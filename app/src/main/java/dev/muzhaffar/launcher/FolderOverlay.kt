package dev.muzhaffar.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.graphics.Bitmap
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/** Folder yang terbuka di atas home: nama bisa diganti, isi dalam kartu kaca. */
class FolderOverlay(
    context: Context,
    folder: Slot.Folder,
    installed: Map<String, LauncherActivityInfo>,
    /** Tempat ikon folder di layar; kartu mekar dari sini dan kembali ke sini. */
    private val from: RectF,
    backdrop: Bitmap?,
    private val onRename: (String) -> Unit,
    private val onHold: (String) -> Unit,
    private val onOpen: (String, IconCell) -> Unit,
    private val onClose: () -> Unit
) : FrameLayout(context) {

    private val back = View(context).apply {
        val dim = ColorDrawable(Color.argb(70, 0, 0, 0))
        background = if (backdrop == null) dim else LayerDrawable(arrayOf(BitmapDrawable(resources, backdrop), dim))
        alpha = 0f
    }
    private val column = LinearLayout(context)
    private val card = ScrollView(context)
    private val spring = SpringAnimation(FloatValueHolder(0f)).apply {
        minimumVisibleChange = 0.002f
        spring = SpringForce().setStiffness(300f).setDampingRatio(0.86f)
        addUpdateListener { _, t, _ -> step(t) }
    }
    private var onClosed: (() -> Unit)? = null

    init {
        addView(back)
        setOnClickListener { onClose() }

        val name = EditText(context).apply {
            setText(folder.name)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
            typeface = Tokens.semibold(context)
            background = null
            maxLines = 1
            inputType = EditorInfo.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, _, _ -> onRename(text.toString()); false }
            setOnFocusChangeListener { _, focused -> if (!focused) onRename(text.toString()) }
        }

        val grid = GridLayout(context).apply { columnCount = 3 }
        val width = (resources.displayMetrics.widthPixels - context.dp(72)) / 3
        for (id in folder.ids) {
            val cell = IconCell(context)
            cell.show(Slot.App(id), installed)
            cell.pressable()
            cell.setOnClickListener { onOpen(id, cell) }
            cell.setOnLongClickListener { onHold(id); true }
            grid.addView(cell, GridLayout.LayoutParams().apply {
                this.width = width
                bottomMargin = context.dp(16)
            })
        }

        card.apply {
            isClickable = true
            // Persegi seperti di iOS, walau isinya sedikit.
            minimumHeight = resources.displayMetrics.widthPixels - context.dp(48)
            setPadding(context.dp(12), context.dp(20), context.dp(12), context.dp(4))
            addView(grid)
        }
        card.background = GlassDrawable(card, context.dp(40).toFloat(), 0.16f) {
            // Seredup latar buram di belakangnya, supaya kartunya tidak menyala sendiri.
            Wallpaper.glass(context).let { GlassSource(it.bitmap, it.scale, 0.27f) }
        }

        column.apply {
            orientation = LinearLayout.VERTICAL
            addView(name)
            addView(card)
        }
        addView(column, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
            marginStart = context.dp(24)
            marginEnd = context.dp(24)
        })

        column.alpha = 0f
        spring.addEndListener { _, _, value, _ ->
            if (value < 0.5f) onClosed?.invoke() else GlassDrawable.invalidateTree(this)
        }
        column.post { spring.animateToFinalPosition(1f) }
    }

    fun close(onEnd: () -> Unit) {
        onClosed = onEnd
        spring.spring.dampingRatio = 1f
        spring.animateToFinalPosition(0f)
    }

    /** 0 = seukuran ikon folder di tempatnya, 1 = kartu penuh di tengah layar. */
    private fun step(t: Float) {
        val small = from.width() / card.width.coerceAtLeast(1)
        val s = mix(small, 1f, t)
        column.pivotX = card.width / 2f
        column.pivotY = card.top + card.height / 2f
        column.scaleX = s
        column.scaleY = s
        column.translationX = (from.centerX() - (column.left + column.pivotX)) * (1f - t)
        column.translationY = (from.centerY() - (column.top + column.pivotY)) * (1f - t)
        column.alpha = part(t, 0f, 0.35f)
        back.alpha = t.coerceIn(0f, 1f)
        card.invalidate()
    }
}
