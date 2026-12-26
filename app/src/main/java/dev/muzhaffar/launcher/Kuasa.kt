package dev.muzhaffar.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.Executors
import rikka.shizuku.Shizuku

/**
 * Sambungan ke KuasaService lewat Shizuku. Opsional: tanpa Shizuku tidak ada yang berubah dan Beranda tetap jalan.
 * Dipakai dari thread utama saja.
 */
object Kuasa {
    enum class State { TIDAK_TERPASANG, TIDAK_JALAN, BELUM_DIIZINKAN, SIAP }

    private const val FIRST_WAIT = 8_000L
    private const val LAST_WAIT = 300_000L
    private const val SHIZUKU = "moe.shizuku.privileged.api"

    /** Dipanggil di thread utama tiap keadaan berubah. */
    var onChanged: (() -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())

    /** Selama proses Beranda hidup token ini hidup; begitu mati, KuasaService mengembalikan panel bawaan. */
    private val owner = Binder()
    private var app: Context? = null
    private var service: IKuasa? = null
    private var binding = false
    private var wanted = TakeoverFlags.NONE

    /** Prosesnya dibutuhkan untuk saklar atau menutup app, walau tidak ada panel yang dimatikan. */
    private var needed = false
    private val worker = Executors.newSingleThreadExecutor()
    private val camera = Executors.newSingleThreadExecutor()

