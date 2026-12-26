package dev.muzhaffar.launcher

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Jalur cadangan untuk HP tanpa Shizuku: meminjamkan kemampuan aksesibilitas ke [Panel]. Dengan Shizuku layanan ini
 * boleh tetap mati, dan sebagian app bank memang menolak jalan selama ada layanan aksesibilitas yang menyala.
 */
class PanelService : AccessibilityService(), Stand {

    override val windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
    override val hasKeyboard = true
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private var strip: View? = null

    override fun onServiceConnected() {
        instance = this
        Panel.refresh(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        when (event?.eventType) {
            null -> {}
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> Panel.front(pkg, event.className?.toString(), event.eventTime)
            else -> Panel.touched(pkg)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        Panel.refresh(this)
        super.onDestroy()
    }

    override fun screenshot(done: (Bitmap?) -> Unit) = takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
        // Dibiarkan sebagai bitmap perangkat keras: tajam dan tanpa menyalin.
        override fun onSuccess(screenshot: ScreenshotResult) =
            done(screenshot.hardwareBuffer.use { Bitmap.wrapHardwareBuffer(it, screenshot.colorSpace) })

        override fun onFailure(errorCode: Int) = done(null)
    })

    override fun goHome() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    override fun powerMenu() {
        performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
    }

    override fun strip(at: IntRange?, onTouch: (MotionEvent) -> Unit) {
        strip?.let { windows.removeView(it) }
        strip = at?.let {
            stripView(this, onTouch).also { view -> windows.addView(view, stripParams(windowType, it.first, it.last - it.first + 1)) }
        }
    }

    override fun add(view: View, params: WindowManager.LayoutParams) = windows.addView(view, params)
    override fun update(view: View, params: WindowManager.LayoutParams) = windows.updateViewLayout(view, params)
    override fun remove(view: View) = windows.removeView(view)

    override fun addGesture(view: HomeGesture, height: Int) =
        windows.addView(view, stripParams(windowType, 0, height).apply { gravity = Gravity.BOTTOM })

    override fun removeGesture(view: HomeGesture) = windows.removeView(view)

    companion object {
        /** Null kalau aksesibilitasnya mati. */
        var instance: PanelService? = null
            private set
    }
}

fun stripView(context: android.content.Context, onTouch: (MotionEvent) -> Unit) = View(context).apply {
    setOnTouchListener { _, e ->
        onTouch(e)
        true
    }
}

fun stripParams(type: Int, y: Int, height: Int) = WindowManager.LayoutParams(
    WindowManager.LayoutParams.MATCH_PARENT, height, type,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
    PixelFormat.TRANSLUCENT
).apply {
    gravity = Gravity.TOP
    // Tanpa ini Android mendorong garisnya ke bawah status bar.
    fitInsetsTypes = 0
    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    this.y = y
}

/** Tidak boleh fokus, supaya kunci asli di bawahnya tetap mendengarkan sidik jari. */
fun lockParams(type: Int) = WindowManager.LayoutParams(
    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, type,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
    PixelFormat.TRANSLUCENT
).apply {
    fitInsetsTypes = 0
    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
}
