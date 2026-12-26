package dev.muzhaffar.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import java.io.File
import java.util.Locale

/**
 * Nama aplikasi yang disimpan di cache. Android membuka berkas tiap aplikasi untuk membaca namanya,
 * dan di HP dengan ratusan aplikasi itu makan satu sampai dua detik setiap Beranda dimulai.
 * Lokasi berkas aplikasi berubah tiap kali diperbarui, jadi dipakai sebagai penanda nama lama.
 */
object AppLabels {
    private var known: MutableMap<String, String>? = null
    private var changed = false

    private fun file(context: Context) = File(context.cacheDir, "nama-app.txt")

    private fun key(info: LauncherActivityInfo) =
        "${info.componentName.flattenToString()}\t${info.applicationInfo.sourceDir}\t${Locale.getDefault().toLanguageTag()}"

    @Synchronized
    fun of(context: Context, info: LauncherActivityInfo): String {
        val map = known ?: load(context).also { known = it }
        return map.getOrPut(key(info)) {
            changed = true
            info.label.toString().replace('\n', ' ')
        }
    }

    private fun load(context: Context): MutableMap<String, String> = runCatching {
        file(context).readLines().filter { it.count { c -> c == '\t' } >= 3 }.associateTo(HashMap()) { line ->
            val cut = line.split('\t', limit = 4)
            cut.take(3).joinToString("\t") to cut[3]
        }
    }.getOrDefault(HashMap())

    /** Hanya menyimpan aplikasi yang masih terpasang. */
    @Synchronized
    fun save(context: Context, installed: Collection<LauncherActivityInfo>) {
        val map = known ?: return
        if (!changed) return
        changed = false
        map.keys.retainAll(installed.mapTo(HashSet()) { key(it) })
        val text = map.entries.joinToString("\n") { "${it.key}\t${it.value}" }
        val to = file(context)
        Thread { runCatching { to.writeText(text) } }.start()
    }
}

fun LauncherActivityInfo.name(context: Context): String = AppLabels.of(context, this)
