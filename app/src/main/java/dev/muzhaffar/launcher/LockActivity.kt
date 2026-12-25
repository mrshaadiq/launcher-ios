package dev.muzhaffar.launcher

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.provider.MediaStore
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.widget.ImageView
import android.widget.Space
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast

/**
 * Lapisan tampilan di layar kunci: jam besar, notifikasi, senter, kamera. Bukan pengaman:
 * geser ke atas memanggil kunci asli Android (PIN/sidik jari).
 */
class LockActivity : Activity() {

    private val notifList by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private var torchOn = false
    private var downY = 0f

    private val cameras by lazy { getSystemService(CameraManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchOn = enabled
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        val status = StatusBar(this, showTime = false)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = LayerDrawable(
                arrayOf(
                    BitmapDrawable(resources, Wallpaper.sharp(this@LockActivity)),
                    ColorDrawable(Color.argb(40, 0, 0, 0))
                )
            )
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val top = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                status.layoutParams = status.layoutParams.apply { height = top }
                v.setPadding(dp(16), 0, dp(16), bars.bottom + dp(8))
                insets
            }
        }

        column.addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0).apply {
            marginStart = -dp(16)
            marginEnd = -dp(16)
            bottomMargin = dp(22)
        })
        column.addView(TextClock(this).apply {
            format24Hour = "EEEE, d MMMM"
            format12Hour = "EEEE, d MMMM"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Tokens.semibold(this@LockActivity)
        })
        column.addView(TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "h:mm"
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(Color.argb(235, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 104f)
            typeface = Tokens.semibold(this@LockActivity)
        })

        notifList.gravity = Gravity.BOTTOM
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(notifList)
        }
        column.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(16)
        })

        val buttons = LinearLayout(this)
        buttons.addView(round("Senter", R.drawable.ic_cc_torch) { toggleTorch() }, LinearLayout.LayoutParams(dp(58), dp(58)))
        buttons.addView(Space(this), LinearLayout.LayoutParams(0, 1, 1f))
        buttons.addView(round("Kamera", R.drawable.ic_cc_camera) {
            try {
                startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE))
            } catch (e: Exception) {
                Toast.makeText(this, "Kamera tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(dp(58), dp(58)))
        column.addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(30), dp(12), dp(30), dp(20))
        })
        setContentView(column)
        hideStatusBar()
    }

    override fun onStart() {
        super.onStart()
        cameras.registerTorchCallback(mainExecutor, torchCallback)
        NotifService.onChanged = { refresh() }
        refresh()
    }

    override fun onStop() {
        cameras.unregisterTorchCallback(torchCallback)
        NotifService.onChanged = null
        super.onStop()
    }

    /** Kalau HP punya PIN/pola, isi notifikasi tidak ditampilkan di layar kunci. */
    private fun refresh() = fillNotifications(notifList, { unlock() }, showText = !keyguard.isDeviceSecure)

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) downY = e.rawY
        if (e.actionMasked == MotionEvent.ACTION_UP && downY - e.rawY > dp(120)) unlock()
        return super.dispatchTouchEvent(e)
    }

    private fun unlock() {
        if (!keyguard.isKeyguardLocked) {
            finish()
            return
        }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = finish()
        })
    }

    @Deprecated("Back tidak menutup layar kunci")
    override fun onBackPressed() {}

    private fun toggleTorch() {
        runCatching {
            val id = cameras.cameraIdList.first {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cameras.setTorchMode(id, !torchOn)
        }.onFailure { Toast.makeText(this, "Senter tidak bisa dinyalakan", Toast.LENGTH_SHORT).show() }
    }

    private fun round(label: String, icon: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        contentDescription = label
        setPadding(dp(17), dp(17), dp(17), dp(17))
        background = panelCard(this@LockActivity, 29, Tokens.GLASS_MEDIUM)
        setOnClickListener { onClick() }
        pressable()
    }
}
