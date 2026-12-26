package dev.muzhaffar.launcher

import android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL
import android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Widget di halaman pertama: id, provider ("builtin:..." untuk jam dan kalender sendiri),
 * dan tinggi dalam baris grid. Disimpan di widgets.json.
 */
data class PlacedWidget(val id: Int, val provider: String, val rows: Int)

object WidgetStore {

    fun save(file: File, widgets: List<PlacedWidget>) {
        val arr = JSONArray()
        for (w in widgets) {
            arr.put(JSONObject().put("id", w.id).put("provider", w.provider).put("rows", w.rows))
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(arr.toString())
            tmp.delete()
        }
    }

    /** Daftar kosong kalau berkas belum ada atau rusak. */
    fun load(file: File): List<PlacedWidget> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                PlacedWidget(o.getInt("id"), o.getString("provider"), o.optInt("rows", 1))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

/** Jam dan kalender bawaan yang berurutan ditaruh berdampingan, dua kotak kecil seperti iOS. */
fun widgetBlocks(list: List<PlacedWidget>): List<List<PlacedWidget>> {
    val out = mutableListOf<MutableList<PlacedWidget>>()
    for (w in list) {
        val last = out.lastOrNull()
        if (w.builtin && last != null && last.size == 1 && last[0].builtin) last.add(w) else out.add(mutableListOf(w))
    }
    return out
}

fun blockRows(block: List<PlacedWidget>): Int = if (block[0].builtin) 2 else block[0].rows

private val PlacedWidget.builtin get() = provider.startsWith("builtin:")

/**
 * Apakah layar pengaturan widget harus dibuka sebelum widgetnya dipasang. Boleh dilewati hanya kalau pembuatnya
 * bilang opsional dan widgetnya bisa diatur lagi nanti.
 */
fun needsSetup(hasScreen: Boolean, features: Int): Boolean {
    val skippable = WIDGET_FEATURE_RECONFIGURABLE or WIDGET_FEATURE_CONFIGURATION_OPTIONAL
    return hasScreen && features and skippable != skippable
}
