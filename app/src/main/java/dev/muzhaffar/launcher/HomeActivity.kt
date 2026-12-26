package dev.muzhaffar.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RectF
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.os.UserHandle
import android.provider.Settings
import android.view.DragEvent
import android.view.HapticFeedbackConstants
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import java.io.File
import kotlin.math.abs

class HomeActivity : Activity() {

    private lateinit var root: FrameLayout
    private lateinit var pager: ViewPager2
    private lateinit var dockRow: LinearLayout
    private lateinit var dots: TextView
    private var paging = false
    private lateinit var done: TextView
    private lateinit var edges: List<View>
    private lateinit var widgets: Widgets

    private var installed: Map<String, LauncherActivityInfo> = emptyMap()
    private var model: HomeModel = HomeModel.empty()
    private val file by lazy { File(filesDir, "home.json") }

    private var editing = false
    private var dragging = false
    private var folder: FolderOverlay? = null
    private var lastFlip = 0L
    private var downX = 0f
    private var downY = 0f
    private var swipeDone = false
    private var pulling = false
    private var tracker: VelocityTracker? = null

    private lateinit var content: LinearLayout
    private var launch: LaunchOverlay? = null
    /** Beranda baru kembali dari aplikasi lain, belum lama tampil. */
    private var returning = false
    private var drawnState = ""

    companion object {
        private var shown: HomeActivity? = null

        /** Sejauh ini Beranda mundur waktu kartu app mulai menyusut pulang. */
        private const val APART = 0.43f

        /** Potret buram Beranda untuk latar pemindah app. */
        fun picture(): Bitmap? = shown?.snapshot()

        /** Daftar app yang sudah dibaca Beranda, supaya pencarian tidak membacanya lagi. Null kalau belum ada. */
        fun apps(): Map<String, LauncherActivityInfo>? = shown?.installed?.takeIf { it.isNotEmpty() }
    }

    private lateinit var probe: SurfaceView
    private var anchor: IBinder? = null

