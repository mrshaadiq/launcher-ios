package dev.muzhaffar.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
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
        .sortedBy { it.label.toString().lowercase() }
        .associateBy { it.componentName.flattenToString() }
}

/** Membuka aplikasi; dari ikon (from) muncul membesar dari posisinya. */
fun launchApp(context: Context, info: LauncherActivityInfo, from: android.view.View? = null) {
    try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val options = from?.let {
            android.app.ActivityOptions.makeClipRevealAnimation(it, 0, 0, it.width, it.height).toBundle()
        }
        launcherApps.startMainActivity(info.componentName, info.user, null, options)
    } catch (e: Exception) {
        Toast.makeText(context, "Aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
    }
}

fun componentOf(id: String): ComponentName? = ComponentName.unflattenFromString(id)
