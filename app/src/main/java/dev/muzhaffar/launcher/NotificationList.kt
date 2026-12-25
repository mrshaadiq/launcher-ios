package dev.muzhaffar.launcher

import android.app.Notification
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.text.format.DateUtils
import android.view.Gravity
import android.widget.ImageView
import android.service.notification.StatusBarNotification
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

/** Kartu translusen dengan tepi terang, dipakai di atas latar buram (panel dan kunci layar). */
fun panelCard(context: Context, radiusDp: Int, alpha: Int = 46): GradientDrawable = GradientDrawable().apply {
    setColor(Color.argb(alpha, 255, 255, 255))
    cornerRadius = context.dp(radiusDp).toFloat()
    setStroke(context.dp(1), Color.argb(50, 255, 255, 255))
}

/** Daftar notifikasi dikelompokkan per aplikasi. Ketuk membuka, geser ke samping menghapus. */
fun fillNotifications(list: LinearLayout, onOpen: () -> Unit, showText: Boolean = true) {
    val ctx = list.context
    list.removeAllViews()
    val groups = NotifService.active.values.toList().asReversed().groupBy { it.packageName }
    if (groups.isEmpty()) {
        list.addView(TextView(ctx).apply {
            text = "Tidak ada notifikasi"
            setTextColor(Color.LTGRAY)
            setPadding(ctx.dp(4), ctx.dp(8), 0, ctx.dp(8))
        })
        return
    }
    for ((pkg, items) in groups) {
        for (sbn in items) {
            list.addView(
                notificationCard(ctx, pkg, sbn, onOpen, showText),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = ctx.dp(8)
                }
            )
        }
    }
}

private fun notificationCard(ctx: Context, pkg: String, sbn: StatusBarNotification, onOpen: () -> Unit, showText: Boolean): View {
    val extras = sbn.notification.extras
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    val pm = ctx.packageManager
    val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

    fun line(value: String, size: Float, color: Int = Color.WHITE) = TextView(ctx).apply {
        text = value
        textSize = size
        setTextColor(color)
        ellipsize = TextUtils.TruncateAt.END
    }

    val card = LinearLayout(ctx).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(14), ctx.dp(14), ctx.dp(14), ctx.dp(14))
        background = panelCard(ctx, 24, Tokens.GLASS_MEDIUM)
    }
    val size = ctx.dp(38)
    card.addView(ImageView(ctx).apply {
        setImageBitmap(AppIcons.get("notif:$pkg", size) { runCatching { pm.getApplicationIcon(pkg) }.getOrNull() })
    }, LinearLayout.LayoutParams(size, size).apply { marginEnd = ctx.dp(12) })

    val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    val head = LinearLayout(ctx)
    head.addView(line(if (showText && title.isNotEmpty()) title else app, 15f).apply {
        typeface = Tokens.semibold(ctx)
        maxLines = 1
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    head.addView(line(DateUtils.formatDateTime(ctx, sbn.postTime, DateUtils.FORMAT_SHOW_TIME), 13f, Color.LTGRAY))
    texts.addView(head)
    val detail = if (showText) body else "Notifikasi"
    if (detail.isNotEmpty()) texts.addView(line(detail, 15f).apply { maxLines = 3 })
    card.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

    card.setOnClickListener {
        try {
            sbn.notification.contentIntent?.send()
            onOpen()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Notifikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
        }
    }
    swipeToDismiss(card) { NotifService.dismiss(sbn.key) }
    return card
}

private fun swipeToDismiss(view: View, onDismiss: () -> Unit) {
    var startX = 0f
    var moving = false
    val slop = ViewConfiguration.get(view.context).scaledTouchSlop
    view.setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.rawX
                moving = false
                false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - startX
                if (!moving && abs(dx) > slop) {
                    moving = true
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    v.isPressed = false
                }
                if (moving) {
                    v.translationX = dx
                    v.alpha = 1f - (abs(dx) / v.width).coerceAtMost(0.8f)
                }
                moving
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasMoving = moving
                if (moving) {
                    if (e.actionMasked == MotionEvent.ACTION_UP && abs(v.translationX) > v.width / 3) {
                        val to = if (v.translationX > 0) v.width.toFloat() else -v.width.toFloat()
                        v.animate().translationX(to).alpha(0f).setDuration(150).withEndAction(onDismiss)
                    } else {
                        v.animate().translationX(0f).alpha(1f).setDuration(150)
                    }
                }
                wasMoving
            }
            else -> false
        }
    }
    view.isClickable = true
}
