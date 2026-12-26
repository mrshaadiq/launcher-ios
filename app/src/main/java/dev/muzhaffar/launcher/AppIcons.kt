package dev.muzhaffar.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.LruCache
import java.io.File
import java.util.concurrent.Executors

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

    fun get(id: String, px: Int, bleed: Boolean = false, disk: File? = null, drawable: () -> Drawable?): Bitmap? {
        val key = "$id@$px"
        cache.get(key)?.let { return it }
        disk?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.let {
            cache.put(key, it)
            return it
        }
        val d = drawable() ?: return null
        val bmp = squircle(d, px, bleed)
        cache.put(key, bmp)
        if (disk != null) writer.execute { store(bmp, disk) }
        return bmp
    }

    private val writer = Executors.newSingleThreadExecutor()

    /** Berkas ikon di cache. [source] berubah saat aplikasi diperbarui, jadi ikon lama tidak terpakai lagi. */
    fun file(context: Context, id: String, source: String, px: Int) =
        File(context.cacheDir, "ikon/${Integer.toHexString(id.hashCode())}-$px-${Integer.toHexString(source.hashCode())}.png")

    private fun store(bmp: Bitmap, to: File) {
        runCatching {
            to.parentFile?.mkdirs()
            val stale = to.name.substringBeforeLast('-') + "-"
            to.parentFile?.listFiles { f -> f.name.startsWith(stale) }?.forEach { it.delete() }
            val part = File(to.path + ".tmp")
            part.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            part.renameTo(to)
        }
    }

    fun clear() = cache.evictAll()

    /** Ubin penuh: ikon adaptif digambar lapis demi lapis supaya topeng bawaan HP tidak terpakai. */
    private fun squircle(d: Drawable, px: Int, bleed: Boolean): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val r = px * 0.25f
        val path = Path().apply { addRoundRect(RectF(0f, 0f, px.toFloat(), px.toFloat()), r, r, Path.Direction.CW) }
        canvas.clipPath(path)
        if (d is AdaptiveIconDrawable) {
            // Lapisan adaptif 108dp dengan bagian terlihat 72dp, jadi dilebihkan 25% tiap sisi.
            val extra = px / 4
            listOfNotNull(d.background, d.foreground).forEach {
                it.setBounds(-extra, -extra, px + extra, px + extra)
                it.draw(canvas)
            }
        } else {
            // Ikon lama tidak penuh sampai tepi, jadi diberi ubin putih.
            val inset = if (bleed) 0 else px / 10
            if (!bleed) canvas.drawColor(Color.WHITE)
            d.setBounds(inset, inset, px - inset, px - inset)
            d.draw(canvas)
        }
        return out
    }
}
