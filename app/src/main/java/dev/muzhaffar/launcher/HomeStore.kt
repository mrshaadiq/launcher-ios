package dev.muzhaffar.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Menyimpan susunan home sebagai JSON di penyimpanan internal aplikasi. */
object HomeStore {

    fun save(file: File, model: HomeModel) {
        val root = JSONObject()

        val pages = JSONArray()
        for (page in model.pages) {
            val arr = JSONArray()
            for (slot in page) {
                arr.put(
                    when (slot) {
                        null -> JSONObject.NULL
                        Slot.Blocked -> JSONObject().put("t", "blocked")
                        is Slot.App -> JSONObject().put("t", "app").put("id", slot.id)
                        is Slot.Folder -> JSONObject()
                            .put("t", "folder")
                            .put("name", slot.name)
                            .put("ids", JSONArray(slot.ids))
                    }
                )
            }
            pages.put(arr)
        }
        root.put("pages", pages)

        val dock = JSONArray()
        for (id in model.dock) dock.put(id ?: JSONObject.NULL)
        root.put("dock", dock)
        root.put("hidden", JSONArray(model.hidden.toList()))

        // Tulis ke berkas sementara dulu, lalu ganti, supaya berkas tidak rusak kalau app tertutup di tengah.
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(root.toString())
            tmp.delete()
        }
    }

    /** Null kalau berkas belum ada atau rusak. */
    fun load(file: File): HomeModel? {
        if (!file.exists()) return null
        return try {
            val root = JSONObject(file.readText())
            val pagesJson = root.getJSONArray("pages")
            val pages = (0 until pagesJson.length()).map { p ->
                val arr = pagesJson.getJSONArray(p)
                (0 until arr.length()).map { i -> readSlot(arr, i) }
            }
            val dockJson = root.getJSONArray("dock")
            val dock = (0 until dockJson.length()).map { i ->
                if (dockJson.isNull(i)) null else dockJson.getString(i)
            }
            val hiddenJson = root.optJSONArray("hidden")
            val hidden = if (hiddenJson == null) emptySet()
                else (0 until hiddenJson.length()).map { hiddenJson.getString(it) }.toSet()
            HomeModel(pages = pages, dock = dock, hidden = hidden)
        } catch (e: Exception) {
            null
        }
    }

    private fun readSlot(arr: JSONArray, i: Int): Slot? {
        if (arr.isNull(i)) return null
        val o = arr.getJSONObject(i)
        return when (o.getString("t")) {
            "app" -> Slot.App(o.getString("id"))
            "blocked" -> Slot.Blocked
            "folder" -> {
                val ids = o.getJSONArray("ids")
                Slot.Folder(o.getString("name"), (0 until ids.length()).map { ids.getString(it) })
            }
            else -> null
        }
    }
}