    /** Bagian bawaan yang sedang benar-benar mati, bukan cuma diminta mati. */
    var held = TakeoverFlags.NONE
        private set
    val holding get() = held != TakeoverFlags.NONE

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            binding = false
            patience = FIRST_WAIT
            main.removeCallbacks(retry)
            service = IKuasa.Stub.asInterface(binder)
            changed()
            watch()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            binding = false
            service = null
            watching = false
            held = TakeoverFlags.NONE
            onChanged?.invoke()
            // Prosesnya mati sendiri: panel bawaan sudah kembali, coba pasang lagi setelah jeda.
            main.postDelayed({ sync() }, 2000)
        }
    }

    fun state(context: Context): State = when {
        !running() -> if (installed(context)) State.TIDAK_JALAN else State.TIDAK_TERPASANG
        !allowed() -> State.BELUM_DIIZINKAN
        else -> State.SIAP
    }

    /** Membuka langkah berikutnya: memasang Shizuku, menjalankannya, atau memberi izin. */
    fun next(context: Context): List<Intent> = when (state(context)) {
        State.TIDAK_TERPASANG -> listOf(
            // Tanpa nama paket, toko bawaan HP bisa merebutnya.
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$SHIZUKU")).setPackage("com.android.vending"),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU"))
        )
        // Pernah ditolak permanen: izinnya hanya bisa dibuka dari dalam Shizuku.
        State.BELUM_DIIZINKAN -> if (runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(true)) manager(context) else emptyList()
        else -> manager(context)
    }

    fun askPermission() {
        runCatching { Shizuku.requestPermission(1) }
    }

    /** Diingat walau belum siap, lalu diterapkan begitu Shizuku tersambung. */
    fun apply(context: Context, flags: TakeoverFlags) {
        if (flags == wanted && flags == held) return
        wanted = flags
        listen(context)
        sync()
    }

    /** Menyiapkan sambungan supaya [ready] secepatnya. Tidak berpengaruh tanpa Shizuku. */
    fun connect(context: Context) {
        needed = true
        listen(context)
        if (service == null) sync()
    }

    val ready get() = service != null

    /** Mengubah saklar. False kalau belum tersambung; hasilnya dikirim ke [done] di thread utama. */
    fun radio(radio: Radio, on: Boolean, done: (Boolean) -> Unit): Boolean = run({ it.radio(radio.name, on) }, done)

    /** Menutup app sungguhan. False kalau belum tersambung. */
    fun closeApp(pkg: String): Boolean = run({ it.closeApp(pkg) }) {}

    // ---- Pengganti aksesibilitas ----

    /** Kuasa sudah mengabari app yang tampil, jadi panel bisa berdiri di atasnya. */
    var watching = false
        private set

    private val news = object : IKabar.Stub() {
        override fun front(pkg: String?, screen: String?) {
            val at = SystemClock.uptimeMillis()
            main.post { Panel.front(pkg, screen, at) }
        }

        override fun edge(action: Int, x: Float, y: Float, at: Long) {
            main.post { onEdge?.invoke(action, x, y, at) }
        }
    }

    /** Sentuhan tepi bawah dari layar sentuhnya langsung, di HP yang menahannya. */
    private var onEdge: ((Int, Float, Float, Long) -> Unit)? = null

    /** [ready] menerima true kalau mulai sekarang sentuhan di sana datang lewat [touch], bukan lewat jendela. */
    fun edge(zone: Int, width: Int, height: Int, touch: ((Int, Float, Float, Long) -> Unit)?, ready: (Boolean) -> Unit = {}) {
        onEdge = touch
        run({ it.edge(zone, width, height) }, ready)
    }

    private fun watch() {
        val target = service ?: return
        run({ it.watch(news) }) { ok ->
            if (service !== target) return@run
            watching = ok
            onChanged?.invoke()
        }
    }

    /** Dikerjakan berurutan di thread sendiri. Tanpa sambungan, tidak terjadi apa-apa. */
    fun ask(task: (IKuasa) -> Boolean) {
        run(task) {}
    }

    /** Seperti [ask], tapi kalau ditolak HP, Kuasa dianggap tidak bisa dipakai dan semua yang bawaan dikembalikan. */
    fun must(task: (IKuasa) -> Boolean) {
        val target = service
        run(task) { ok ->
            if (ok || service !== target) return@run
            watching = false
            onChanged?.invoke()
        }
    }

    fun screenshot(done: (Bitmap?) -> Unit) {
        val target = service ?: return done(null)
        camera.execute {
            val shot = runCatching { target.screenshot()?.let { picture(it) } }.getOrNull()
            main.post { done(shot) }
        }
    }

    @Suppress("DEPRECATION")
    private fun picture(shot: Bundle): Bitmap? {
        shot.classLoader = HardwareBuffer::class.java.classLoader
        val buffer = shot.getParcelable<HardwareBuffer>("buffer") ?: return shot.getParcelable("bitmap")
        val space = ColorSpace.Named.values().getOrElse(shot.getInt("space")) { ColorSpace.Named.SRGB }
        return buffer.use { Bitmap.wrapHardwareBuffer(it, ColorSpace.get(space)) }
    }

    private fun run(task: (IKuasa) -> Boolean, done: (Boolean) -> Unit): Boolean {
        val target = service ?: return false
        worker.execute {
            val ok = runCatching { task(target) }.getOrDefault(false)
            main.post { done(ok) }
        }
        return true
    }

    private fun listen(context: Context) {
        if (app == null) {
            app = context.applicationContext
            Shizuku.addBinderReceivedListenerSticky({ changed() }, main)
            Shizuku.addBinderDeadListener({
                service = null
                watching = false
                held = TakeoverFlags.NONE
                binding = false
                changed()
            }, main)
            Shizuku.addRequestPermissionResultListener({ _, _ -> changed() }, main)
        }
    }

    private fun changed() {
        sync()
        onChanged?.invoke()
    }

    private fun sync() {
        val context = app ?: return
        if (service != null) return send()
        // Prosesnya baru dibuat kalau memang ada pekerjaannya.
        if (binding || (wanted == TakeoverFlags.NONE && !needed) || state(context) != State.SIAP) return
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        val args = Shizuku.UserServiceArgs(ComponentName(context, KuasaService::class.java))
            .daemon(false).tag("kuasa").processNameSuffix("kuasa").version(version)
        binding = runCatching { Shizuku.bindUserService(args, connection) }.isSuccess
        main.removeCallbacks(retry)
        main.postDelayed(retry, patience)
        patience = (patience * 2).coerceAtMost(LAST_WAIT)
    }

    /** Shizuku kadang tidak pernah menjawab, misalnya tepat setelah Beranda diperbarui. Dicoba lagi, makin lama makin jarang. */
    private val retry = Runnable {
        if (service != null) return@Runnable
        binding = false
        sync()
    }
    private var patience = FIRST_WAIT

    private fun send() {
        val done = runCatching { service?.hold(owner, wanted.what, wanted.what2) }.getOrNull() == true
        held = if (done) wanted else TakeoverFlags.NONE
    }

    private fun running() = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    private fun allowed() =
        runCatching { !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
    private fun installed(context: Context) = manager(context).isNotEmpty()
    private fun manager(context: Context) = listOfNotNull(context.packageManager.getLaunchIntentForPackage(SHIZUKU))
}
