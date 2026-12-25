package dev.muzhaffar.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

fun Context.dp(v: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

/** Satu kotak: ikon di atas kaca, lalu nama. */
class IconCell(context: Context) : LinearLayout(context) {
    private val size = context.dp(60)
    val icon = ImageView(context)
    private val label = TextView(context)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        label.setTextColor(Color.WHITE)
        label.setShadowLayer(context.dp(4).toFloat(), 0f, context.dp(1).toFloat(), Color.argb(160, 0, 0, 0))
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        label.maxLines = 1
        label.ellipsize = android.text.TextUtils.TruncateAt.END
        label.gravity = Gravity.CENTER_HORIZONTAL
        addView(icon, LayoutParams(size, size))
        addView(label, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(4)
        })
    }

    fun show(slot: Slot?, installed: Map<String, LauncherActivityInfo>) {
        when (slot) {
            is Slot.App -> {
                val info = installed[slot.id]
                icon.background = GlassDrawable(icon, size * 0.24f)
                icon.setPadding(context.dp(6), context.dp(6), context.dp(6), context.dp(6))
                icon.setImageBitmap(bitmap(slot.id, info))
                label.text = info?.label ?: "(dicopot)"
            }
            is Slot.Folder -> {
                icon.background = GlassDrawable(icon, size * 0.24f, 0.3f)
                icon.setPadding(context.dp(7), context.dp(7), context.dp(7), context.dp(7))
                icon.setImageBitmap(mosaic(slot, installed))
                label.text = slot.name
            }
            else -> {
                icon.background = null
                icon.setImageDrawable(null)
                label.text = ""
            }
        }
    }

    private fun bitmap(id: String, info: LauncherActivityInfo?): Bitmap? =
        AppIcons.get(id, size) { info?.getIcon(resources.displayMetrics.densityDpi) }

    /** Pratinjau folder: empat ikon pertama. */
    private fun mosaic(folder: Slot.Folder, installed: Map<String, LauncherActivityInfo>): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val gap = size / 16
        val cell = (size - gap) / 2
        folder.ids.take(4).forEachIndexed { i, id ->
            val x = (i % 2) * (cell + gap)
            val y = (i / 2) * (cell + gap)
            bitmap(id, installed[id])?.let { canvas.drawBitmap(it, null, Rect(x, y, x + cell, y + cell), paint) }
        }
        return out
    }
}
