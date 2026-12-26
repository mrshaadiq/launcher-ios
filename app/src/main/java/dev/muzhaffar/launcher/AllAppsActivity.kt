package dev.muzhaffar.launcher

import android.app.Activity
import android.content.pm.LauncherActivityInfo
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** Pencarian aplikasi: dibuka dengan menggeser home ke bawah. */
class AllAppsActivity : Activity() {

    private var installed: Map<String, LauncherActivityInfo> = emptyMap()
    private var shown: List<String> = emptyList()
    private lateinit var grid: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        installed = HomeActivity.apps() ?: loadInstalled(this)

        val search = EditText(this).apply {
            hint = "Cari"
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0)
            compoundDrawablePadding = dp(8)
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            maxLines = 1
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_GO
            background = panelCard(this@AllAppsActivity, 22)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = filter(s.toString())
                override fun afterTextChanged(s: Editable?) {}
            })
            setOnEditorActionListener { _, _, _ ->
                shown.firstOrNull()?.let { id -> installed[id]?.let { launchApp(this@AllAppsActivity, it) } }
                true
            }
        }
        // Hanya baris yang terlihat yang dibuat, supaya keyboard langsung siap di HP dengan ratusan aplikasi.
        grid = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(context, HomeModel.COLUMNS)
            itemAnimator = null
            adapter = Results()
        }

        val status = StatusBar(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = LayerDrawable(
                arrayOf(
                    BitmapDrawable(resources, Wallpaper.blurred(this@AllAppsActivity)),
                    ColorDrawable(Color.argb(90, 0, 0, 0))
                )
            )
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                val top = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                status.layoutParams = status.layoutParams.apply { height = top }
                v.setPadding(dp(16), 0, dp(16), bars.bottom)
                insets
            }
            addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0).apply {
                marginStart = -dp(16)
                marginEnd = -dp(16)
                bottomMargin = dp(12)
            })
            addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(
                grid,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(16) }
            )
        }
        setContentView(column)
        hideStatusBar()
        search.requestFocus()
        filter("")
    }

    private fun filter(query: String) {
        val q = query.trim().lowercase()
        shown = installed.filter { q.isEmpty() || it.value.name(this).lowercase().contains(q) }.keys.toList()
        grid.adapter?.notifyDataSetChanged()
        grid.scrollToPosition(0)
    }

    private inner class Results : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = shown.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val box = IconCell(this@AllAppsActivity)
            box.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(20) }
            return object : RecyclerView.ViewHolder(box) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val box = holder.itemView as IconCell
            val id = shown[position]
            box.show(Slot.App(id), installed)
            box.pressable()
            box.setOnClickListener { open(id, box) }
        }
    }

    private var leaving = false

    private fun open(id: String, box: IconCell) {
        val info = installed[id] ?: return
        if (leaving) return
        leaving = true
        val at = IntArray(2)
        box.icon.getLocationInWindow(at)
        val half = box.icon.width / 2f
        val cx = at[0] + half * box.scaleX
        val cy = at[1] + half * box.scaleY
        val card = LaunchOverlay(this, box.iconBitmap, RecentApps.snapshot(info.componentName), RectF(cx - half, cy - half, cx + half, cy + half)) {}
        addContentView(card, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        card.open {
            if (!launchApp(this, info, box)) finish()
        }
    }

    /** Seperti iOS: setelah membuka aplikasi dari pencarian, pulangnya langsung ke Beranda. */
    override fun onStop() {
        super.onStop()
        if (leaving) finish()
    }
}
