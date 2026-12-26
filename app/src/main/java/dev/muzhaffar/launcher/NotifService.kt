package dev.muzhaffar.launcher

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Membaca notifikasi aktif untuk ditampilkan di panel.
 * Izin ini diberikan manual di Settings > Akses notifikasi. Tidak ada data yang dikirim keluar.
 */
class NotifService : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        active.clear()
        activeNotifications?.forEach { add(it) }
        changed()
        onConnection?.invoke()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        add(sbn)
        changed()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        active.remove(sbn.key)
        changed()
    }

    private fun add(sbn: StatusBarNotification) {
        // Notifikasi milik launcher sendiri dan notifikasi yang sedang berjalan (misalnya musik) tidak dimasukkan.
        if (sbn.packageName == packageName || sbn.isOngoing) return
        active[sbn.key] = sbn
    }

    /** Android kadang memutus layanan ini. Isi lama dibuang supaya tidak tampil basi, lalu minta disambung lagi. */
    override fun onListenerDisconnected() {
        instance = null
        active.clear()
        changed()
        onConnection?.invoke()
        reconnect(this)
    }

    override fun onDestroy() {
        instance = null
        onConnection?.invoke()
        super.onDestroy()
    }

    companion object {
        /** Notifikasi aktif, urut masuk. Dipakai satu proses dengan panel. */
        val active = LinkedHashMap<String, StatusBarNotification>()

        /** Instance yang sedang tersambung, null kalau izin akses notifikasi dicabut. */
        var instance: NotifService? = null
            private set

        /** Dipanggil tiap daftar berubah. Panel memasang ini saat terbuka. */
        var onChanged: (() -> Unit)? = null

        /** Dipanggil saat akses notifikasi tersambung atau terputus. */
        var onConnection: (() -> Unit)? = null

        /** Tidak berpengaruh kalau masih tersambung atau izinnya sudah dicabut. */
        fun reconnect(context: Context) {
            if (instance != null || !Setup.notifOn(context)) return
            runCatching { requestRebind(ComponentName(context, NotifService::class.java)) }
        }

        private fun changed() {
            onChanged?.invoke()
        }

        /** Menghapus banyak sekaligus, daftar cukup digambar ulang sekali. */
        fun dismissAll(keys: List<String>) {
            keys.forEach {
                instance?.cancelNotification(it)
                active.remove(it)
            }
            changed()
        }

        /** Membatalkan satu notifikasi dari daftar dan dari status bar. */
        fun dismiss(key: String) {
            instance?.cancelNotification(key)
            active.remove(key)
            changed()
        }
    }
}
