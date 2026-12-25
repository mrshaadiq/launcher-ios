package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.SeekBar

/** Warna daftar kelompok iOS, terang dan gelap. */
class IosColors(context: Context) {
    val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val back = if (dark) Color.BLACK else Color.rgb(242, 242, 247)
    val card = if (dark) CARD_DARK else Color.WHITE
    val text = if (dark) Color.WHITE else Color.BLACK
    val second = if (dark) Color.rgb(152, 152, 159) else Color.rgb(133, 133, 139)
    val chevron = if (dark) Color.rgb(90, 90, 95) else Color.rgb(196, 196, 199)
    val line = if (dark) Color.rgb(56, 56, 58) else Color.rgb(224, 224, 228)
    val pressed = if (dark) Color.rgb(58, 58, 60) else Color.rgb(209, 209, 214)
    val fill = if (dark) Color.rgb(57, 57, 61) else Color.rgb(228, 228, 230)
}

/** Baris iOS tidak mengecil saat ditekan, melainkan menjadi abu-abu lalu memudar. */
fun rowPress(color: Int) = StateListDrawable().apply {
    setExitFadeDuration(260)
    addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(color))
    addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
}

/** Slider iOS: jalur tipis biru, tombol lonjong putih. */
fun SeekBar.iosStyle(colors: IosColors): SeekBar = apply {
    fun bar(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = context.dp(3).toFloat()
        setSize(0, context.dp(6))
    }
    val layers = LayerDrawable(arrayOf(bar(colors.fill), ClipDrawable(bar(Tokens.BLUE), Gravity.START, ClipDrawable.HORIZONTAL)))
    layers.setId(0, android.R.id.background)
    layers.setId(1, android.R.id.progress)
    for (i in 0..1) {
        layers.setLayerHeight(i, context.dp(6))
        layers.setLayerGravity(i, Gravity.CENTER_VERTICAL or Gravity.FILL_HORIZONTAL)
    }
    progressDrawable = layers
    thumb = GradientDrawable().apply {
        setColor(Color.WHITE)
        cornerRadius = context.dp(12).toFloat()
        setSize(context.dp(38), context.dp(24))
        setStroke(2, Color.argb(46, 0, 0, 0))
    }
    thumbOffset = context.dp(19)
    splitTrack = false
    background = null
    setPadding(context.dp(19), context.dp(8), context.dp(19), context.dp(8))
}

/** Ikon baris: kotak bersudut bulat berwarna dengan gambar putih. */
fun Context.settingIcon(icon: Int, color: Int, size: Int) = LayerDrawable(arrayOf(
    GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(lighten(color), color)).apply {
        cornerRadius = size * 0.26f
        setSize(size, size)
    },
    InsetDrawable(getDrawable(icon)!!.mutate().apply { setTint(Color.WHITE) }, (size * 0.18f).toInt())
))

private fun lighten(color: Int): Int {
    fun up(v: Int) = v + (255 - v) * 14 / 100
    return Color.rgb(up(Color.red(color)), up(Color.green(color)), up(Color.blue(color)))
}

/** Ponsel mini berisi wallpaper: pratinjau layar kunci (jam) atau Beranda (kisi ikon). */
@SuppressLint("ViewConstructor")
class MiniPhone(context: Context, private val home: Boolean, private val darkUi: Boolean? = null) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val picture: Bitmap = Wallpaper.sharp(context)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = w * 0.15f
        rect.set(0f, 0f, w, h)
        paint.shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            val s = maxOf(w / picture.width, h / picture.height)
            setLocalMatrix(Matrix().apply { setScale(s, s) })
        }
        canvas.drawRoundRect(rect, r, r, paint)
        paint.shader = null
        if (darkUi == true) {
            paint.color = Color.argb(110, 0, 0, 0)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.color = Color.WHITE
        if (home) {
            val cell = w / 5.2f
            val icon = cell * 0.72f
            val left = (w - cell * 4) / 2 + (cell - icon) / 2
            for (row in 0..5) for (col in 0..3) {
                if (row == 5 || row < 4) {
                    paint.alpha = if (row == 5) 235 else 190
                    val x = left + col * cell
                    val y = if (row == 5) h - cell * 1.15f else h * 0.12f + row * cell * 1.25f
                    canvas.drawRoundRect(x, y, x + icon, y + icon, icon * 0.26f, icon * 0.26f, paint)
                }
            }
        } else {
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Tokens.semibold(context)
            paint.textSize = w * 0.3f
            canvas.drawText("09.41", w / 2, h * 0.27f, paint)
            if (darkUi != null) {
                paint.color = if (darkUi) Color.rgb(44, 44, 46) else Color.argb(235, 255, 255, 255)
                for (i in 0..1) {
                    val y = h * (0.62f + i * 0.13f)
                    canvas.drawRoundRect(w * 0.08f, y, w * 0.92f, y + h * 0.1f, w * 0.07f, w * 0.07f, paint)
                }
            }
        }
    }
}
