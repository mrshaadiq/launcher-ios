package dev.muzhaffar.launcher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import java.io.File

class HomeActivity : Activity() {

    companion object {
        /** Id host widget. Dipakai untuk semua widget di home ini. */
        private const val WIDGET_HOST_ID = 1024
        private const val REQ_PICK_WIDGET = 1
        private const val REQ_BIND_WIDGET = 2
    }

    private lateinit var pager: ViewPager2
    private lateinit var dockRow: LinearLayout
    private lateinit var widgetHost: AppWidgetHost
    private lateinit var widgetBox: LinearLayout
    private val widgetFile by lazy { File(filesDir, "widgets.json") }
    private var installed: Map<String, LauncherActivityInfo> = emptyMap()
    private var model: HomeModel = HomeModel.empty()
    private val file by lazy { File(filesDir, "home.json") }
    private val iconPx by lazy { dp(60) }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        pager = findViewById(R.id.pager)
        dockRow = findViewById(R.id.dock)
        pager.adapter = PageAdapter()

        // Jarak dari status bar dan navigasi dihitung dari inset sistem, bukan fitsSystemWindows.
        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        findViewById<Button>(R.id.btn_all_apps).setOnClickListener {
            startActivity(Intent(this, AllAppsActivity::class.java))
        }

        // Wallpaper digambar sampai ke balik status bar dan navigasi.
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                GlassDrawable.invalidateTree(pager)
            }
        })
        dockRow.background = GlassDrawable(dockRow, dp(28).toFloat())

        widgetBox = findViewById(R.id.widgets)
        widgetHost = AppWidgetHost(this, WIDGET_HOST_ID)
        findViewById<Button>(R.id.btn_add_widget).setOnClickListener { pickWidget() }
    }

    override fun onStart() {
        super.onStart()
        widgetHost.startListening()
    }

    override fun onStop() {
        widgetHost.stopListening()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        findViewById<View>(R.id.root).background =
            android.graphics.drawable.BitmapDrawable(resources, Wallpaper.sharp(this))
        dockRow.background = GlassDrawable(dockRow, dp(28).toFloat())
        refresh()
        renderWidgets()
    }

    // ---- Widget ----

    /** Membuka pemilih widget bawaan Android. Hasilnya diproses di onActivityResult. */
    private fun pickWidget() {
        val id = widgetHost.allocateAppWidgetId()
        val pick = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        startActivityForResult(pick, REQ_PICK_WIDGET)
    }

    @Deprecated("Dipakai untuk pemilih dan bind widget")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        if (id == -1) return

        when (requestCode) {
            REQ_PICK_WIDGET -> {
                if (resultCode != RESULT_OK) {
                    widgetHost.deleteAppWidgetId(id)
                    return
                }
                val manager = AppWidgetManager.getInstance(this)
                val info = manager.getAppWidgetInfo(id) ?: run {
                    widgetHost.deleteAppWidgetId(id)
                    return
                }
                if (manager.bindAppWidgetIdIfAllowed(id, info.provider)) {
                    saveWidget(id, info)
                } else {
                    // Izin bind belum ada: minta ke pengguna lewat layar bawaan.
                    val bind = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    startActivityForResult(bind, REQ_BIND_WIDGET)
                }
            }
            REQ_BIND_WIDGET -> {
                if (resultCode == RESULT_OK) {
                    val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
                    if (info != null) saveWidget(id, info) else widgetHost.deleteAppWidgetId(id)
                } else {
                    widgetHost.deleteAppWidgetId(id)
                }
            }
        }
    }

    private fun saveWidget(id: Int, info: AppWidgetProviderInfo) {
        // minHeight dari AppWidgetProviderInfo sudah dalam dp.
        val h = maxOf(80, info.minHeight)
        val list = WidgetStore.load(widgetFile) + PlacedWidget(id, info.provider.flattenToString(), h)
        WidgetStore.save(widgetFile, list)
        renderWidgets()
    }

    /** Menampilkan widget yang tersimpan di atas halaman. Widget yang sudah hilang dibuang. */
    private fun renderWidgets() {
        widgetBox.removeAllViews()
        val manager = AppWidgetManager.getInstance(this)
        val saved = WidgetStore.load(widgetFile)
        val kept = saved.filter { manager.getAppWidgetInfo(it.id) != null }
        if (kept.size != saved.size) WidgetStore.save(widgetFile, kept)

        for (w in kept) {
            val info = manager.getAppWidgetInfo(w.id) ?: continue
            val view = widgetHost.createView(this, w.id, info)
            view.setOnLongClickListener {
                AlertDialog.Builder(this)
                    .setTitle("Widget")
                    .setItems(arrayOf("Hapus dari home")) { _, _ -> removeWidget(w.id) }
                    .show()
                true
            }
            widgetBox.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(w.heightDp)).apply {
                bottomMargin = dp(8)
            })
        }
    }

    private fun removeWidget(id: Int) {
        WidgetStore.save(widgetFile, WidgetStore.load(widgetFile).filter { it.id != id })
        widgetHost.deleteAppWidgetId(id)
        renderWidgets()
    }

    private fun refresh() {
        installed = loadInstalled(this)
        val saved = HomeStore.load(file) ?: HomeModel.empty()
        model = syncHome(saved, installed.keys)
        HomeStore.save(file, model)
        renderDock()
        pager.adapter?.notifyDataSetChanged()
    }

    private fun renderDock() {
        dockRow.removeAllViews()
        for (id in model.dock) {
            dockRow.addView(
                cell(id?.let { Slot.App(it) }),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
    }

    /** Satu kotak di grid atau dock. slot null = kotak kosong. */
    private fun cell(slot: Slot?): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        if (slot == null) {
            box.visibility = View.INVISIBLE
            box.addView(View(this), LinearLayout.LayoutParams(iconPx, iconPx))
            return box
        }

        val icon = ImageView(this).apply {
            background = GlassDrawable(this, iconPx * 0.24f)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val label = TextView(this).apply {
            setTextColor(Color.WHITE)
            setShadowLayer(dp(4).toFloat(), 0f, dp(1).toFloat(), Color.argb(160, 0, 0, 0))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_HORIZONTAL
        }

        when (slot) {
            is Slot.App -> {
                val info = installed[slot.id]
                icon.setImageBitmap(AppIcons.get(slot.id, iconPx) {
                    info?.getIcon(resources.displayMetrics.densityDpi)
                })
                label.text = info?.label?.toString() ?: "(dicopot)"
                box.setOnClickListener { info?.let { launchApp(this, it) } }
                box.setOnLongClickListener {
                    showAppMenu(slot.id, label.text.toString())
                    true
                }
            }
            is Slot.Folder -> {
                icon.setImageDrawable(folderDrawable())
                label.text = slot.name
                box.setOnClickListener { showFolder(slot) }
            }
        }

        box.addView(icon, LinearLayout.LayoutParams(iconPx, iconPx))
        box.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
        return box
    }

    private fun folderDrawable(): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = iconPx * 0.22f
        setColor(Color.argb(90, 255, 255, 255))
    }

    /** Satu halaman: 6 baris, masing-masing 4 kotak sama lebar. */
    private fun pageView(index: Int): LinearLayout {
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val page = model.pages.getOrNull(index).orEmpty()
        for (row in 0 until HomeModel.ROWS) {
            val rowView = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0 until HomeModel.COLUMNS) {
                val i = row * HomeModel.COLUMNS + col
                rowView.addView(
                    cell(page.getOrNull(i)),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        gravity = Gravity.CENTER
                    }
                )
            }
            column.addView(
                rowView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            )
        }
        return column
    }

    private fun showAppMenu(id: String, label: String) {
        AlertDialog.Builder(this)
            .setTitle(label)
            .setItems(arrayOf("Hapus dari home")) { _, _ -> removeFromHome(id) }
            .show()
    }

    /** Mencopot dari home saja. Aplikasinya tetap terpasang dan ada di Semua aplikasi. */
    private fun removeFromHome(id: String) {
        val pages = model.pages.map { page ->
            page.map { slot ->
                when (slot) {
                    is Slot.App -> if (slot.id == id) null else slot
                    is Slot.Folder -> {
                        val rest = slot.ids.filter { it != id }
                        when {
                            rest.isEmpty() -> null
                            rest.size == 1 -> Slot.App(rest[0])
                            else -> Slot.Folder(slot.name, rest)
                        }
                    }
                    null -> null
                }
            }
        }
        val dock = model.dock.map { if (it == id) null else it }
        model = model.copy(pages = pages, dock = dock, hidden = model.hidden + id)
        HomeStore.save(file, model)
        renderDock()
        pager.adapter?.notifyDataSetChanged()
    }

    private fun showFolder(folder: Slot.Folder) {
        val labels = folder.ids.map { installed[it]?.label?.toString() ?: it }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(folder.name)
            .setItems(labels) { _, which ->
                installed[folder.ids[which]]?.let { launchApp(this, it) }
            }
            .show()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private inner class PageAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = model.pages.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val frame = FrameLayout(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
                setPadding(dp(12), dp(24), dp(12), dp(8))
            }
            return object : RecyclerView.ViewHolder(frame) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val frame = holder.itemView as FrameLayout
            frame.removeAllViews()
            frame.addView(
                pageView(position),
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        }
    }
}
