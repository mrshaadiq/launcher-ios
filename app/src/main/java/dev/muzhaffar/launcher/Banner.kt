package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import kotlin.math.abs

/**
 * high: app-nya meminta tampil mencolok. quiet: ditahan Jangan Ganggu. update dan once: hanya memperbarui isi, dan
 * app-nya minta tidak mengganggu lagi. muted: diwakili anggota lain di grupnya.
 */
fun bannerWorthy(high: Boolean, quiet: Boolean, update: Boolean, once: Boolean, muted: Boolean): Boolean =
    high && !quiet && !muted && !(update && once)

/** Dalam satu grup hanya ringkasannya, atau hanya isinya, yang boleh bersuara. */
fun groupMuted(grouped: Boolean, summary: Boolean, behavior: Int): Boolean = grouped && when (behavior) {
    Notification.GROUP_ALERT_SUMMARY -> !summary
    Notification.GROUP_ALERT_CHILDREN -> summary
    else -> false
}

/** Telepon masuk dan alarm: banner-nya tidak boleh hilang sendiri. */
val StatusBarNotification.insistent: Boolean
    get() = notification.fullScreenIntent != null || isOngoing && notification.category == Notification.CATEGORY_CALL

/** Mengirim atas nama Beranda yang sedang tampil; app pengirimnya di latar dan tidak boleh membuka layar sendiri. */
fun PendingIntent.fire(context: Context, fill: Intent? = null): Boolean = runCatching {
    val options = if (Build.VERSION.SDK_INT < 34) null else ActivityOptions.makeBasic()
        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
    send(context, 0, fill, null, null, null, options)
}.isSuccess

/** Membuka notifikasi. Yang minta hilang setelah diketuk ikut dihapus; biasanya itu tugas panel bawaan. */
fun openNotification(context: Context, sbn: StatusBarNotification): Boolean {
    val target = sbn.notification.contentIntent ?: sbn.notification.fullScreenIntent ?: return false
    if (!target.fire(context)) return false
    if (sbn.notification.flags and Notification.FLAG_AUTO_CANCEL != 0) NotifService.dismiss(sbn.key)
    return true
}

/** Kolom balasan bebas di tombol ini, kalau ada. */
val Notification.Action.replyInput: RemoteInput? get() = remoteInputs?.firstOrNull { it.allowFreeFormInput }

fun sendReply(context: Context, action: Notification.Action, text: String): Boolean {
    val input = action.replyInput ?: return false
    val fill = Intent()
    RemoteInput.addResultsToIntent(action.remoteInputs, fill, Bundle().apply { putCharSequence(input.resultKey, text) })
    RemoteInput.setResultsSource(fill, RemoteInput.SOURCE_FREE_FORM_INPUT)
    return action.actionIntent?.fire(context, fill) == true
}

fun notificationTitle(context: Context, sbn: StatusBarNotification): String =
    sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() } ?: appLabel(context, sbn.packageName)

/** Teks lengkap kalau app-nya menyertakan versi panjang. */
fun notificationText(sbn: StatusBarNotification, full: Boolean = false): String = sbn.notification.extras.run {
    (if (full) getCharSequence(Notification.EXTRA_BIG_TEXT) else null) ?: getCharSequence(Notification.EXTRA_TEXT)
}?.toString().orEmpty()

fun appLabel(context: Context, pkg: String): String = runCatching {
    context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() }
}.getOrDefault(pkg)

/** Warna tombol telepon: hijau menjawab, merah menolak atau menutup. Null untuk tombol biasa. */
fun callColor(sbn: StatusBarNotification, action: Notification.Action): Int? {
    fun same(key: String) = action.actionIntent != null && action.actionIntent == runCatching {
        @Suppress("DEPRECATION") sbn.notification.extras.getParcelable<PendingIntent>(key)
    }.getOrNull()
    return when {
        same("android.answerIntent") -> Color.rgb(48, 209, 88)
        same("android.declineIntent") || same("android.hangUpIntent") -> Color.rgb(255, 69, 58)
        else -> null
    }
}

/** Baris ikon, judul, dan isi, dipakai banner dan kartu rinci. */
@SuppressLint("ViewConstructor")
class NotificationHead(context: Context, private val lines: Int) : LinearLayout(context) {
    private val icon = ImageView(context)
    private val title = label(16f).apply {
        typeface = Tokens.semibold(context)
        maxLines = 1
    }
    private val age = label(13f).apply { setTextColor(Color.argb(170, 255, 255, 255)) }
    private val body = label(15f).apply { maxLines = lines }

