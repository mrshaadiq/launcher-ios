package dev.muzhaffar.launcher

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.ImageView
import android.text.TextUtils
import android.provider.AlarmClock
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast

/**
 * Isi panel: pusat kontrol (control = true) atau notifikasi. Geser ke atas atau ketuk area kosong
 * untuk menutup. Pemanggil memanggil start() saat tampil dan stop() saat ditutup.
 */
class ControlPanel(private val ctx: Context, private val control: Boolean, private val onClose: () -> Unit) {

    private val cameraManager = ctx.getSystemService(CameraManager::class.java)
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val notificationManager = ctx.getSystemService(NotificationManager::class.java)

    private val flashId: String? = runCatching {
        cameraManager.cameraIdList.firstOrNull {
            cameraManager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    private var torchOn = false
    private var torchButton: ImageView? = null
    private val notifList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    /** Satu kolom grid: empat kolom dengan tiga celah di dalam tepi 24dp. */
    private val gap = ctx.dp(16)
    private val unit = (ctx.resources.displayMetrics.widthPixels - ctx.dp(74) - 3 * ctx.dp(16)) / 4
    private val double = unit * 2 + gap

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == flashId) {
                torchOn = enabled
                torchButton?.let { paint(it, enabled, Color.WHITE, ORANGE) }
            }
        }
    }

    val root: View = if (control) buildControls() else buildNotifications()

    fun start() {
        if (control) {
            if (flashId != null) cameraManager.registerTorchCallback(ctx.mainExecutor, torchCallback)
        } else {
            NotifService.onChanged = { fillNotifications(notifList, onClose) }
            fillNotifications(notifList, onClose)
        }
    }

    fun stop() {
        if (control) {
            if (flashId != null) cameraManager.unregisterTorchCallback(torchCallback)
        } else {
            NotifService.onChanged = null
        }
    }

    /** Kolom panel: geser ke atas atau ketuk area kosong menutup. */
    private fun column() = object : LinearLayout(ctx) {
        private var downY = 0f
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) downY = e.rawY
            if (e.actionMasked == MotionEvent.ACTION_UP) onClose()
            return true
        }

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) downY = e.rawY
            // Geseran ke atas yang dimulai di bagian bawah layar menutup panel.
            return e.actionMasked == MotionEvent.ACTION_MOVE &&
                downY > height * 0.85f && downY - e.rawY > ctx.dp(40)
        }
    }.apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ctx.dp(20), ctx.dp(56), ctx.dp(20), ctx.dp(32))
    }

    private fun buildNotifications(): View {
        val column = column()
        column.addView(TextClock(ctx).apply {
            format24Hour = "EEEE, d MMMM"
            format12Hour = "EEEE, d MMMM"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Tokens.semibold(ctx)
        })
        column.addView(TextClock(ctx).apply {
            format24Hour = "HH:mm"
            format12Hour = "h:mm"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 104f)
            typeface = Tokens.semibold(ctx)
            includeFontPadding = false
            setPadding(0, 0, 0, ctx.dp(20))
        })
        val scroll = ScrollView(ctx).apply { addView(notifList) }
        column.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        column.addView(TextView(ctx).apply {
            text = "Geser ke atas untuk menutup"
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
            textSize = 12f
            setPadding(0, ctx.dp(16), 0, 0)
            setOnClickListener { onClose() }
        })
        return column
    }

    private fun buildControls(): View {
        val column = column()
        column.setPadding(ctx.dp(37), ctx.dp(132), ctx.dp(37), ctx.dp(32))
        column.addView(line(connectivity(), media()))

        val rotate = round(R.drawable.ic_cc_rotate, "Kunci rotasi") { toggleRotation(it) }
        paint(rotate, Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0, Color.WHITE, RED)
        val torch = round(R.drawable.ic_cc_torch, "Senter") { toggleTorch() }
        torchButton = torch
        val left = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        left.addView(line(rotate to unit, torch to unit))
        left.addView(focus(), LinearLayout.LayoutParams(double, unit).apply { topMargin = gap })

        val brightness = VerticalSlider(
            ctx, R.drawable.ic_cc_sun, Tokens.ORANGE, 255,
            Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        ) { value ->
            if (canWrite()) {
                Settings.System.putInt(
                    ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, maxOf(1, value))
            }
        }
        val volume = VerticalSlider(
            ctx, R.drawable.ic_cc_volume, Tokens.BLUE,
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        ) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) }
        val right = LinearLayout(ctx)
        right.addView(brightness, LinearLayout.LayoutParams(unit, double))
        right.addView(volume, LinearLayout.LayoutParams(unit, double).apply { marginStart = gap })
        column.addView(line(left to double, right to double), below())

        column.addView(line(
            round(R.drawable.ic_cc_timer, "Timer") { open(Intent(AlarmClock.ACTION_SHOW_TIMERS)) } to unit,
            round(R.drawable.ic_cc_calculator, "Kalkulator") {
                open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
            } to unit,
            round(R.drawable.ic_cc_camera, "Kamera") { open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) } to unit
        ), below())
        return column
    }

    /** Kartu 2x2: mode pesawat, data, Wi-Fi, Bluetooth. Ketukan membuka layar sistemnya. */
    private fun connectivity(): Pair<View, Int> {
        fun on(key: String) = runCatching { Settings.Global.getInt(ctx.contentResolver, key, 0) != 0 }.getOrDefault(false)
        val size = (double - ctx.dp(42)) / 2
        fun button(icon: Int, name: String, key: String, color: Int, intent: Intent) =
            round(icon, name) { open(intent) }.also { paint(it, on(key), color, Color.WHITE) }
        fun pair(a: View, b: View) = LinearLayout(ctx).apply {
            addView(a, LinearLayout.LayoutParams(size, size))
            addView(b, LinearLayout.LayoutParams(size, size).apply { marginStart = ctx.dp(14) })
        }
        val card = card().apply { setPadding(ctx.dp(14), ctx.dp(14), ctx.dp(14), ctx.dp(14)) }
        card.addView(pair(
            button(R.drawable.ic_cc_airplane, "Mode pesawat", Settings.Global.AIRPLANE_MODE_ON, ORANGE,
                Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)),
            button(R.drawable.ic_cc_data, "Data seluler", "mobile_data", GREEN,
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        ))
        card.addView(pair(
            button(R.drawable.ic_cc_wifi, "Wi-Fi", Settings.Global.WIFI_ON, BLUE, Intent(Settings.Panel.ACTION_WIFI)),
            button(R.drawable.ic_cc_bluetooth, "Bluetooth", Settings.Global.BLUETOOTH_ON, BLUE,
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        ), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = ctx.dp(14) })
        return card to double
    }

    /** Kartu musik 2x2. Sesi media butuh akses notifikasi; tanpa itu tertulis "Tidak diputar". */
    private fun media(): Pair<View, Int> {
        val controller: MediaController? = runCatching {
            ctx.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(ctx, NotifService::class.java))
                .firstOrNull()
        }.getOrNull()
        val data = controller?.metadata
        fun text(value: String, size: Float, color: Int) = TextView(ctx).apply {
            text = value
            gravity = Gravity.CENTER
            textSize = size
            setTextColor(color)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val card = card().apply {
            gravity = Gravity.CENTER
            setPadding(ctx.dp(12), ctx.dp(12), ctx.dp(12), ctx.dp(12))
        }
        card.addView(text(data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Tidak diputar", 15f, Color.WHITE))
        card.addView(text(data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), 12f, Color.LTGRAY))

        var playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING
        fun button(icon: Int, name: String, action: (ImageView) -> Unit) = ImageView(ctx).apply {
            setImageResource(icon)
            contentDescription = name
            setPadding(ctx.dp(10), ctx.dp(10), ctx.dp(10), ctx.dp(10))
            setOnClickListener { action(this) }
            pressable()
        }
        val buttons = LinearLayout(ctx).apply { setPadding(0, ctx.dp(18), 0, 0) }
        val each = { LinearLayout.LayoutParams(0, ctx.dp(44), 1f) }
        buttons.addView(button(R.drawable.ic_cc_prev, "Sebelumnya") { controller?.transportControls?.skipToPrevious() }, each())
        buttons.addView(button(if (playing) R.drawable.ic_cc_pause else R.drawable.ic_cc_play, "Putar atau jeda") {
            val controls = controller?.transportControls ?: return@button
            if (playing) controls.pause() else controls.play()
            playing = !playing
            it.setImageResource(if (playing) R.drawable.ic_cc_pause else R.drawable.ic_cc_play)
        }, each())
        buttons.addView(button(R.drawable.ic_cc_next, "Berikutnya") { controller?.transportControls?.skipToNext() }, each())
        card.addView(buttons)
        return card to double
    }

    /** Pil "Jangan ganggu" selebar dua kolom. */
    private fun focus(): View {
        val icon = ImageView(ctx)
        val pill = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
            isClickable = true
            pressable()
        }
        val label = TextView(ctx).apply {
            text = "Jangan ganggu"
            textSize = 13f
            setPadding(ctx.dp(10), 0, 0, 0)
        }
        icon.setImageResource(R.drawable.ic_cc_moon)
        icon.setPadding(ctx.dp(10), ctx.dp(10), ctx.dp(10), ctx.dp(10))
        fun show(on: Boolean) {
            pill.background = panelCard(ctx, 40, if (on) 235 else Tokens.GLASS_MEDIUM)
            paint(icon, on, PURPLE, Color.WHITE)
            label.setTextColor(if (on) Color.BLACK else Color.WHITE)
        }
        pill.addView(icon, LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)))
        pill.addView(label)
        show(notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL)
        pill.setOnClickListener {
            if (!notificationManager.isNotificationPolicyAccessGranted) {
                open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            } else {
                val on = notificationManager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
                notificationManager.setInterruptionFilter(
                    if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
                )
                show(on)
            }
        }
        return pill
    }

    private fun card() = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = panelCard(ctx, Tokens.RADIUS_CARD, Tokens.GLASS_MEDIUM)
        isClickable = true // ketukan di kartu tidak menutup panel
    }

    private fun round(icon: Int, name: String, onClick: (ImageView) -> Unit) = ImageView(ctx).apply {
        setImageResource(icon)
        contentDescription = name
        scaleType = ImageView.ScaleType.FIT_CENTER
        val pad = unit / 4
        setPadding(pad, pad, pad, pad)
        paint(this, false, Color.WHITE, Color.WHITE)
        setOnClickListener { onClick(this) }
        pressable()
    }

    /** Lingkaran tombol: warna latar dan ikon saat aktif, kaca saat mati. */
    private fun paint(button: ImageView, on: Boolean, activeBack: Int, activeIcon: Int) {
        button.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (on) activeBack else Color.argb(Tokens.GLASS_MEDIUM, 255, 255, 255))
        }
        button.setColorFilter(if (on) activeIcon else Color.WHITE)
    }

    private fun line(vararg cells: Pair<View, Int>) = LinearLayout(ctx).apply {
        isBaselineAligned = false
        cells.forEachIndexed { i, (view, width) ->
            val height = if (view is ImageView) width else ViewGroup.LayoutParams.WRAP_CONTENT
            val fixed = if (width == double && view is LinearLayout && view.isClickable) double else height
            addView(view, LinearLayout.LayoutParams(width, fixed).apply { marginStart = if (i == 0) 0 else gap })
        }
    }

    private fun below() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = gap }

    private fun toggleTorch() {
        val id = flashId
        if (id == null) {
            toast("HP ini tidak punya senter")
            return
        }
        runCatching { cameraManager.setTorchMode(id, !torchOn) }.onFailure { toast("Senter tidak bisa dinyalakan") }
    }

    private fun toggleRotation(button: ImageView) {
        if (!canWrite()) return
        val auto = Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
        Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (auto) 0 else 1)
        paint(button, auto, Color.WHITE, RED)
    }

    /** Kecerahan dan rotasi butuh izin "Ubah setelan sistem"; kalau belum, buka layarnya. */
    private fun canWrite(): Boolean {
        if (Settings.System.canWrite(ctx)) return true
        open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        return false
    }

    /** Membuka layar sistem lalu menutup panel, supaya layarnya tidak tertutup overlay. */
    private fun open(intent: Intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            onClose()
        } catch (e: Exception) {
            toast("Layar ini tidak tersedia di HP ini")
        }
    }

    private fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()

    private companion object {
        val ORANGE = Tokens.ORANGE
        val GREEN = Tokens.GREEN
        val BLUE = Tokens.BLUE
        val RED = Tokens.RED
        val PURPLE = Tokens.INDIGO
    }
}
