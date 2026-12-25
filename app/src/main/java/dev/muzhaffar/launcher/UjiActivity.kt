package dev.muzhaffar.launcher

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Layar uji dari Tahap 1: info perangkat dan tombol ganti home default. Dibuka dari Semua aplikasi. */
class UjiActivity : Activity() {

    private lateinit var infoView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_uji)

        infoView = findViewById(R.id.info)

        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            val pad = (16 * resources.displayMetrics.density).toInt()
            v.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom)
            insets
        }

        findViewById<Button>(R.id.btn_home_settings).setOnClickListener {
            openSafely(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        findViewById<Button>(R.id.btn_settings).setOnClickListener {
            openSafely(Intent(Settings.ACTION_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        infoView.text = infoText(
            release = Build.VERSION.RELEASE,
            sdk = Build.VERSION.SDK_INT,
            navMode = Settings.Secure.getInt(contentResolver, "navigation_mode", -1),
            totalRamBytes = totalRam()
        )
    }

    private fun totalRam(): Long {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return mi.totalMem
    }

    private fun openSafely(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Layar ini tidak tersedia di HP ini", Toast.LENGTH_SHORT).show()
        }
    }
}
