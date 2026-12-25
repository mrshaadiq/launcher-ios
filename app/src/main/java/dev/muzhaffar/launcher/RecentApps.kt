package dev.muzhaffar.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.Process

/** Satu kartu di pemindah aplikasi. */
class RecentApp(val component: ComponentName, val label: String) {
    /** Potret terakhir layarnya. Null kalau belum sempat, atau aplikasinya melarang (misalnya bank). */
    var snapshot: Bitmap? = null
}

/** Memindahkan key ke depan dan membatasi panjang daftar. Yang paling baru di depan. */
fun <T> bringToFront(list: MutableList<T>, item: T, max: Int, same: (T, T) -> Boolean) {
    list.removeAll { same(it, item) }
    list.add(0, item)
    while (list.size > max) list.removeAt(list.size - 1)
}

/**
 * Aplikasi yang baru dipakai, dicatat oleh PanelService saat aplikasi tampil ke depan.
 * Urutannya disimpan supaya tetap ada setelah HP dinyalakan ulang. Potret layarnya hanya ada di memori.
 */
object RecentApps {
    private const val MAX = 10
    val list = ArrayList<RecentApp>()
    private val launchable = HashMap<String, RecentApp?>()

    /**
     * Mencatat paket yang baru tampil. Null kalau bukan aplikasi yang bisa dibuka dari Beranda.
     * main dipakai untuk Catatan dan Pengaturan, dua aplikasi dalam satu paket.
     */
    fun onShown(context: Context, pkg: String, main: Class<*>? = null): RecentApp? {
        val app = list.firstOrNull { it.component.packageName == pkg && (main == null || it.component.className == main.name) }
            ?: launchable.getOrPut(main?.name ?: pkg) { find(context, pkg, main?.name) }
            ?: return null
        if (list.firstOrNull() !== app) {
            bringToFront(list, app, MAX) { a, b -> a.component == b.component }
            save(context)
        }
        return app
    }

    fun snapshot(component: ComponentName): Bitmap? = list.firstOrNull { it.component == component }?.snapshot

    fun remove(context: Context, app: RecentApp) {
        list.remove(app)
        app.snapshot = null
        save(context)
    }

    /** Membaca urutan terakhir setelah layanan mulai lagi. Aplikasi yang sudah dihapus dilewati. */
    fun load(context: Context) {
        if (list.isNotEmpty()) return
        Prefs.get(context).getString(KEY, "").orEmpty().split('\n').forEach { id ->
            val at = ComponentName.unflattenFromString(id) ?: return@forEach
            find(context, at.packageName, at.className)?.let { list += it }
        }
    }

    /** Pemindah dimatikan: catatannya ikut dihapus. */
    fun forget(context: Context) {
        clear()
        Prefs.get(context).edit().remove(KEY).apply()
    }

    fun clear() {
        list.clear()
        launchable.clear()
    }

    private fun save(context: Context) =
        Prefs.get(context).edit().putString(KEY, list.joinToString("\n") { it.component.flattenToString() }).apply()

    private const val KEY = "recent_apps"

    private fun find(context: Context, pkg: String, main: String?): RecentApp? = runCatching {
        context.getSystemService(LauncherApps::class.java)
            .getActivityList(pkg, Process.myUserHandle()).firstOrNull { main == null || it.componentName.className == main }
            ?.let { RecentApp(it.componentName, it.label.toString()) }
    }.getOrNull()
}
