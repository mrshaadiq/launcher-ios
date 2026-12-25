package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View

/** Slider tegak berbentuk pil: diisi dari bawah, ikon di bagian bawah. */
@SuppressLint("ViewConstructor")
class VerticalSlider(
    context: Context,
    icon: Int,
    /** Warna ikon saat tertutup isian putih. */
    private val activeTint: Int,
    private val max: Int,
    private var value: Int,
    private val onChange: (Int) -> Unit
) : View(context) {

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(Tokens.GLASS_MEDIUM, 255, 255, 255) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 255) }
    private val glyph = context.getDrawable(icon)!!.mutate()
    private val pill = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val radius = w * 0.49f
        pill.reset()
        pill.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.clipPath(pill)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), track)
        val top = height * (1f - value.toFloat() / maxOf(1, max))
        canvas.drawRect(0f, top, width.toFloat(), height.toFloat(), fill)
        val size = context.dp(28)
        val left = (width - size) / 2
        val y = height - size - context.dp(18)
        glyph.setBounds(left, y, left + size, y + size)
        glyph.setTint(if (top < y + size / 2) activeTint else Color.WHITE)
        glyph.draw(canvas)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) {
            val next = ((1f - e.y / height).coerceIn(0f, 1f) * max).toInt()
            if (next != value) {
                value = next
                onChange(next)
                invalidate()
            }
        }
        return true
    }
}
