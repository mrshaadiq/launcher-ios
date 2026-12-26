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
class IconCell(context: Context, private val showLabel: Boolean = true) : LinearLayout(context) {
    private val size = context.dp(Tokens.ICON)
    val icon = ImageView(context)
    private val label = TextView(context)

    /** Gambar ikon yang sedang tampil, dipakai animasi buka aplikasi. */
    val iconBitmap: Bitmap? get() = (icon.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        label.setTextColor(Color.WHITE)
        label.setShadowLayer(context.dp(4).toFloat(), 0f, context.dp(1).toFloat(), Color.argb(160, 0, 0, 0))
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        label.maxLines = 1
        label.ellipsize = android.text.TextUtils.TruncateAt.END
        label.gravity = Gravity.CENTER_HORIZONTAL
        addView(icon, LayoutParams(size, size))
        addView(label, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(5)
        })
        if (!showLabel) label.visibility = GONE
    }

    private var redraw: (() -> Unit)? = null

    /** Menggambar ulang ikon yang isinya berubah (Jam, Kalender), sendiri atau di dalam folder. Yang lain dibiarkan. */
    fun refreshLive() = redraw?.invoke()

    fun show(slot: Slot?, installed: Map<String, LauncherActivityInfo>) {
        val ids = when (slot) {
            is Slot.App -> listOf(slot.id)
            is Slot.Folder -> slot.ids.take(9)
            else -> emptyList()
        }
        val live = ids.any { SystemIcons.cacheKey(SystemIcons.roleOf(context, it), it) != it }
        redraw = if (live) ({ show(slot, installed) }) else null
        icon.imageAlpha = 255
        when (slot) {
            is Slot.App -> {
                val info = installed[slot.id]
                icon.background = null
                icon.setPadding(0, 0, 0, 0)
                icon.setImageBitmap(bitmap(slot.id, info))
                // Dinonaktifkan: tetap di tempatnya, tapi redup.
                if (info == null) icon.imageAlpha = 110
                label.text = info?.name(context) ?: disabledApp(context, slot.id)?.loadLabel(context.packageManager) ?: "(dicopot)"
            }
            is Slot.Folder -> {
                icon.background = GlassDrawable(icon, size * 0.25f, 0.3f)
                icon.setPadding(context.dp(11), context.dp(11), context.dp(11), context.dp(11))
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

    private fun bitmap(id: String, info: LauncherActivityInfo?): Bitmap? {
        val role = SystemIcons.roleOf(context, id)
        val own = id.startsWith(context.packageName)
        // Ikon buatan sendiri murah digambar dan isinya berubah; hanya ikon aplikasi yang disimpan di cache.
        val disk = if (role == null && !own && info != null) AppIcons.file(context, id, info.applicationInfo.sourceDir, size) else null
        return AppIcons.get(SystemIcons.cacheKey(role, id), size, bleed = own || role != null, disk = disk) {
            when {
                role != null -> SystemIcons.drawable(context, role)
                info == null -> disabledApp(context, id)?.loadIcon(context.packageManager)
                else -> info.getIcon(resources.displayMetrics.densityDpi)
            }
        }
    }

    /** Pratinjau folder: sembilan ikon pertama, tiga kolom. */
    private fun mosaic(folder: Slot.Folder, installed: Map<String, LauncherActivityInfo>): Bitmap {
        val inner = size - 2 * context.dp(11)
        val out = Bitmap.createBitmap(inner, inner, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val gap = context.dp(3)
        val cell = (inner - 2 * gap) / 3
        folder.ids.take(9).forEachIndexed { i, id ->
            val x = (i % 3) * (cell + gap)
            val y = (i / 3) * (cell + gap)
            bitmap(id, installed[id])?.let { canvas.drawBitmap(it, null, Rect(x, y, x + cell, y + cell), paint) }
        }
        return out
    }
}
