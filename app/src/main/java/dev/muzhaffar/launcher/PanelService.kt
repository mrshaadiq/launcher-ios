package dev.muzhaffar.launcher

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.Executors

/**
 * Letak garis penarik panel, dari atas layar. Menumpang di bagian bawah status bar, jadi ketukan ke app di bawahnya
 * tidak pernah tertelan, dan sisa di atasnya tetap milik panel sistem. Null saat mendatar: game dan video jangan terganggu.
 * Kalau panel bawaan sudah mati ([taken]), seluruh status bar jadi milik Beranda, mulai dari tepi teratas.
 */
fun edgeStrip(statusBar: Int, wanted: Int, landscape: Boolean, taken: Boolean = false): IntRange? =
    when {
        landscape -> null
        taken -> 0 until statusBar
        else -> statusBar - minOf(wanted, statusBar * 2 / 3) until statusBar
    }

/**
 * Menangkap geseran dari tepi atas layar dan menampilkan panel: separuh kanan = pusat kontrol,
 * separuh kiri = notifikasi. Juga memunculkan lapisan kunci saat layar mati.
 *
 * Tidak membaca isi layar (canRetrieveWindowContent = false). Potret layar dipakai sebagai latar buram panel
 * dan gambar kartu pemindah aplikasi, disimpan di memori saja.
 */
class PanelService : AccessibilityService() {

    companion object {
        private const val BLUR_SCALE = 10

        /** Selama ini tanpa kabar dari Beranda atau app lain berarti jarinya ditahan. */
        private const val HELD = 450L
        private var running: PanelService? = null

        /** Dipakai Beranda untuk geseran dari bagian atas home. False kalau layanan mati atau panel dimatikan. */
        fun open(control: Boolean): Boolean {
            val service = running ?: return false
            if (!Prefs.panelEnabled(service)) return false
            service.beginPull(control)
            return true
        }

        /** Beranda tampil lagi karena gestur pulang. */
        fun onHome() {
            running?.landed()
        }

        /** App yang baru ditinggalkan, supaya Beranda bisa menyusutkannya ke ikonnya. Hanya sekali baca. */
        fun takeLeft(): RecentApp? = running?.run {
            val app = if (restoring == null) left ?: current else null
            left = null
            current = null
            app
        }

        /**
         * Selama gestur pulang, Android baru menampilkan Beranda setelah animasinya sendiri selesai. Sampai saat itu
         * Beranda digambar di jendela layanan ini, jadi kartunya terlihat menyusut ke ikon.
         */
        fun mirror(home: View, onShown: () -> Unit) {
            running?.addMirror(home, onShown) ?: onShown()
        }

        /** Gestur milik Beranda sendiri sedang membawa pulang sebuah kartu, menunggu [land]. */
        val landing get() = running?.gesture?.landing == true

        /** Beranda siap: kartunya menyusut ke ikon di [target], atau memudar kalau ikonnya tidak tampil. */
        fun land(home: View, target: RectF?, icon: Bitmap?, onStep: (Float) -> Unit, onEnd: () -> Unit) {
            running?.landCard(home, target, icon, onStep, onEnd) ?: onEnd()
        }

        fun homeVisible() {
            running?.apply { if (gesture?.landing != true && mirror?.home != null) handler.postDelayed(unmirror, 50) }
        }

        /** PIN dibatalkan: lapisan kunci kembali. App di baliknya ikut melapor sebentar, itu bukan tanda untuk menyingkir. */
        fun showLock() {
            running?.apply {
                lockSettled = SystemClock.uptimeMillis() + 1200
                addLock()
            }
        }
        fun hideLock() = running?.removeLock() ?: Unit

        /** Membuka satu notifikasi penuh dengan tombolnya. False kalau layanan mati atau HP terkunci. */
        fun detail(sbn: StatusBarNotification, onOpen: () -> Unit): Boolean {
            val service = running ?: return false
            if (service.locked) return false
            service.showDetail(sbn, onOpen)
            return true
        }

        /** Jari masih menarik (dy piksel sejak panel dipanggil), lalu dilepas dengan kecepatan tertentu. */
        fun pull(dy: Float) = running?.pullTo(dy) ?: Unit
        fun release(velocity: Float) = running?.releasePull(velocity) ?: Unit
    }

