package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.app.AppComponentFactory
import android.content.pm.ApplicationInfo
import android.os.Process

/**
 * Memberi nama pada proses Kuasa sebelum Shizuku menyiapkannya. Framework HP MediaTek membandingkan nama proses
 * tanpa memeriksa kosong, dan proses dari shell memang tidak bernama, jadi tanpa ini prosesnya mati sebelum mulai.
 * Di proses app biasa tidak melakukan apa pun.
 */
class KuasaNama : AppComponentFactory() {

    override fun instantiateClassLoader(cl: ClassLoader, info: ApplicationInfo): ClassLoader {
        if (Process.myUid() == Process.SHELL_UID) runCatching { name(info) }
        return super.instantiateClassLoader(cl, info)
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi", "BlockedPrivateApi")
    companion object {
        private val thread = Class.forName("android.app.ActivityThread")
        private fun current() = thread.getMethod("currentActivityThread").invoke(null)
        private fun bound() = thread.getDeclaredField("mBoundApplication").apply { isAccessible = true }

        private fun name(info: ApplicationInfo) {
            val now = current() ?: return
            if (bound().get(now) != null) return
            val type = Class.forName("android.app.ActivityThread\$AppBindData")
            val data = type.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
            fun set(field: String, value: Any) = type.getDeclaredField(field).apply { isAccessible = true }.set(data, value)
            set("processName", "${info.packageName}:kuasa")
            set("appInfo", info)
            bound().set(now, data)
        }

        /** Selesai disiapkan. Kalau dibiarkan, panggilan ke sistem mengaku dari Beranda padahal haknya milik shell. */
        fun forget() {
            runCatching { current()?.let { bound().set(it, null) } }
        }
    }
}
