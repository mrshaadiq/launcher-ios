package dev.muzhaffar.launcher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.MotionEvent
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/** Animasi pegas. Hanya posisi, ukuran, dan transparansi yang digerakkan. */
fun View.springTo(
    property: DynamicAnimation.ViewProperty,
    target: Float,
    stiffness: Float = SpringForce.STIFFNESS_MEDIUM,
    damping: Float = SpringForce.DAMPING_RATIO_LOW_BOUNCY
) {
    // Satu animasi per properti: dua pegas yang jalan bersamaan (ketukan cepat) bisa berhenti di ukuran salah.
    @Suppress("UNCHECKED_CAST")
    val running = getTag(R.id.springs) as? HashMap<DynamicAnimation.ViewProperty, SpringAnimation>
        ?: HashMap<DynamicAnimation.ViewProperty, SpringAnimation>().also { setTag(R.id.springs, it) }
    val anim = running.getOrPut(property) { SpringAnimation(this, property).apply { spring = SpringForce() } }
    anim.spring.stiffness = stiffness
    anim.spring.dampingRatio = damping
    anim.animateToFinalPosition(target)
}

/** Mengecil (atau membesar, untuk tombol kaca) saat ditekan, membal saat dilepas. Tidak menelan sentuhan. */
fun View.pressable(pressed: Float = 0.9f) {
    setOnTouchListener { v, e ->
        val scale = when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressed
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 1f
            else -> null
        }
        if (scale != null) {
            v.springTo(DynamicAnimation.SCALE_X, scale)
            v.springTo(DynamicAnimation.SCALE_Y, scale)
        }
        false
    }
}

/** Goyangan kecil mode atur ikon, dengan fase acak per ikon. */
fun View.jiggle() {
    ObjectAnimator.ofFloat(this, View.ROTATION, -2.2f, 2.2f).apply {
        duration = 130
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        startDelay = (Math.random() * 120).toLong()
        val view = this@jiggle
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) = cancel()
        })
        start()
    }
}
