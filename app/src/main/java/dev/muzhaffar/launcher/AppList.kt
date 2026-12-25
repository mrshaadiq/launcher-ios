package dev.muzhaffar.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.widget.Toast

/**
 * Aplikasi yang bisa dibuka, kunci id "paket/kelas", urut abjad.
 * Aplikasi launcher ini sendiri tidak ikut.
 */
fun loadInstalled(context: Context): Map<String, LauncherActivityInfo> {
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    return launcherApps.getActivityList(null, Process.myUserHandle())
        .filter { it.componentName.packageName != context.packageName }
        .sortedBy { it.label.toString().lowercase() }
        .associateBy { it.componentName.flattenToString() }
}

/** Membuka aplikasi; kalau gagal, muncul pesan singkat. */
fun launchApp(context: Context, info: LauncherActivityInfo) {
    try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        launcherApps.startMainActivity(info.componentName, info.user, null, null)
    } catch (e: Exception) {
        Toast.makeText(context, "Aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
    }
}

fun componentOf(id: String): ComponentName? = ComponentName.unflattenFromString(id)
