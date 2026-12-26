package dev.muzhaffar.launcher

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.dynamicanimation.animation.DynamicAnimation
import kotlin.math.abs

/** Kartu translusen dengan tepi terang, untuk latar yang tidak punya sumber kaca. */
fun panelCard(context: Context, radiusDp: Int, alpha: Int = 46): GradientDrawable = GradientDrawable().apply {
    setColor(Color.argb(alpha, 255, 255, 255))
    cornerRadius = context.dp(radiusDp).toFloat()
    setStroke(context.dp(1), Color.argb(50, 255, 255, 255))
}

/** Yang sedang berjalan (unduhan, panggilan) di atas dan tidak bertukar tempat; sisanya terbaru dulu. */
fun <T> notificationOrder(items: List<T>, ongoing: (T) -> Boolean, time: (T) -> Long): List<T> {
    val (running, rest) = items.partition(ongoing)
    return running + rest.sortedByDescending(time)
}

/** Pemutar musik sudah punya kartu di pusat kontrol. */
fun listed(own: Boolean, media: Boolean): Boolean = !own && !media

/** 0 sampai 1, atau null kalau tidak ada kemajuan yang bisa digambar. */
fun progressOf(value: Int, max: Int, indeterminate: Boolean): Float? =
    if (indeterminate || max <= 0) null else (value / max.toFloat()).coerceIn(0f, 1f)

/** Waktu notifikasi seperti iOS: "sekarang", "5 mnt lalu", "3 jam lalu", lalu jam atau tanggal (clock). */
fun notificationAge(now: Long, posted: Long, clock: (Long) -> String): String {
    val minutes = (now - posted) / 60_000
    return when {
        minutes < 1 -> "sekarang"
        minutes < 60 -> "$minutes mnt lalu"
        minutes < 4 * 60 -> "${minutes / 60} jam lalu"
        else -> clock(posted)
    }
}

/** Jam untuk hari ini, "Kemarin" plus jam, atau tanggal. Selalu format Indonesia, tidak ikut bahasa sistem. */
fun notificationClock(now: Long, posted: Long, is24: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
    val at = Instant.ofEpochMilli(posted).atZone(zone)
    val days = ChronoUnit.DAYS.between(at.toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
    val time = at.format(DateTimeFormatter.ofPattern(if (is24) "HH.mm" else "h.mm"))
    return when {
        days <= 0 -> time
        days == 1L -> "Kemarin $time"
        else -> at.format(DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("id-ID")))
    }
}

/**
 * Notifikasi bertumpuk per aplikasi. Ketuk tumpukan untuk membentangkan, ketuk kartu untuk membuka,
 * geser ke kiri untuk menghapus.
 */
