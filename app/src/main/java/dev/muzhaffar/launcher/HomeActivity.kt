package dev.muzhaffar.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.app.Activity
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class HomeActivity : Activity() {

    private lateinit var infoView: TextView
    private lateinit var appList: ListView
    private var apps: List<LauncherActivityInfo> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        infoView = findViewById(R.id.info)
        appList = findViewById(R.id.app_list)

        // Padding dihitung di sini, bukan lewat fitsSystemWindows: fitsSystemWindows
        // menimpa android:padding dengan inset sistem, jadi padding 16dp hilang.
        val basePad = (16 * resources.displayMetrics.density).toInt()
        findViewById<LinearLayout>(R.id.root).setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(
                basePad + bars.left,
                basePad + bars.top,
                basePad + bars.right,
                basePad + bars.bottom
            )
            insets
        }

        findViewById<Button>(R.id.btn_home_settings).setOnClickListener {
            openSafely(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        findViewById<Button>(R.id.btn_settings).setOnClickListener {
            openSafely(Intent(Settings.ACTION_SETTINGS))
        }

        appList.setOnItemClickListener { _, _, position, _ ->
            val info = apps[position]
            try {
                val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
                launcherApps.startMainActivity(info.componentName, info.user, null, null)
            } catch (e: Exception) {
                Toast.makeText(this, "Aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            }
        }

        loadApps()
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

    // Tombol Kembali sengaja tidak melakukan apa-apa, supaya layar ini tetap di depan.
    @Deprecated("Tombol Kembali dikosongkan untuk layar uji")
    override fun onBackPressed() {
        // sengaja kosong
    }

    private fun loadApps() {
        val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        apps = launcherApps.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != packageName }
            .sortedBy { it.label.toString().lowercase() }

        appList.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            apps.map { it.label.toString() }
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
