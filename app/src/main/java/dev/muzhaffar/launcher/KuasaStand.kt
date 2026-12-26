package dev.muzhaffar.launcher

import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.Region
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.IBinder
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceControlViewHost
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Pijakan tanpa aksesibilitas. Semua yang tampil dan menerima sentuhan tetap milik Beranda; proses Kuasa hanya
 * menaruhnya di atas app lain. Overlay app biasa tidak dipakai: Settings dan app bank boleh menyembunyikannya, dan
 * tanpa garis bawah pengguna tidak bisa pulang.
 */
@TargetApi(33)
class KuasaStand(private val context: Context, private val token: IBinder) : Stand {
    override val windowType = WindowManager.LayoutParams.TYPE_APPLICATION
    override val hasKeyboard = false

    private val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    private val hosts = HashMap<Int, SurfaceControlViewHost>()
    private val stage = Stage(context) { awake -> Kuasa.ask { it.show(STAGE, awake) } }

    init {
        val screen = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        put(STAGE, stage, 0, screen.width(), screen.height(), visible = false)
    }

    private fun put(slot: Int, view: View, y: Int, width: Int, height: Int, visible: Boolean = true) {
        hosts.remove(slot)?.release()
        val host = SurfaceControlViewHost(context, display, token)
        host.setView(view, width, height)
        hosts[slot] = host
        val content = Bundle().apply { putParcelable("surface", host.surfacePackage) }
        Kuasa.must { it.place(slot, content, y, visible) }
    }

    private fun clear(slot: Int) {
        val host = hosts.remove(slot) ?: return
        Kuasa.ask { it.place(slot, null, 0, false) }
        host.release()
    }

    override fun add(view: View, params: WindowManager.LayoutParams) = stage.put(view, params)
    override fun update(view: View, params: WindowManager.LayoutParams) = stage.change(view, params)
    override fun remove(view: View) = stage.take(view)

    override fun screenshot(done: (Bitmap?) -> Unit) = Kuasa.screenshot(done)

    override fun goHome() {
        Kuasa.ask { it.goHome() }
    }

    override fun powerMenu() {
        Kuasa.ask { it.powerMenu() }
    }

    private val screenWidth get() = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.width()
    private val screenHeight get() = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.height()

    override fun strip(at: IntRange?, onTouch: (MotionEvent) -> Unit) {
        if (at == null) clear(TOP) else put(TOP, stripView(context, onTouch), at.first, screenWidth, at.count())
    }

    override fun addGesture(view: HomeGesture, height: Int) {
        // Panggung dibangunkan sejak jari menempel, jadi kartunya tidak terlambat muncul.
        view.onFinger = { stage.ready(it) }
        put(BOTTOM, view, screenHeight - height, screenWidth, height)
    }

    override fun removeGesture(view: HomeGesture) {
        view.onFinger = null
        stage.ready(false)
        clear(BOTTOM)
    }

    override fun guard(on: Boolean) = Kuasa.ask { it.guard(on) }

    override fun close() = hosts.keys.toList().forEach { clear(it) }

    private companion object {
        /** Urutan tumpukannya: panel yang terbuka didahulukan dari garis-garis tepi. */
        const val TOP = 0
        const val BOTTOM = 1
        const val STAGE = 2
    }
}

/** Susunan semua yang sedang tampil. Bagian yang tidak menerima sentuhan meneruskannya ke app di bawahnya. */
@TargetApi(33)
private class Stage(context: Context, private val wake: (Boolean) -> Unit) : FrameLayout(context) {

    private inner class Slot(val view: View, var params: WindowManager.LayoutParams) : FrameLayout(context) {
        val touchable get() = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0
        val focusable get() = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE == 0
        override fun dispatchTouchEvent(e: MotionEvent) = touchable && super.dispatchTouchEvent(e)
    }

    private val slots = ArrayList<Slot>()
    private var expecting = false
    private var told = false

    fun put(view: View, params: WindowManager.LayoutParams) {
        val slot = Slot(view, params)
        slots += slot
        slot.addView(view, LayoutParams(LayoutParams.MATCH_PARENT, params.height))
        addView(slot, LayoutParams(params.width, params.height, params.gravity))
        settle()
        if (slot.focusable) view.requestFocus()
    }

    fun change(view: View, params: WindowManager.LayoutParams) {
        slots.firstOrNull { it.view === view }?.params = params
        settle()
    }

    fun take(view: View) {
        val slot = slots.firstOrNull { it.view === view } ?: return
        slots -= slot
        slot.removeView(view)
        removeView(slot)
        settle()
    }

    fun ready(now: Boolean) {
        expecting = now
        settle()
    }

    private var downX = 0f
    private var downY = 0f
    private var taken = false

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = e.x
            downY = e.y
            taken = false
        } else if (!taken && edgeBack(downX, e.x - downX, e.y - downY, width, context.dp(24), context.dp(32))) {
            val top = slots.lastOrNull { it.focusable }?.view
            if (top != null) {
                taken = true
                val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                top.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
                top.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            }
        }
        return taken || super.dispatchTouchEvent(e)
    }

    private fun settle() {
        val now = expecting || slots.isNotEmpty()
        if (now != told) {
            told = now
            wake(now)
        }
        touchable()
    }

    private fun touchable() {
        val region = Region()
        for (slot in slots) if (slot.touchable) region.union(Rect(slot.left, slot.top, slot.right, slot.bottom))
        rootSurfaceControl?.setTouchableRegion(region)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        touchable()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        touchable()
    }
}

/** Geseran dari tepi kiri atau kanan ke tengah, pengganti gestur kembali bawaan. */
fun edgeBack(from: Float, dx: Float, dy: Float, width: Int, edge: Int, slop: Int): Boolean =
    abs(dx) > slop && abs(dx) > abs(dy) && (from < edge && dx > 0 || from > width - edge && dx < 0)
