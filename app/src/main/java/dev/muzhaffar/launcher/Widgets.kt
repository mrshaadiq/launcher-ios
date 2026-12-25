package dev.muzhaffar.launcher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val CLOCK = "builtin:clock"
private const val CALENDAR = "builtin:calendar"
private const val REQ_PICK = 101
private const val REQ_BIND = 102

/** Semua urusan widget halaman pertama: pasang, ubah ukuran, urutkan, hapus, gambar. */
class Widgets(private val activity: Activity, private val onChanged: () -> Unit) {

    val host = AppWidgetHost(activity, 1024)
    private val manager = AppWidgetManager.getInstance(activity)
    private val file = File(activity.filesDir, "widgets.json")

    /** Tidak lebih dari lima baris, supaya selalu ada sisa satu baris ikon. */
    private val maxRows = HomeModel.ROWS - 1

    fun list(): List<PlacedWidget> {
        val saved = WidgetStore.load(file)
        val kept = saved.filter { it.provider.startsWith("builtin:") || manager.getAppWidgetInfo(it.id) != null }
        if (kept.size != saved.size) WidgetStore.save(file, kept)
        return kept
    }

    fun rows(): Int = list().sumOf { it.rows }.coerceAtMost(maxRows)

    /** Tumpukan widget setinggi rows() baris. */
    fun area(rowHeight: Int): View {
        val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        var used = 0
        for (w in list()) {
            val rows = w.rows.coerceAtMost(maxRows - used)
            if (rows <= 0) break
            used += rows
            val height = rows * rowHeight - activity.dp(8)
            val view = create(w, height) ?: continue
            view.setOnLongClickListener { menu(w); true }
            column.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).apply {
                bottomMargin = activity.dp(8)
            })
        }
        return column
    }

    private fun create(w: PlacedWidget, height: Int): View? = when (w.provider) {
        CLOCK -> clock()
        CALENDAR -> calendar()
        else -> manager.getAppWidgetInfo(w.id)?.let { info ->
            host.createView(activity, w.id, info).apply {
                val density = resources.displayMetrics.density
                val width = resources.displayMetrics.widthPixels / density - 24
                updateAppWidgetSize(Bundle(), listOf(SizeF(width, height / density)))
            }
        }
    }

    private fun card() = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = GlassDrawable(this, activity.dp(24).toFloat())
        setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(8))
    }

    private fun text(value: String, sp: Float, color: Int = Color.WHITE) = TextView(activity).apply {
        text = value
        gravity = Gravity.CENTER
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    private fun clock(): View = card().apply {
        addView(TextClock(activity).apply {
            format24Hour = "HH:mm"
            format12Hour = "h:mm"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
        })
        addView(TextClock(activity).apply {
            format24Hour = "EEEE, d MMMM"
            format12Hour = "EEEE, d MMMM"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        })
        setOnClickListener {
            open(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
        }
    }

    private fun calendar(): View = card().apply {
        val today = LocalDate.now()
        val month = YearMonth.from(today)
        addView(text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())), 14f))
        val grid = GridLayout(activity).apply { columnCount = 7 }
        fun add(view: View) {
            val spec = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f)
            )
            spec.width = 0
            spec.height = 0
            grid.addView(view, spec)
        }
        for (d in listOf("S", "S", "R", "K", "J", "S", "M")) add(text(d, 10f, Color.LTGRAY))
        for (day in monthCells(month)) {
            val cell = text(day?.toString() ?: "", 11f)
            if (day == today.dayOfMonth) {
                cell.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.rgb(255, 69, 58))
                }
            }
            add(cell)
        }
        addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setOnClickListener {
            open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
        }
    }

    private fun open(intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(activity, "Tidak ada aplikasi untuk ini", Toast.LENGTH_SHORT).show()
        }
    }

    private fun menu(w: PlacedWidget) {
        val actions = arrayOf("Perbesar", "Perkecil", "Pindah ke atas", "Pindah ke bawah", "Hapus widget")
        AlertDialog.Builder(activity).setTitle("Widget").setItems(actions) { _, which ->
            val all = list().toMutableList()
            val i = all.indexOfFirst { it.id == w.id }
            if (i < 0) return@setItems
            when (which) {
                0 -> if (rows() < maxRows) all[i] = w.copy(rows = w.rows + 1) else full()
                1 -> all[i] = w.copy(rows = maxOf(1, w.rows - 1))
                2 -> if (i > 0) all.add(i - 1, all.removeAt(i))
                3 -> if (i < all.lastIndex) all.add(i + 1, all.removeAt(i))
                4 -> {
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
        val rows = w.rows.coerceAtMost(maxRows - all.sumOf { it.rows })
        if (rows <= 0) {
            full()
            if (w.id >= 0) host.deleteAppWidgetId(w.id)
            return
        }
        WidgetStore.save(file, all + w.copy(rows = rows))
        onChanged()
    }

    fun onResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQ_PICK && requestCode != REQ_BIND) return
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        if (id == -1) return
        val info = manager.getAppWidgetInfo(id)
        if (resultCode != Activity.RESULT_OK || (requestCode == REQ_PICK && info == null)) {
            host.deleteAppWidgetId(id)
            return
        }
        if (info == null) return
        if (requestCode == REQ_PICK && !manager.bindAppWidgetIdIfAllowed(id, info.provider)) {
            // Izin bind belum ada: Android yang bertanya ke pengguna.
            val bind = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            activity.startActivityForResult(bind, REQ_BIND)
            return
        }
        // minHeight sudah dalam piksel; satu baris grid kira-kira 100dp.
        val rows = (info.minHeight / activity.dp(100) + 1).coerceIn(1, 3)
        add(PlacedWidget(id, info.provider.flattenToString(), rows))
    }
}
