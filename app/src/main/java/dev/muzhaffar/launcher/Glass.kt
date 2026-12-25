package dev.muzhaffar.launcher

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.view.ViewGroup

/**
 * Kaca: potongan wallpaper buram sesuai posisi view di layar, diberi warna tipis dan kilau tepi.
 * Android 13+ juga membelokkan isi di tepi (pembiasan) dengan shader AGSL.
 */
class GlassDrawable(
    private val host: View,
    private val radius: Float,
    private val tint: Float = Prefs.glassTint(host.context) / 100f
) : Drawable() {

    private val rect = RectF()
    private val loc = IntArray(2)
    private val matrix = Matrix()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val veil = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = host.resources.displayMetrics.density
    }
    private var bitmap: Bitmap? = null
    private var shader: BitmapShader? = null
    private var lens: RuntimeShader? = null

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        val bg = Wallpaper.blurred(host.context)
        if (bg !== bitmap) {
            bitmap = bg
            shader = BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val s = shader ?: return
        host.getLocationOnScreen(loc)
        val x = loc[0].toFloat()
        val y = loc[1].toFloat()

        if (Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated) {
            matrix.setScale(Wallpaper.SCALE.toFloat(), Wallpaper.SCALE.toFloat())
            s.setLocalMatrix(matrix)
            val l = lens ?: RuntimeShader(LENS).also { lens = it }
            l.setInputShader("bg", s)
            l.setFloatUniform("size", rect.width(), rect.height())
            l.setFloatUniform("origin", x, y)
            l.setFloatUniform("radius", radius.coerceAtMost(minOf(rect.width(), rect.height()) / 2f))
            l.setFloatUniform("tint", tint)
            fill.shader = l
            canvas.drawRoundRect(rect, radius, radius, fill)
        } else {
            matrix.setScale(Wallpaper.SCALE.toFloat(), Wallpaper.SCALE.toFloat())
            matrix.postTranslate(-x, -y)
            s.setLocalMatrix(matrix)
            fill.shader = s
            canvas.drawRoundRect(rect, radius, radius, fill)
            veil.setARGB(50, 0, 0, 0)
            canvas.drawRoundRect(rect, radius, radius, veil)
            veil.setARGB((tint * 255).toInt(), 255, 255, 255)
            canvas.drawRoundRect(rect, radius, radius, veil)
        }

        rim.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(0xB4FFFFFF.toInt(), 0x22FFFFFF, 0x66FFFFFF),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        val half = rim.strokeWidth / 2f
        rect.inset(half, half)
        canvas.drawRoundRect(rect, radius - half, radius - half, rim)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Wajib ada di Drawable")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private const val LENS = """
            uniform shader bg;
            uniform float2 size;
            uniform float2 origin;
            uniform float radius;
            uniform float tint;
            half4 main(float2 p) {
                float2 c = p - size * 0.5;
                float2 q = abs(c) - (size * 0.5 - radius);
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
                float edge = clamp(1.0 + d / (radius * 0.8 + 1.0), 0.0, 1.0);
                float2 dir = c / (length(c) + 0.001);
                half4 col = bg.eval(p + origin - dir * edge * edge * radius * 0.9);
                // Latar yang sangat terang diredupkan supaya teks putih tetap terbaca.
                float lum = dot(float3(col.rgb), float3(0.299, 0.587, 0.114));
                if (lum > 0.4) col.rgb *= half((0.4 + (lum - 0.4) * 0.2) / lum);
                col.rgb = mix(col.rgb, half3(1.0), half(tint + edge * edge * 0.16));
                return half4(col.rgb, 1.0);
            }
        """

        /** Menggambar ulang semua view di bawah root, dipakai saat halaman digeser supaya kaca ikut posisinya. */
        fun invalidateTree(root: View) {
            if (root.background is GlassDrawable) root.invalidate()
            if (root is ViewGroup) for (i in 0 until root.childCount) invalidateTree(root.getChildAt(i))
        }
    }
}
