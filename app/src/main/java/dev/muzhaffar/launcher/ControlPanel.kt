package dev.muzhaffar.launcher

import android.app.Notification
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/**
 * Isi panel pusat kontrol: senter, volume, pintasan Wi-Fi dan Bluetooth, dan daftar notifikasi.
 * Dibuka dari PanelService. Pemanggil memanggil start() saat tampil dan stop() saat ditutup.
 */
class ControlPanel(private val ctx: Context, private val onClose: () -> Unit) {

    private val cameraManager = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val flashId: String? = try {
        cameraManager.cameraIdList.firstOrNull {
            cameraManager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (e: CameraAccessException) {
        null
    }

    private var torchOn = false
    private val torchButton = Button(ctx)
    private val notifList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == flashId) {
                torchOn = enabled
                updateTorchText()
            }
        }
    }

    val root: View = build()

    fun start() {
        if (flashId != null) cameraManager.registerTorchCallback(ctx.mainExecutor, torchCallback)
        NotifService.onChanged = { refreshNotifications() }
        refreshNotifications()
    }

    fun stop() {
        if (flashId != null) cameraManager.unregisterTorchCallback(torchCallback)
        NotifService.onChanged = null
    }

    private fun build(): View {
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(48), dp(20), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.argb(230, 28, 28, 30))
                cornerRadii = floatArrayOf(dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), 0f, 0f, 0f, 0f)
            }
        }

        column.addView(title("Pusat kontrol"))

        val tiles = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        torchButton.setOnClickListener { toggleTorch() }
        tiles.addView(tile(torchButton))
        tiles.addView(tile(Button(ctx).apply {
            text = "Wi-Fi"
            setOnClickListener { openSafely(Settings.Panel.ACTION_WIFI) }
        }))
        tiles.addView(tile(Button(ctx).apply {
            text = "Bluetooth"
            setOnClickListener { openSafely(Settings.ACTION_BLUETOOTH_SETTINGS) }
        }))
        column.addView(tiles)
        if (flashId == null) torchButton.isEnabled = false
        updateTorchText()

        column.addView(label("Volume"))
        column.addView(SeekBar(ctx).apply {
            max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })

        column.addView(label("Notifikasi"))
        val scroll = ScrollView(ctx).apply {
            addView(notifList, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        column.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        column.addView(Button(ctx).apply {
            text = "Tutup"
            setOnClickListener { onClose() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })

        return column
    }

    private fun toggleTorch() {
        val id = flashId ?: return
        try {
            cameraManager.setTorchMode(id, !torchOn)
        } catch (e: CameraAccessException) {
            Toast.makeText(ctx, "Senter tidak bisa dinyalakan", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateTorchText() {
        torchButton.text = if (torchOn) "Senter: nyala" else "Senter"
    }

    private fun refreshNotifications() {
        notifList.removeAllViews()
        val items = NotifService.active.values.toList().asReversed()
        if (items.isEmpty()) {
            notifList.addView(TextView(ctx).apply {
                text = "Tidak ada notifikasi"
                setTextColor(Color.GRAY)
                setPadding(0, dp(8), 0, dp(8))
            })
            return
        }
        for (sbn in items) {
            val title = sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body = sbn.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            notifList.addView(TextView(ctx).apply {
                text = if (body.isEmpty()) title else "$title\n$body"
                setTextColor(Color.WHITE)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    setColor(Color.argb(60, 255, 255, 255))
                    cornerRadius = dp(14).toFloat()
                }
                setOnClickListener {
                    try {
                        sbn.notification.contentIntent?.send()
                    } catch (e: Exception) {
                        Toast.makeText(ctx, "Notifikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
                    }
                }
                setOnLongClickListener {
                    NotifService.dismiss(sbn.key)
                    true
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
        }
    }

    private fun title(text: String) = TextView(ctx).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        setPadding(0, 0, 0, dp(12))
    }

    private fun label(text: String) = TextView(ctx).apply {
        this.text = text
        setTextColor(Color.GRAY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun tile(button: Button): View {
        button.isAllCaps = false
        button.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(4), 0, dp(4), 0)
        }
        return button
    }

    private fun openSafely(action: String) {
        try {
            ctx.startActivity(android.content.Intent(action).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(ctx, "Layar ini tidak tersedia di HP ini", Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()
}