    private var windowManager: WindowManager? = null
    private var strip: View? = null
    private var stripAt: IntRange? = null

    /** Layar mati atau terkunci: panel bawaan harus hidup supaya layar PIN normal. */
    private var locked = false
    private var frame: PanelFrame? = null
    private var opening = false

    /** Jarak tarikan terakhir; null kalau jari sudah lepas. */
    private var pull: Float? = null

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.PANEL_ENABLED) applyEnabled()
        if (key == Prefs.SWITCHER_ENABLED) {
            if (!Prefs.switcherEnabled(this)) RecentApps.forget(this)
            updateTakeover()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> {
                    removeLock()
                    lockChanged(false)
                }
                // Belum sempat terkunci waktu dinyalakan lagi: jangan menutupi HP yang terbuka.
                Intent.ACTION_SCREEN_ON -> if (!keyguard.isKeyguardLocked) {
                    removeLock()
                    lockChanged(false)
                }
                Intent.ACTION_SCREEN_OFF -> {
                    lockChanged(true)
                    removeBanner()
                    removeDetail()
                    restoring = null
                    removePanel()
                    removeSwitcher()
                    gesture?.finish()
                    removeMirror()
                    handler.removeCallbacksAndMessages(null)
                    if (!Prefs.lockEnabled(context)) return
                    if (keyguard.isDeviceSecure) addLock() else openLock(ask = false)
                }
            }
        }
    }

    // ---- Layar kunci ----

    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private var lock: LockView? = null
    private var lockSettled = 0L

    /** Layar selalu-menyala (AOD) milik sistem tidak boleh tertutup. */
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(id: Int) = dimLock()
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
    }

    private fun dimLock() {
        val state = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.state
        lock?.visibility = if (state == Display.STATE_DOZE || state == Display.STATE_DOZE_SUSPEND) View.INVISIBLE else View.VISIBLE
    }

    /**
     * Digambar di atas kunci asli, bukan menggantikannya: kunci asli yang tertutup activity berhenti
     * mendengarkan sidik jari, sedangkan yang tertutup lapisan ini tetap mendengarkan.
     */
    private fun addLock() {
        if (lock != null) return
        val view = LockView(ContextThemeWrapper(this, R.style.Theme_Beranda), showText = false, throwAway = true) { openLock(ask = true) }
        val lp = overlay().apply { flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE }
        windowManager?.addView(view, lp)
        lock = view
        view.start()
        dimLock()
    }

    private fun removeLock() {
        val view = lock ?: return
        lock = null
        view.stop()
        windowManager?.removeView(view)
    }

    private fun openLock(ask: Boolean) {
        try {
            startActivity(LockActivity.intent(this, ask), ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle())
        } catch (e: Exception) {
            // Sebagian HP melarang; kunci asli tetap jalan.
            removeLock()
        }
    }

    override fun onServiceConnected() {
        running = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        Prefs.get(this).registerOnSharedPreferenceChangeListener(prefsListener)
        if (Prefs.switcherEnabled(this)) RecentApps.load(this)
        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, handler)
        locked = keyguard.isKeyguardLocked
        Kuasa.onChanged = { placeStrips() }
        NotifService.onConnection = { updateTakeover() }
        NotifService.onBanner = { showBanner(it) }
        NotifService.onGone = { key ->
            banner?.let { if (it.sbn.key == key) it.leave() }
            detail?.let { if (it.sbn.key == key) it.close() }
        }
        applyEnabled()
    }

    private fun lockChanged(now: Boolean) {
        locked = now
        updateTakeover()
    }

    private val landscape get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /** Panel dan gestur bawaan dimatikan selama Beranda bisa menggantikannya, lalu garis-garis penarik menyesuaikan. */
    private fun updateTakeover() {
        Kuasa.apply(this, panelFlags(Prefs.panelEnabled(this), NotifService.instance != null, locked, landscape) +
            gestureFlags(Prefs.switcherEnabled(this), Setup.isHome(this), swipeNavigation(), locked, landscape))
        placeStrips()
    }

    /** Navigasi Android memakai gestur (2), bukan tiga tombol (0) atau dua tombol (1). */
    private fun swipeNavigation(): Boolean {
        val id = resources.getIdentifier("config_navBarInteractionMode", "integer", "android")
        return id != 0 && resources.getInteger(id) == 2
    }

    private fun placeStrips() {
        placeStrip()
        placeGesture()
    }

    /** Garis tepi dipasang hanya kalau pusat kontrol aktif di pengaturan launcher. */
    private fun applyEnabled() {
        if (!Prefs.panelEnabled(this)) removePanel()
        updateTakeover()
    }

    private fun placeStrip() {
        val at = if (Prefs.panelEnabled(this)) edgeStrip(statusBarHeight(), dp(24), landscape, Kuasa.held.takesPanel) else null
        // Letaknya sama: jangan diganti, siapa tahu jari sedang menarik dari sana.
        if (at == stripAt) return
        strip?.let { windowManager?.removeView(it) }
        strip = null
        stripAt = at
        at?.let { addStrip(it) }
    }

    /** Layar diputar: garisnya disembunyikan atau dipasang lagi. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (windowManager != null) applyEnabled()
    }

    // ---- Gestur bawah ----

    private var gesture: HomeGesture? = null

    /** Pemindah app yang dibuka gestur milik Beranda: Beranda sudah tampil di belakangnya. */
    private var ownSwitcher = false

    /** Hanya dipasang kalau gestur bawaan benar-benar mati, supaya tidak pernah ada dua. */
    private fun placeGesture() {
        if (Kuasa.held.takesGestures == (gesture != null)) return
        gesture?.let {
            gesture = null
            windowManager?.removeView(it)
            return
        }
        val view = HomeGesture(ContextThemeWrapper(this, R.style.Theme_Beranda), host)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            dp(18),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        windowManager?.addView(view, lp)
        gesture = view
        view.shown = !atHome
    }

    private var atHome = false
        set(value) {
            field = value
            gesture?.shown = !value
        }

    private val host = object : GestureHost {
        override val front get() = current
        override val previous get() = RecentApps.list.firstOrNull { it !== current }

        override fun screenshot(done: (Bitmap?) -> Unit) =
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                // Dibiarkan sebagai bitmap perangkat keras: tajam dan tanpa menyalin.
                override fun onSuccess(screenshot: ScreenshotResult) =
                    done(screenshot.hardwareBuffer.use { Bitmap.wrapHardwareBuffer(it, screenshot.colorSpace) })

                override fun onFailure(errorCode: Int) = done(null)
            })

        override fun cover(view: View) {
            handler.removeCallbacks(snap)
            // Cermin Beranda harus di bawah kartunya, jadi dipasang lebih dulu.
            armMirror()
            handler.removeCallbacks(unmirror)
            windowManager?.addView(view, overlay().apply {
                flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            })
        }

        override fun uncover(view: View) {
            windowManager?.removeView(view)
            if (mirror?.home == null) removeMirror() else handler.postDelayed(unmirror, 120)
        }

        override fun goHome() {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }

        override fun start(app: RecentApp) = this@PanelService.start(app)
        override fun openSwitcher(from: RectF?) = showSwitcher(own = true, from = from)

        override fun leaveSwitcher(end: GestureEnd) {
            val view = switcher ?: return
            val app = view.front
            when {
                end == GestureEnd.STAY && app != null -> {
                    current = app
                    view.reveal(app)
                }
                end == GestureEnd.HOME -> {
                    goHome()
                    view.close(home = false)
                }
                // App di belakangnya dipulangkan diam-diam, jadi kartu yang dibuang atau dipilih tidak meninggalkan sisa.
                app != null -> goHome()
            }
        }
    }

    private fun landCard(home: View, target: RectF?, icon: Bitmap?, onStep: (Float) -> Unit, onEnd: () -> Unit) {
        addMirror(home) { gesture?.land(target, icon, onStep, onEnd) ?: onEnd() }
    }

    /** Garis bawah hitam di atas latar terang, putih di atas latar gelap. */
    private fun tint(shot: Bitmap?) {
        gesture?.dark = shot?.let {
            val y = it.height - it.height / 60
            val spots = floatArrayOf(0.1f, 0.25f, 0.75f, 0.9f).map { x -> Color.luminance(it.getPixel((it.width * x).toInt(), y)) }
            spots.average() > 0.4
        }
    }

    // ---- Banner dan rincian notifikasi ----

    private var banner: BannerView? = null

    /** Notifikasi yang potret latarnya sedang diambil. */
    private var coming: String? = null
    private var detail: NotificationDetail? = null

    /** Potret layar yang diburamkan, untuk latar. Null kalau app-nya melarang. */
    private fun blurredScreen(done: (Bitmap?) -> Unit) =
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) = done(screenshot.hardwareBuffer.use { buffer ->
                Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                    ?.let { Wallpaper.blur(it, BLUR_SCALE) }
            })

            override fun onFailure(errorCode: Int) = done(null)
        })

    /**
     * Android tidak menampilkan banner apa pun, termasuk telepon masuk, selama panel bawaannya dimatikan. Jadi banner
     * Beranda tampil persis selama itu, dan tidak punya saklar sendiri supaya telepon tidak pernah terlewat.
     */
    private fun showBanner(sbn: StatusBarNotification) {
        if (locked || lock != null || !Kuasa.held.takesPanel) return
        val now = banner?.takeUnless { it.leaving }
        if (now?.sbn?.key == sbn.key) return now.bind(sbn)
        if (!sbn.insistent) {
            // Telepon yang belum dijawab tidak boleh tergeser pesan. Di panel notifikasi, kartunya sudah tampil di daftar.
            if (now?.sbn?.insistent == true || frame != null || detail != null) return
        } else closePanel()
        if (coming == sbn.key) return
        coming = sbn.key
        blurredScreen { shot ->
            if (coming == sbn.key) coming = null
            // Potretnya datang belakangan; notifikasinya bisa sudah hilang atau HP sudah terkunci.
            val latest = NotifService.active[sbn.key]
            if (locked || latest == null) return@blurredScreen
            removeBanner()
            val glass = shot?.let { GlassSource(it, BLUR_SCALE.toFloat(), 0.35f) }
            lateinit var view: BannerView
            view = BannerView(ContextThemeWrapper(this, R.style.Theme_Beranda), latest, glass, onDetail = { showDetail(it) {} }) {
                if (banner === view) removeBanner()
            }
            windowManager?.addView(view, overlay().apply {
                height = WindowManager.LayoutParams.WRAP_CONTENT
                gravity = Gravity.TOP
                flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            })
            banner = view
        }
    }

    private fun removeBanner() {
        val view = banner ?: return
        banner = null
        windowManager?.removeView(view)
    }

    private fun showDetail(sbn: StatusBarNotification, onOpen: () -> Unit) {
        if (detail != null) return
        blurredScreen { shot ->
            if (locked || detail != null) return@blurredScreen
            val dim = ColorDrawable(Color.argb(if (shot == null) 225 else 110, 0, 0, 0))
            val back = if (shot == null) dim else LayerDrawable(arrayOf(BitmapDrawable(resources, shot), dim))
            val glass = shot?.let { GlassSource(it, BLUR_SCALE.toFloat(), 0.3f) }
            val view = NotificationDetail(ContextThemeWrapper(this, R.style.Theme_Beranda), sbn, back, glass, onOpen) { removeDetail() }
            @Suppress("DEPRECATION")
            windowManager?.addView(view, overlay().apply { softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE })
            detail = view
        }
    }

    private fun removeDetail() {
        val view = detail ?: return
        detail = null
        windowManager?.removeView(view)
    }

    // ---- Pemindah aplikasi ----

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var switcher: AppSwitcher? = null
    private var current: RecentApp? = null

    private var left: RecentApp? = null
    private var lastPkg: String? = null

    /** App yang harus kembali tampil karena geseran dari tepi bawah hanya dimaksudkan menutup panel. */
    private var restoring: RecentApp? = null

    private var mirror: Mirror? = null
    private val unmirror = Runnable { removeMirror() }
    private var landedAt = 0L

    /** Jendela bening yang disiapkan saat gestur mulai, supaya Beranda langsung tergambar begitu jari lepas. */
    private inner class Mirror : View(this@PanelService) {
        var home: View? = null
        var onShown: (() -> Unit)? = null

        override fun onDraw(canvas: Canvas) {
            val target = home ?: return
            target.draw(canvas)
            onShown?.let { post(it) }
            onShown = null
            postInvalidateOnAnimation()
        }
    }

    private fun armMirror() {
        if (mirror != null) return
        val lp = overlay().apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        mirror = Mirror().also { windowManager?.addView(it, lp) }
        handler.removeCallbacks(unmirror)
        handler.postDelayed(unmirror, 1500)
    }

    private fun addMirror(home: View, onShown: () -> Unit) {
        armMirror()
        mirror?.apply {
            this.home = home
            this.onShown = onShown
            invalidate()
        }
        handler.removeCallbacks(unmirror)
        handler.postDelayed(unmirror, 1500)
    }

    private fun removeMirror() {
        handler.removeCallbacks(unmirror)
        mirror?.let { windowManager?.removeView(it) }
        mirror = null
    }

    private val openSwitcher = Runnable { showSwitcher() }
    private val snap = Runnable { snapshotCurrent() }
    private val restore = Runnable { restoring?.let { start(it) } }
    private val restored = Runnable {
        restoring = null
        removePanel()
    }

    /** Hanya memakai nama paket dan nama layar yang baru tampil. Isi layar tidak dibaca. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // Telepon masuk, alarm, menu daya, atau kamera muncul di bawah lapisan kunci: beri jalan.
        if (lock != null && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && SystemClock.uptimeMillis() > lockSettled &&
            coversLock(event.packageName?.toString(), event.className?.toString(), packageName)) removeLock()
        // App-nya sendiri sudah tampil (telepon yang dibuka, misalnya): banner-nya tidak perlu lagi.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && banner?.sbn?.packageName == event.packageName?.toString()) banner?.leave()
        if (!Prefs.switcherEnabled(this)) return
        val pkg = event.packageName?.toString() ?: return
        // Launcher utama bisa diganti di pengaturan mana pun; gestur bawaan harus kembali kalau bukan Beranda lagi.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != lastPkg) {
            lastPkg = pkg
            updateTakeover()
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            // Digulung atau diketuk: potret lagi setelah tenang, supaya kartu sama dengan layar yang ditinggalkan.
            if (pkg == current?.component?.packageName) {
                handler.removeCallbacks(snap)
                handler.postDelayed(snap, 700)
            }
            return
        }
        val screen = event.className?.toString().orEmpty()
        // Dialog dan jendela kecil memakai nama kelas Android; yang dihitung hanya layar penuh.
        if (pkg == packageName) {
            when (screen.substringAfterLast('.')) {
                "HomeActivity", "AllAppsActivity" -> {
                    if (restoring == null) current = null
                    atHome = screen.endsWith("HomeActivity")
                    handler.removeCallbacks(snap)
                }
                "NotesActivity", "NoteActivity" -> shown(RecentApps.onShown(this, pkg, NotesActivity::class.java))
                "SettingsActivity", "UjiActivity" -> shown(RecentApps.onShown(this, pkg, SettingsActivity::class.java))
            }
            return
        }
        if (screen.contains("Recents")) {
            handler.removeCallbacks(snap)
            // Usap cepat: Beranda sudah melapor lebih dulu daripada peristiwa ini.
            if (landedAt >= event.eventTime || switcher != null || frame != null || restoring != null) return
            // Muncul begitu jari mulai menggeser. Dari app, kartu bawaan menempel di jari sampai jelas ditahan;
            // pulang, batal, atau pindah app selalu disusul layar lain sebelum itu. Dari Beranda tidak ada kartu
            // yang perlu diikuti, jadi langsung ditutup.
            left = current
            if (current != null) armMirror()
            handler.removeCallbacks(openSwitcher)
            handler.postDelayed(openSwitcher, if (current == null) 0 else HELD)
            return
        }
        if (!screen.startsWith("android.")) atHome = false
        val app = RecentApps.onShown(this, pkg)
        if (app != null && (current !== app || !screen.startsWith("android."))) shown(app)
    }

    private fun shown(app: RecentApp?) {
        if (app == null) return
        atHome = false
        if (current !== app) tint(app.snapshot)
        gesture?.appShown(app)
        left = null
        handler.removeCallbacks(openSwitcher)
        if (gesture?.landing != true) removeMirror()
        switcher?.reveal(app)
        if (restoring === app) {
            handler.removeCallbacks(restore)
            handler.removeCallbacks(restored)
            handler.postDelayed(restored, 250)
        }
        current = app
        handler.removeCallbacks(snap)
        // Setelah layarnya jadi, lalu dua kali lagi untuk isi yang selesai dimuat belakangan.
        for (wait in longArrayOf(900, 3000, 8000)) handler.postDelayed(snap, wait)
    }

    private fun landed() {
        landedAt = SystemClock.uptimeMillis()
        handler.removeCallbacks(openSwitcher)
        if (restoring != null) {
            handler.removeCallbacks(restore)
            handler.post(restore)
            return
        }
        if (!ownSwitcher) switcher?.land()
    }

    /** Panel ditutup dari tepi bawah. Kalau di bawahnya ada app, app itu dikembalikan di balik panel. */
    private fun keepApp() {
        val app = current ?: return
        restoring = app
        handler.postDelayed(restore, 900)
        handler.postDelayed(restored, 2200)
    }

    private fun start(app: RecentApp) {
        runCatching {
            getSystemService(LauncherApps::class.java).startMainActivity(
                app.component, Process.myUserHandle(), null, ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
            )
        }
    }

    private fun snapshotCurrent() {
        val app = current ?: return
        if (frame != null || opening || switcher != null) return
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val small = screenshot.hardwareBuffer.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)?.let {
                        Bitmap.createScaledBitmap(it, it.width / 2, it.height / 2, true).copy(Bitmap.Config.RGB_565, false)
                    }
                }
                handler.post {
                    if (current === app) {
                        app.snapshot = small
                        tint(small)
                    }
                }
            }

            // Aplikasi yang melarang potret layar cukup tampil dengan ikonnya.
            override fun onFailure(errorCode: Int) {}
        })
    }

    private fun showSwitcher(own: Boolean = false, from: RectF? = null) {
        if (switcher != null) return
        Kuasa.connect(this)
        ownSwitcher = own
        if (!own) removeMirror()
        val front = current
        val view = AppSwitcher(ContextThemeWrapper(this, R.style.Theme_Beranda), RecentApps.list.toList(),
            following = front != null && RecentApps.list.firstOrNull() === front,
            home = if (front == null) HomeActivity.picture() else null,
            from = from,
            sure = own,
            // Recents bawaan masih ada di belakang; ganti Beranda dulu sebelum kartu memudar.
            onHome = {
                left = null
                if (!own) performGlobalAction(GLOBAL_ACTION_HOME)
            }) { removeSwitcher() }
        // Fokus dan sentuhan baru diminta setelah gesturnya selesai, supaya sistem tidak menganggapnya terganggu.
        val lp = overlay().apply { flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE }
        windowManager?.addView(view, lp)
        switcher = view
        current = null
        handler.postDelayed({
            if (switcher === view) windowManager?.updateViewLayout(view, overlay())
        }, if (own) 0 else 900)
    }

    private fun removeSwitcher() {
        val view = switcher ?: return
        switcher = null
        windowManager?.removeView(view)
    }

    override fun onInterrupt() {
        removePanel()
    }

    override fun onDestroy() {
        running = null
        Kuasa.onChanged = null
        NotifService.onConnection = null
        NotifService.onBanner = null
        NotifService.onGone = null
        removeBanner()
        removeDetail()
        // Tanpa layanan ini tidak ada panel Beranda, jadi panel bawaan harus kembali.
        Kuasa.apply(this, TakeoverFlags.NONE)
        handler.removeCallbacksAndMessages(null)
        worker.shutdown()
        removeSwitcher()
        removeMirror()
        RecentApps.clear()
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        runCatching { unregisterReceiver(screenReceiver) }
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        removeLock()
        removePanel()
        strip?.let { windowManager?.removeView(it) }
        strip = null
        gesture?.let { windowManager?.removeView(it) }
        gesture = null
        super.onDestroy()
    }

    /** Garis tipis di atas status bar. Geseran ke bawah menarik panel. */
    private fun addStrip(at: IntRange) {
        val view = View(this)
        var downY = 0f
        var opened = false
        var tracker: VelocityTracker? = null
        view.setOnTouchListener { _, e ->
            val moved = e.rawY - downY
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY
                    opened = false
                    tracker = VelocityTracker.obtain()
                }
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL -> {
                    if (!opened && moved > dp(16)) {
                        opened = true
                        beginPull(control = e.rawX > resources.displayMetrics.widthPixels / 2)
                    }
                    if (opened) pullTo(moved)
                }
            }
            tracker?.addMovement(e)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                val velocity = tracker?.run { computeCurrentVelocity(1000); yVelocity } ?: 0f
                tracker?.recycle()
                tracker = null
                // Sistem sering mengambil gestur ini dan mengirim CANCEL; panel tetap dilanjutkan terbuka.
                if (opened) releasePull(if (e.actionMasked == MotionEvent.ACTION_CANCEL) 1000f else velocity)
            }
            true
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            at.last - at.first + 1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            // Tanpa ini Android mendorong garisnya ke bawah status bar.
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            y = at.first
        }

        windowManager?.addView(view, lp)
        strip = view
    }

    private fun beginPull(control: Boolean) {
        // Panel lama masih meluncur menutup: tarikan baru langsung menggantikannya.
        if (frame?.closing == true && restoring == null) removePanel()
        if (frame != null || opening) return
        pull = 0f
        val themed = ContextThemeWrapper(this, R.style.Theme_Beranda)
        if (!control) {
            val face = LockFace(themed, showTime = true, showText = true, camera = LockFace.CAMERA) { closePanel() }
            show(face, LockFace.backdrop(this), sheet = true)
            return
        }
        // Potret layar sekali, buramkan, lalu tampilkan. Kalau gagal, pakai warna semi transparan.
        opening = true
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val blurred = screenshot.hardwareBuffer.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                        ?.copy(Bitmap.Config.ARGB_8888, false)
                        ?.let { Wallpaper.blur(it, BLUR_SCALE) }
                }
                showControls(themed, blurred)
            }

            override fun onFailure(errorCode: Int) = showControls(themed, null)
        })
    }

    private fun showControls(themed: Context, blurred: Bitmap?) {
        opening = false
        if (frame != null) return
        val dim = ColorDrawable(Color.argb(if (blurred == null) 225 else 118, 0, 0, 0))
        val glass = blurred?.let { GlassSource(it, BLUR_SCALE.toFloat(), 0.3f) }
        val controls = ControlPanel(themed, glass, onPower = {
            removePanel()
            performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
        }) { closePanel() }
        val back = if (blurred == null) dim else LayerDrawable(arrayOf(BitmapDrawable(resources, blurred), dim))
        show(controls, back, sheet = false)
    }

    private fun show(content: PanelContent, backdrop: Drawable, sheet: Boolean) {
        val view = PanelFrame(this, content, backdrop, sheet, current?.snapshot, { keepApp() }) {
            // Jendelanya tetap menutupi sampai app di bawahnya kembali.
            if (restoring == null) removePanel()
        }
        windowManager?.addView(view, overlay())
        frame = view
        content.start()
        // Jari bisa sudah lepas selama potret layar diambil.
        val dy = pull
        if (dy != null) view.pull(dy) else view.settle(open = true)
    }

    private fun overlay() = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Boleh fokus, supaya tombol kembali menutup panel dan navigasi sistem bisa disembunyikan sementara.
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            // Menutupi seluruh layar, termasuk di balik status bar dan navigasi.
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

    private fun pullTo(dy: Float) {
        if (pull == null) return
        pull = dy
        frame?.pull(dy)
    }

    private fun releasePull(velocity: Float) {
        if (pull == null) return
        pull = null
        frame?.releasePull(velocity)
    }

    private fun closePanel() = frame?.close() ?: Unit

    private fun removePanel() {
        val view = frame ?: return
        frame = null
        view.content.stop()
        windowManager?.removeView(view)
    }
}
