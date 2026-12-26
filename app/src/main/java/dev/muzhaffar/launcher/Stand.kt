package dev.muzhaffar.launcher

import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/** Yang tidak bisa dilakukan app biasa. [Panel] meminjamnya dari layanan aksesibilitas atau dari Kuasa. */
interface Stand {
    /** Jenis jendela untuk yang digambar di atas app lain. */
    val windowType: Int

    /** Jendelanya bisa memegang fokus: papan ketik dan tombol kembali sampai ke sana. */
    val hasKeyboard: Boolean

    fun add(view: View, params: WindowManager.LayoutParams)
    fun update(view: View, params: WindowManager.LayoutParams)
    fun remove(view: View)

    /** Potret layar, dikirim di thread utama. Null kalau app-nya melarang. */
    fun screenshot(done: (Bitmap?) -> Unit)
    fun goHome()
    fun powerMenu()

    /** Garis penangkap tarikan di tepi atas. Null = dilepas. */
    fun strip(at: IntRange?, onTouch: (MotionEvent) -> Unit)

    /** Garis penangkap gestur di tepi bawah, setinggi [height] piksel. */
    fun addGesture(view: HomeGesture, height: Int)
    fun removeGesture(view: HomeGesture)

    /** Lapisan kunci sedang tampil: menu daya harus tetap bisa muncul di atasnya. */
    fun guard(on: Boolean) {}

    fun close() {}
}

enum class StandKind { NONE, ACCESS, KUASA }

/** Aksesibilitas hanya dipakai kalau pengguna menyalakannya sendiri; Kuasa cukup untuk semuanya, mulai Android 13. */
fun standFor(access: Boolean, kuasa: Boolean, sdk: Int): StandKind = when {
    access -> StandKind.ACCESS
    kuasa && sdk >= 33 -> StandKind.KUASA
    else -> StandKind.NONE
}
