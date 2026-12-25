package dev.muzhaffar.launcher

import android.app.Activity
import android.app.AlertDialog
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

    private lateinit var pager: ViewPager2
    private lateinit var dockRow: LinearLayout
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
    }

    override fun onResume() {
        super.onResume()
        refresh()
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

        val icon = ImageView(this)
        val label = TextView(this).apply {
            setTextColor(Color.WHITE)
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
