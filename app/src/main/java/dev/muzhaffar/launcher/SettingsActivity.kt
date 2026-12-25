package dev.muzhaffar.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.widget.SeekBar
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Halaman Settings bergaya iOS: kartu-kartu berisi baris pengaturan. Sebagian besar membuka layar Android asli. */
class SettingsActivity : Activity() {

    private companion object {
        const val REQ_WALLPAPER = 1
    }

    private lateinit var panelStatus: TextView
    private lateinit var notifStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        content.addView(title("Pengaturan"))

        content.addView(section("Pusat kontrol"))
        val card1 = card()
        card1.addView(row("Aktif", Switch(this).apply {
            isChecked = Prefs.panelEnabled(this@SettingsActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setPanelEnabled(this@SettingsActivity, on) }
        }))
        panelStatus = valueText()
        card1.addView(line("Izin aksesibilitas", panelStatus))
        card1.addView(action("Buka pengaturan aksesibilitas") { openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        content.addView(card1)
        content.addView(hint("Pusat kontrol dibuka dengan menggeser dari bawah status bar. Kalau izin aksesibilitas mati, geseran ini tidak berfungsi."))

        content.addView(section("Notifikasi"))
        val card2 = card()
        notifStatus = valueText()
        card2.addView(line("Akses notifikasi", notifStatus))
        card2.addView(action("Buka akses notifikasi") { openSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
        content.addView(card2)

        content.addView(section("Layar kunci"))
        val lockCard = card()
        lockCard.addView(row("Tampilan kunci Beranda", Switch(this).apply {
            isChecked = Prefs.lockEnabled(this@SettingsActivity)
            setOnCheckedChangeListener { _, on ->
                Prefs.get(this@SettingsActivity).edit().putBoolean(Prefs.LOCK_ENABLED, on).apply()
            }
        }))
        content.addView(lockCard)
        content.addView(hint("Hanya tampilan. PIN atau sidik jari asli tetap dipakai. Butuh izin aksesibilitas."))

        content.addView(section("Tampilan"))
        val card3 = card()
        card3.addView(action("Ganti wallpaper") { pickWallpaper() })
        card3.addView(TextView(this).apply {
            text = "Kaca: bening ↔ pekat"
            setTextColor(Color.WHITE)
            setPadding(dp(16), dp(8), dp(16), 0)
        })
        card3.addView(SeekBar(this).apply {
            max = 60
            progress = Prefs.glassTint(this@SettingsActivity)
            setPadding(dp(24), dp(8), dp(24), dp(16))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) Prefs.get(this@SettingsActivity).edit().putInt(Prefs.GLASS_TINT, value).apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })
        content.addView(card3)

        content.addView(section("Lainnya"))
        val card4 = card()
        card4.addView(action("Info uji") { startActivity(Intent(this, UjiActivity::class.java)) })
        card4.addView(action("Buka Settings Android") { openSafely(Intent(Settings.ACTION_SETTINGS)) })
        content.addView(card4)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(content)
        }
        setContentView(scroll)

        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        panelStatus.text = if (accessibilityOn()) "Aktif" else "Mati"
        notifStatus.text = if (notificationOn()) "Aktif" else "Mati"
    }

    private fun accessibilityOn(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val me = ComponentName(this, PanelService::class.java).flattenToString()
        return enabled.split(':').any { it == me }
    }

    private fun notificationOn(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        val me = ComponentName(this, NotifService::class.java).flattenToString()
        return enabled.split(':').any { it == me }
    }

    /** Pemilih foto Android, tanpa izin akses file. */
    private fun pickWallpaper() {
        val intent = if (Build.VERSION.SDK_INT >= 33) {
            Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*")
        } else {
            Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
        }
        try {
            startActivityForResult(intent, REQ_WALLPAPER)
        } catch (e: Exception) {
            Toast.makeText(this, "Pemilih foto tidak tersedia di HP ini", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Dipakai untuk pemilih foto")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != REQ_WALLPAPER || resultCode != RESULT_OK || uri == null) return
        Toast.makeText(this, "Memasang wallpaper…", Toast.LENGTH_SHORT).show()
        val app = applicationContext
        Thread {
            val ok = runCatching { Wallpaper.set(app, uri) }.isSuccess
            runOnUiThread {
                Toast.makeText(app, if (ok) "Wallpaper terpasang" else "Gambar tidak bisa dipakai", Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private fun openSafely(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Layar ini tidak tersedia di HP ini", Toast.LENGTH_SHORT).show()
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.rgb(28, 28, 30))
            cornerRadius = dp(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        }
    }

    private fun row(label: String, control: View): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(12))
        addView(TextView(this@SettingsActivity).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(control)
    }

    private fun line(label: String, value: TextView): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(12))
        addView(TextView(this@SettingsActivity).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(value)
    }

    private fun action(label: String, onClick: () -> Unit): View = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun valueText() = TextView(this).apply {
        setTextColor(Color.GRAY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
    }

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        setPadding(dp(4), dp(8), 0, dp(16))
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text.uppercase()
        setTextColor(Color.GRAY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(8), dp(16), 0, dp(6))
    }

    private fun hint(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(Color.GRAY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(8), 0, dp(8), dp(8))
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
