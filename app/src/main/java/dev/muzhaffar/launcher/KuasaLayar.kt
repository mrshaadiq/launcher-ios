package dev.muzhaffar.launcher

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.MessageQueue.OnFileDescriptorEventListener
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.view.Display
import android.view.SurfaceControl
import android.view.SurfaceControlViewHost
import java.io.File
import java.io.FileDescriptor
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Bagian Kuasa yang menyentuh layar. Berjalan di proses shell, jadi boleh menaruh gambar di atas status bar dan
 * kunci asli, memotret layar, dan tahu app yang tampil. Tidak menyimpan dan tidak mengirim apa pun selain ke Beranda.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "BlockedPrivateApi")
class KuasaLayar {

    private val watcher = Handler(HandlerThread("depan").apply { start() }.looper)

    @Volatile private var news: IKabar? = null
    private var watching = false
    private var last: ComponentName? = null

    // ---- App yang tampil ----

    fun watch(news: IKabar) {
        this.news = news
        watcher.post {
            last = null
            if (!watching) watching = runCatching { listen() }.isSuccess
            look()
        }
    }

    /** Yang penting hanya "ada yang berubah", jadi nomor peristiwanya tidak perlu dikenali dan tahan beda versi Android. */
    private fun listen() {
        val type = Class.forName("android.app.ITaskStackListener")
        val ear = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code !in FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
                watcher.post(look)
                watcher.removeCallbacks(again)
                watcher.postDelayed(again, 250)
                return true
            }
        }
        val listener = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ -> if (method.name == "asBinder") ear else null }
        val manager = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!!
        manager.javaClass.getMethod("registerTaskStackListener", type).invoke(manager, listener)
    }

    private val look = Runnable { look() }

    /** Kadang kabarnya datang sebelum layar barunya benar-benar di depan. */
    private val again = Runnable { look() }

    private fun look() {
        val now = runCatching { frontmost() }.getOrNull() ?: return
        if (now == last) return
        last = now
        runCatching { news?.front(now.packageName, now.className) }
    }

    private fun frontmost(): ComponentName? {
        val type = Class.forName("android.app.ActivityTaskManager")
        val manager = type.getMethod("getInstance").invoke(null)
        val tasks = type.getMethod("getTasks", Int::class.java).invoke(manager, 1) as List<*>
        return (tasks.firstOrNull() as? ActivityManager.RunningTaskInfo)?.topActivity
    }

    // ---- Tombol daya ----

    private var buttons = emptyList<FileDescriptor>()

    /** Menu daya sudah atau segera tampil; Beranda menyingkirkan lapisan kuncinya seperti untuk layar penting lain. */
    private val menu = Runnable { runCatching { news?.front("com.android.systemui", "GlobalActions") } }

    fun guard(on: Boolean) {
        watcher.post {
            watcher.removeCallbacks(menu)
            for (fd in buttons) {
                watcher.looper.queue.removeOnFileDescriptorEventListener(fd)
                runCatching { Os.close(fd) }
            }
            buttons = if (on) runCatching { listenButtons() }.getOrDefault(emptyList()) else emptyList()
        }
    }

    /** Layar sentuh juga ada di antara perangkat ini, tapi hanya tombol daya dan volume atas yang dilihat. */
    private fun listenButtons(): List<FileDescriptor> {
        val keys = PowerKeys()
        return File("/dev/input").listFiles().orEmpty().mapNotNull { file ->
            follow(watcher, file.path) { type, code, value, _ -> press(keys.read(type, code, value)) }
        }
    }

    private fun press(press: PowerKeys.Press?) {
        when (press) {
            PowerKeys.Press.WAIT -> watcher.postDelayed(menu, HELD)
            PowerKeys.Press.CANCEL -> watcher.removeCallbacks(menu)
            PowerKeys.Press.MENU -> watcher.post(menu)
            null -> {}
        }
    }

    // ---- Tepi bawah ----

    private val toucher by lazy { Handler(HandlerThread("sentuh").apply { start() }.looper) }
    private var screens = emptyList<FileDescriptor>()

    /**
     * XOS menahan sentuhan di tepi bawah sampai launcher bawaannya memutuskan, lalu membuang gerakannya. Karena gestur
     * bawaannya mati, keputusan itu tidak pernah datang. Layar sentuhnya dibaca langsung, tanpa mengubah aturan XOS.
     */
    private val withheld by lazy {
        runCatching { Class.forName("android.hardware.input.IInputManager").methods.any { it.name == "setSwipeUpChannelRegion" } }.getOrDefault(false)
    }

    @Synchronized
    fun edge(zone: Int, width: Int, height: Int): Boolean {
        for (fd in screens) {
            toucher.looper.queue.removeOnFileDescriptorEventListener(fd)
            runCatching { Os.close(fd) }
        }
        screens = emptyList()
        if (zone <= 0 || !withheld) return false
        val listing = ProcessBuilder("getevent", "-p").redirectErrorStream(true).start().inputStream.use { it.readBytes().decodeToString() }
        screens = touchScreens(listing).mapNotNull { screen ->
            val reader = TouchReader(screen.maxX, screen.maxY, width, height, zone)
            follow(toucher, screen.path) { type, code, value, at ->
                reader.read(type, code, value)?.let { news?.edge(it.action, it.x, it.y, at) }
            }
        }
        return screens.isNotEmpty()
    }

    /** Membaca satu perangkat input selama masih tersambung. Null kalau tidak boleh dibuka. */
    private fun follow(thread: Handler, path: String, onEvent: (Int, Int, Int, Long) -> Unit): FileDescriptor? {
        val fd = runCatching { Os.open(path, OsConstants.O_RDONLY or OsConstants.O_NONBLOCK, 0) }.getOrNull() ?: return null
        val size = if (Process.is64Bit()) 24 else 16
        val bytes = ByteBuffer.allocate(size * 64).order(ByteOrder.nativeOrder())
        thread.looper.queue.addOnFileDescriptorEventListener(fd, OnFileDescriptorEventListener.EVENT_INPUT) { _, _ ->
            bytes.clear()
            // Perangkatnya dicabut: berhenti mendengarkan yang satu ini saja.
            val count = runCatching { Os.read(fd, bytes) }.getOrDefault(0)
            val now = SystemClock.uptimeMillis()
            val clock = System.currentTimeMillis()
            for (at in 0..count - size step size) runCatching {
                // Waktu dari kernel: saat HP sibuk kejadiannya datang menumpuk, dan kecepatan jarinya harus tetap benar.
                val time = if (size == 24) bytes.getLong(at) * 1000 + bytes.getLong(at + 8) / 1000
                    else bytes.getInt(at) * 1000L + bytes.getInt(at + 4) / 1000
                val age = (clock - time).takeIf { it in 0..2000 } ?: 0
                onEvent(bytes.getShort(at + size - 8).toInt(), bytes.getShort(at + size - 6).toInt(), bytes.getInt(at + size - 4), now - age)
            }
            if (count > 0) OnFileDescriptorEventListener.EVENT_INPUT else 0
        }
        return fd
    }

    // ---- Lapisan ----

    private val layers = HashMap<Int, SurfaceControl>()

    /**
     * Android menolak jendela dari proses yang bukan app, jadi gambar dan penerima sentuhannya tetap milik Beranda.
     * Di sini hanya dibuatkan induk di susunan layar, di atas status bar dan kunci asli.
     */
    @Synchronized
    fun place(slot: Int, content: Bundle?, y: Int, visible: Boolean) {
        val old = layers.remove(slot)
        if (content != null) {
            content.classLoader = SurfaceControlViewHost::class.java.classLoader
            @Suppress("DEPRECATION")
            val given = content.getParcelable<SurfaceControlViewHost.SurfacePackage>("surface")!!
            val child = given.javaClass.getMethod("getSurfaceControl").invoke(given) as SurfaceControl
            val parent = SurfaceControl.Builder().setName("Beranda $slot").build()
            SurfaceControl.Transaction().use { t ->
                t.javaClass.getMethod("setLayerStack", SurfaceControl::class.java, Int::class.java).invoke(t, parent, 0)
                // Dianggap setara bilah navigasi, supaya app di bawahnya tidak mengira ditutupi app asing.
                runCatching { t.javaClass.getMethod("setTrustedOverlay", SurfaceControl::class.java, Boolean::class.java).invoke(t, parent, true) }
                t.setLayer(parent, TOP + slot).setPosition(parent, 0f, y.toFloat()).setVisibility(parent, visible)
                    .reparent(child, parent).setVisibility(child, true).apply()
            }
            layers[slot] = parent
        }
        old?.let { drop(it) }
    }

    @Synchronized
    fun show(slot: Int, visible: Boolean) {
        val layer = layers.getValue(slot)
        SurfaceControl.Transaction().use { it.setVisibility(layer, visible).apply() }
    }

    private fun drop(layer: SurfaceControl) {
        SurfaceControl.Transaction().use { it.setVisibility(layer, false).reparent(layer, null).apply() }
        layer.release()
    }

    /** Beranda mati: tidak boleh ada gambar yang tertinggal. */
    @Synchronized
    fun clear() {
        news = null
        guard(false)
        runCatching { edge(0, 0, 0) }
        layers.values.forEach { drop(it) }
        layers.clear()
    }

    // ---- Potret layar ----

    fun screenshot(): Bundle? {
        val shot = runCatching { capture() }.getOrNull() ?: return raw()?.let { Bundle().apply { putParcelable("bitmap", it) } }
        val type = shot.javaClass
        if (type.getMethod("containsSecureLayers").invoke(shot) as Boolean) return null
        return Bundle().apply {
            putParcelable("buffer", type.getMethod("getHardwareBuffer").invoke(shot) as HardwareBuffer)
            putInt("space", (type.getMethod("getColorSpace").invoke(shot) as? ColorSpace)?.id ?: 0)
        }
    }

    /** Android 14 ke atas. Nama kelasnya berganti di Android 17. */
    private fun capture(): Any? {
        if (Build.VERSION.SDK_INT < 34) return null
        val type = runCatching { Class.forName("android.window.ScreenCaptureInternal\$CaptureArgs") }
            .getOrElse { Class.forName("android.window.ScreenCapture\$CaptureArgs") }.name.substringBefore('$')
        val listener = Class.forName(type).getMethod("createSyncCaptureListener").invoke(null)!!
        val manager = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null)!!
        manager.javaClass.getMethod("captureDisplay", Int::class.java, Class.forName("$type\$CaptureArgs"), Class.forName("$type\$ScreenCaptureListener"))
            .invoke(manager, Display.DEFAULT_DISPLAY, null, listener)
        return Class.forName("$type\$SynchronousScreenCaptureListener").getMethod("getBuffer").invoke(listener)
    }

    /** Lebih lambat, tapi ada di semua versi: 16 byte kepala, lalu pikselnya. */
    private fun raw(): Bitmap? = runCatching {
        val data = ProcessBuilder("screencap").start().inputStream.use { it.readBytes() }
        val head = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val width = head.int
        val height = head.int
        val skip = data.size - width * height * 4
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(ByteBuffer.wrap(data, skip, data.size - skip).slice()) }
    }.getOrNull()

    private companion object {
        /** Jauh di atas susunan milik Android. */
        const val TOP = 2_000_000

        /** Tombol daya ditekan selama ini berarti ditahan, bukan mematikan layar. */
        const val HELD = 350L
    }
}