    init {
        gravity = Gravity.CENTER_VERTICAL
        val size = context.dp(38)
        addView(icon, LayoutParams(size, size).apply { marginEnd = context.dp(12) })
        val top = LinearLayout(context)
        top.addView(title, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(age)
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(top)
            addView(body)
        }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    fun bind(sbn: StatusBarNotification, full: Boolean, when_: String) {
        icon.setImageBitmap(AppIcons.get("notif:${sbn.packageName}", context.dp(38)) {
            runCatching { context.packageManager.getApplicationIcon(sbn.packageName) }.getOrNull()
        })
        title.text = notificationTitle(context, sbn)
        body.text = notificationText(sbn, full)
        body.visibility = if (body.text.isEmpty()) GONE else VISIBLE
        age.text = when_
    }

    private fun label(size: Float) = TextView(context).apply {
        textSize = size
        setTextColor(Color.WHITE)
        ellipsize = TextUtils.TruncateAt.END
    }
}

/**
 * Banner di atas app: ketuk membuka, usap ke atas menyingkirkan, tarik ke bawah atau tahan menampilkan pilihannya.
 * Telepon masuk membawa tombolnya sendiri dan menunggu dijawab.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class BannerView(
    context: Context,
    sbn: StatusBarNotification,
    glass: GlassSource?,
    private val onDetail: (StatusBarNotification) -> Unit,
    /** Dipanggil setelah banner selesai keluar layar. */
    private val onGone: () -> Unit
) : FrameLayout(context) {

    var sbn = sbn
        private set
    private val card = LinearLayout(context)
    private val head = NotificationHead(context, lines = 2)
    private val buttons = LinearLayout(context)
    private var leaving = false
    private val expire = Runnable { leave() }

    init {
        setPadding(context.dp(8), context.statusBarHeight(), context.dp(8), context.dp(16))
        clipToPadding = false
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(context.dp(12), context.dp(12), context.dp(16), context.dp(12))
        card.background = if (glass != null) GlassDrawable(card, context.dp(24).toFloat(), 0.12f) { glass }
            else GradientDrawable().apply {
                setColor(Color.argb(242, 44, 44, 48))
                cornerRadius = context.dp(24).toFloat()
            }
        card.addView(head)
        card.addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(40)).apply { topMargin = context.dp(12) })
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        card.setOnTouchListener { _, e -> touch(e) }
        bind(sbn)
        card.alpha = 0f
        card.translationY = -context.dp(140).toFloat()
        card.post {
            if (leaving) return@post
            card.animate().alpha(1f).setDuration(120)
            slideTo(0f)
        }
    }

    fun bind(now: StatusBarNotification) {
        sbn = now
        head.bind(now, full = false, when_ = if (now.insistent) "" else "sekarang")
        buttons.removeAllViews()
        if (now.insistent) now.notification.actions?.take(3)?.forEach { buttons.addView(button(it)) }
        buttons.visibility = if (buttons.childCount == 0) GONE else VISIBLE
        countdown()
    }

    private fun button(action: Notification.Action) = TextView(context).apply {
        // Tanpa warna bawaan judulnya; di atas tombol hijau dan merah tidak terbaca.
        text = action.title?.toString()
        textSize = 15f
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        typeface = Tokens.semibold(context)
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(callColor(sbn, action) ?: Color.argb(60, 255, 255, 255))
            cornerRadius = context.dp(20).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
            marginStart = context.dp(4)
            marginEnd = context.dp(4)
        }
        pressable(0.95f)
        setOnClickListener {
            if (action.replyInput != null) detail() else {
                action.actionIntent?.fire(context)
                leave()
            }
        }
    }

    private fun countdown() {
        removeCallbacks(expire)
        if (!sbn.insistent) postDelayed(expire, SHOWN)
    }

    private fun slideTo(y: Float) = card.springTo(DynamicAnimation.TRANSLATION_Y, y, 320f, 0.82f)

    fun leave() {
        if (leaving) return
        leaving = true
        removeCallbacks(expire)
        card.animate().translationY(-height.toFloat()).alpha(0f).setDuration(220).withEndAction(onGone)
    }

    private fun detail() {
        if (leaving) return
        leaving = true
        removeCallbacks(expire)
        removeCallbacks(longPress)
        onDetail(sbn)
        card.animate().alpha(0f).setDuration(150).withEndAction(onGone)
    }

    private var downY = 0f
    private var downX = 0f
    private var moved = false
    private var tracker: VelocityTracker? = null
    private val longPress = Runnable { if (!moved) detail() }
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    private fun touch(e: MotionEvent): Boolean {
        if (leaving) return true
        val dy = e.rawY - downY
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                moved = false
                tracker = VelocityTracker.obtain()
                removeCallbacks(expire)
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (!moved && maxOf(abs(dy), abs(e.rawX - downX)) > slop) {
                    moved = true
                    removeCallbacks(longPress)
                }
                if (moved) card.translationY = if (dy < 0) dy else dy * 0.45f
                if (dy > context.dp(56)) detail()
            }
        }
        // Kartunya ikut bergerak, jadi kecepatan dihitung dari posisi di layar.
        tracker?.apply {
            val at = MotionEvent.obtain(e).apply { setLocation(e.rawX, e.rawY) }
            addMovement(at)
            at.recycle()
        }
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            removeCallbacks(longPress)
            val vy = tracker?.run { computeCurrentVelocity(1000); yVelocity } ?: 0f
            tracker?.recycle()
            tracker = null
            when {
                leaving -> {}
                e.actionMasked == MotionEvent.ACTION_UP && !moved -> {
                    openNotification(context, sbn)
                    leave()
                }
                dy < -context.dp(24) || vy < -600 -> leave()
                else -> {
                    slideTo(0f)
                    countdown()
                }
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(expire)
        removeCallbacks(longPress)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val SHOWN = 5000L
    }
}
