package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs

/** Yang dibutuhkan gestur bawah dari layanan yang memasangnya. */
interface GestureHost {
    /** App yang sedang tampil. Null berarti Beranda. */
    val front: RecentApp?
    /** App sebelum yang sedang tampil. */
    val previous: RecentApp?

    fun screenshot(done: (Bitmap?) -> Unit)
    /** Jendela penuh yang tidak bisa disentuh, di atas segalanya. */
    fun cover(view: View)
    fun uncover(view: View)

    fun goHome()
    fun start(app: RecentApp)
    /** Pemindah app muncul selagi jari masih menempel. from: letak kartu yang sedang dipegang. */
    fun openSwitcher(from: RectF?)
    /** Jari lepas dari pemindah yang baru muncul. */
    fun leaveSwitcher(end: GestureEnd)
}

/**
 * Garis di tepi bawah layar, pengganti gestur bawaan yang dimatikan lewat Kuasa: usap ke atas pulang, tahan membuka
 * pemindah app, geser ke kanan ke app sebelumnya.
 */
@SuppressLint("ViewConstructor")
class HomeGesture(context: Context, private val host: GestureHost) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Di Beranda garisnya tidak digambar, sama seperti iOS. */
    var shown = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** Warna garis mengikuti latar app; null = ikut tema HP. */
    var dark: Boolean? = null
        set(value) {
            field = value
            invalidate()
        }

    /** Diberi tahu saat jari menempel (true) dan lepas (false). */
    var onFinger: ((Boolean) -> Unit)? = null

    private val night get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    override fun onDraw(canvas: Canvas) {
        if (shown) drawPill(canvas, paint, dark ?: !night)
    }

    // ---- Sentuhan ----

    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var anchorX = 0f
    private var anchorY = 0f
    private var up = 0f
    private var side = 0f
    private var app: RecentApp? = null
    private var started = false
    private var held = false
    private var ended: GestureEnd? = null

    /** Nomor gestur, supaya potret layar yang datang terlambat tidak dipakai gestur berikutnya. */
    private var turn = 0
    private var ready = false
    private var shot: Bitmap? = null
    private var frame: GestureFrame? = null

    /** Kartu sedang menunggu Beranda tampil untuk menyusut ke ikonnya. */
    var landing = false
        private set

    private val pause = Runnable { hold() }
    private val giveUp = Runnable { arrive(null) }
    private val expire = Runnable { finish() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                onFinger?.invoke(true)
                finish()
                tracker = VelocityTracker.obtain()
                downX = e.rawX
                downY = e.rawY
                anchorX = downX
                anchorY = downY
                up = 0f
                side = 0f
                started = false
                held = false
                ended = null
                shot = null
                app = host.front
                ready = app == null
                val mine = ++turn
                if (app != null) {
                    host.screenshot { if (mine == turn) arrive(it) }
                    postDelayed(giveUp, SHOT_WAIT)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                up = downY - e.rawY
                side = e.rawX - downX
                if (!started && maxOf(up, abs(side)) > context.dp(10)) started = true
                if (started) begin()
                frame?.track(up, side)
                if (maxOf(abs(e.rawX - anchorX), abs(e.rawY - anchorY)) > context.dp(5)) {
                    anchorX = e.rawX
                    anchorY = e.rawY
                    removeCallbacks(pause)
                    if (!held && up > context.dp(60) && up > abs(side)) postDelayed(pause, PAUSE)
                }
            }
        }
        // Koordinat layar, bukan koordinat garis yang tingginya hanya beberapa dp.
        tracker?.addMovement(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            removeCallbacks(pause)
            val density = resources.displayMetrics.density
            val end = tracker?.run {
                computeCurrentVelocity(1000)
                gestureEnd(up / density, side / density, -yVelocity / density, xVelocity / density, held)
            } ?: GestureEnd.STAY
            tracker?.recycle()
            tracker = null
            release(if (e.actionMasked == MotionEvent.ACTION_CANCEL) GestureEnd.STAY else end)
            onFinger?.invoke(false)
        }
        return true
    }

    private fun release(end: GestureEnd) {
        when {
            held -> host.leaveSwitcher(end)
            !started -> {}
            app == null -> if (end == GestureEnd.HOME) host.goHome()
            frame == null -> ended = end
            else -> settle(end)
        }
    }

    private fun arrive(picture: Bitmap?) {
        removeCallbacks(giveUp)
        if (ready) return
        ready = true
        shot = picture ?: app?.snapshot
        if (started) begin()
    }

    /** Potret layarnya sudah ada dan jari sudah jelas menggeser: kartunya menggantikan app di layar. */
    private fun begin() {
        val front = app ?: return
        if (!ready || frame != null || held) return
        frame = GestureFrame(context, front, shot, host.previous).also {
            host.cover(it)
            it.track(up, side)
        }
        ended?.let { settle(it) }
        ended = null
    }

    private fun hold() {
        if (held || !started) return
        held = true
        performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
        host.openSwitcher(frame?.cardRect())
        // Pemindah menggambar kartunya di tempat yang sama dulu, baru yang ini pergi.
        postDelayed(expire, 60)
    }

    private fun settle(end: GestureEnd) {
        val card = frame ?: return
        val before = host.previous
        when {
            end == GestureEnd.HOME -> {
                landing = true
                postDelayed(expire, 1300)
                host.goHome()
            }
            end == GestureEnd.OLDER && before != null -> {
                postDelayed(expire, 1800)
                card.slide(back = false) { host.start(before) }
            }
            else -> card.slide(back = true) { finish() }
        }
    }

    /** App lain sudah tampil di balik kartu. */
    fun appShown(app: RecentApp) {
        if (frame == null || tracker != null || landing || app === this.app) return
        removeCallbacks(expire)
        postDelayed(expire, 220)
    }

    /**
     * Beranda sudah siap di bawah kartu: kartunya menyusut ke [target], letak ikonnya di layar. Tanpa ikon yang tampil,
     * kartunya mengecil sambil memudar.
     */
    fun land(target: RectF?, icon: Bitmap?, onStep: (Float) -> Unit, onEnd: () -> Unit) {
        val card = frame ?: return onEnd()
        removeCallbacks(expire)
        card.land(target, icon, onStep) {
            onEnd()
            if (frame === card) finish()
        }
    }

    /** Menutup apa pun yang masih tampil dari gestur ini. */
    fun finish() {
        removeCallbacks(expire)
        removeCallbacks(giveUp)
        landing = false
        val card = frame ?: return
        frame = null
        host.uncover(card)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(pause)
        finish()
        super.onDetachedFromWindow()
    }

    private companion object {
        /** Jari diam selama ini berarti ditahan. */
        const val PAUSE = 130L

        /** Potret layar yang lebih lama dari ini diganti potret terakhir. */
        const val SHOT_WAIT = 150L
    }
}

