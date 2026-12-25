package dev.muzhaffar.launcher

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * Menangkap geseran dari tepi atas layar dan menampilkan panel: separuh kanan = pusat kontrol,
 * separuh kiri = notifikasi. Juga memunculkan lapisan kunci saat layar mati.
 *
 * Tidak membaca isi layar (canRetrieveWindowContent = false). Potret layar hanya dipakai sebagai
 * latar buram panel, disimpan di memori saja.
 */
class PanelService : AccessibilityService() {

    companion object {
        private var running: PanelService? = null

        /** Dipakai Beranda untuk geseran dari bagian atas home. False kalau layanan mati atau panel dimatikan. */
        fun open(control: Boolean): Boolean {
            val service = running ?: return false
            if (!Prefs.panelEnabled(service)) return false
            service.openPanel(control)
            return true
        }
    }

    private var windowManager: WindowManager? = null
    private var strip: View? = null
    private var panel: View? = null
    private var controls: ControlPanel? = null
    private var opening = false

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.PANEL_ENABLED) applyEnabled()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            closePanel()
            if (Prefs.lockEnabled(context)) {
                try {
                    startActivity(Intent(context, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    // Sebagian HP melarang; kunci asli tetap jalan.
                }
            }
        }
    }

    override fun onServiceConnected() {
        running = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        Prefs.get(this).registerOnSharedPreferenceChangeListener(prefsListener)
        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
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
        running = null
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        runCatching { unregisterReceiver(screenReceiver) }
        closePanel()
        strip?.let { windowManager?.removeView(it) }
        strip = null
        super.onDestroy()
    }

    /** Garis tipis di tepi atas. Geseran ke bawah membuka panel. */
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
                        openPanel(control = e.rawX > resources.displayMetrics.widthPixels / 2)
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

    /** Potret layar sekali, blur, lalu tampilkan panel. Kalau gagal, pakai warna semi transparan. */
    private fun openPanel(control: Boolean) {
        if (panel != null || opening) return
        opening = true
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val blurred = screenshot.hardwareBuffer.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                        ?.copy(Bitmap.Config.ARGB_8888, false)
                        ?.let { Wallpaper.blur(it, 10) }
                }
                show(control, blurred)
            }

            override fun onFailure(errorCode: Int) = show(control, null)
        })
    }

    private fun show(control: Boolean, blurred: Bitmap?) {
        opening = false
        if (panel != null) return

        val cp = ControlPanel(ContextThemeWrapper(this, R.style.Theme_Beranda), control) { closePanel() }
        val dim = ColorDrawable(Color.argb(if (blurred == null) 225 else 110, 12, 14, 20))
        val background: Drawable =
            if (blurred == null) dim else LayerDrawable(arrayOf(BitmapDrawable(resources, blurred), dim))

        val frame = FrameLayout(this).apply {
            this.background = background
            addView(cp.root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            // Menutupi seluruh layar, termasuk di balik status bar dan navigasi.
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        windowManager?.addView(frame, lp)
        panel = frame
        controls = cp
        cp.start()

        frame.alpha = 0f
        frame.animate().alpha(1f).setDuration(140)
        cp.root.translationY = -dp(120).toFloat()
        cp.root.springTo(DynamicAnimation.TRANSLATION_Y, 0f, SpringForce.STIFFNESS_LOW, 0.75f)
    }

    private fun closePanel() {
        controls?.stop()
        controls = null
        panel?.let { windowManager?.removeView(it) }
        panel = null
    }
}
