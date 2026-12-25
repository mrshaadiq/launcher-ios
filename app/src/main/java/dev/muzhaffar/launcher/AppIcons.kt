package dev.muzhaffar.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.LruCache

/**
 * Ikon dengan bentuk squircle buatan sendiri (bukan bentuk merek Apple).
 * Hasilnya di-cache supaya tidak digambar ulang tiap halaman digeser.
 */
object AppIcons {

    // Batas cache dalam KB, sekitar 1/16 memori aplikasi.
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 16).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun get(id: String, px: Int, drawable: () -> Drawable?): Bitmap? {
        val key = "$id@$px"
        cache.get(key)?.let { return it }
        val d = drawable() ?: return null
        val bmp = squircle(d, px)
        cache.put(key, bmp)
        return bmp
    }

    fun clear() = cache.evictAll()

    private fun squircle(d: Drawable, px: Int): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val r = px * 0.22f
        val path = Path().apply { addRoundRect(RectF(0f, 0f, px.toFloat(), px.toFloat()), r, r, Path.Direction.CW) }
        canvas.clipPath(path)
        d.setBounds(0, 0, px, px)
        d.draw(canvas)
        return out
    }
}