    override fun onDestroy() {
        if (shown === this) shown = null
        Panel.unanchor(this, anchor)
        getSystemService(LauncherApps::class.java).unregisterCallback(appsChanged)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shown = this
        setContentView(R.layout.activity_home)
        root = findViewById(R.id.root)
        // Tidak pernah tampil; hanya jalan resmi untuk mendapat tanda jendela ini.
        probe = SurfaceView(this).apply { visibility = View.GONE }
        root.addView(probe, 1, 1)
        pager = findViewById(R.id.pager)
        dockRow = findViewById(R.id.dock)
        dots = findViewById(R.id.dots)
        done = findViewById(R.id.done)
        edges = listOf(findViewById(R.id.edge_left), findViewById(R.id.edge_right))
        widgets = Widgets(this) { refresh() }

        // Wallpaper digambar sampai ke balik status bar dan navigasi.
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val status = StatusBar(this)
        content = findViewById(R.id.content)
        content.addView(status, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
        content.setOnApplyWindowInsetsListener { v, insets ->
            // Status bar Android disembunyikan, tingginya tetap dipakai oleh status bar sendiri.
            val top = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            status.layoutParams = status.layoutParams.apply { height = top }
            v.setPadding(0, 0, 0, insets.getInsets(WindowInsets.Type.navigationBars()).bottom)
            insets
        }
        hideStatusBar()

        pager.adapter = PageAdapter()
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                GlassDrawable.invalidateTree(pager)
            }
            override fun onPageSelected(position: Int) = updateDots()
            override fun onPageScrollStateChanged(state: Int) {
                paging = state != ViewPager2.SCROLL_STATE_IDLE
                updateDots()
            }
        })

        getSystemService(LauncherApps::class.java).registerCallback(appsChanged)
        done.setOnClickListener { setEditing(false) }
        dots.typeface = Tokens.semibold(this)
        dots.setOnClickListener { startActivity(Intent(this, AllAppsActivity::class.java)) }
        edges.forEachIndexed { i, edge -> edge.setOnDragListener { _, e -> onEdgeDrag(e, if (i == 0) -1 else 1) } }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideStatusBar()
            Panel.homeVisible()
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.host.startListening()
        Panel.refresh(this)
        // Baru ada setelah jendelanya terpasang, jadi ditanyakan tiap kali tampil.
        root.post {
            anchor = probe.hostToken ?: return@post
            Panel.anchor(this, anchor)
        }
        registerReceiver(minute, IntentFilter(Intent.ACTION_TIME_TICK))
    }

    override fun onStop() {
        returning = true
        widgets.host.stopListening()
        unregisterReceiver(minute)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        val look = "${Wallpaper.version}/${Prefs.glassTint(this)}"
        if (look != drawnLook) {
            drawnLook = look
            root.background = BitmapDrawable(resources, Wallpaper.sharp(this))
            dockRow.background = GlassDrawable(dockRow, dp(Tokens.RADIUS_DOCK).toFloat())
            dots.background = GlassDrawable(dots, dp(16).toFloat())
            done.background = GlassDrawable(done, dp(16).toFloat())
            drawnState = ""
        }
        if (installed.isEmpty()) refresh() else root.postDelayed(lateRefresh, 700)
        if (!Prefs.get(this).getBoolean(Prefs.SETUP_SEEN, false)) {
            Prefs.get(this).edit().putBoolean(Prefs.SETUP_SEEN, true).apply()
            if (!Setup.complete(this)) startActivity(Setup.intent(this))
        }
        NotifService.reconnect(this)
        Panel.onHome()
        val left = Panel.takeLeft()
        if (Panel.landing) {
            glide(left)
            root.postDelayed({ returning = false }, 400)
            return
        }
        returnToIcon(left)
        if (left != null && returning) {
            Panel.mirror(root) { collapseLaunch() }
            root.postDelayed({ if (hasWindowFocus()) collapseLaunch() }, 600)
        } else collapseLaunch()
        root.postDelayed({ returning = false }, 400)
    }

    override fun onPause() {
        root.removeCallbacks(lateRefresh)
        super.onPause()
    }

    /** App dipasang, dicopot, atau dinonaktifkan: langsung diperbarui kalau Beranda sedang tampil, selain itu saat kembali. */
    private val appsChanged = object : LauncherApps.Callback() {
        override fun onPackageAdded(name: String, user: UserHandle) = changed()
        override fun onPackageRemoved(name: String, user: UserHandle) = changed()
        override fun onPackageChanged(name: String, user: UserHandle) = changed()
        override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = changed()
        override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = changed()

        private fun changed() {
            if (!hasWindowFocus()) return
            root.removeCallbacks(lateRefresh)
            root.postDelayed(lateRefresh, 300)
        }
    }

    /** Jarum di ikon Jam ikut maju selama Beranda tampil. */
    private val minute = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refreshLive(pager)
            refreshLive(dockRow)
        }
    }

    private fun refreshLive(view: View) {
        if (view is IconCell) view.refreshLive()
        else if (view is ViewGroup) for (i in 0 until view.childCount) refreshLive(view.getChildAt(i))
    }

    private var drawnLook = ""

    /** Daftar aplikasi dibaca di luar UI thread, setelah animasi kembali selesai, dan hanya digambar kalau berubah. */
    private val lateRefresh = Runnable {
        Thread {
            val now = loadInstalled(this)
            runOnUiThread { if (!isDestroyed && !dragging && folder == null) show(now) }
        }.start()
    }

    // ---- Animasi buka dan tutup aplikasi ----

    private fun openApp(id: String, box: IconCell) {
        val info = installed[id]
        if (info == null) {
            Toast.makeText(this, "Aplikasi ini sedang dinonaktifkan", Toast.LENGTH_SHORT).show()
            return
        }
        if (launch != null) return
        launch = card(info.componentName, box).also {
            it.open {
                if (!launchApp(this, info, box)) collapseLaunch()
            }
        }
        // Kalau aplikasinya ternyata tidak pernah tampil, Beranda jangan sampai tertutup kartu.
        root.postDelayed(launchTimeout, 2500)
    }

    /** Kartu di antara ikon dan layar penuh, sudah terpasang di atas Beranda. */
    private fun card(component: android.content.ComponentName, box: IconCell): LaunchOverlay {
        return LaunchOverlay(this, box.iconBitmap, RecentApps.snapshot(component), iconRect(box)) { recede(it) }.also {
            root.addView(it)
            // Saat pulang jendela ini belum ditata ulang sistem, sedangkan kartunya harus langsung tampak.
            it.layout(0, 0, root.width, root.height)
        }
    }

    /**
     * Pulang dari app yang tidak dibuka lewat ikon di sini (pencarian, notifikasi, pemindah app): kartunya tetap
     * menyusut ke ikonnya kalau ikon itu ada di halaman yang tampil.
     */
    private fun returnToIcon(app: RecentApp?) {
        if (app == null) return
        val box = app.component.flattenToString().let { findCell(pager, it) ?: findCell(dockRow, it) }
        if (box == null) {
            launch?.let { root.removeView(it) }
            launch = null
            content.alpha = 1f
            content.scaleX = 0.9f
            content.scaleY = 0.9f
            content.animate().scaleX(1f).scaleY(1f).setDuration(350).setInterpolator(android.view.animation.DecelerateInterpolator(2f))
            return
        }
        launch?.let { root.removeView(it) }
        // Ukuran Beranda dikembalikan dulu supaya letak ikonnya terbaca benar.
        content.scaleX = 1f
        content.scaleY = 1f
        launch = card(app.component, box).also { it.prepareClose() }
    }

    /** Pulang lewat gestur milik Beranda: kartunya masih di jendela layanan, di sini cukup menunjukkan letak ikonnya. */
    private fun glide(app: RecentApp?) {
        launch?.let { root.removeView(it) }
        launch = null
        root.removeCallbacks(launchTimeout)
        recede(0f)
        val box = app?.component?.flattenToString()?.let { findCell(pager, it) ?: findCell(dockRow, it) }
        val target = box?.let { iconRect(it) }
        recede(APART)
        if (box == null) content.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(350)
            .setInterpolator(android.view.animation.DecelerateInterpolator(2f))
        Panel.land(root, target, box?.iconBitmap, { recede(it * APART) }) {
            if (box != null) recede(0f)
            GlassDrawable.invalidateTree(content)
        }
    }

    /** Beranda menjauh sedikit di belakang kartu, dan mendekat lagi saat kembali. */
    private fun recede(t: Float) {
        val s = mix(1f, 0.9f, t.coerceIn(0f, 1f))
        content.scaleX = s
        content.scaleY = s
        content.alpha = 1f - part(t, 0.35f, 1f)
    }

    /** Letak ikon di layar. Ikonnya mungkin sedang mengecil karena ditekan; yang dipakai ukuran aslinya. */
    private fun iconRect(box: IconCell): RectF {
        val at = IntArray(2)
        box.icon.getLocationInWindow(at)
        val cx = at[0] + box.icon.width * box.scaleX / 2
        val cy = at[1] + box.icon.height * box.scaleY / 2
        val half = box.icon.width / 2f
        return RectF(cx - half, cy - half, cx + half, cy + half)
    }

    private fun findCell(view: View, id: String): IconCell? {
        if (view is IconCell) return view.takeIf { it.tag == id && it.icon.getGlobalVisibleRect(android.graphics.Rect()) }
        if (view !is ViewGroup) return null
        for (i in 0 until view.childCount) findCell(view.getChildAt(i), id)?.let { return it }
        return null
    }

    private val launchTimeout = Runnable { if (hasWindowFocus()) collapseLaunch() }

    private fun collapseLaunch() {
        val card = launch ?: return
        launch = null
        root.removeCallbacks(launchTimeout)
        card.close {
            root.removeView(card)
            content.scaleX = 1f
            content.scaleY = 1f
            content.alpha = 1f
            GlassDrawable.invalidateTree(content)
        }
    }

    /** Tombol home saat launcher sudah tampil: tutup folder, keluar mode atur, balik ke halaman pertama. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeFolder()
        setEditing(false)
        Panel.onHome()
        // Pulang dari aplikasi tetap di halaman yang sama; baru ketukan berikutnya ke halaman pertama.
        if (!returning) pager.currentItem = 0
    }

    @Deprecated("Back tidak boleh menutup home")
    override fun onBackPressed() {
        when {
            folder != null -> closeFolder()
            editing -> setEditing(false)
            else -> pager.currentItem = 0
        }
    }

    @Deprecated("Dipakai pemilih widget")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        widgets.onResult(requestCode, resultCode, data)
    }

    /** Geser ke bawah di halaman ikon membuka pencarian. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                swipeDone = false
                pulling = false
                tracker?.recycle()
                tracker = VelocityTracker.obtain()
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = e.rawY - downY
                val onIcons = folder == null && !editing && !dragging && pager.currentItem < model.pages.size
                if (!swipeDone && onIcons && dy > dp(if (fromTop()) 24 else 90) && dy > abs(e.rawX - downX) * 2 && downY < dockRow.top) {
                    swipeDone = true
                    // Batalkan sentuhan di ikon supaya tidak ikut terbuka.
                    val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    // Seperti iOS: dari bagian atas membuka panel (kanan = pusat kontrol), selain itu pencarian.
                    val screen = resources.displayMetrics
                    pulling = fromTop() && Panel.open(control = downX > screen.widthPixels / 2)
                    if (!pulling && fromTop() && !Setup.panelOn(this) && Prefs.panelEnabled(this)) {
                        // Panel butuh izin; jangan diam-diam membuka pencarian.
                        startActivity(Setup.intent(this))
                    } else if (!pulling) {
                        startActivity(Intent(this, AllAppsActivity::class.java))
                    }
                    return true
                }
            }
        }
        tracker?.addMovement(e)
        if (pulling) {
            if (e.actionMasked == MotionEvent.ACTION_MOVE) Panel.pull(e.rawY - downY)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                pulling = false
                val cancelled = e.actionMasked == MotionEvent.ACTION_CANCEL
                Panel.release(if (cancelled) 1000f else tracker?.run { computeCurrentVelocity(1000); yVelocity } ?: 0f)
            }
        }
        return if (swipeDone) true else super.dispatchTouchEvent(e)
    }

    /** Geseran yang dimulai di bagian atas layar menarik panel, bukan pencarian. */
    private fun fromTop() = downY < resources.displayMetrics.heightPixels * 0.22f

    private fun refresh() {
        drawnState = ""
        show(loadInstalled(this))
    }

    private fun show(now: Map<String, LauncherActivityInfo>) {
        // App nonaktif yang dicopot tidak mengubah daftar app aktif, jadi ikut dicatat.
        val state = now.entries.joinToString { "${it.key}=${it.value.name(this)}" } + away(model, now.keys)
        if (state == drawnState) {
            refreshLive(pager)
            refreshLive(dockRow)
            return
        }
        drawnState = state
        installed = now
        val saved = HomeStore.load(file) ?: starterHome(installed.keys, SystemIcons.starters(this, installed.keys))
        model = sync(saved.reserveRows(widgets.rows()))
        HomeStore.save(file, model)
        redraw()
    }

    private fun sync(from: HomeModel): HomeModel =
        syncHome(from, installed.keys, away(from, installed.keys))

    private fun away(from: HomeModel, active: Set<String>): Set<String> =
        (from.ids() - active).filterTo(HashSet()) { disabledApp(this, it) != null }

    private fun apply(next: HomeModel) {
        model = next
        HomeStore.save(file, model)
        redraw()
    }

    private fun redraw() {
        renderDock()
        pager.adapter?.notifyDataSetChanged()
        updateDots()
    }

    private fun updateDots() {
        // Seperti iOS: pil "Cari" saat diam, titik halaman saat digeser.
        val count = model.pages.size + 1
        dots.text = if (!paging) "Cari" else SpannableString(List(count) { "●" }.joinToString("  ")).apply {
            setSpan(ForegroundColorSpan(Color.argb(95, 255, 255, 255)), 0, length, 0)
            val at = pager.currentItem * 3
            if (at < length) setSpan(ForegroundColorSpan(Color.WHITE), at, at + 1, 0)
        }
        dots.setCompoundDrawablesRelativeWithIntrinsicBounds(if (paging) 0 else R.drawable.ic_search, 0, 0, 0)
    }

    private fun renderDock() {
        dockRow.removeAllViews()
        model.dock.forEachIndexed { i, id ->
            dockRow.addView(
                cell(id?.let { Slot.App(it) }, Pos.Dock(i)),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
    }

    // ---- Ikon, seret, dan folder ----

    private fun cell(slot: Slot?, pos: Pos): IconCell {
        val box = IconCell(this, showLabel = pos !is Pos.Dock)
        box.show(slot, installed)
        box.tag = (slot as? Slot.App)?.id
        box.setOnDragListener { v, e -> onCellDrag(v as IconCell, pos, e) }
        if (slot == null) {
            box.setOnLongClickListener { homeMenu(); true }
            return box
        }
        box.pressable()
        if (editing) box.jiggle()
        box.setOnClickListener {
            when (slot) {
                is Slot.App -> if (!editing) openApp(slot.id, box)
                is Slot.Folder -> openFolder(slot, pos as Pos.Grid, box)
                Slot.Blocked -> {}
            }
        }
        box.setOnLongClickListener {
            box.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            box.startDragAndDrop(ClipData.newPlainText("", ""), View.DragShadowBuilder(box.icon), pos, 0)
            true
        }
        return box
    }

    private fun onCellDrag(box: IconCell, pos: Pos, e: DragEvent): Boolean {
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> {
                if (!dragging) {
                    dragging = true
                    edges.forEach { it.visibility = View.VISIBLE }
                }
            }
            DragEvent.ACTION_DRAG_ENTERED -> box.icon.alpha = 0.5f
            DragEvent.ACTION_DRAG_EXITED -> box.icon.alpha = 1f
            DragEvent.ACTION_DROP -> {
                box.icon.alpha = 1f
                val from = e.localState as Pos
                if (from == pos) {
                    // Ditahan lalu dilepas di tempat: tampilkan menu.
                    box.post { iconMenu(pos) }
                } else {
                    // Tepat di tengah ikon = gabung jadi folder, di pinggir = tukar.
                    val center = abs(e.x - box.width / 2f) < box.icon.width * 0.3f
                    val next = model.move(from, pos, merge = center)
                    box.post {
                        setEditing(true, redraw = false)
                        apply(next)
                    }
                }
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                box.icon.alpha = 1f
                if (dragging) {
                    dragging = false
                    box.post { edges.forEach { it.visibility = View.GONE } }
                }
            }
        }
        return true
    }

    /** Menyeret ke tepi layar pindah halaman; di halaman terakhir, tepi kanan membuat halaman baru. */
    private fun onEdgeDrag(e: DragEvent, direction: Int): Boolean {
        if (e.action == DragEvent.ACTION_DRAG_LOCATION || e.action == DragEvent.ACTION_DRAG_ENTERED) {
            val now = System.currentTimeMillis()
            if (now - lastFlip > 800) {
                lastFlip = now
                val target = pager.currentItem + direction
                if (target == model.pages.size && model.pages.last().any { it != null }) {
                    model = model.copy(pages = model.pages + listOf(List(HomeModel.PER_PAGE) { null }))
                    pager.adapter?.notifyDataSetChanged()
                    updateDots()
                }
                if (target in 0 until model.pages.size) pager.currentItem = target
            }
        }
        return true
    }

    private fun setEditing(value: Boolean, redraw: Boolean = true) {
        if (editing == value) return
        editing = value
        done.visibility = if (value) View.VISIBLE else View.GONE
        if (redraw) apply(sync(model))
    }

    private fun iconMenu(pos: Pos) {
        val slot = model.slotAt(pos) ?: return
        val title = when (slot) {
            is Slot.App -> installed[slot.id]?.name(this) ?: disabledApp(this, slot.id)?.loadLabel(packageManager) ?: "Aplikasi"
            is Slot.Folder -> slot.name
            Slot.Blocked -> return
        }
        val actions = buildList {
            add("Atur ikon")
            if (slot is Slot.App) {
                add("Info aplikasi")
                add("Hapus dari home")
            }
        }
        AlertDialog.Builder(this).setTitle(title).setItems(actions.toTypedArray()) { _, which ->
            when (actions[which]) {
                "Atur ikon" -> setEditing(true)
                "Info aplikasi" -> appInfo((slot as Slot.App).id)
                "Hapus dari home" -> removeFromHome((slot as Slot.App).id)
            }
        }.show()
    }

    private fun appInfo(id: String) {
        val pkg = componentOf(id)?.packageName ?: return
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    }

    private fun homeMenu() {
        val actions = arrayOf("Tambah widget", "Atur ikon", "Pengaturan")
        AlertDialog.Builder(this).setItems(actions) { _, which ->
            when (which) {
                0 -> widgets.showAdd()
                1 -> setEditing(true)
                2 -> startActivity(Intent(this, SettingsActivity::class.java))
            }
        }.show()
    }

    /** Mencopot dari home saja. Aplikasinya tetap terpasang dan ada di Semua aplikasi. */
    private fun removeFromHome(id: String) {
        val pages = model.pages.map { page ->
            page.map { slot ->
                when (slot) {
                    is Slot.App -> if (slot.id == id) null else slot
                    is Slot.Folder -> {
                        val rest = slot.ids - id
                        when (rest.size) {
                            0 -> null
                            1 -> Slot.App(rest[0])
                            else -> slot.copy(ids = rest)
                        }
                    }
                    else -> slot
                }
            }
        }
        val dock = model.dock.map { if (it == id) null else it }
        apply(model.copy(pages = pages, dock = dock, hidden = model.hidden + id))
    }

    private fun openFolder(slot: Slot.Folder, pos: Pos.Grid, box: IconCell) {
        if (folder != null) return
        val at = IntArray(2)
        box.icon.getLocationInWindow(at)
        val half = box.icon.width / 2f
        val cx = at[0] + half * box.scaleX
        val cy = at[1] + half * box.scaleY
        folder = FolderOverlay(
            this, slot, installed,
            from = RectF(cx - half, cy - half, cx + half, cy + half),
            backdrop = snapshot(),
            onRename = { name -> if (model.slotAt(pos) is Slot.Folder) apply(model.renameFolder(pos, name)) },
            onHold = { id ->
                val actions = arrayOf("Keluarkan dari folder", "Hapus dari home")
                AlertDialog.Builder(this).setItems(actions) { _, which ->
                    closeFolder()
                    if (which == 0) apply(model.takeOutOfFolder(pos, id)) else removeFromHome(id)
                }.show()
            },
            onOpen = { id, cell -> openApp(id, cell) },
            onClose = { closeFolder() }
        ).also { root.addView(it) }
    }

    /** Beranda dipotret kecil lalu diburamkan sekali untuk latar folder, jadi tidak ada blur tiap frame. */
    private fun snapshot(): Bitmap? = runCatching {
        val scale = 8
        val small = Bitmap.createBitmap(root.width / scale, root.height / scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(small)
        canvas.scale(1f / scale, 1f / scale)
        root.draw(canvas)
        Wallpaper.blur(small, 1)
    }.getOrNull()

    private fun closeFolder() {
        val open = folder ?: return
        folder = null
        open.clearFocus()
        open.close { root.removeView(open) }
    }

    // ---- Halaman ----

    private fun gridPage(index: Int, height: Int): View {
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val page = model.pages[index]
        val rowHeight = minOf(height / HomeModel.ROWS, dp(100))
        var first = 0
        if (index == 0) {
            first = page.takeWhile { it == Slot.Blocked }.size / HomeModel.COLUMNS
            if (first > 0) {
                column.addView(
                    widgets.area(rowHeight),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, first * rowHeight)
                )
            }
        }
        for (row in first until HomeModel.ROWS) {
            val rowView = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0 until HomeModel.COLUMNS) {
                val i = row * HomeModel.COLUMNS + col
                rowView.addView(
                    cell(page.getOrNull(i), Pos.Grid(index, i)),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                )
            }
            column.addView(rowView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight))
        }
        return column
    }

    /** Halaman paling kanan: semua aplikasi urut abjad. */
    private fun libraryPage(): View = RecyclerView(this).apply {
        val ids = installed.keys.toList()
        layoutManager = GridLayoutManager(this@HomeActivity, HomeModel.COLUMNS)
        clipToPadding = false
        adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = ids.size
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val box = IconCell(this@HomeActivity).apply {
                    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100))
                }
                return object : RecyclerView.ViewHolder(box) {}
            }
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val box = holder.itemView as IconCell
                val id = ids[position]
                box.show(Slot.App(id), installed)
                box.pressable()
                box.setOnClickListener { openApp(id, box) }
                box.setOnLongClickListener {
                    AlertDialog.Builder(this@HomeActivity).setItems(arrayOf("Tambahkan ke home", "Info aplikasi")) { _, which ->
                        if (which == 0) apply(sync(model.copy(hidden = model.hidden - id)))
                        else appInfo(id)
                    }.show()
                    true
                }
            }
        }
        addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) =
                GlassDrawable.invalidateTree(recyclerView)
        })
    }

    private inner class PageAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = model.pages.size + 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val frame = FrameLayout(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
                setPadding(dp(16), dp(28), dp(16), dp(4))
            }
            return object : RecyclerView.ViewHolder(frame) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val frame = holder.itemView as FrameLayout
            frame.removeAllViews()
            if (position >= model.pages.size) {
                frame.addView(libraryPage())
                return
            }
            // Tinggi baris baru diketahui setelah halaman diukur.
            val height = pager.height - frame.paddingTop - frame.paddingBottom
            if (height > 0) {
                frame.addView(gridPage(position, height))
            } else {
                pager.post { notifyDataSetChanged() }
            }
        }
    }
}
