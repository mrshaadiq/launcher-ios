package dev.muzhaffar.launcher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Shader
import android.net.Uri
import android.view.WindowManager
import java.io.File

/** Wallpaper milik launcher: salinan tajam untuk latar, salinan buram kecil untuk kaca. */
object Wallpaper {
    /** Salinan buram berukuran 1/SCALE layar. */
    const val SCALE = 8
    private const val GLASS_SCALE = 5

    private var sharp: Bitmap? = null
    private var blurred: Bitmap? = null

    /** Naik setiap kali wallpaper diganti, supaya layar tahu harus menggambar ulang. */
    var version = 0
        private set

    private fun file(context: Context) = File(context.filesDir, "wallpaper.jpg")

    fun screen(context: Context): Rect =
        context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds

    fun sharp(context: Context): Bitmap = sharp ?: run {
        val f = file(context)
        val loaded = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        (loaded ?: defaultArt(screen(context))).also { sharp = it }
    }

    fun blurred(context: Context): Bitmap = blurred ?: blur(sharp(context), SCALE).also { blurred = it }

    private var glass: GlassSource? = null

    /** Latar untuk kaca: buramnya lebih tipis dari blurred(), karena kaca cair masih menembuskan bentuk. */
    fun glass(context: Context): GlassSource =
        glass ?: GlassSource(blur(sharp(context), GLASS_SCALE, 2), GLASS_SCALE.toFloat()).also { glass = it }

    /** Gambar dikecilkan 1/scale lalu diblur. Juga dipakai untuk potret layar di balik panel. */
    fun blur(source: Bitmap, scale: Int, radius: Int = 3): Bitmap {
        val w = maxOf(1, source.width / scale)
        val h = maxOf(1, source.height / scale)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(boxBlur(px, w, h, radius), 0, w, 0, 0, w, h)
        return out
    }

    /** Memasang foto pilihan pengguna sebagai wallpaper launcher dan sistem. Panggil di luar UI thread. */
    fun set(context: Context, uri: Uri) {
        val screen = screen(context)
        val source = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val s = info.size
            val scale = maxOf(screen.width().toFloat() / s.width, screen.height().toFloat() / s.height)
            if (scale < 1f) d.setTargetSize((s.width * scale).toInt(), (s.height * scale).toInt())
        }
        val cropped = centerCrop(source, screen.width(), screen.height())
        file(context).outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        try {
            WallpaperManager.getInstance(context).setBitmap(cropped)
        } catch (e: Exception) {
            // Sebagian HP menolak; wallpaper launcher tetap terpasang.
        }
        sharp = cropped
        blurred = blur(cropped, SCALE)
        glass = null
        version++
    }

    private fun centerCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = (src.width * scale).toInt()
        val dh = (src.height * scale).toInt()
        val dst = Rect((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh)
        Canvas(out).drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** Wallpaper bawaan buatan sendiri: langit senja dan lapisan pegunungan. */
    private fun defaultArt(screen: Rect): Bitmap {
        val w = screen.width()
        val h = screen.height()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(0xFF12355B.toInt(), 0xFF5B8DB8.toInt(), 0xFFE8B89A.toInt()),
            floatArrayOf(0f, 0.45f, 0.75f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        fun ridge(color: Int, vararg points: Pair<Float, Float>) {
            val path = Path()
            path.moveTo(0f, h.toFloat())
            for ((x, y) in points) path.lineTo(x * w, y * h)
            path.lineTo(w.toFloat(), h.toFloat())
            path.close()
            paint.color = color
            canvas.drawPath(path, paint)
        }
        ridge(0xFF4A6580.toInt(), 0f to .66f, .18f to .55f, .34f to .63f, .62f to .46f, .80f to .60f, 1f to .52f)
        ridge(0xFF2B3F5C.toInt(), 0f to .74f, .25f to .64f, .45f to .76f, .68f to .63f, 1f to .75f)
        ridge(0xFF16223A.toInt(), 0f to .84f, .30f to .76f, .55f to .87f, .78f to .77f, 1f to .84f)
        return out
    }
}
