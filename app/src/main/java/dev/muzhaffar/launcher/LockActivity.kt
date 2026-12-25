package dev.muzhaffar.launcher

import android.app.Activity
import android.app.KeyguardManager
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.MotionEvent
import android.view.VelocityTracker
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.DynamicAnimation

/**
 * Lapisan tampilan di layar kunci: jam besar, notifikasi, senter, kamera. Bukan pengaman:
 * geser ke atas memanggil kunci asli Android (PIN/sidik jari).
 */
class LockActivity : Activity() {

    private lateinit var face: LockFace
    private var downY = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null

    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        // Kalau HP punya PIN/pola, isi notifikasi tidak ditampilkan di layar kunci.
        face = LockFace(this, showTime = false, showText = !keyguard.isDeviceSecure, camera = LockFace.CAMERA_LOCKED) { unlock() }
        face.background = LockFace.backdrop(this)
        setContentView(FrameLayout(this).apply {
            // Wallpaper yang sama dengan Beranda, jadi yang terangkat terlihat menyambung.
            background = BitmapDrawable(resources, Wallpaper.sharp(this@LockActivity))
            addView(face)
        })
        hideStatusBar()
    }

    override fun onStart() {
        super.onStart()
        face.start()
    }

    override fun onStop() {
        face.stop()
        super.onStop()
    }

    /** Layar kunci ikut naik bersama jari, lalu terlempar ke atas atau jatuh kembali. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        val height = resources.displayMetrics.heightPixels
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = e.rawY
                dragging = false
                tracker = VelocityTracker.obtain()
            }
            MotionEvent.ACTION_MOVE -> {
                // Dari bagian bawah saja, supaya daftar notifikasi tetap bisa digulung.
                if (!dragging && downY > height * 0.7f && downY - e.rawY > dp(16)) {
                    dragging = true
                    val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                }
                if (dragging) face.translationY = (e.rawY - downY).coerceAtMost(0f)
            }
        }
        tracker?.addMovement(e)
        if (!dragging) return super.dispatchTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            val velocity = tracker?.run { computeCurrentVelocity(1000); yVelocity } ?: 0f
            tracker?.recycle()
            tracker = null
            val up = velocity < -800 || (velocity < 400 && face.translationY < -height * 0.25f)
            if (up && !keyguard.isDeviceSecure) {
                face.springTo(DynamicAnimation.TRANSLATION_Y, -height.toFloat(), 260f, 1f)
                face.postDelayed({ unlock() }, 140)
            } else {
                face.springTo(DynamicAnimation.TRANSLATION_Y, 0f, 300f, 0.85f)
                if (up) unlock()
            }
        }
        return true
    }

    private fun unlock() {
        if (!keyguard.isKeyguardLocked) {
            leave()
            return
        }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = leave()
            override fun onDismissCancelled() = settleBack()
            override fun onDismissError() = settleBack()
        })
    }

    private fun settleBack() = face.springTo(DynamicAnimation.TRANSLATION_Y, 0f, 300f, 0.85f)

    private fun leave() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.hold, R.anim.fade_out)
    }

    @Deprecated("Back tidak menutup layar kunci")
    override fun onBackPressed() {}
}
