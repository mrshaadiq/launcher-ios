package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Slider tegak berbentuk pil: diisi dari bawah, ikon di bagian bawah. Seperti iOS, nilainya ikut
 * jari dari posisi terakhir (tidak melompat ke titik sentuh) dan pilnya meregang kalau ditarik lewat batas.
 * Latar kacanya dipasang pemanggil lewat background.
 */
@SuppressLint("ViewConstructor")
class VerticalSlider(
    context: Context,
    icon: Int,
    /** Warna ikon saat tertutup isian putih. */
    private val activeTint: Int,
    private val max: Int,
    value: Int,
    private val onChange: (Int) -> Unit
) : View(context) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(240, 255, 255, 255) }
    private val glyph = context.getDrawable(icon)!!.mutate()
    private val pill = Path()
    private var level = (value.toFloat() / maxOf(1, max)).coerceIn(0f, 1f)
    private var sent = value
    private var startY = 0f
    private var startLevel = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val radius = w * 0.49f
        pill.reset()
        pill.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.clipPath(pill)
        val top = height * (1f - level)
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
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startY = e.rawY
                startLevel = level
                stretch(0f, 1.05f)
            }
            MotionEvent.ACTION_MOVE -> {
                val raw = startLevel + (startY - e.rawY) / height
                level = raw.coerceIn(0f, 1f)
                stretch(raw - level, 1.05f)
                val next = (level * max).roundToInt()
                if (next != sent) {
                    sent = next
                    onChange(next)
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> stretch(0f, 1f)
        }
        return true
    }

    /** over = seberapa jauh ditarik melewati ujung, dalam satuan tinggi slider. */
    private fun stretch(over: Float, base: Float) {
        val pull = (1f - 1f / (abs(over) * 0.55f + 1f)) * 0.3f
        if (over != 0f) pivotY = if (over > 0) height.toFloat() else 0f
        springTo(DynamicAnimation.SCALE_Y, base + pull, 700f, 0.7f)
        springTo(DynamicAnimation.SCALE_X, base - pull * 0.5f, 700f, 0.7f)
    }
}