@SuppressLint("ViewConstructor")
class NotificationStack(
    context: Context,
    /** Latar wallpaper tempat kaca mengambil gambarnya. */
    private val anchor: View,
    private val showText: Boolean,
    private val onOpen: () -> Unit
) : LinearLayout(context) {

    private val expanded = HashSet<String>()
    private val seen = HashSet<String>()
    private var confirmClear = false

    /** Kartu yang sedang tampil, untuk memperbarui isinya tanpa membongkar daftar. */
    private val cards = HashMap<String, Card>()
    private var shape: List<Any> = emptyList()

    init {
        orientation = VERTICAL
        gravity = Gravity.BOTTOM
        clipChildren = false
    }

    fun refresh() {
        // Terbaru di atas, baik di dalam tumpukan maupun antar-app.
        val (running, rest) = notificationOrder(NotifService.active.values.toList(), { it.isOngoing }, { it.postTime })
            .partition { it.isOngoing }
        val groups = rest.groupBy { it.packageName }.mapValues { (_, items) -> withoutSummary(items) }
        val ongoing = running.groupBy { it.packageName }.values.flatMap { withoutSummary(it) }
        expanded.retainAll(groups.filterValues { it.size > 1 }.keys)
        // Unduhan melapor beberapa kali per detik. Selama susunannya sama, cukup isinya yang diganti.
        val now = listOf(confirmClear, ongoing.map { it.key }, groups.map { (pkg, items) -> items.map { it.key } + (pkg in expanded) })
        if (now == shape && childCount > 0) {
            for ((key, card) in cards) NotifService.active[key]?.let { card.bind(it) }
            return
        }
        shape = now
        cards.clear()
        removeAllViews()
        if (groups.isEmpty() && ongoing.isEmpty()) {
            confirmClear = false
            addView(text("Tidak Ada Notifikasi", 15f, Color.argb(170, 255, 255, 255)).apply {
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, context.dp(24))
            }, below(0))
            return
        }
        addView(title(clearable = rest.any { it.isClearable }), below(4))
        var order = 0
        for (item in ongoing) add(card(item.packageName, item), item.key, order++)
        for ((pkg, items) in groups) {
            if (items.size > 1 && pkg in expanded) {
                addView(groupHeader(pkg), below(2))
                for (item in items) add(card(pkg, item), item.key, order++)
            } else {
                add(if (items.size > 1) stack(pkg, items) else card(pkg, items[0]), items[0].key, order++)
            }
        }
        seen.clear()
        seen += NotifService.active.keys
    }

    /** Ringkasan grup bikinan sistem biasanya kosong; cukup tampil kalau tidak ada isinya. */
    private fun withoutSummary(items: List<StatusBarNotification>) =
        items.filterNot { it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 }.ifEmpty { items.take(1) }

    /** Kartu baru masuk dengan membesar dan naik, beruntun dari atas. Kartu lama diam saja. */
    private fun add(view: View, key: String, order: Int) {
        addView(view, below(8))
        if (key in seen) return
        view.alpha = 0f
        view.scaleX = 0.9f
        view.scaleY = 0.9f
        view.translationY = context.dp(40).toFloat()
        view.postDelayed({
            view.animate().alpha(1f).setDuration(180)
            view.springTo(DynamicAnimation.SCALE_X, 1f, 320f, 0.8f)
            view.springTo(DynamicAnimation.SCALE_Y, 1f, 320f, 0.8f)
            view.springTo(DynamicAnimation.TRANSLATION_Y, 0f, 320f, 0.8f)
        }, order.coerceAtMost(8) * 35L)
    }

    private fun title(clearable: Boolean) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(10), 0, context.dp(4), 0)
        addView(text("Pusat Notifikasi", 20f).apply { typeface = Tokens.semibold(context) },
            LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (!clearable) return@apply
        // Seperti iOS: ketukan pertama berubah jadi "Hapus", ketukan kedua membersihkan semuanya.
        addView(pill(if (confirmClear) "Hapus" else null, "Hapus semua notifikasi") {
            if (!confirmClear) {
                confirmClear = true
                refresh()
            } else {
                confirmClear = false
                NotifService.dismissAll(NotifService.active.values.filter { it.isClearable }.map { it.key })
            }
        })
    }

    private fun groupHeader(pkg: String) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(10), context.dp(6), context.dp(4), 0)
        addView(text(appName(pkg), 17f).apply { typeface = Tokens.semibold(context) },
            LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(pill("Ringkas", "Ringkas notifikasi") {
            expanded -= pkg
            refresh()
        })
        addView(pill(null, "Hapus notifikasi ${appName(pkg)}") {
            NotifService.dismissApp(pkg)
        }, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(30)).apply { marginStart = context.dp(8) })
    }

    /** Tombol kaca kecil: teks, atau tanda silang kalau teksnya kosong. */
    private fun pill(label: String?, description: String, onClick: () -> Unit): View {
        val view: View = if (label != null) {
            text(label, 14f).apply {
                gravity = Gravity.CENTER
                setPadding(context.dp(14), 0, context.dp(14), 0)
            }
        } else {
            ImageView(context).apply {
                setImageResource(R.drawable.ic_cc_close)
                setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
            }
        }
        view.contentDescription = description
        view.background = GlassDrawable(view, context.dp(15).toFloat(), 0.2f, anchor = anchor)
        view.layoutParams = LayoutParams(
            if (label == null) context.dp(30) else ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(30)
        )
        view.setOnClickListener { onClick() }
        view.pressable(1.12f)
        return view
    }

    /** Kartu teratas dengan satu atau dua tepi kartu mengintip di bawahnya. */
    private fun stack(pkg: String, items: List<StatusBarNotification>): View {
        val frame = FrameLayout(context).apply { clipChildren = false }
        val layers = (items.size - 1).coerceAtMost(2)
        for (i in layers downTo 1) {
            val edge = View(context)
            edge.background = GlassDrawable(edge, context.dp(RADIUS).toFloat(), 0.10f, anchor = anchor)
            edge.alpha = if (i == 1) 0.85f else 0.55f
            frame.addView(edge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(48), Gravity.BOTTOM).apply {
                marginStart = context.dp(12 * i)
                marginEnd = context.dp(12 * i)
                bottomMargin = context.dp(8 * (layers - i))
            })
        }
        val more = "${items.size - 1} notifikasi lagi"
        frame.addView(card(pkg, items[0], more) {
            expanded += pkg
            seen -= items.drop(1).map { it.key }.toSet()
            refresh()
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(8 * layers)
        })
        return frame
    }

    private fun card(pkg: String, sbn: StatusBarNotification, more: String? = null, onTap: (() -> Unit)? = null): View =
        Card(pkg, sbn, more, onTap).also { cards[sbn.key] = it }.view

    private inner class Card(private val pkg: String, private var sbn: StatusBarNotification, private val more: String?, onTap: (() -> Unit)?) {
        private val head = text("", 15f).apply {
            typeface = Tokens.semibold(context)
            maxLines = 1
        }
        private val age = text("", 13f, FAINT)
        private val timer = Chronometer(context).apply {
            textSize = 13f
            setTextColor(FAINT)
        }
        private val detail = text("", 15f).apply { maxLines = 4 }
        private val bar = ProgressLine(context)

        val view: View = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(12), context.dp(12), context.dp(16), context.dp(12))
            background = GlassDrawable(this, context.dp(RADIUS).toFloat(), 0.2f, anchor = anchor)
        }.also { build(it) }

        init {
            bind(sbn)
            view.setOnClickListener { onTap?.invoke() ?: open() }
            swipe(view, { sbn.isClearable }) {
                // Menggeser tumpukan menghapus semua isinya, seperti di iOS.
                if (more == null) NotifService.dismiss(sbn.key) else NotifService.dismissApp(pkg)
            }
        }

        private fun build(card: LinearLayout) {
            val size = context.dp(38)
            card.addView(ImageView(context).apply {
                setImageBitmap(AppIcons.get("notif:$pkg", size) {
                    runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull()
                })
            }, LayoutParams(size, size).apply { marginEnd = context.dp(12) })
            val texts = LinearLayout(context).apply { orientation = VERTICAL }
            val top = LinearLayout(context)
            top.addView(head, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(age)
            top.addView(timer)
            texts.addView(top)
            texts.addView(detail)
            texts.addView(bar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(4)).apply {
                topMargin = context.dp(8)
                bottomMargin = context.dp(4)
            })
            if (more != null) texts.addView(text(more, 13f, FAINT))
            card.addView(texts, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        fun bind(now: StatusBarNotification) {
            sbn = now
            val extras = now.notification.extras
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            head.setIfNew(if (showText && title.isNotEmpty()) title else appName(pkg))
            detail.setIfNew(if (showText) body else "Notifikasi")
            detail.visibility = if (detail.text.isEmpty()) GONE else VISIBLE

            // Panggilan menghitung lamanya sendiri. Unduhan tidak perlu keterangan "sekarang".
            val counting = now.isOngoing && extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
            timer.visibility = if (counting) VISIBLE else GONE
            if (counting) {
                timer.base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - now.notification.`when`)
                timer.start()
            } else timer.stop()
            age.visibility = if (now.isOngoing) GONE else VISIBLE
            if (!now.isOngoing) age.setIfNew(notificationAge(System.currentTimeMillis(), now.postTime) {
                notificationClock(System.currentTimeMillis(), it, DateFormat.is24HourFormat(context))
            })

            val progress = progressOf(extras.getInt(Notification.EXTRA_PROGRESS), extras.getInt(Notification.EXTRA_PROGRESS_MAX),
                extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
            bar.visibility = if (progress == null) GONE else VISIBLE
            if (progress != null) bar.value = progress
        }

        private fun open() {
            try {
                sbn.notification.contentIntent?.send()
                onOpen()
            } catch (e: Exception) {
                Toast.makeText(context, "Notifikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun TextView.setIfNew(value: String) {
        if (text.toString() != value) text = value
    }

    private fun appName(pkg: String) = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun text(value: String, size: Float, color: Int = Color.WHITE) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun below(margin: Int) = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { bottomMargin = context.dp(margin) }

    private companion object {
        const val RADIUS = 24
        val FAINT = Color.argb(170, 255, 255, 255)
    }
}

/** Bilah kemajuan tipis dengan ujung bulat. */
private class ProgressLine(context: Context) : View(context) {
    var value = 0f
        set(v) {
            field = v
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val r = height / 2f
        paint.color = Color.argb(70, 255, 255, 255)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, paint)
        paint.color = Color.WHITE
        canvas.drawRoundRect(0f, 0f, maxOf(height.toFloat(), width * value), height.toFloat(), r, r, paint)
    }
}

/** Geser ke kiri menghapus. Ke kanan, atau kalau tidak boleh dihapus, terasa berat dan selalu kembali. */
@SuppressLint("ClickableViewAccessibility")
private fun swipe(view: View, allowed: () -> Boolean, onDismiss: () -> Unit) {
    var startX = 0f
    var startY = 0f
    var moving = false
    var tracker: VelocityTracker? = null
    val slop = ViewConfiguration.get(view.context).scaledTouchSlop
    view.setOnTouchListener { v, e ->
        // Kartunya ikut bergerak, jadi kecepatan dihitung dari posisi di layar.
        val onScreen = MotionEvent.obtain(e).apply { setLocation(e.rawX, e.rawY) }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) tracker = VelocityTracker.obtain()
        tracker?.addMovement(onScreen)
        onScreen.recycle()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.rawX
                startY = e.rawY
                moving = false
                v.springTo(DynamicAnimation.SCALE_X, 0.97f, 500f, 1f)
                v.springTo(DynamicAnimation.SCALE_Y, 0.97f, 500f, 1f)
                false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - startX
                if (!moving && abs(dx) > slop && abs(dx) > abs(e.rawY - startY)) {
                    moving = true
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    v.isPressed = false
                    v.cancelLongPress()
                }
                if (moving) v.translationX = if (dx < 0 && allowed()) dx else dx * 0.15f
                moving
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                v.springTo(DynamicAnimation.SCALE_X, 1f, 500f, 0.8f)
                v.springTo(DynamicAnimation.SCALE_Y, 1f, 500f, 0.8f)
                val velocity = tracker?.run { computeCurrentVelocity(1000); xVelocity } ?: 0f
                tracker?.recycle()
                tracker = null
                if (moving) {
                    val gone = allowed() && (v.translationX < -v.width * 0.4f || (velocity < -1500 && v.translationX < 0))
                    if (e.actionMasked == MotionEvent.ACTION_UP && gone) {
                        v.animate().translationX(-v.width * 1.15f).setDuration(180).withEndAction {
                            // Kartu di bawahnya naik menutup celah sebelum daftar digambar ulang.
                            collapse(v.parent as? FrameLayout ?: v, onDismiss)
                        }
                    } else {
                        v.springTo(DynamicAnimation.TRANSLATION_X, 0f, 400f, 0.8f)
                    }
                }
                moving
            }
            else -> false
        }
    }
    view.isClickable = true
}

private fun collapse(view: View, onEnd: () -> Unit) {
    val from = view.height
    android.animation.ValueAnimator.ofInt(from, 0).apply {
        duration = 200
        interpolator = android.view.animation.PathInterpolator(0.32f, 0.72f, 0f, 1f)
        addUpdateListener { view.layoutParams = view.layoutParams.apply { height = it.animatedValue as Int } }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) = onEnd()
        })
        start()
    }
}
