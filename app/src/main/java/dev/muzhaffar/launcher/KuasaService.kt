package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.os.Binder
import android.os.IBinder
import kotlin.system.exitProcess

/**
 * Berjalan di prosesnya sendiri dengan hak shell, bukan di dalam aplikasi. Penonaktifan dititipkan atas nama
 * token milik proses ini: begitu prosesnya mati karena sebab apa pun, Android mengembalikan panel bawaan.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi")
class KuasaService : IKuasa.Stub() {

    private val token = Binder()
    private var owner: IBinder? = null

    /** Beranda mati: kembalikan semuanya. */
    private val ownerGone = IBinder.DeathRecipient { runCatching { apply(0, 0) } }

    private val statusBar: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "statusbar") as IBinder
        Class.forName("com.android.internal.statusbar.IStatusBarService\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    @Synchronized
    override fun hold(owner: IBinder, what: Int, what2: Int): Boolean {
        if (this.owner !== owner) {
            this.owner?.unlinkToDeath(ownerGone, 0)
            // Pemilik yang sudah mati melempar di sini, jadi tidak ada yang sempat dimatikan.
            owner.linkToDeath(ownerGone, 0)
            this.owner = owner
        }
        // Ditolak separuh jalan: jangan tinggalkan panel bawaan mati sebagian.
        return runCatching { apply(what, what2) }.onFailure { runCatching { apply(0, 0) } }.isSuccess
    }

    override fun destroy() {
        runCatching { apply(0, 0) }
        exitProcess(0)
    }

    @Synchronized
    private fun apply(what: Int, what2: Int) {
        call("disable", what)
        call("disable2", what2)
    }

    private fun call(name: String, flags: Int) {
        statusBar.javaClass.getMethod(name, Int::class.java, IBinder::class.java, String::class.java)
            .invoke(statusBar, flags, token, "com.android.shell")
    }
}
