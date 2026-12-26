package dev.muzhaffar.launcher

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.View

/**
 * Bukan pengaman: hanya memanggil kunci asli Android. Di HP dengan PIN, layar ini cuma jembatan dari
 * lapisan kunci (PanelService) ke PIN asli. Di HP tanpa PIN, layar ini sendiri yang menjadi layar kunci.
 */
class LockActivity : Activity() {

    companion object {
        private const val ASK = "ask"

        fun intent(context: Context, ask: Boolean): Intent =
            Intent(context, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(ASK, ask)
    }

    private var lock: LockView? = null
    private var asked = false
    private var askedAt = 0L
    private var retries = 0
    private val asking get() = intent.getBooleanExtra(ASK, false)
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    /** Kunci asli terbuka tanpa lewat layar ini, misalnya dengan sidik jari. */
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = leaveIfUnlocked()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
        setShowWhenLocked(true)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        build()
        hideStatusBar()
    }

    private fun build() {
        lock?.stop()
        lock = if (asking) null else LockView(this, showText = !keyguard.isDeviceSecure, throwAway = !keyguard.isDeviceSecure) { unlock() }
        setContentView(lock ?: View(this).apply { background = BitmapDrawable(resources, Wallpaper.sharp(this@LockActivity)) })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        asked = false
        retries = 0
        build()
        lock?.start()
    }

    override fun onStart() {
        super.onStart()
        lock?.start()
    }

    override fun onStop() {
        lock?.stop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        leaveIfUnlocked()
        if (asking) askSoon()
    }

    /** PIN diminta setelah layar ini benar-benar tampil; terlalu awal, Android membatalkannya. */
    private fun askSoon() {
        window.decorView.removeCallbacks(ask)
        window.decorView.postDelayed(ask, 200)
    }

    private val ask = Runnable {
        if (!asked && !isFinishing) {
            asked = true
            askedAt = SystemClock.uptimeMillis()
            unlock()
        }
    }

    override fun onDestroy() {
        unregisterReceiver(unlocked)
        super.onDestroy()
    }

    /** HP tanpa PIN tidak punya kunci asli yang bisa ditunggu, jadi di sana hanya geseran yang menutup. */
    private fun leaveIfUnlocked() {
        if (keyguard.isDeviceSecure && !keyguard.isKeyguardLocked && getSystemService(PowerManager::class.java).isInteractive) leave()
    }

    private fun unlock() {
        if (!keyguard.isKeyguardLocked) {
            leave()
            return
        }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = leave()
            override fun onDismissCancelled() = cancelled()
            override fun onDismissError() = cancelled()
        })
        // Jendela ini sudah tampil; lapisan di atasnya boleh pergi supaya PIN asli kelihatan.
        if (asking) PanelService.hideLock()
    }

    private fun cancelled() {
        // Dibatalkan secepat ini berarti oleh sistem, bukan oleh pengguna.
        if (asking && retries < 3 && SystemClock.uptimeMillis() - askedAt < 400) {
            retries++
            asked = false
            askSoon()
            return
        }
        if (asking) {
            PanelService.showLock()
            leave()
        } else lock?.settleBack()
    }

    private fun leave() {
        if (isFinishing) return
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.hold, R.anim.fade_out)
    }

    @Deprecated("Back tidak menutup layar kunci")
    override fun onBackPressed() {
        if (asking) cancelled()
    }
}
