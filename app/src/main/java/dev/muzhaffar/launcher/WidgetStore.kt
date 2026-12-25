package dev.muzhaffar.launcher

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
