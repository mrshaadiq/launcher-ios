package dev.muzhaffar.launcher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

private const val CLOCK = "builtin:clock"
private const val CALENDAR = "builtin:calendar"
private const val REQ_PICK = 101
private const val REQ_SETUP = 102

/** Mengatur ulang widget yang sudah terpasang; hasilnya tidak mengubah susunan. */
private const val REQ_EDIT = 103

/** Semua urusan widget halaman pertama: pasang, ubah ukuran, urutkan, hapus, gambar. */
class Widgets(private val activity: Activity, private val onChanged: () -> Unit) {

    val host = AppWidgetHost(activity, 1024)
    private val manager = AppWidgetManager.getInstance(activity)
    private val file = File(activity.filesDir, "widgets.json")

    /** Nomor widget yang sedang dipilih atau diatur, belum dipasang di Beranda. */
    private var pending = -1

    /** Tidak lebih dari lima baris, supaya selalu ada sisa satu baris ikon. */
    private val maxRows = HomeModel.ROWS - 1

    fun list(): List<PlacedWidget> {
        val saved = WidgetStore.load(file)
        val kept = saved.filter { it.provider.startsWith("builtin:") || manager.getAppWidgetInfo(it.id) != null }
        if (kept.size != saved.size) WidgetStore.save(file, kept)
        return kept
    }

    fun rows(): Int = widgetBlocks(list()).sumOf { blockRows(it) }.coerceAtMost(maxRows)

