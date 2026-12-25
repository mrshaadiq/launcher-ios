package dev.muzhaffar.launcher

import android.app.Notification
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
        val name = runCatching {
            ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        list.addView(TextView(ctx).apply {
            text = name
            setTextColor(Color.LTGRAY)
            textSize = 12f
            setPadding(ctx.dp(8), ctx.dp(8), 0, ctx.dp(4))
        })
        for (sbn in items) {
            list.addView(
                notificationCard(ctx, sbn, onOpen, showText),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = ctx.dp(6)
                }
            )
        }
    }
}

private fun notificationCard(ctx: Context, sbn: StatusBarNotification, onOpen: () -> Unit, showText: Boolean): View {
    val extras = sbn.notification.extras
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    val card = TextView(ctx).apply {
        text = when {
            !showText -> "Notifikasi"
            body.isEmpty() -> title
            else -> "$title\n$body"
        }
        setTextColor(Color.WHITE)
        maxLines = 4
        setPadding(ctx.dp(16), ctx.dp(12), ctx.dp(16), ctx.dp(12))
        background = panelCard(ctx, 24, Tokens.GLASS_MEDIUM)
    }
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
