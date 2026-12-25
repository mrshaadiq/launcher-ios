package dev.muzhaffar.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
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

        content.addView(section("Tampilan"))
        val card3 = card()
        card3.addView(action("Ganti wallpaper") { openSafely(Intent(Intent.ACTION_SET_WALLPAPER)) })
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