    /** Tumpukan widget setinggi rows() baris. */
    fun area(rowHeight: Int): View {
        val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        var used = 0
        for (block in widgetBlocks(list())) {
            val rows = blockRows(block).coerceAtMost(maxRows - used)
            if (rows <= 0) break
            used += rows
            val slot = rows * rowHeight
            val line = LinearLayout(activity)
            for ((i, w) in block.withIndex()) {
                val view = tile(w, slot) ?: continue
                line.addView(view, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = if (i == 0) activity.dp(11) else activity.dp(22)
                    if (i == block.lastIndex) marginEnd = activity.dp(11)
                })
            }
            column.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, slot))
        }
        return column
    }

    /** Satu widget: kartu di atas, nama di bawahnya seperti label ikon. */
    private fun tile(w: PlacedWidget, slot: Int): View? {
        val height = minOf(activity.dp(164), slot - activity.dp(26))
        val view = create(w, height) ?: return null
        view.setOnLongClickListener { menu(w); true }
        val name = when (w.provider) {
            CLOCK -> "Jam"
            CALENDAR -> "Kalender"
            else -> manager.getAppWidgetInfo(w.id)?.loadLabel(activity.packageManager).orEmpty()
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height))
            addView(text(name, 12f).apply { maxLines = 1 },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = activity.dp(5)
                })
        }
    }

    private fun create(w: PlacedWidget, height: Int): View? = when (w.provider) {
        CLOCK -> clock()
        CALENDAR -> calendar()
        else -> manager.getAppWidgetInfo(w.id)?.let { info ->
            host.createView(activity, w.id, info).apply {
                val density = resources.displayMetrics.density
                val width = resources.displayMetrics.widthPixels / density - 54
                updateAppWidgetSize(Bundle(), listOf(SizeF(width, height / density)))
            }
        }
    }

    private fun text(value: String, sp: Float) = TextView(activity).apply {
        text = value
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    private fun clock(): View = ClockFace(activity).apply {
        setOnClickListener { open(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)) }
    }

    private fun calendar(): View = CalendarFace(activity).apply {
        setOnClickListener { open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)) }
    }

    private fun open(intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(activity, "Tidak ada aplikasi untuk ini", Toast.LENGTH_SHORT).show()
        }
    }

    private fun menu(w: PlacedWidget) {
        val builtin = w.provider.startsWith("builtin:")
        val info = if (builtin) null else manager.getAppWidgetInfo(w.id)
        val editable = info?.configure != null && info.widgetFeatures and WIDGET_FEATURE_RECONFIGURABLE != 0
        val actions = (if (editable) arrayOf("Edit widget") else emptyArray()) + arrayOf("Pindah ke atas", "Pindah ke bawah", "Hapus widget") +
            if (builtin) emptyArray() else arrayOf("Perbesar", "Perkecil")
        AlertDialog.Builder(activity).setTitle("Widget").setItems(actions) { _, which ->
            if (actions[which] == "Edit widget") {
                setup(w.id, REQ_EDIT)
                return@setItems
            }
            val all = list().toMutableList()
            val i = all.indexOfFirst { it.id == w.id }
            if (i < 0) return@setItems
            when (actions[which]) {
                "Perbesar" -> if (rows() < maxRows) all[i] = w.copy(rows = w.rows + 1) else full()
                "Perkecil" -> all[i] = w.copy(rows = maxOf(1, w.rows - 1))
                "Pindah ke atas" -> if (i > 0) all.add(i - 1, all.removeAt(i))
                "Pindah ke bawah" -> if (i < all.lastIndex) all.add(i + 1, all.removeAt(i))
                else -> {
                    all.removeAt(i)
                    if (w.id >= 0) host.deleteAppWidgetId(w.id)
                }
            }
            WidgetStore.save(file, all)
            onChanged()
        }.show()
    }

    private fun full() = Toast.makeText(activity, "Halaman pertama sudah penuh", Toast.LENGTH_SHORT).show()

    fun showAdd() {
        if (rows() >= maxRows) {
            full()
            return
        }
        val choices = arrayOf("Jam", "Kalender", "Widget aplikasi lain…")
        AlertDialog.Builder(activity).setTitle("Tambah widget").setItems(choices) { _, which ->
            when (which) {
                0 -> add(PlacedWidget(nextBuiltinId(), CLOCK, 1))
                1 -> add(PlacedWidget(nextBuiltinId(), CALENDAR, 2))
                else -> {
                    val id = host.allocateAppWidgetId()
                    pending = id
                    val pick = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    activity.startActivityForResult(pick, REQ_PICK)
                }
            }
        }.show()
    }

    private fun nextBuiltinId(): Int = minOf(0, list().minOfOrNull { it.id } ?: 0) - 1

    private fun add(w: PlacedWidget) {
        val all = list()
        val used = widgetBlocks(all).sumOf { blockRows(it) }
        val rows = w.rows.coerceAtMost(maxRows - used)
        if (rows <= 0) {
            full()
            if (w.id >= 0) host.deleteAppWidgetId(w.id)
            return
        }
        WidgetStore.save(file, all + w.copy(rows = rows))
        onChanged()
    }

    fun onResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQ_PICK && requestCode != REQ_SETUP) return
        // Saat dibatalkan, sebagian layar tidak mengirim balik nomornya.
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)?.takeIf { it != -1 } ?: pending
        pending = -1
        if (id == -1) return
        val info = manager.getAppWidgetInfo(id)
        if (resultCode != Activity.RESULT_OK || info == null) {
            host.deleteAppWidgetId(id)
            return
        }
        // Pemilih widget Android sudah menyambungkannya. Meminta sambungan sekali lagi justru ditolak.
        if (requestCode == REQ_PICK && needsSetup(info.configure != null, info.widgetFeatures)) {
            pending = id
            if (setup(id, REQ_SETUP)) return
            pending = -1
        }
        // minHeight sudah dalam piksel; satu baris grid kira-kira 100dp.
        val rows = (info.minHeight / activity.dp(100) + 1).coerceIn(1, 3)
        add(PlacedWidget(id, info.provider.flattenToString(), rows))
    }

    /** Membuka layar pengaturan milik widget. False kalau layarnya tidak bisa dibuka. */
    private fun setup(id: Int, request: Int): Boolean =
        runCatching { host.startAppWidgetConfigureActivityForResult(activity, id, 0, request, null) }.isSuccess
}
