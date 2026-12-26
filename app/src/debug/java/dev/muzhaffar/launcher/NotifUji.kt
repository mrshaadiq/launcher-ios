package dev.muzhaffar.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Looper

/**
 * Mengirim notifikasi contoh atas nama shell, karena notifikasi Beranda sendiri tidak ditampilkan. Lewat adb:
 * CLASSPATH=<apk> app_process / dev.muzhaffar.launcher.NotifUji unduh 40
 */
object NotifUji {
    private const val SHELL = "com.android.shell"

    @JvmStatic
    fun main(args: Array<String>) {
        Looper.prepareMainLooper()
        val thread = Class.forName("android.app.ActivityThread")
        val system = thread.getMethod("getSystemContext").invoke(thread.getMethod("systemMain").invoke(null)) as Context
        val context = system.createPackageContext(SHELL, 0)
        val manager = context.getSystemService(NotificationManager::class.java)
        // Lewat layanannya langsung: NotificationManager memakai nama paket "android" di proses ini dan ditolak.
        val service = NotificationManager::class.java.getMethod("getService").invoke(null)!!
        val enqueue = service.javaClass.methods.first { it.name == "enqueueNotificationWithTag" }
        fun send(id: Int, n: Notification) {
            enqueue.invoke(service, SHELL, SHELL, "uji", id, n, 0)
        }
        val kind = args[0]
        val value = args.getOrNull(1).orEmpty()
        manager.createNotificationChannel(NotificationChannel("penting", "Uji penting", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel("senyap", "Uji senyap", NotificationManager.IMPORTANCE_LOW))
        fun builder(channel: String, title: String, text: String) = Notification.Builder(context, channel)
            .setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle(title).setContentText(text)
            .setContentIntent(answer(context, "buka", 9))
        when (kind) {
            "batal" -> {
                service.javaClass.methods.first { it.name == "cancelAllNotifications" }.invoke(service, SHELL, 0)
                // Salurannya ikut dihapus, supaya tidak ada sisa di setelan HP yang dipakai menguji.
                listOf("penting", "senyap").forEach { manager.deleteNotificationChannel(it) }
            }
            "unduh" -> send(1, builder("senyap", "film.mp4", "$value% selesai").setOngoing(true).setOnlyAlertOnce(true)
                .setProgress(100, value.toInt(), false).addAction(action(context, "Batalkan", 1)).build())
            "panggilan" -> send(2, builder("senyap", "Panggilan berlangsung", "Budi").setOngoing(true)
                .setUsesChronometer(true).setWhen(System.currentTimeMillis() - 65_000).addAction(action(context, "Akhiri", 2)).build())
            "pesan" -> send(args.getOrNull(2)?.toInt() ?: 3, builder("penting", "Budi", value.ifEmpty { "Jadi ketemu jam berapa?" })
                .addAction(reply(context)).addAction(action(context, "Tandai Dibaca", 3)).build())
            "biasa" -> send(4, builder("penting", "Pengingat", value.ifEmpty { "Rapat 10 menit lagi" }).build())
        }
        println("terkirim $kind")
        System.exit(0)
    }

    private fun answer(context: Context, what: String, code: Int, mutable: Boolean = false) = PendingIntent.getBroadcast(context, code,
        Intent().setClassName("dev.muzhaffar.launcher", NotifUjiReceiver::class.java.name).putExtra("apa", what),
        PendingIntent.FLAG_UPDATE_CURRENT or if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)

    private fun action(context: Context, name: String, code: Int) =
        Notification.Action.Builder(null as Icon?, name, answer(context, name, code)).build()

    private fun reply(context: Context) = Notification.Action.Builder(null as Icon?, "Balas", answer(context, "Balas", 4, mutable = true))
        .addRemoteInput(RemoteInput.Builder("isi").setLabel("Pesan").build()).build()
}

/** Mencatat tombol notifikasi contoh yang benar-benar terkirim. Lihat lewat logcat -s NotifUji. */
class NotifUjiReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence("isi")
        android.util.Log.i("NotifUji", "${intent.getStringExtra("apa")} isi=$text")
    }
}
