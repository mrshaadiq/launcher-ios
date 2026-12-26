package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.service.notification.StatusBarNotification
import android.text.InputType
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.dynamicanimation.animation.DynamicAnimation

/**
 * Satu notifikasi dibuka penuh di atas latar buram: isinya lengkap, tombol dari app-nya, balas langsung, tunda, hapus.
 * Dipanggil dengan menahan kartu di pusat notifikasi atau menarik banner ke bawah.
 */
@SuppressLint("ViewConstructor")
class NotificationDetail(
    context: Context,
    val sbn: StatusBarNotification,
    backdrop: Drawable,
    glass: GlassSource?,
    /** Notifikasinya dibuka, jadi panel di bawahnya ikut ditutup. */
    private val onOpen: () -> Unit,
    private val onClosed: () -> Unit
) : FrameLayout(context) {

    private val back = View(context).apply { background = backdrop }
    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val menu = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val bar = LinearLayout(context)
    private val field = EditText(context)
    private var replying: Notification.Action? = null
    private var leaving = false

    init {
        addView(back, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            defaultFocusHighlightEnabled = false
        }
        column.gravity = Gravity.CENTER_VERTICAL
        column.setPadding(context.dp(12), context.statusBarHeight() + context.dp(12), context.dp(12), context.dp(24))
        val card = NotificationHead(context, lines = 14).apply {
            setPadding(context.dp(14), context.dp(14), context.dp(16), context.dp(14))
            background = if (glass != null) GlassDrawable(this, context.dp(26).toFloat(), 0.2f) { glass } else panelCard(context, 26, 60)
            val now = System.currentTimeMillis()
            bind(sbn, full = true, when_ = if (sbn.isOngoing) "" else notificationAge(now, sbn.postTime) {
                notificationClock(now, it, DateFormat.is24HourFormat(context))
            })
            setOnClickListener {
                if (openNotification(context, sbn)) onOpen() else toast("Notifikasi tidak bisa dibuka")
                close()
            }
        }
        column.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        menu.background = GradientDrawable().apply {
            setColor(Color.argb(200, 44, 44, 48))
            cornerRadius = context.dp(22).toFloat()
        }
        menu.clipToOutline = true
        column.addView(menu, LinearLayout.LayoutParams(context.dp(264), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(10) })
        column.setOnClickListener { close() }
        scroll.addView(column)
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(replyBar(), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        actions()

        // Papan ketik mendorong kartunya ke atas dan kolom balasannya menempel di atasnya.
        setOnApplyWindowInsetsListener { _, insets ->
            val ime = insets.getInsets(WindowInsets.Type.ime()).bottom
            setPadding(0, 0, 0, ime)
            insets
        }
        alpha = 0f
        column.scaleX = 0.92f
        column.scaleY = 0.92f
        animate().alpha(1f).setDuration(140)
        column.springTo(DynamicAnimation.SCALE_X, 1f, 380f, 0.8f)
        column.springTo(DynamicAnimation.SCALE_Y, 1f, 380f, 0.8f)
    }

    private fun actions() {
        menu.removeAllViews()
        for (action in sbn.notification.actions.orEmpty()) {
            if (action.title.isNullOrBlank()) continue
            row(action.title.toString(), callColor(sbn, action) ?: Color.WHITE) {
                if (action.replyInput != null) reply(action) else {
                    if (action.actionIntent?.fire(context) != true) toast("Pilihan ini tidak bisa dijalankan")
                    close()
                }
            }
        }
        if (sbn.isClearable) {
            row("Tunda") { snoozes() }
            row("Hapus", Color.rgb(255, 105, 97)) {
                NotifService.dismiss(sbn.key)
                close()
            }
        }
        menu.visibility = if (menu.childCount == 0) GONE else VISIBLE
    }

    private fun snoozes() {
        menu.removeAllViews()
        for ((name, minutes) in listOf("15 Menit" to 15L, "1 Jam" to 60L, "3 Jam" to 180L)) row("$name Lagi") {
            if (NotifService.snooze(sbn.key, minutes * 60_000)) toast("Muncul lagi dalam ${name.lowercase()}") else toast("Tidak bisa ditunda")
            close()
        }
    }

    private fun row(name: String, color: Int = Color.WHITE, onClick: () -> Unit) {
        if (menu.childCount > 0) menu.addView(View(context).apply { setBackgroundColor(Color.argb(40, 255, 255, 255)) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
        menu.addView(TextView(context).apply {
            text = name
            textSize = 17f
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            setPadding(context.dp(18), 0, context.dp(18), 0)
            pressable(0.97f)
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(50)))
    }

    private fun replyBar(): View {
        bar.visibility = GONE
        bar.gravity = Gravity.BOTTOM
        bar.setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(12))
        field.apply {
            textSize = 17f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.argb(130, 255, 255, 255))
            maxLines = 5
            minHeight = context.dp(42)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(context.dp(16), context.dp(9), context.dp(16), context.dp(9))
            background = GradientDrawable().apply {
                setColor(Color.argb(200, 44, 44, 48))
                setStroke(context.dp(1), Color.argb(60, 255, 255, 255))
                cornerRadius = context.dp(21).toFloat()
            }
        }
        bar.addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = context.dp(8) })
        bar.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_send)
            contentDescription = "Kirim"
            setPadding(context.dp(9), context.dp(9), context.dp(9), context.dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(10, 132, 255))
            }
            pressable()
            setOnClickListener { send() }
        }, LinearLayout.LayoutParams(context.dp(42), context.dp(42)))
        return bar
    }

    private fun reply(action: Notification.Action) {
        replying = action
        menu.visibility = GONE
        field.hint = action.replyInput?.label ?: action.title
        bar.visibility = VISIBLE
        field.requestFocus()
        context.getSystemService(InputMethodManager::class.java).showSoftInput(field, 0)
    }

    private fun send() {
        val text = field.text.toString().trim()
        val action = replying ?: return
        if (text.isEmpty()) return
        // Gagal: tulisannya jangan sampai hilang.
        if (!sendReply(context, action, text)) return toast("Balasan tidak terkirim")
        close()
    }

    fun close() {
        if (leaving) return
        leaving = true
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
        animate().alpha(0f).setDuration(160).withEndAction(onClosed)
    }

    private var edgeY = -1f

    /** Usap dari tepi bawah menutup, seperti di mana pun; gestur bawaan sedang mati dan garis Beranda tertutup jendela ini. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) edgeY = if (e.y > height - context.dp(26)) e.y else -1f
        if (edgeY >= 0) {
            if (edgeY - e.y > context.dp(40)) close()
            return true
        }
        return super.dispatchTouchEvent(e)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) close()
        return true
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
