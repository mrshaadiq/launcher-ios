package dev.muzhaffar.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import android.widget.Toast

/**
 * Aplikasi yang bisa dibuka, kunci id "paket/kelas", urut abjad.
 * Layar home sendiri tidak ikut; Catatan dan Pengaturan milik launcher tetap ikut.
 */
fun loadInstalled(context: Context): Map<String, LauncherActivityInfo> {
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    return launcherApps.getActivityList(null, Process.myUserHandle())
        .filter { it.componentName.className != HomeActivity::class.java.name }
        .sortedBy { it.name(context).lowercase() }
        .also { AppLabels.save(context, it) }
        .associateBy { it.componentName.flattenToString() }
}

/** Membuka aplikasi. Kartu yang membesar dari ikon digambar oleh LaunchOverlay di layar pemanggil. */
fun launchApp(context: Context, info: LauncherActivityInfo, from: android.view.View? = null): Boolean {
    try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val options = from?.let {
            // Mulai dari seukuran layar = hanya memudar masuk, di atas kartu yang sedang membesar.
            val all = it.rootView
            android.app.ActivityOptions.makeScaleUpAnimation(all, 0, 0, all.width, all.height).toBundle()
        }
        launcherApps.startMainActivity(info.componentName, info.user, null, options)
        return true
    } catch (e: Exception) {
        Toast.makeText(context, "Aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
        return false
    }
}

/** Aplikasi yang masih terpasang tapi sedang dinonaktifkan. Null kalau aktif, sudah dicopot, atau layarnya sudah tidak ada. */
fun disabledApp(context: Context, id: String): ActivityInfo? {
    val component = componentOf(id) ?: return null
    return runCatching {
        context.packageManager.getActivityInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
    }.getOrNull()?.takeIf { !it.applicationInfo.enabled }
}

fun componentOf(id: String): ComponentName? = ComponentName.unflattenFromString(id)

/** Ikon yang sama dengan di Beranda, untuk layar lain seperti pemindah app dan Pengaturan. */
fun homeIcon(context: Context, component: ComponentName, size: Int): android.graphics.Bitmap? {
    val id = component.flattenToString()
    val role = SystemIcons.roleOf(context, id)
    val own = component.packageName == context.packageName
    return AppIcons.get("kartu:" + SystemIcons.cacheKey(role, id), size, bleed = own || role != null) {
        if (role != null) SystemIcons.drawable(context, role)
        else runCatching { context.packageManager.getActivityIcon(component) }.getOrNull()
    }
}
