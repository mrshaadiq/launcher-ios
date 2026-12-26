package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Process
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Titik tengah kartu relatif ke tengah layar, dalam lebar layar. d = 0 kartu di depan, negatif = lebih lama.
 * Kartu lama menumpuk rapat di kiri, kartu yang dilewati meluncur keluar di kanan.
 */
fun switcherOffset(d: Float): Float =
    if (d <= 0f) FRONT - (0.5f + FRONT) * (1f - exp(d * 1.05f)) else FRONT + d * 0.78f

private const val FRONT = 0.05f

/**
 * Pemindah aplikasi bergaya iOS: kartu bertumpuk, geser menyamping untuk memilih, lempar ke atas untuk membuang,
 * ketuk untuk membuka, ketuk area kosong untuk ke Beranda.
 */
@SuppressLint("ViewConstructor")
class AppSwitcher(
    context: Context,
    apps: List<RecentApp>,
    /** Kartu pertama adalah aplikasi yang tadi ditarik jari: melebur masuk di tempat yang sama. */
    private val following: Boolean,
    /** Potret buram Beranda kalau dipanggil dari Beranda; kartu menyusul setelah jari jelas ditahan. */
    home: Bitmap?,
    /** Letak kartu yang sedang dipegang jari, kalau gesturnya milik Beranda sendiri. */
    private var from: RectF? = null,
    /** Jari sudah jelas ditahan: susunannya langsung tampil. */
    private val sure: Boolean = false,
    private val onHome: () -> Unit,
    /** Dipanggil saat sudah aman menghapus jendela ini. */
    private val onClosed: () -> Unit
) : FrameLayout(context) {

    private inner class Card(val app: RecentApp) {
        val holder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val icon = ImageView(context)
        val label = TextView(context)
        val image = ImageView(context)
        /** Geseran posisi sementara saat kartu lain dibuang. */
        var shift = 0f
    }

    /** App yang masih tampil di belakang jendela ini, kalau dibuka dari sebuah app. */
    val front get() = if (following) cards.firstOrNull()?.app else null

    private val screenW = resources.displayMetrics.widthPixels
    private val screenH = context.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds.height()
    private val cardW = (screenW * SCALE).toInt()
    private val cardH = (screenH * SCALE).toInt()
    private val header = context.dp(42)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    private val back = View(context)
    private val cards = apps.map { Card(it) }.toMutableList()
    private val empty = TextView(context)

    /** Indeks kartu yang sedang di depan, boleh pecahan selama digeser. */
    private var scroll = 0f
    /** 0 = belum masuk, 1 = susunan lengkap. */
    private var enter = 0f
    private var leaving = false
    private val wait get() = if (sure) 0L else HOLD

    private val scroller = spring(300f, 1f) { scroll = it; place() }
    private val entering = spring(230f, 0.88f) { enter = it; place() }

    init {
        clipChildren = false
        back.background = LayerDrawable(arrayOf(BitmapDrawable(resources, Wallpaper.blurred(context)), ColorDrawable(Color.argb(70, 0, 0, 0))))
        addView(back, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        // Yang paling lama digambar dulu, jadi yang terbaru ada di atas.
        for (card in cards.asReversed()) addView(build(card), LayoutParams(cardW, cardH + header, Gravity.CENTER).apply {
            bottomMargin = header / 2
        })
        empty.apply {
            text = "Tidak Ada App Terbaru"
            textSize = 20f
            typeface = Tokens.semibold(context)
            setTextColor(Color.argb(200, 255, 255, 255))
            gravity = Gravity.CENTER
            visibility = if (cards.isEmpty()) VISIBLE else GONE
        }
        addView(empty, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (home != null) {
            // Dari Beranda yang tajam ke latar pemindah tanpa lompatan warna.
            val cover = View(context).apply { background = BitmapDrawable(resources, home) }
            addView(cover, 1, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            cover.animate().alpha(0f).setStartDelay(wait).setDuration(260).withEndAction { removeView(cover) }
            empty.alpha = 0f
            empty.animate().alpha(1f).setStartDelay(wait).setDuration(200)
        }
        place()
        if (from == null) {
            alpha = 0f
            animate().alpha(1f).setDuration(130)
        }
        if (following) entering.animateToFinalPosition(1f)
        else postDelayed({ if (!leaving) entering.animateToFinalPosition(1f) }, wait)
    }

    private fun build(card: Card): View {
        val head = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(10), 0, 0, context.dp(8))
        }
        val size = context.dp(28)
        card.icon.setImageBitmap(homeIcon(context, card.app.component, size))
        head.addView(card.icon, LinearLayout.LayoutParams(size, size).apply { marginEnd = context.dp(9) })
        card.label.apply {
            text = card.app.label
            textSize = 16f
            maxLines = 1
            typeface = Tokens.semibold(context)
            setTextColor(Color.WHITE)
        }
        head.addView(card.label)
        card.holder.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, header))

        val radius = context.dp(32).toFloat()
        val frame = FrameLayout(context).apply {
            background = ColorDrawable(Color.rgb(28, 28, 30))
            clipToOutline = true
            elevation = context.dp(12).toFloat()
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        val shot = card.app.snapshot
        if (shot != null) {
            card.image.setImageBitmap(shot)
            card.image.scaleType = ImageView.ScaleType.FIT_XY
            frame.addView(card.image, LayoutParams(cardW, cardW * shot.height / shot.width))
        } else {
            // Aplikasi yang melarang potret layar: cukup ikonnya di tengah.
            val big = context.dp(76)
            card.image.setImageBitmap(homeIcon(context, card.app.component, big))
            frame.addView(card.image, LayoutParams(big, big, Gravity.CENTER))
        }
        card.holder.clipChildren = false
        card.holder.clipToPadding = false
        card.holder.addView(frame, LinearLayout.LayoutParams(cardW, cardH))
        return card.holder
    }

    private fun spring(stiffness: Float, damping: Float, onStep: (Float) -> Unit) = SpringAnimation(FloatValueHolder(0f)).apply {
        minimumVisibleChange = 0.001f
        spring = SpringForce().setStiffness(stiffness).setDampingRatio(damping)
        addUpdateListener { _, value, _ -> onStep(value) }
    }

    private fun place() {
        val t = enter
        if (!leaving) back.alpha = 1f
        cards.forEachIndexed { i, card ->
            val d = scroll - i + card.shift
            val x = switcherOffset(d) * screenW
            // Kartu depan masuk dari ukuran hampir penuh; yang lain menyusul dari kiri.
            val lead = i == 0 && following
            val grip = if (lead) from else null
            val startX = grip?.let { it.centerX() - screenW / 2f } ?: if (lead) 0f else -screenW * 0.9f
            val depth = 1f + 0.035f * d.coerceIn(-3f, 0f)
            val s = depth * if (lead) mix(grip?.let { it.width() / cardW } ?: 0.92f, 1f, t) else 1f
            card.holder.apply {
                pivotX = cardW / 2f
                pivotY = header + cardH / 2f
                translationX = mix(startX, x, t)
                // Gambar kartunya tepat di tengah layar, jadi selisihnya cukup dari titik tengah.
                if (grip != null) translationY = mix(grip.centerY() - screenH / 2f, 0f, t)
                scaleX = s
                scaleY = s
                visibility = if (d < -4.5f || d > 1.6f) INVISIBLE else VISIBLE
            }
            card.label.alpha = (1f - part(-d, 0.1f, 0.6f)) * t.coerceIn(0f, 1f)
            card.icon.alpha = (1f - part(-d, 1.1f, 1.8f)) * t.coerceIn(0f, 1f)
        }
    }

    // ---- Sentuhan ----

    private var downX = 0f
    private var downY = 0f
    private var startScroll = 0f
    private var held: Card? = null
    /** Sentuhan mulai dari tepi bawah: usap ke atas berarti ke Beranda. */
    private var edge = false
    private var mode = 0 // 0 belum jelas, 1 menyamping, 2 melempar kartu
    private var tracker: VelocityTracker? = null

    private fun cardAt(x: Float, y: Float): Card? = cards.firstOrNull {
        val h = it.holder
        h.visibility == VISIBLE && x >= h.left + h.translationX && x <= h.right + h.translationX && y >= h.top && y <= h.bottom
    }

    override fun onInterceptTouchEvent(e: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (leaving) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracker = VelocityTracker.obtain()
                downX = e.x
                downY = e.y
                startScroll = scroll
                mode = 0
                held = cardAt(e.x, e.y)
                scroller.cancel()
                edge = e.y > height - context.dp(26)
                if (from != null) {
                    from = null
                    cards.firstOrNull()?.holder?.translationY = 0f
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - downX
                val dy = e.y - downY
                if (mode == 0 && maxOf(abs(dx), abs(dy)) > slop) mode = if (held != null && abs(dy) > abs(dx)) 2 else 1
                if (mode == 1) {
                    val raw = startScroll + dx / (screenW * 0.72f)
                    val max = (cards.size - 1).coerceAtLeast(0).toFloat()
                    scroll = when {
                        raw < 0 -> raw * 0.3f
                        raw > max -> max + (raw - max) * 0.3f
                        else -> raw
                    }
                    place()
                }
                if (mode == 2) held?.holder?.translationY = if (dy < 0) dy else dy * 0.12f
            }
        }
        tracker?.addMovement(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            tracker?.computeCurrentVelocity(1000)
            val vx = tracker?.xVelocity ?: 0f
            val vy = tracker?.yVelocity ?: 0f
            tracker?.recycle()
            tracker = null
            val card = held
            when {
                edge && e.actionMasked == MotionEvent.ACTION_UP && (vy < -400 || e.y < downY - context.dp(60)) -> close()
                mode == 1 || e.actionMasked == MotionEvent.ACTION_CANCEL -> {
                    card?.holder?.springTo(DynamicAnimation.TRANSLATION_Y, 0f, 400f, 0.8f)
                    val target = (scroll + vx / screenW * 0.35f).roundToInt().coerceIn(0, (cards.size - 1).coerceAtLeast(0))
                    scroller.setStartValue(scroll)
                    scroller.setStartVelocity((vx / screenW).coerceIn(-8f, 8f))
                    scroller.animateToFinalPosition(target.toFloat())
                }
                mode == 2 && card != null ->
                    if (vy < -900 || card.holder.translationY < -cardH * 0.4f) discard(card)
                    else card.holder.springTo(DynamicAnimation.TRANSLATION_Y, 0f, 400f, 0.8f)
                card != null -> open(card)
                else -> close()
            }
        }
        return true
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) close()
        return true
    }

    /** Kartu terlempar ke atas, sisanya merapat. App-nya ikut ditutup kalau Kuasa tersambung; tanpa itu Android melarangnya. */
    private fun discard(card: Card) {
        val index = cards.indexOf(card)
        if (index < 0) return
        RecentApps.remove(context, card.app)
        quit(card.app)
        card.holder.animate().translationY(-screenH.toFloat()).setDuration(260)
            .setInterpolator(android.view.animation.PathInterpolator(0.32f, 0.72f, 0f, 1f))
            .withEndAction { removeView(card.holder) }
        cards.removeAt(index)
        if (cards.isEmpty()) {
            postDelayed({ close() }, 220)
            return
        }
        val last = cards.size - 1
        // Kartu yang lebih lama bergeser maju satu tempat; kalau yang dibuang paling tua, susunannya mundur.
        if (scroll > last) {
            scroller.setStartValue(scroll)
            scroller.animateToFinalPosition(last.toFloat())
        } else {
            val moving = cards.drop(index)
            moving.forEach { it.shift = -1f }
            val close = spring(320f, 0.9f) { v ->
                moving.forEach { it.shift = v }
                place()
            }
            close.setStartValue(-1f)
            close.animateToFinalPosition(0f)
        }
        place()
    }

    private fun quit(app: RecentApp) {
        if (app.component.packageName != context.packageName) {
            Kuasa.closeApp(app.component.packageName)
            return
        }
        // Catatan dan Pengaturan satu proses dengan Beranda: cukup jendelanya yang ditutup.
        context.getSystemService(ActivityManager::class.java).appTasks
            .filter { it.taskInfo.baseIntent.component?.className == app.component.className }
            .forEach { it.finishAndRemoveTask() }
    }

    /** Kartu membesar memenuhi layar, lalu aplikasinya muncul persis di atasnya. */
    private fun open(card: Card) {
        leaving = true
        scroller.cancel()
        entering.cancel()
        val h = card.holder
        val fromX = h.translationX
        val fromScale = h.scaleX
        // Titik tengah gambar kartu ke titik tengah layar.
        val toY = screenH / 2f - (h.top + header + cardH / 2f)
        var launched = false
        val grow = spring(300f, 1f) { t ->
            val s = mix(fromScale, 1f / SCALE, t)
            h.scaleX = s
            h.scaleY = s
            h.translationX = fromX * (1f - t)
            h.translationY = toY * t
            card.label.alpha = 1f - part(t, 0f, 0.3f)
            card.icon.alpha = card.label.alpha
            for (other in cards) if (other !== card) other.holder.alpha = 1f - part(t, 0f, 0.5f)
            if (t > 0.85f && !launched) {
                launched = true
                launch(card.app)
            }
        }
        h.bringToFront()
        grow.animateToFinalPosition(1f)
    }

    private fun launch(app: RecentApp) {
        val ok = runCatching {
            context.getSystemService(LauncherApps::class.java).startMainActivity(
                app.component, Process.myUserHandle(), null, ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
            )
        }.isSuccess
        if (!ok) RecentApps.remove(context, app)
        fade(if (ok) 380 else 0)
    }

    private fun fade(delay: Long) {
        animate().alpha(0f).setStartDelay(delay).setDuration(160).withEndAction(onClosed)
    }

    /** Jarinya ternyata pulang: kartu menyusut dan menyerahkan sisanya ke animasi Beranda. */
    fun land() {
        if (leaving) return
        if (enter > 0.97f) return close(home = false)
        leaving = true
        entering.cancel()
        cards.firstOrNull()?.holder?.animate()?.scaleX(0.86f)?.scaleY(0.86f)?.setDuration(170)
        for (card in cards.drop(1)) card.holder.visibility = INVISIBLE
        animate().alpha(0f).setDuration(170).withEndAction(onClosed)
    }

    /** Geseran dibatalkan atau pindah ke app sebelah: app-nya sudah tampil di bawah jendela ini. */
    fun reveal(app: RecentApp?) {
        if (leaving) return
        leaving = true
        entering.cancel()
        val front = cards.firstOrNull()
        if (following && front != null && front.app === app) {
            front.holder.animate().scaleX(1f / SCALE).scaleY(1f / SCALE).translationX(0f).setDuration(180)
            for (card in cards.drop(1)) card.holder.animate().alpha(0f).setDuration(100)
            animate().alpha(0f).setStartDelay(150).setDuration(90).withEndAction(onClosed)
        } else animate().alpha(0f).setDuration(160).withEndAction(onClosed)
    }

    /** Ke Beranda: kartu meluncur ke kiri sambil latarnya memudar. */
    fun close(home: Boolean = true) {
        if (leaving) return
        leaving = true
        entering.cancel()
        if (home) onHome()
        for (card in cards) {
            card.holder.animate().translationX(card.holder.translationX - screenW * 0.35f).alpha(0f).setDuration(220)
        }
        empty.animate().alpha(0f).setDuration(150)
        animate().alpha(0f).setStartDelay(220).setDuration(220).withEndAction(onClosed)
    }

    private companion object {
        const val SCALE = 0.64f
        /** Usap cepat di Beranda selesai sebelum ini, jadi kartunya tidak sempat muncul. */
        const val HOLD = 450L
    }
}
