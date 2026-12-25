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
import androidx.dynamicanimation.animation.DynamicAnimation

/** Folder yang terbuka di atas home: nama bisa diganti, isi dalam kartu kaca. */
class FolderOverlay(
    context: Context,
    folder: Slot.Folder,
    installed: Map<String, LauncherActivityInfo>,
    private val onRename: (String) -> Unit,
    private val onHold: (String) -> Unit,
    private val onClose: () -> Unit
) : FrameLayout(context) {

    init {
        setBackgroundColor(Color.argb(110, 0, 0, 0))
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
            cell.setOnClickListener { installed[id]?.let { launchApp(context, it, cell) } }
            cell.setOnLongClickListener { onHold(id); true }
            grid.addView(cell, GridLayout.LayoutParams().apply {
                this.width = width
                bottomMargin = context.dp(16)
            })
        }

        val card = ScrollView(context).apply {
            isClickable = true
            setPadding(context.dp(12), context.dp(20), context.dp(12), context.dp(4))
            addView(grid)
        }
        card.background = GlassDrawable(card, context.dp(40).toFloat(), 0.22f)

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(name)
            addView(card)
        }
        addView(column, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
            marginStart = context.dp(24)
            marginEnd = context.dp(24)
        })

        column.scaleX = 0.7f
        column.scaleY = 0.7f
        column.springTo(DynamicAnimation.SCALE_X, 1f)
        column.springTo(DynamicAnimation.SCALE_Y, 1f)
        alpha = 0f
        animate().alpha(1f).setDuration(150).withEndAction { GlassDrawable.invalidateTree(this) }
        column.viewTreeObserver.addOnDrawListener { if (column.scaleX != 1f) card.invalidate() }
    }
}
