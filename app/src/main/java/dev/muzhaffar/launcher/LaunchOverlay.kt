package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/** Nilai antara dua angka. */
fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Bagian dari t di antara from dan to, dijepit 0..1. */
fun part(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

/**
 * Buka dan tutup aplikasi seperti iOS: kartu bersudut bulat membesar dari ikon sampai memenuhi layar,
 * lalu menyusut balik ke ikon saat kembali. Aplikasinya sendiri muncul di atas kartu ini.
 */
@SuppressLint("ViewConstructor")
class LaunchOverlay(
    context: Context,
    private val icon: Bitmap?,
    /** Potret terakhir aplikasinya; kartu menampilkannya alih-alih warna polos. */
    private val snapshot: Bitmap?,
    private val from: RectF,
    /** Ikut dipanggil tiap langkah, supaya isi Beranda bisa mengecil bersamaan. */
    private val onStep: (Float) -> Unit
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val dst = RectF()
    private val screenRadius = context.dp(44).toFloat()
    private val back =
        if (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
            Color.rgb(18, 18, 18) else Color.WHITE

    /** Letak kartu saat jari melepasnya. Null: kartunya berangkat dari layar penuh. */
    var start: RectF? = null

    private var progress = 0f
    private var spring: SpringAnimation? = null

    private var onCovered: (() -> Unit)? = null

    /** onCovered dipanggil sekali saat kartu hampir memenuhi layar: waktunya aplikasi muncul. */
    fun open(onCovered: () -> Unit) {
        this.onCovered = onCovered
        run(1f, 330f) {}
    }

    fun close(onEnd: () -> Unit) {
        prepareClose()
        run(0f, 230f, onEnd)
    }

    /** Aplikasinya sendiri sudah menyusut oleh sistem; kartu meneruskan dari ukuran itu ke ikon. */
    fun prepareClose() {
        spring?.cancel()
        progress = if (start == null) 0.43f else 1f
        onStep(progress)
        invalidate()
    }

    private fun run(target: Float, stiffness: Float, onEnd: () -> Unit) {
        spring?.cancel()
        spring = SpringAnimation(FloatValueHolder(progress)).apply {
            minimumVisibleChange = 0.002f
            spring = SpringForce(target).setStiffness(stiffness)
                .setDampingRatio(if (target == 1f) 1f else 0.86f)
            addUpdateListener { _, value, _ ->
                progress = value
                onStep(value)
                if (value > 0.7f) {
                    onCovered?.invoke()
                    onCovered = null
                }
                invalidate()
            }
            addEndListener { _, canceled, _, _ -> if (!canceled) onEnd() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val t = progress
        val w = width.toFloat()
        val h = height.toFloat()
        // Lebar mendahului tinggi sedikit, jadi kartunya terasa mekar dari ikon.
        val tw = 1f - (1f - t) * (1f - t * 0.25f)
        val far = start
        val cx = mix(from.centerX(), far?.centerX() ?: (w / 2), t)
        val cy = mix(from.centerY(), far?.centerY() ?: (h / 2), t)
        val hw = mix(from.width(), far?.width() ?: w, tw) / 2
        val hh = mix(from.height(), far?.height() ?: h, t) / 2
        if (hw <= 0 || hh <= 0) return
        rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
        val radius = mix(from.width() * 0.25f, screenRadius * (far?.let { it.width() / w } ?: 1f), part(t, 0f, 0.6f)).coerceAtMost(minOf(hw, hh))

        val fade = 1f - part(t, 0.08f, 0.38f)
        paint.color = back
        paint.alpha = (255 * part(t, 0f, 0.12f)).toInt()
        canvas.drawRoundRect(rect, radius, radius, paint)
        if (snapshot != null) {
            canvas.save()
            clip.rewind()
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.clipPath(clip)
            dst.set(rect.left, rect.top, rect.right, rect.top + rect.width() * snapshot.height / snapshot.width)
            paint.alpha = (255 * part(t, 0.05f, 0.4f)).toInt()
            canvas.drawBitmap(snapshot, null, dst, paint)
            canvas.restore()
        }
        if (icon != null && fade > 0f) {
            dst.set(cx - hw, cy - hw, cx + hw, cy + hw)
            paint.alpha = (255 * fade).toInt()
            canvas.drawBitmap(icon, null, dst, paint)
        }
    }
}
