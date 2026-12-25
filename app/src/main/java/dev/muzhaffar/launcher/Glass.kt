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

/** Gambar di balik kaca: potongan layar yang sudah diburamkan, ukuran 1/scale, diredupkan sebanyak dim. */
class GlassSource(val bitmap: Bitmap, val scale: Float, val dim: Float = 0f)

/**
 * Kaca cair: isi di balik view dibelokkan di bibirnya seperti lensa, warnanya sedikit terurai,
 * lalu diberi kilau tepi yang mengikuti arah cahaya dari kiri atas.
 * Android 13+ memakai shader AGSL; di bawahnya cukup buram, warna tipis, dan garis tepi.
 */
class GlassDrawable(
    private val host: View,
    private val radius: Float,
    private val tint: Float = Prefs.glassTint(host.context) / 100f,
    /** View yang membawa gambar latarnya sendiri dan bisa bergeser (lembar notifikasi). Null = latar diam di layar. */
    private val anchor: View? = null,
    private val source: () -> GlassSource = { Wallpaper.glass(host.context) }
) : Drawable() {

    private val rect = RectF()
    private val loc = IntArray(2)
    private val matrix = Matrix()
    private val density = host.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val veil = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private var bitmap: Bitmap? = null
    private var shader: BitmapShader? = null
    private var lens: RuntimeShader? = null

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        if (rect.isEmpty) return
        val src = source()
        if (src.bitmap !== bitmap) {
            bitmap = src.bitmap
            shader = BitmapShader(src.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                if (Build.VERSION.SDK_INT >= 33) setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }
        }
        val s = shader ?: return
        val r = radius.coerceAtMost(minOf(rect.width(), rect.height()) / 2f)
        host.getLocationOnScreen(loc)
        var x = loc[0].toFloat()
        var y = loc[1].toFloat()
        if (anchor != null) {
            anchor.getLocationOnScreen(loc)
            x -= loc[0]
            y -= loc[1]
        }

        if (Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated) {
            matrix.setScale(src.scale, src.scale)
            s.setLocalMatrix(matrix)
            val l = lens ?: RuntimeShader(LENS).also { lens = it }
            l.setInputShader("bg", s)
            l.setFloatUniform("size", rect.width(), rect.height())
            l.setFloatUniform("origin", x, y)
            l.setFloatUniform("radius", r)
            l.setFloatUniform("bezel", (minOf(rect.width(), rect.height()) * 0.28f).coerceAtMost(22 * density))
            l.setFloatUniform("px", density)
            l.setFloatUniform("tint", tint)
            l.setFloatUniform("dim", 1f - src.dim)
            fill.shader = l
            canvas.drawRoundRect(rect, r, r, fill)
            return
        }

        matrix.setScale(src.scale, src.scale)
        matrix.postTranslate(-x, -y)
        s.setLocalMatrix(matrix)
        fill.shader = s
        canvas.drawRoundRect(rect, r, r, fill)
        veil.setARGB((mix(40f, 255f, src.dim)).toInt().coerceAtMost(200), 0, 0, 0)
        canvas.drawRoundRect(rect, r, r, veil)
        veil.setARGB((tint * 255).toInt(), 255, 255, 255)
        canvas.drawRoundRect(rect, r, r, veil)
        rim.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(0xB4FFFFFF.toInt(), 0x22FFFFFF, 0x66FFFFFF),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        val half = rim.strokeWidth / 2f
        rect.inset(half, half)
        canvas.drawRoundRect(rect, r - half, r - half, rim)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Wajib ada di Drawable")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        /**
         * d = jarak ke tepi (negatif di dalam), n = arah keluar dari tepi terdekat.
         * Bibir kaca dianggap lengkung seperempat lingkaran, jadi pembelokannya paling kuat tepat di tepi.
         */
        private const val LENS = """
            uniform shader bg;
            uniform float2 size;
            uniform float2 origin;
            uniform float radius;
            uniform float bezel;
            uniform float px;
            uniform float tint;
            uniform float dim;

            half4 main(float2 p) {
                float2 c = p - size * 0.5;
                float2 q = abs(c) - (size * 0.5 - radius);
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
                float2 a = max(q, 0.0);
                float2 n = (q.x > 0.0 || q.y > 0.0) ? a / (length(a) + 0.001)
                         : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
                n *= sign(c + 0.0001);

                float t = clamp(1.0 + d / bezel, 0.0, 1.0);
                float bend = 1.0 - sqrt(max(1.0 - t * t, 0.0));
                float2 at = p + origin;
                float2 off = n * bend * bezel * 1.7;

                // Warna terurai tipis di bibir: merah dan biru dibelokkan sedikit berbeda.
                float3 col;
                col.g = bg.eval(at - off).g;
                col.r = bg.eval(at - off * 0.90).r;
                col.b = bg.eval(at - off * 1.10).b;
                col *= dim;

                // Kaca membuat warna sedikit lebih hidup; latar sangat terang diredupkan supaya teks terbaca.
                float lum = dot(col, float3(0.299, 0.587, 0.114));
                col = mix(float3(lum), col, 1.25);
                if (lum > 0.45) col *= (0.45 + (lum - 0.45) * 0.3) / lum;
                col = mix(col, float3(1.0), tint);

                // Kilau: terang di kiri atas, pantulan lebih lemah di kanan bawah, gelap tipis di dalam bibir.
                float side = dot(n, normalize(float2(-0.55, -0.83)));
                float light = 0.16 + 0.62 * pow(max(side, 0.0), 1.5) + 0.40 * pow(max(-side, 0.0), 2.0);
                float line = smoothstep(-1.6 * px, -0.5 * px, d);
                float glow = bend * 0.16;
                float shade = t * t * (1.0 - line) * 0.10;
                col = col * (1.0 - shade) + (line * light + glow * light) * (1.0 - col * 0.5);
                return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
            }
        """

        /** Menggambar ulang semua kaca di bawah root, dipakai saat halaman digeser supaya kaca ikut posisinya. */
        fun invalidateTree(root: View) {
            if (root.background is GlassDrawable) root.invalidate()
            if (root is ViewGroup) for (i in 0 until root.childCount) invalidateTree(root.getChildAt(i))
        }
    }
}
