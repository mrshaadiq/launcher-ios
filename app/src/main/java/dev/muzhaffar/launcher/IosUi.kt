package dev.muzhaffar.launcher

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/** Bagian bersama layar bergaya iOS: Pengaturan dan Catatan. */

/** Warna kartu kelompok di latar hitam. */
val CARD_DARK = Color.rgb(28, 28, 30)

/** Pasang isi layar di bawah status bar sendiri, di latar hitam. */
fun Activity.setIosContent(body: View) {
    val status = StatusBar(this)
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.BLACK)
        addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
        addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setOnApplyWindowInsetsListener { v, insets ->
            val top = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            status.layoutParams = status.layoutParams.apply { height = top }
            val bottom = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.ime()).bottom
            v.setPadding(0, 0, 0, bottom)
            insets
        }
    }
    setContentView(root)
    hideStatusBar()
}

fun Context.largeTitle(value: String) = TextView(this).apply {
    text = value
    setTextColor(Color.WHITE)
    textSize = 34f
    typeface = android.graphics.Typeface.create(resources.getFont(R.font.inter), 700, false)
    setPadding(dp(4), dp(12), 0, dp(12))
}

/** Kartu kelompok dengan garis pemisah antarbaris, seperti daftar iOS. */
fun Context.groupCard(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = cardShape(dp(26))
    clipToOutline = true
    showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
    dividerDrawable = android.graphics.drawable.InsetDrawable(
        GradientDrawable().apply {
            setColor(Color.rgb(56, 56, 58))
            setSize(0, 1)
        }, dp(16), 0, dp(16), 0
    )
}

/** Saklar hijau iOS: jalur lonjong, tombol putih lonjong. */
fun Switch.iosStyle(off: Int = Color.rgb(57, 57, 61)): Switch = apply {
    fun track(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = context.dp(14).toFloat()
        setSize(context.dp(64), context.dp(28))
    }
    trackTintList = null
    thumbTintList = null
    trackDrawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_checked), track(Tokens.GREEN))
        addState(intArrayOf(), track(off))
    }
    // Tombol 39x24 di dalam jalur 64x28: jarak 2 di sekelilingnya.
    // LayerDrawable, bukan InsetDrawable: Switch melebarkan tombol sebesar padding InsetDrawable.
    thumbDrawable = LayerDrawable(arrayOf(GradientDrawable().apply {
        setColor(Color.WHITE)
        cornerRadius = context.dp(12).toFloat()
        setSize(context.dp(39), context.dp(24))
    })).apply { setLayerInset(0, context.dp(2), context.dp(2), context.dp(2), context.dp(2)) }
    switchMinWidth = context.dp(64)
    showText = false
    background = null
}

/** Lingkaran centang untuk checklist, seperti di Catatan iOS. */
fun Context.circleCheck(): Drawable {
    fun circle(fill: Int, stroke: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        setStroke(dp(2), stroke)
        setSize(dp(24), dp(24))
    }
    return StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_checked), circle(NOTES_ACCENT, NOTES_ACCENT))
        addState(intArrayOf(), circle(Color.TRANSPARENT, Color.GRAY))
    }
}

fun tint(color: Int): ColorStateList = ColorStateList.valueOf(color)
