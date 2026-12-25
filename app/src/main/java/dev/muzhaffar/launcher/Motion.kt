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
    val anim = SpringAnimation(this, property, target)
    anim.spring.stiffness = stiffness
    anim.spring.dampingRatio = damping
    anim.start()
}

/** Mengecil saat ditekan, membal saat dilepas. Tidak menelan sentuhan. */
fun View.pressable() {
    setOnTouchListener { v, e ->
        val scale = when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> 0.9f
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
