package dev.muzhaffar.launcher

import android.app.Notification
import android.app.NotificationManager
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
        // Layanan ini yang pertama hidup setelah HP dinyalakan, jadi panelnya ikut disiapkan dari sini.
        Panel.refresh(this)
        onConnection?.invoke()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val update = sbn.key in active
        add(sbn)
        changed()
        if (sbn.key in active && alerts(sbn, update)) onBanner?.invoke(speaker(sbn))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        active.remove(sbn.key)
        changed()
        onGone?.invoke(sbn.key)
    }

    private fun alerts(sbn: StatusBarNotification, update: Boolean): Boolean {
        val ranking = Ranking()
        if (currentRanking?.getRanking(sbn.key, ranking) != true) return false
        val n = sbn.notification
        return bannerWorthy(
            high = ranking.importance >= NotificationManager.IMPORTANCE_HIGH,
            quiet = !ranking.matchesInterruptionFilter() ||
                ranking.suppressedVisualEffects and NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK != 0,
            update = update, once = n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0,
            muted = groupMuted(n.group != null, summary(sbn), n.groupAlertBehavior)
        )
    }

    private fun summary(sbn: StatusBarNotification) = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0

    /** Ringkasan grup biasanya cuma "2 pesan baru"; yang ditampilkan isi terbarunya. */
    private fun speaker(sbn: StatusBarNotification): StatusBarNotification =
        if (!summary(sbn)) sbn else active.values.filter { it.groupKey == sbn.groupKey && !summary(it) }.maxByOrNull { it.postTime } ?: sbn

    private fun add(sbn: StatusBarNotification) {
        if (!listed(own = sbn.packageName == packageName, media = sbn.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION))) return drop(sbn)
        // Layanan latar yang sengaja dibuat paling tidak penting oleh app-nya cuma mengotori daftar.
        if (sbn.isOngoing && importance(sbn.key) <= NotificationManager.IMPORTANCE_MIN) return drop(sbn)
        active[sbn.key] = sbn
    }

    /** Yang tadinya tampil bisa berubah jadi tidak layak tampil. */
    private fun drop(sbn: StatusBarNotification) {
        active.remove(sbn.key)
    }

    private fun importance(key: String): Int {
        val ranking = Ranking()
        return if (currentRanking?.getRanking(key, ranking) == true) ranking.importance else NotificationManager.IMPORTANCE_DEFAULT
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

        /** Notifikasi yang layak jadi banner. */
        var onBanner: ((StatusBarNotification) -> Unit)? = null

        /** Satu notifikasi hilang, entah dihapus, dijawab, atau dibatalkan app-nya. */
        var onGone: ((String) -> Unit)? = null

        /** Menyembunyikan sementara; Android memunculkannya lagi sendiri. */
        fun snooze(key: String, ms: Long): Boolean {
            val service = instance ?: return false
            return runCatching { service.snoozeNotification(key, ms) }.isSuccess
        }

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

        /** Menghapus semua milik satu app, kecuali yang sedang berjalan. */
        fun dismissApp(pkg: String) =
            dismissAll(active.values.filter { it.packageName == pkg && it.isClearable }.map { it.key })

        /** Membatalkan satu notifikasi dari daftar dan dari status bar. */
        fun dismiss(key: String) {
            instance?.cancelNotification(key)
            active.remove(key)
            changed()
        }
    }
}
