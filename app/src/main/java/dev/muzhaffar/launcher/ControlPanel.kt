package dev.muzhaffar.launcher

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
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
import android.widget.SeekBar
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
    private lateinit var torchTile: TextView
    private val notifList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == flashId && control) {
                torchOn = enabled
                highlight(torchTile, enabled)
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
            format24Hour = "HH:mm"
            format12Hour = "h:mm"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 56f)
        })
        column.addView(TextClock(ctx).apply {
            format24Hour = "EEEE, d MMMM"
            format12Hour = "EEEE, d MMMM"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, ctx.dp(16))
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
        media()?.let { column.addView(it, block()) }

        torchTile = tile("Senter") { toggleTorch() }
        val dnd = tile("Jangan\nganggu") { toggleDnd(it) }
        highlight(dnd, notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL)
        val rotate = tile("Kunci\nrotasi") { toggleRotation(it) }
        highlight(rotate, Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0)

        column.addView(row(
            tile("Wi-Fi") { open(Intent(Settings.Panel.ACTION_WIFI)) },
            tile("Bluetooth") { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
            tile("Data") { open(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) },
            tile("Mode\npesawat") { open(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) }
        ))
        column.addView(row(
            torchTile,
            dnd,
            rotate,
            tile("Kamera") { open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
        ))

        column.addView(label("Kecerahan"))
        column.addView(slider(255, Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)) { value ->
            if (canWrite()) {
                Settings.System.putInt(
                    ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, maxOf(1, value))
            }
        }, block())
        column.addView(label("Volume"))
        column.addView(slider(
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        ) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) }, block())
        return column
    }

    /** Kartu musik dari sesi media yang aktif. Butuh akses notifikasi; tanpa itu tidak ditampilkan. */
    private fun media(): View? {
        val controller: MediaController = runCatching {
            ctx.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(ctx, NotifService::class.java))
                .firstOrNull()
        }.getOrNull() ?: return null

        val data = controller.metadata
        val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Tidak diputar"
        val artist = data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = panelCard(ctx, 26)
            setPadding(ctx.dp(16), ctx.dp(12), ctx.dp(16), ctx.dp(8))
        }
        card.addView(TextView(ctx).apply {
            text = if (artist.isEmpty()) title else "$title\n$artist"
            setTextColor(Color.WHITE)
            maxLines = 2
        })
        val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        var isPlaying = playing
        fun button(text: String, action: (TextView) -> Unit) = TextView(ctx).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 24f
            setPadding(0, ctx.dp(8), 0, ctx.dp(8))
            setOnClickListener { action(this) }
        }
        val buttons = LinearLayout(ctx)
        val share = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        buttons.addView(button("⏮") { controller.transportControls.skipToPrevious() }, share)
        buttons.addView(button(if (playing) "⏸" else "▶") {
            if (isPlaying) controller.transportControls.pause() else controller.transportControls.play()
            isPlaying = !isPlaying
            it.text = if (isPlaying) "⏸" else "▶"
        }, LinearLayout.LayoutParams(share))
        buttons.addView(button("⏭") { controller.transportControls.skipToNext() }, LinearLayout.LayoutParams(share))
        card.addView(buttons)
        return card
    }

    private fun toggleTorch() {
        val id = flashId
        if (id == null) {
            toast("HP ini tidak punya senter")
            return
        }
        runCatching { cameraManager.setTorchMode(id, !torchOn) }.onFailure { toast("Senter tidak bisa dinyalakan") }
    }

    private fun toggleDnd(tile: TextView) {
        if (!notificationManager.isNotificationPolicyAccessGranted) {
            open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return
        }
        val off = notificationManager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
        notificationManager.setInterruptionFilter(
            if (off) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        highlight(tile, off)
    }

    private fun toggleRotation(tile: TextView) {
        if (!canWrite()) return
        val auto = Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
        Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (auto) 0 else 1)
        highlight(tile, auto)
    }

    /** Kecerahan dan rotasi butuh izin "Ubah setelan sistem"; kalau belum, buka layarnya. */
    private fun canWrite(): Boolean {
        if (Settings.System.canWrite(ctx)) return true
        open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        return false
    }

    private fun tile(label: String, onClick: (TextView) -> Unit) = TextView(ctx).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        textSize = 11f
        background = panelCard(ctx, 36)
        setOnClickListener { onClick(this) }
        pressable()
    }

    private fun highlight(tile: TextView, on: Boolean) {
        tile.background = panelCard(ctx, 36, if (on) 235 else 46)
        tile.setTextColor(if (on) Color.BLACK else Color.WHITE)
    }

    private fun row(vararg tiles: View) = LinearLayout(ctx).apply {
        val size = (ctx.resources.displayMetrics.widthPixels - ctx.dp(40 + 36)) / 4
        tiles.forEachIndexed { i, tile ->
            addView(tile, LinearLayout.LayoutParams(size, size).apply { marginStart = if (i == 0) 0 else ctx.dp(12) })
        }
        setPadding(0, 0, 0, ctx.dp(12))
        // Tanpa ini ubin berteks dua baris turun mengikuti garis dasar teks.
        isBaselineAligned = false
    }

    private fun slider(max: Int, value: Int, onChange: (Int) -> Unit) = SeekBar(ctx).apply {
        this.max = max
        progress = value
        background = panelCard(ctx, 24)
        setPadding(ctx.dp(20), ctx.dp(16), ctx.dp(20), ctx.dp(16))
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) onChange(value)
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
    }

    private fun block() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = ctx.dp(12) }

    private fun label(text: String) = TextView(ctx).apply {
        this.text = text
        setTextColor(Color.LTGRAY)
        textSize = 12f
        setPadding(ctx.dp(8), 0, 0, ctx.dp(4))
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
}
