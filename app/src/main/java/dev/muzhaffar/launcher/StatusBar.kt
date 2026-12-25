package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Status bar buatan sendiri bergaya iOS: jam di kiri, sinyal, Wi-Fi, dan baterai di kanan.
 * Dipakai di Beranda dan layar kunci, menggantikan status bar Android di dua layar itu.
 */
@SuppressLint("ViewConstructor")
class StatusBar(context: Context, private val showTime: Boolean = true) : View(context) {

    /** Warna tulisan dan ikon; hitam di atas latar terang. */
    var ink = Color.WHITE
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Tokens.semibold(context) }
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val telephony = context.getSystemService(TelephonyManager::class.java)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) = invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        })
    }

    override fun onDetachedFromWindow() {
        context.unregisterReceiver(receiver)
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val mid = height / 2f
        paint.style = Paint.Style.FILL
        paint.color = ink
        if (showTime) {
            val pattern = if (DateFormat.is24HourFormat(context)) "HH.mm" else "h.mm"
            paint.textSize = 17 * d
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(LocalTime.now().format(DateTimeFormatter.ofPattern(pattern)), 58 * d, mid + 6 * d, paint)
        }

        // Baterai, dari kanan.
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val charging = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        var right = width - 30 * d
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d
        paint.alpha = 115
        canvas.drawRoundRect(RectF(right - 25 * d, mid - 6.5f * d, right, mid + 6.5f * d), 4 * d, 4 * d, paint)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(right + 1.5f * d, mid - 2 * d, right + 3 * d, mid + 2 * d), d, d, paint)
        paint.color = if (charging) Tokens.GREEN else if (level <= 20) Tokens.RED else ink
        val fill = 21 * d * level / 100f
        canvas.drawRoundRect(RectF(right - 23 * d, mid - 4.5f * d, right - 23 * d + fill, mid + 4.5f * d), 2 * d, 2 * d, paint)
        right -= 32 * d
        paint.color = ink

        // Wi-Fi: tiga busur, hanya saat tersambung.
        val wifi = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        if (wifi) {
            val cx = right - 8 * d
            val bottom = mid + 5.5f * d
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.4f * d
            for (r in listOf(5.5f, 10f)) {
                canvas.drawArc(RectF(cx - r * d, bottom - r * d, cx + r * d, bottom + r * d), 225f, 90f, false, paint)
            }
            paint.style = Paint.Style.FILL
            canvas.drawCircle(cx, bottom - d, 1.8f * d, paint)
            right -= 23 * d
        }

        // Sinyal seluler: empat batang.
        val signal = runCatching { telephony.signalStrength?.level }.getOrNull() ?: 0
        for (i in 0 until 4) {
            val x = right - (4 - i) * 4.8f * d
            val h = (4 + i * 2.5f) * d
            paint.alpha = if (i < signal) 255 else 90
            canvas.drawRoundRect(RectF(x, mid + 5.5f * d - h, x + 3.2f * d, mid + 5.5f * d), d, d, paint)
        }
        paint.alpha = 255
    }
}

/** Sembunyikan status bar Android; geser dari atas memunculkannya sebentar. */
fun Activity.hideStatusBar() {
    window.insetsController?.apply {
        systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsets.Type.statusBars())
    }
}
