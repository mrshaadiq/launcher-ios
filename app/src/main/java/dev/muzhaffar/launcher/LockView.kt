package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import android.view.VelocityTracker
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.DynamicAnimation

/**
 * Layar kunci lengkap dengan geserannya: ikut naik bersama jari, lalu terlempar ke atas atau jatuh kembali.
 * Dipakai lapisan di atas kunci asli (Panel) dan LockActivity.
 */
@SuppressLint("ViewConstructor")
class LockView(
    context: Context,
    showText: Boolean,
    /** Terlempar habis ke atas sebelum onUnlock. False: jatuh kembali, onUnlock dipanggil seketika. */
    private val throwAway: Boolean,
    private val onUnlock: () -> Unit
) : FrameLayout(context) {

    private val face = LockFace(context, showTime = false, showText = showText, camera = LockFace.CAMERA_LOCKED) { onUnlock() }
    private var downY = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null

    init {
        face.background = LockFace.backdrop(context)
        // Wallpaper yang sama dengan Beranda, jadi yang terangkat terlihat menyambung.
        background = BitmapDrawable(resources, Wallpaper.sharp(context))
        addView(face)
    }

    fun start() = face.start()
    fun stop() = face.stop()
    fun settleBack() = face.springTo(DynamicAnimation.TRANSLATION_Y, 0f, 300f, 0.85f)

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = e.rawY
                dragging = false
                tracker?.recycle()
                tracker = VelocityTracker.obtain()
            }
            // Lemparan sangat cepat bisa sampai tanpa satu pun MOVE, jadi UP ikut dihitung.
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                // Dari bagian bawah saja, supaya daftar notifikasi tetap bisa digulung.
                if (!dragging && downY > height * 0.7f && downY - e.rawY > context.dp(16)) {
                    dragging = true
                    val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                }
                if (dragging) face.translationY = (e.rawY - downY).coerceAtMost(0f)
            }
        }
        tracker?.addMovement(e)
        if (!dragging) {
            super.dispatchTouchEvent(e)
            return true
        }
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            val velocity = tracker?.run { computeCurrentVelocity(1000); yVelocity } ?: 0f
            tracker?.recycle()
            tracker = null
            val up = velocity < -800 || (velocity < 400 && face.translationY < -height * 0.25f)
            if (up && throwAway) {
                face.springTo(DynamicAnimation.TRANSLATION_Y, -height.toFloat(), 260f, 1f)
                postDelayed(onUnlock, 140)
            } else {
                settleBack()
                if (up) onUnlock()
            }
        }
        return true
    }
}

/**
 * Jendela yang baru muncul saat terkunci adalah layar penting (telepon, alarm, menu daya, kamera), jadi lapisan
 * kunci harus memberi jalan. Yang tidak dihitung: kunci asli dan AOD yang melapor tiap layar menyala, jendela
 * sensor sidik jari XOS (hanya gambar), dan bilah sampingnya.
 */
fun coversLock(pkg: String?, screen: String?, own: String): Boolean = when (pkg) {
    null, own, "com.transsion.smartpanel", "com.transsion.aod" -> false
    // Dialog sistem memakai nama kelasnya sendiri; kunci asli hanya kerangka biasa.
    "com.android.systemui" -> screen?.startsWith("android.widget.") == false
    else -> screen != "android.widget.ImageView"
}

/** Kabar layar mati masih berlaku. Yang terlambat hanya dipakai kalau HP-nya terkunci dan belum sempat ditangani. */
fun screenWentOff(awake: Boolean, locked: Boolean, keyguard: Boolean) = !awake || !locked && keyguard
