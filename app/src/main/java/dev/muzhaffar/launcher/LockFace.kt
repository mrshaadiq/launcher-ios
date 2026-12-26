package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Tanggal layar kunci, misalnya "Sabtu, 26 Desember". */
fun lockDate(day: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("id-ID")))

/**
 * Wajah layar kunci: tanggal, jam besar, notifikasi, senter, kamera. Di iOS pusat notifikasi adalah
 * layar yang sama, jadi dipakai berdua oleh LockActivity dan panel notifikasi.
 */
@SuppressLint("ViewConstructor")
class LockFace(
    context: Context,
    showTime: Boolean,
    private val showText: Boolean,
    private val camera: Intent,
    private val onOpen: () -> Unit
) : LinearLayout(context), PanelContent {

    override val root: View get() = this
    private val status = StatusBar(context, showTime)
    private val notifications = NotificationStack(context, this, showText, onOpen)
    private val cameras = context.getSystemService(CameraManager::class.java)
    private var torchOn = false
    private lateinit var torch: ImageView

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchOn = enabled
            torch.background = if (enabled) circle(Color.WHITE) else glass(torch)
            torch.setColorFilter(if (enabled) Color.BLACK else Color.WHITE)
        }
    }

    init {
        orientation = VERTICAL
        clipToPadding = false
        setPadding(context.dp(12), 0, context.dp(12), context.dp(28))
        addView(status, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.statusBarHeight()).apply {
            marginStart = -context.dp(12)
            marginEnd = -context.dp(12)
            bottomMargin = context.dp(22)
        })
        // Tanggal selalu berbahasa Indonesia seperti teks lain; TextClock mengikuti bahasa sistem.
        val date = TextView(context).apply { lockStyle(TypedValue.COMPLEX_UNIT_SP, 21f) }
        addView(date)
        addView(TextClock(context).apply {
            lockStyle(TypedValue.COMPLEX_UNIT_DIP, 104f)
            // Jam berganti tiap menit, jadi tanggal ikut benar setelah tengah malam.
            doAfterTime { date.text = lockDate(LocalDate.now()) }
            format24Hour = "HH.mm"
            format12Hour = "h.mm"
        })

        val scroll = ScrollView(context).apply {
            isFillViewport = true
            // Tanpa ini Android menggambar kotak samar setelah tombol fisik ditekan.
            defaultFocusHighlightEnabled = false
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            clipToPadding = false
            // Kartu memudar di bawah jam, tidak terpotong tegas.
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(context.dp(36))
            addView(notifications)
        }
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = context.dp(12) })

        torch = round("Senter", R.drawable.ic_cc_torch) { toggleTorch() }
        val buttons = LinearLayout(context)
        buttons.addView(torch, LayoutParams(context.dp(54), context.dp(54)))
        buttons.addView(Space(context), LayoutParams(0, 1, 1f))
        buttons.addView(round("Kamera", R.drawable.ic_cc_camera) {
            try {
                context.startActivity(Intent(camera).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                if (showTime) onOpen()
            } catch (e: Exception) {
                toast("Kamera tidak bisa dibuka")
            }
        }, LayoutParams(context.dp(54), context.dp(54)))
        addView(buttons, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(context.dp(36), context.dp(12), context.dp(36), context.dp(22))
        })
        // Panel menutupi garis beranda milik sistem, jadi digambar sendiri. Di layar kunci garis aslinya masih tampak.
        if (showTime) {
            addView(View(context).apply { background = panelCard(context, 3, 235) },
                LayoutParams(context.dp(139), context.dp(5)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = -context.dp(20)
                })
        }
    }

    override fun start() {
        cameras.registerTorchCallback(context.mainExecutor, torchCallback)
        NotifService.onChanged = { notifications.refresh() }
        notifications.refresh()
    }

    override fun stop() {
        cameras.unregisterTorchCallback(torchCallback)
        NotifService.onChanged = null
    }

    private fun TextClock.doAfterTime(action: () -> Unit) {
        action()
        addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) = action()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    private fun TextView.lockStyle(unit: Int, size: Float) {
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(Color.argb(240, 255, 255, 255))
        setTextSize(unit, size)
        typeface = Tokens.semibold(context)
    }

    private fun glass(view: View) = GlassDrawable(view, context.dp(27).toFloat(), 0.14f, anchor = this)

    private fun round(label: String, icon: Int, onClick: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        contentDescription = label
        setPadding(dp15, dp15, dp15, dp15)
        background = glass(this)
        setOnClickListener { onClick() }
        pressable(1.15f)
    }

    private val dp15 get() = context.dp(15)

    private fun toggleTorch() {
        runCatching {
            val id = cameras.cameraIdList.first {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cameras.setTorchMode(id, !torchOn)
        }.onFailure { toast("Senter tidak bisa dinyalakan") }
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    companion object {
        val CAMERA get() = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        val CAMERA_LOCKED get() = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE)

        fun backdrop(context: Context): Drawable = LayerDrawable(
            arrayOf(BitmapDrawable(context.resources, Wallpaper.sharp(context)), ColorDrawable(Color.argb(40, 0, 0, 0)))
        )
    }
}

/** Lingkaran polos, untuk tombol yang sedang aktif. */
fun circle(color: Int) = android.graphics.drawable.GradientDrawable().apply {
    shape = android.graphics.drawable.GradientDrawable.OVAL
    setColor(color)
}

fun Context.statusBarHeight(): Int {
    val id = resources.getIdentifier("status_bar_height", "dimen", "android")
    return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
}
