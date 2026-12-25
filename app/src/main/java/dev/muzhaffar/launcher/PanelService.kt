package dev.muzhaffar.launcher

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout

/**
 * Menangkap geseran dari tepi atas layar dan menampilkan pusat kontrol.
 *
 * Hanya memakai overlay aksesibilitas (TYPE_ACCESSIBILITY_OVERLAY). Tidak membaca isi layar
 * (canRetrieveWindowContent = false) dan tidak mengirim data keluar.
 */
class PanelService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var strip: View? = null
    private var panel: View? = null
    private var controls: ControlPanel? = null

    private val prefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.PANEL_ENABLED) applyEnabled()
    }

    override fun onServiceConnected() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        Prefs.get(this).registerOnSharedPreferenceChangeListener(prefsListener)
        applyEnabled()
    }

    /** Garis tepi dipasang hanya kalau pusat kontrol aktif di pengaturan launcher. */
    private fun applyEnabled() {
        if (Prefs.panelEnabled(this)) {
            if (strip == null) addStrip()
        } else {
            closePanel()
            strip?.let { windowManager?.removeView(it) }
            strip = null
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Tidak dipakai. Layanan hanya butuh overlay.
    }

    override fun onInterrupt() {
        closePanel()
    }

    override fun onDestroy() {
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        closePanel()
        strip?.let { windowManager?.removeView(it) }
        strip = null
        super.onDestroy()
    }

    /** Garis tipis di tepi atas. Geseran ke bawah lebih dari 40dp membuka panel. */
    private fun addStrip() {
        val view = View(this)
        var downY = 0f
        var opened = false
        view.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY
                    opened = false
                }
                // Sistem sering mengambil gestur ini lebih dulu dan mengirim CANCEL, jadi ambangnya dibuat rendah.
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL -> {
                    if (!opened && e.rawY - downY > dp(16)) {
                        opened = true
                        openPanel()
                    }
                }
            }
            true
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            dp(24),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            // Status bar sistem menangkap sentuhan di atasnya lebih dulu, jadi garis ini ditaruh tepat di bawahnya.
            y = statusBarHeight()
        }

        windowManager?.addView(view, lp)
        strip = view
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun openPanel() {
        if (panel != null) return

        val cp = ControlPanel(this) { closePanel() }
        cp.root.isClickable = true // sentuhan di dalam panel tidak menutupnya

        // Latar redup. Ketuk di luar panel untuk menutup.
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(90, 0, 0, 0))
            setOnClickListener { closePanel() }
            addView(
                cp.root,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    resources.displayMetrics.heightPixels * 3 / 4,
                    Gravity.TOP
                )
            )
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        windowManager?.addView(frame, lp)
        panel = frame
        controls = cp
        cp.start()
    }

    private fun closePanel() {
        controls?.stop()
        controls = null
        panel?.let { windowManager?.removeView(it) }
        panel = null
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