private fun View.drawPill(canvas: Canvas, paint: Paint, dark: Boolean) {
    paint.color = if (dark) Color.argb(230, 0, 0, 0) else Color.argb(235, 255, 255, 255)
    val w = context.dp(138).toFloat()
    val h = context.dp(5).toFloat()
    val bottom = height - context.dp(8).toFloat()
    canvas.drawRoundRect((width - w) / 2, bottom - h, (width + w) / 2, bottom, h / 2, h / 2, paint)
}

/** App yang sedang ditarik sebagai kartu, dengan app sebelumnya di kirinya. */
@SuppressLint("ViewConstructor")
class GestureFrame(context: Context, app: RecentApp, private val shot: Bitmap?, previous: RecentApp?) : FrameLayout(context) {

    private val screen = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    private val w = screen.width().toFloat()
    private val h = screen.height().toFloat()
    private val back = View(context)
    private var radius = 0f
    private val round = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
    }
    private val card = card(app, shot)
    private val older = previous?.let { card(it, it.snapshot) }

    private var scale = 1f
    private var x = 0f
    private var y = 0f

    init {
        back.background = LayerDrawable(arrayOf(BitmapDrawable(resources, Wallpaper.blurred(context)), ColorDrawable(Color.argb(70, 0, 0, 0))))
        addView(back, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        older?.let { addView(it, LayoutParams(screen.width(), screen.height())) }
        addView(card, LayoutParams(screen.width(), screen.height()))
        place()
    }

    private fun card(app: RecentApp, picture: Bitmap?) = FrameLayout(context).apply {
        background = ColorDrawable(Color.rgb(28, 28, 30))
        clipToOutline = true
        outlineProvider = round
        val image = ImageView(context)
        if (picture != null) {
            image.setImageBitmap(picture)
            image.scaleType = ImageView.ScaleType.FIT_XY
            addView(image, LayoutParams(screen.width(), screen.width() * picture.height / picture.width))
        } else {
            // App yang melarang potret layar: cukup ikonnya di tengah.
            val size = context.dp(96)
            image.setImageBitmap(homeIcon(context, app.component, size))
            addView(image, LayoutParams(size, size, Gravity.CENTER))
        }
    }

    /** Tepi bawah kartu menempel di jari, sedikit mengecil makin tinggi ditarik. */
    fun track(up: Float, side: Float) {
        val lift = up.coerceAtLeast(0f)
        scale = (1f - lift / h * 1.15f).coerceIn(0.3f, 1f)
        // Ke kiri tidak ada tujuannya, jadi terasa berat.
        x = if (side < 0 && lift < context.dp(40) || older == null && lift < context.dp(40)) side * 0.25f else side
        y = h / 2 - lift - scale * h / 2
        place()
    }

    private fun place() {
        val wanted = context.dp(44) * part(1f - scale + abs(x) / w, 0f, 0.05f)
        if (wanted != radius) {
            radius = wanted
            card.invalidateOutline()
            older?.invalidateOutline()
        }
        for (view in listOfNotNull(card, older)) {
            view.scaleX = scale
            view.scaleY = scale
            view.translationY = y
        }
        card.translationX = x
        older?.translationX = x - (w + context.dp(16)) * scale
    }

    fun cardRect(): RectF {
        val cx = w / 2 + x
        val cy = h / 2 + y
        return RectF(cx - w * scale / 2, cy - h * scale / 2, cx + w * scale / 2, cy + h * scale / 2)
    }

    /** Kembali ke app semula, atau meluncur sampai app sebelumnya memenuhi layar. */
    fun slide(back: Boolean, onEnd: () -> Unit) {
        val fromScale = scale
        val fromX = x
        val fromY = y
        val toX = if (back) 0f else w + context.dp(16)
        SpringAnimation(FloatValueHolder(0f)).apply {
            minimumVisibleChange = 0.002f
            spring = SpringForce(1f).setStiffness(420f).setDampingRatio(1f)
            addUpdateListener { _, t, _ ->
                scale = mix(fromScale, 1f, t)
                x = mix(fromX, toX, t)
                y = mix(fromY, 0f, t)
                place()
            }
            addEndListener { _, _, _, _ -> onEnd() }
            start()
        }
    }

    fun land(target: RectF?, icon: Bitmap?, onStep: (Float) -> Unit, onEnd: () -> Unit) {
        older?.visibility = GONE
        back.animate().alpha(0f).setDuration(240)
        if (target == null) {
            card.animate().scaleX(0.25f).scaleY(0.25f).alpha(0f).setDuration(260).withEndAction(onEnd)
            return
        }
        val overlay = LaunchOverlay(context, icon, shot, target, onStep).apply { start = cardRect() }
        addView(overlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        overlay.close(onEnd)
        card.visibility = GONE
    }
}
