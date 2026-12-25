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
 * Hanya ada di memori: tidak disimpan ke berkas dan hilang saat layanan mati.
 */
object RecentApps {
    private const val MAX = 10
    val list = ArrayList<RecentApp>()
    private val launchable = HashMap<String, RecentApp?>()

    /** Mencatat paket yang baru tampil. Null kalau bukan aplikasi yang bisa dibuka dari Beranda. */
    fun onShown(context: Context, pkg: String): RecentApp? {
        val app = list.firstOrNull { it.component.packageName == pkg }
            ?: launchable.getOrPut(pkg) { find(context, pkg) }
            ?: return null
        bringToFront(list, app, MAX) { a, b -> a.component == b.component }
        return app
    }

    fun snapshot(component: ComponentName): Bitmap? =
        list.firstOrNull { it.component.packageName == component.packageName }?.snapshot

    fun remove(app: RecentApp) {
        list.remove(app)
        app.snapshot = null
    }

    fun clear() {
        list.clear()
        launchable.clear()
    }

    private fun find(context: Context, pkg: String): RecentApp? = runCatching {
        context.getSystemService(LauncherApps::class.java)
            .getActivityList(pkg, Process.myUserHandle()).firstOrNull()
            ?.let { RecentApp(it.componentName, it.label.toString()) }
    }.getOrNull()
}
