package dev.muzhaffar.launcher

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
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
 * Menangkap geseran dari tepi atas layar dan menampilkan panel: separuh kanan = pusat kontrol,
 * separuh kiri = notifikasi. Juga memunculkan lapisan kunci saat layar mati.
 *
 * Tidak membaca isi layar (canRetrieveWindowContent = false). Potret layar dipakai sebagai latar buram panel
 * dan gambar kartu pemindah aplikasi, disimpan di memori saja.
 */
class PanelService : AccessibilityService() {

    companion object {
        private const val BLUR_SCALE = 10
        private var running: PanelService? = null

        /** Dipakai Beranda untuk geseran dari bagian atas home. False kalau layanan mati atau panel dimatikan. */
        fun open(control: Boolean): Boolean {
            val service = running ?: return false
            if (!Prefs.panelEnabled(service)) return false
            service.beginPull(control)
            return true
        }

        /** Beranda tampil lagi karena gestur pulang: pemindah aplikasi yang masih terbuka ikut ditutup. */
        fun onHome() {
            running?.switcher?.close()
        }

        /** Jari masih menarik (dy piksel sejak panel dipanggil), lalu dilepas dengan kecepatan tertentu. */
        fun pull(dy: Float) = running?.pullTo(dy) ?: Unit
        fun release(velocity: Float) = running?.releasePull(velocity) ?: Unit
    }

    private var windowManager: WindowManager? = null
    private var strip: View? = null
    private var frame: PanelFrame? = null
    private var opening = false

    /** Jarak tarikan terakhir; null kalau jari sudah lepas. */
    private var pull: Float? = null

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.PANEL_ENABLED) applyEnabled()
        if (key == Prefs.SWITCHER_ENABLED && !Prefs.switcherEnabled(this)) RecentApps.clear()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            removePanel()
            removeSwitcher()
            handler.removeCallbacksAndMessages(null)
            if (Prefs.lockEnabled(context)) {
                try {
                    startActivity(Intent(context, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    // Sebagian HP melarang; kunci asli tetap jalan.
                }
            }
        }
    }

    override fun onServiceConnected() {
        running = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        Prefs.get(this).registerOnSharedPreferenceChangeListener(prefsListener)
        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        applyEnabled()
    }

    /** Garis tepi dipasang hanya kalau pusat kontrol aktif di pengaturan launcher. */
    private fun applyEnabled() {
        if (Prefs.panelEnabled(this)) {
            if (strip == null) addStrip()
        } else {
            removePanel()
            strip?.let { windowManager?.removeView(it) }
            strip = null
        }
    }

    // ---- Pemindah aplikasi ----

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var switcher: AppSwitcher? = null
    private var current: RecentApp? = null

    private val openSwitcher = Runnable { showSwitcher() }
    private val snap = Runnable { snapshotCurrent() }

    /** Hanya memakai nama paket dan nama layar yang baru tampil. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || !Prefs.switcherEnabled(this)) return
        val pkg = event.packageName?.toString() ?: return
        val screen = event.className?.toString().orEmpty()
        if (pkg == packageName) {
            // Jendela panel sendiri juga mengirim peristiwa; yang dihitung hanya layar Beranda.
            if (screen.endsWith("HomeActivity")) {
                current = null
                handler.removeCallbacks(openSwitcher)
                handler.removeCallbacks(snap)
                switcher?.close()
            }
            return
        }
        if (screen.contains("Recents")) {
            handler.removeCallbacks(snap)
            // Layar recents muncul begitu jari mulai menggeser, juga saat cuma mau pulang. Setengah detik tanpa
            // Beranda berarti jarinya ditahan.
            if (switcher == null) {
                handler.removeCallbacks(openSwitcher)
                handler.postDelayed(openSwitcher, 480)
            }
            return
        }
        val app = RecentApps.onShown(this, pkg) ?: return
        current = app
        handler.removeCallbacks(openSwitcher)
        handler.removeCallbacks(snap)
        // Setelah layarnya jadi, lalu dua kali lagi untuk isi yang selesai dimuat belakangan.
        for (wait in longArrayOf(1200, 3000, 8000)) handler.postDelayed(snap, wait)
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
                handler.post { if (current === app) app.snapshot = small }
            }

            // Aplikasi yang melarang potret layar cukup tampil dengan ikonnya.
            override fun onFailure(errorCode: Int) {}
        })
    }

    private fun showSwitcher() {
        if (switcher != null) return
        removePanel()
        val view = AppSwitcher(ContextThemeWrapper(this, R.style.Theme_Beranda), RecentApps.list.toList(),
            // Recents bawaan masih ada di belakang; ganti Beranda dulu sebelum kartu memudar.
            onHome = { performGlobalAction(GLOBAL_ACTION_HOME) }) { removeSwitcher() }
        windowManager?.addView(view, overlay())
        switcher = view
        current = null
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
        handler.removeCallbacksAndMessages(null)
        worker.shutdown()
        removeSwitcher()
        RecentApps.clear()
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        runCatching { unregisterReceiver(screenReceiver) }
        removePanel()
        strip?.let { windowManager?.removeView(it) }
        strip = null
        super.onDestroy()
    }

    /** Garis tipis di tepi atas. Geseran ke bawah menarik panel. */
    private fun addStrip() {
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
            dp(24),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            // Status bar sistem menangkap sentuhan di atasnya lebih dulu, jadi garis ini ditaruh tepat di bawahnya.
            y = this@PanelService.statusBarHeight()
        }

        windowManager?.addView(view, lp)
        strip = view
    }

    private fun beginPull(control: Boolean) {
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
        val view = PanelFrame(this, content, backdrop, sheet) { removePanel() }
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
