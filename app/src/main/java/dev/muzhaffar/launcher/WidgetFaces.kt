package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val INK = Color.rgb(28, 28, 30)

/** Jam analog di kartu putih. Menggambar ulang tiap detik hanya selama terlihat di layar. */
@SuppressLint("ViewConstructor")
class ClockFace(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Tokens.semibold(context)
        textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val corner = context.dp(28).toFloat()
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRoundRect(0f, 0f, w, h, corner, corner, paint)
        drawClock(canvas, paint, w / 2, h / 2, min(w, h) * 0.44f, LocalTime.now(), INK, seconds = true)
        postInvalidateDelayed(1000)
    }
}

/** Muka jam dipakai widget dan ikon Jam. */
fun drawClock(canvas: Canvas, paint: Paint, cx: Float, cy: Float, r: Float, now: LocalTime, ink: Int, seconds: Boolean) {
    fun line(turn: Float, from: Float, to: Float, width: Float, color: Int) {
        val a = turn * 2 * Math.PI.toFloat()
        paint.color = color
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx + sin(a) * from, cy - cos(a) * from, cx + sin(a) * to, cy - cos(a) * to, paint)
    }
    for (i in 0 until 60) {
        line(i / 60f, r * (if (i % 5 == 0) 0.9f else 0.95f), r, r * 0.012f, if (i % 5 == 0) ink else Color.LTGRAY)
    }
    paint.color = ink
    paint.textSize = r * 0.19f
    for (n in 1..12) {
        val a = n / 12f * 2 * Math.PI.toFloat()
        canvas.drawText("$n", cx + sin(a) * r * 0.72f, cy - cos(a) * r * 0.72f + paint.textSize * 0.36f, paint)
    }
    line((now.hour % 12 + now.minute / 60f) / 12f, 0f, r * 0.5f, r * 0.06f, ink)
    line((now.minute + now.second / 60f) / 60f, 0f, r * 0.82f, r * 0.04f, ink)
    if (seconds) line(now.second / 60f, -r * 0.14f, r * 0.88f, r * 0.015f, Tokens.ORANGE)
    paint.color = Tokens.ORANGE
    canvas.drawCircle(cx, cy, r * 0.045f, paint)
}

/** Kalender satu bulan di kartu putih, hari ini dalam lingkaran merah. */
@SuppressLint("ViewConstructor")
class CalendarFace(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Tokens.semibold(context) }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val corner = context.dp(28).toFloat()
        paint.color = Color.WHITE
        canvas.drawRoundRect(0f, 0f, w, h, corner, corner, paint)

        val today = LocalDate.now()
        val month = YearMonth.from(today)
        val cells = monthCells(month)
        // Kisi dipusatkan; di kartu lebar kisinya tidak ikut melar.
        val side = min(w, h)
        val pad = side * 0.09f
        val cellW = (side - 2 * pad) / 7
        val left = (w - cellW * 7) / 2
        val rows = (cells.size + 6) / 7
        val cellH = (h - 2 * pad) / (rows + 2)

        paint.textAlign = Paint.Align.LEFT
        paint.textSize = side * 0.085f
        paint.color = Tokens.RED
        val title = month.format(DateTimeFormatter.ofPattern("MMMM", Locale("id", "ID"))).uppercase()
        canvas.drawText(title, left + cellW * 0.2f, pad + cellH * 0.7f, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.textSize = side * 0.068f
        fun put(text: String, col: Int, row: Int, color: Int) {
            paint.color = color
            canvas.drawText(text, left + cellW * (col + 0.5f), pad + cellH * (row + 0.5f) + paint.textSize * 0.36f, paint)
        }
        listOf("S", "S", "R", "K", "J", "S", "M").forEachIndexed { i, d -> put(d, i, 1, if (i > 4) Color.GRAY else INK) }
        cells.forEachIndexed { i, day ->
            if (day == null) return@forEachIndexed
            val col = i % 7
            val row = i / 7 + 2
            if (day == today.dayOfMonth) {
                paint.color = Tokens.RED
                canvas.drawCircle(left + cellW * (col + 0.5f), pad + cellH * (row + 0.5f), min(cellW, cellH) * 0.55f, paint)
                put("$day", col, row, Color.WHITE)
            } else {
                put("$day", col, row, if (col > 4) Color.GRAY else INK)
            }
        }
    }
}
