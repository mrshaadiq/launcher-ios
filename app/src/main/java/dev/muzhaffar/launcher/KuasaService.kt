package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Berjalan di prosesnya sendiri dengan hak shell, bukan di dalam aplikasi. Penonaktifan dititipkan atas nama
 * token milik proses ini: begitu prosesnya mati karena sebab apa pun, Android mengembalikan panel bawaan.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi")
class KuasaService : IKuasa.Stub() {

    init {
        KuasaNama.forget()
    }

    private val layar by lazy { KuasaLayar() }
    private val token = Binder()
    private var owner: IBinder? = null

    /** Beranda mati: kembalikan semuanya. */
    private val ownerGone = IBinder.DeathRecipient {
        runCatching { apply(0, 0) }
        runCatching { layar.clear() }
    }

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

    override fun radio(name: String, on: Boolean): Boolean = runCatching { shell(Radio.valueOf(name).command(on)) }.getOrDefault(false)

    private fun output(command: List<String>): String =
        ProcessBuilder(command).redirectErrorStream(true).start().inputStream.use { it.readBytes().decodeToString() }

    private fun shell(command: List<String>): Boolean {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        process.inputStream.use { it.readBytes() }
        return process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0
    }

    override fun closeApp(pkg: String): Boolean = runCatching {
        val manager = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!!
        val recents = manager.javaClass.getMethod("getRecentTasks", Int::class.java, Int::class.java, Int::class.java)
            .invoke(manager, 100, ActivityManager.RECENT_WITH_EXCLUDED, 0)!!
        val tasks = recents.javaClass.getMethod("getList").invoke(recents) as List<*>
        val remove = manager.javaClass.getMethod("removeTask", Int::class.java)
        tasks.filterIsInstance<ActivityManager.RecentTaskInfo>()
            .filter { it.baseIntent.component?.packageName == pkg }
            .map { remove.invoke(manager, it.taskId) as Boolean }
            .also { settle(pkg) }
            .let { it.isNotEmpty() && it.all { done -> done } }
    }.getOrDefault(false)

    /** Task yang dihapus belum tentu mematikan prosesnya. Yang dimatikan hanya proses latar; musik dan alarm tetap jalan. */
    private fun settle(pkg: String) {
        thread(isDaemon = true) {
            // Android butuh beberapa detik sebelum menganggapnya proses latar, jadi dicoba beberapa kali.
            // App yang sempat dibuka lagi tidak ikut mati, karena sudah bukan proses latar.
            val before = output(listOf("pidof", pkg)).trim()
            repeat(14) {
                if (before.isEmpty() || output(listOf("pidof", pkg)).trim() != before) return@thread
                Thread.sleep(1500)
                shell(listOf("cmd", "activity", "kill", "--user", "0", pkg))
            }
        }
    }

    override fun watch(news: IKabar): Boolean = runCatching { layar.watch(news) }.isSuccess

    override fun screenshot(): Bundle? = runCatching { layar.screenshot() }.getOrNull()

    override fun goHome(): Boolean =
        shell(listOf("cmd", "activity", "start", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME"))

    override fun powerMenu(): Boolean = runCatching {
        val windows = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null)!!
        windows.javaClass.getMethod("showGlobalActions").invoke(windows)
    }.isSuccess || shell(listOf("input", "keyevent", "--longpress", "POWER"))

    override fun place(slot: Int, content: Bundle?, y: Int, visible: Boolean): Boolean =
        runCatching { layar.place(slot, content, y, visible) }.onFailure { Log.w("Kuasa", "place", it) }.isSuccess

    override fun show(slot: Int, visible: Boolean): Boolean = runCatching { layar.show(slot, visible) }.isSuccess

    override fun guard(on: Boolean): Boolean = runCatching { layar.guard(on) }.isSuccess

    override fun edge(zone: Int, width: Int, height: Int): Boolean =
        runCatching { layar.edge(zone, width, height) }.onFailure { Log.w("Kuasa", "edge", it) }.getOrDefault(false)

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
