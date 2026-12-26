package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Outline
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs

/** Isi panel yang bisa dibuka tutup oleh PanelFrame. */
interface PanelContent {
    val root: View
    fun start()
    fun stop()

    /** 0 = tertutup, 1 = terbuka penuh, lebih dari 1 = ditarik melewati batas. */
    fun step(t: Float) {}

    /** True kalau isi sedang memakai sentuhan sendiri, jadi panel tidak boleh ikut digeser. */
    val busy: Boolean get() = false
}

/**
 * Bingkai panel yang mengikuti jari. Pusat kontrol muncul di tempat (modulnya mekar),
 * pusat notifikasi (sheet) turun sebagai lembar dari atas layar.
 */
@SuppressLint("ViewConstructor")
class PanelFrame(
    context: Context,
    val content: PanelContent,
    backdrop: Drawable,
    private val sheet: Boolean,
    /** Potret app di bawah panel. Menutupi gestur pulang sistem selama panel ditutup dari tepi bawah. */
    private val under: Bitmap?,
    /** Sistem merebut geseran dari tepi bawah dan akan membawa app di bawahnya pulang. */
    private val onStolen: () -> Unit,
    private val onClosed: () -> Unit
) : FrameLayout(context) {

    private val back = View(context).apply { background = backdrop }
    private val holder = FrameLayout(context)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val range: Float
        get() = if (sheet) (if (height > 0) height else resources.displayMetrics.heightPixels).toFloat()
        else context.dp(280).toFloat()

    private var progress = 0f
    var closing = false
        private set
    private val spring = SpringAnimation(FloatValueHolder(0f)).apply {
        minimumVisibleChange = 0.001f
        spring = SpringForce(1f)
        addUpdateListener { _, value, _ -> step(value) }
        addEndListener { _, canceled, value, _ ->
            if (canceled) return@addEndListener
            if (closing && value < 0.5f) onClosed() else GlassDrawable.invalidateTree(this@PanelFrame)
        }
    }

    init {
        val match = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        holder.addView(back, match)
        holder.addView(content.root, LayoutParams(match))
        addView(holder, LayoutParams(match))
        holder.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                outline.setRoundRect(0, 0, view.width, view.height, context.dp(44).toFloat())
        }
        step(0f)
    }

    private fun step(t: Float) {
        progress = t
        if (sheet) {
            holder.translationY = (t.coerceAtMost(1f) - 1f) * range
            holder.clipToOutline = t < 0.995f
        } else {
            back.alpha = t.coerceIn(0f, 1f)
        }
        content.step(t)
    }

    /** Jari menarik sejauh dy piksel dari keadaan tertutup. */
    fun pull(dy: Float) {
        if (closing) return
        spring.cancel()
        moveTo(dy / range)
    }

    private fun moveTo(t: Float) {
        // Lewat dari batas terasa berat, seperti karet.
        step(if (t <= 1f) t.coerceAtLeast(0f) else 1f + (1f - 1f / ((t - 1f) * 0.55f + 1f)) * 0.5f)
    }

    /** Jari dilepas: lanjut terbuka atau tertutup, meneruskan kecepatan jari (piksel per detik). */
    fun settle(open: Boolean, velocity: Float = 0f) {
        closing = !open
        spring.cancel()
        spring.setStartValue(progress)
        spring.setStartVelocity((velocity / range).coerceIn(-12f, 12f))
        spring.spring.stiffness = if (open) 260f else 380f
        spring.spring.dampingRatio = if (open && !sheet) 0.78f else 1f
        spring.animateToFinalPosition(if (open) 1f else 0f)
    }

    fun releasePull(velocity: Float) =
        settle(if (abs(velocity) > 400) velocity > 0 else progress > 0.35f, velocity)

    fun close() {
        if (!closing) settle(false)
    }

    /** Selama panel tampil, geseran dari tepi bawah menutup panel, bukan memulangkan aplikasi di bawahnya. */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        windowInsetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) close()
        return true
    }

    // ---- Geser ke atas untuk menutup, ketuk area kosong ----

    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (closing) return true
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            tracker?.recycle()
            tracker = VelocityTracker.obtain()
            downX = e.x
            downY = e.y
            dragging = false
        }
        tracker?.addMovement(e)
        return super.dispatchTouchEvent(e)
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_MOVE || content.busy) return false
        val dy = e.y - downY
        if (abs(dy) < slop * 1.5f || abs(dy) < abs(e.x - downX)) return false
        // Lembar notifikasi punya daftar yang bisa digulung, jadi hanya ditutup dari tepi bawah.
        if (sheet && (dy > 0 || downY < height * 0.78f)) return false
        dragging = true
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && !content.busy && !(sheet && downY < height * 0.78f)) {
                    dragging = abs(e.y - downY) > slop * 1.5f
                }
                if (dragging) {
                    spring.cancel()
                    moveTo(1f + (e.y - downY) / range)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val v = tracker?.run { computeCurrentVelocity(1000); yVelocity } ?: 0f
                val stolen = e.actionMasked == MotionEvent.ACTION_CANCEL && downY > height * 0.9f
                when {
                    // Sistem merebut geseran dari tepi bawah; maksudnya tetap menutup.
                    stolen -> {
                        if (under != null) background = BitmapDrawable(resources, under)
                        onStolen()
                        close()
                    }
                    dragging -> settle(open = if (abs(v) > 400) v > 0 else progress > 0.7f, velocity = v)
                    e.actionMasked == MotionEvent.ACTION_UP && !sheet && !content.busy -> close()
                }
                dragging = false
            }
        }
        return true
    }
}
