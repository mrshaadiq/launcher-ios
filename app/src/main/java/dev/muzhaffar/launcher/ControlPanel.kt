package dev.muzhaffar.launcher

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.widget.ImageView
import android.text.TextUtils
import android.provider.AlarmClock
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.nfc.NfcManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * Pusat kontrol bergaya iOS. Tiap modul kaca cair yang mengambil gambar dari potret layar yang diburamkan.
 * Tahan kartu konektivitas untuk membentangkannya.
 */
class ControlPanel(
    private val ctx: Context,
    /** Null kalau potret layar gagal; modul memakai warna rata. */
    private val glass: GlassSource?,
    private val onPower: () -> Unit,
    private val onClose: () -> Unit
) : PanelContent {

    private val cameraManager = ctx.getSystemService(CameraManager::class.java)
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val notificationManager = ctx.getSystemService(NotificationManager::class.java)

    private val flashId: String? = runCatching {
        cameraManager.cameraIdList.firstOrNull {
            cameraManager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    private var torchOn = false
    private var torchButton: ImageView? = null
    private val rows = ArrayList<View>()
    private val status by lazy { StatusBar(ctx) }
    private lateinit var column: LinearLayout
    private var expanded: View? = null
    override val busy get() = expanded != null

    /** Satu kolom grid: empat kolom dengan tiga celah di dalam tepi 24dp. */
    private val gap = ctx.dp(16)
    private val unit = (ctx.resources.displayMetrics.widthPixels - ctx.dp(74) - 3 * ctx.dp(16)) / 4
    private val double = unit * 2 + gap

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == flashId) {
                torchOn = enabled
                torchButton?.let { paint(it, enabled, Color.WHITE, ORANGE) }
            }
        }
    }

    override val root: FrameLayout by lazy { FrameLayout(ctx).apply { addView(buildControls()) } }

    override fun start() {
        if (flashId != null) cameraManager.registerTorchCallback(ctx.mainExecutor, torchCallback)
        controller?.registerCallback(mediaCallback)
        Kuasa.connect(ctx)
        for (t in toggles) if (t.key != null) ctx.contentResolver.registerContentObserver(Settings.Global.getUriFor(t.key), false, radioObserver)
    }

    override fun stop() {
        if (flashId != null) cameraManager.unregisterTorchCallback(torchCallback)
        controller?.unregisterCallback(mediaCallback)
        ctx.contentResolver.unregisterContentObserver(radioObserver)
    }

    /** Baris modul mekar beruntun dari atas; ditarik lewat batas, jaraknya meregang. */
    override fun step(t: Float) {
        val s = mix(0.82f, 1f, t.coerceIn(0f, 1f))
        rows.forEachIndexed { i, row ->
            row.translationY = (t - 1f) * ctx.dp(48 + i * 26)
            row.scaleX = s
            row.scaleY = s
            row.alpha = part(t, 0.1f + i * 0.05f, 0.7f + i * 0.05f)
        }
    }

    private fun buildControls(): View {
        column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(ctx.dp(37), 0, ctx.dp(37), 0)
        }
        column.addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.statusBarHeight()).apply {
            marginStart = -ctx.dp(37)
            marginEnd = -ctx.dp(37)
        })
        val top = LinearLayout(ctx).apply { clipChildren = false }
        val small = { LinearLayout.LayoutParams(ctx.dp(34), ctx.dp(34)) }
        top.addView(corner(R.drawable.ic_cc_plus, "Atur pusat kontrol") { open(Intent(ctx, SettingsActivity::class.java)) }, small())
        top.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(corner(R.drawable.ic_cc_power, "Daya") { onPower() }, small())
        // Baris pertama modul mulai di 132dp seperti di kit.
        column.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(34)).apply {
            topMargin = maxOf(ctx.dp(8), ctx.dp(132) - ctx.statusBarHeight() - ctx.dp(34 + 26))
            bottomMargin = ctx.dp(26)
        })
        column.addView(line(connectivity(), media()))

        val rotate = round(R.drawable.ic_cc_rotate, "Kunci rotasi") { toggleRotation(it) }
        paint(rotate, Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0, Color.WHITE, RED)
        val torch = round(R.drawable.ic_cc_torch, "Senter") { toggleTorch() }
        torchButton = torch
        val left = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        left.addView(line(rotate to unit, torch to unit))
        left.addView(focus(), LinearLayout.LayoutParams(double, unit).apply { topMargin = gap })

        val brightness = VerticalSlider(
            ctx, R.drawable.ic_cc_sun, Tokens.YELLOW, 255,
            Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        ) { value ->
            if (canWrite()) {
                Settings.System.putInt(
                    ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, maxOf(1, value))
            }
        }
        val volume = VerticalSlider(
            ctx, R.drawable.ic_cc_volume, Tokens.BLUE,
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        ) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) }
        for (slider in listOf(brightness, volume)) slider.background = module(slider, unit * 0.49f)
        val right = LinearLayout(ctx).apply { clipChildren = false }
        right.addView(brightness, LinearLayout.LayoutParams(unit, double))
        right.addView(volume, LinearLayout.LayoutParams(unit, double).apply { marginStart = gap })
        column.addView(line(left to double, right to double), below())

        column.addView(line(
            round(R.drawable.ic_cc_timer, "Timer") { open(Intent(AlarmClock.ACTION_SHOW_TIMERS)) } to unit,
            round(R.drawable.ic_cc_calculator, "Kalkulator") {
                open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
            } to unit,
            round(R.drawable.ic_cc_camera, "Kamera") { open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) } to unit
        ), below())
        for (i in 1 until column.childCount) rows += column.getChildAt(i)
        return column
    }

    /** Tombol kecil di pojok atas, tanpa warna aktif. */
    private fun corner(icon: Int, name: String, onClick: () -> Unit) = ImageView(ctx).apply {
        setImageResource(icon)
        contentDescription = name
        setPadding(ctx.dp(8), ctx.dp(8), ctx.dp(8), ctx.dp(8))
        background = module(this, ctx.dp(17).toFloat())
        setOnClickListener { onClick() }
        pressable(1.15f)
    }

    private fun module(view: View, radius: Float): Drawable =
        if (glass == null) panelCard(ctx, (radius / ctx.dp(1)).toInt(), Tokens.GLASS_MEDIUM)
        else GlassDrawable(view, radius, 0.13f) { glass }

    /** [on] null berarti keadaannya tidak diketahui. [radio] diisi kalau bisa diubah langsung lewat Kuasa. */
    private class Toggle(
        val icon: Int, val name: String, on: Boolean?, val color: Int, val intent: Intent,
        val radio: Radio? = null, val key: String? = null
    ) {
        /** Tombol kecil dan versi bentangnya sama-sama ikut berubah. */
        val faces = ArrayList<(Boolean?) -> Unit>()
        var on: Boolean? = on
            set(value) {
                if (field == value) return
                field = value
                faces.forEach { it(value) }
            }
    }

    private fun global(key: String) = runCatching { Settings.Global.getInt(ctx.contentResolver, key, 0) }.getOrDefault(0)

    /** Keadaan asli dari sistem, juga kalau diubah dari tempat lain atau perintahnya ternyata gagal. */
    private fun readRadios() {
        for (t in toggles) if (t.key != null) t.on = radioOn(global(t.key))
    }

    private val radioObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            readRadios()
            // Sambungannya baru benar-benar putus atau jadi beberapa saat setelah setelannya berubah.
            for (wait in longArrayOf(300, 1500, 4000)) status.postInvalidateDelayed(wait)
        }
    }

    private val toggles: List<Toggle> by lazy {
        fun on(key: String) = radioOn(global(key))
        listOf(
            Toggle(R.drawable.ic_cc_airplane, "Mode Pesawat", on(Settings.Global.AIRPLANE_MODE_ON), ORANGE,
                Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Radio.PESAWAT, Settings.Global.AIRPLANE_MODE_ON),
            Toggle(R.drawable.ic_cc_data, "Data Seluler", on("mobile_data"), GREEN,
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)),
            Toggle(R.drawable.ic_cc_wifi, "Wi-Fi", on(Settings.Global.WIFI_ON), BLUE, Intent(Settings.Panel.ACTION_WIFI),
                Radio.WIFI, Settings.Global.WIFI_ON),
            Toggle(R.drawable.ic_cc_bluetooth, "Bluetooth", on(Settings.Global.BLUETOOTH_ON), BLUE,
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS), Radio.BLUETOOTH, Settings.Global.BLUETOOTH_ON),
            Toggle(R.drawable.ic_cc_nfc, "NFC", ctx.getSystemService(NfcManager::class.java)?.defaultAdapter?.isEnabled == true, BLUE,
                Intent(Settings.Panel.ACTION_NFC)),
            Toggle(R.drawable.ic_cc_hotspot, "Hotspot", hotspotOn(sharedConnections(ctx)), GREEN, Intent(Settings.ACTION_WIRELESS_SETTINGS))
        )
    }

    private fun toggleButton(t: Toggle) = round(t.icon, t.name) { flip(t) }.also { view ->
        val show = { on: Boolean? -> paint(view, on == true, t.color, Color.WHITE, inCard = true) }
        show(t.on)
        t.faces += show
    }

    /** Langsung berubah kalau Kuasa tersambung, selain itu membuka layar sistemnya. */
    private fun flip(t: Toggle) {
        val next = t.on != true
        if (t.radio == null || !Kuasa.radio(t.radio, next) { ok -> if (!ok) refused(t) }) return open(t.intent)
        t.on = next
    }

    private fun refused(t: Toggle) {
        readRadios()
        toast("${t.name} tidak bisa diubah")
    }

    /**
     * Kartu 2x2: mode pesawat, data, Wi-Fi, Bluetooth. Ditahan membentang; di versi bentang, menahan satu tombol
     * membuka layar sistemnya, misalnya untuk memilih jaringan.
     */
    private fun connectivity(): Pair<View, Int> {
        val size = (double - ctx.dp(42)) / 2
        val card = card().apply { setPadding(ctx.dp(14), ctx.dp(14), ctx.dp(14), ctx.dp(14)) }
        val expand = View.OnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            expand(card, connectivityLarge())
            true
        }
        card.setOnLongClickListener(expand)
        toggles.take(4).chunked(2).forEachIndexed { i, pair ->
            val row = LinearLayout(ctx).apply { clipChildren = false }
            pair.forEachIndexed { j, toggle ->
                row.addView(toggleButton(toggle).apply { setOnLongClickListener(expand) },
                    LinearLayout.LayoutParams(size, size).apply { marginStart = if (j == 0) 0 else ctx.dp(14) })
            }
            card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = if (i == 0) 0 else ctx.dp(14) })
        }
        return card to double
    }

    /** Versi bentang: enam sakelar dengan nama dan keadaannya. */
    private fun connectivityLarge(): LinearLayout {
        val large = card(38).apply { setPadding(ctx.dp(16), ctx.dp(26), ctx.dp(16), ctx.dp(26)) }
        fun label(value: String, size: Float, color: Int) = TextView(ctx).apply {
            text = value
            gravity = Gravity.CENTER
            textSize = size
            setTextColor(color)
            maxLines = 1
        }
        toggles.chunked(2).forEachIndexed { i, pair ->
            val row = LinearLayout(ctx)
            for (toggle in pair) {
                val cell = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                cell.addView(toggleButton(toggle).apply {
                    setOnLongClickListener {
                        open(toggle.intent)
                        true
                    }
                }, LinearLayout.LayoutParams(ctx.dp(62), ctx.dp(62)).apply { bottomMargin = ctx.dp(8) })
                cell.addView(label(toggle.name, 14f, Color.WHITE))
                if (toggle.on != null) {
                    val state = label("", 13f, Color.argb(160, 255, 255, 255))
                    val show = { on: Boolean? -> state.text = if (on == true) "Nyala" else "Mati" }
                    show(toggle.on)
                    toggle.faces += show
                    cell.addView(state)
                }
                row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            large.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = if (i == 0) 0 else ctx.dp(24) })
        }
        return large
    }

    /** Membentangkan satu modul dari tempatnya ke tengah layar; modul lain memudar ke belakang. */
    private fun expand(from: View, large: View) {
        if (expanded != null) return
        val shade = FrameLayout(ctx)
        shade.addView(large, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ).apply { setMargins(ctx.dp(48), 0, ctx.dp(48), 0) })
        root.addView(shade)
        expanded = shade
        val a = IntArray(2)
        val b = IntArray(2)
        val spring = SpringAnimation(FloatValueHolder(0f)).apply {
            minimumVisibleChange = 0.002f
            spring = SpringForce(1f).setStiffness(320f).setDampingRatio(0.82f)
        }
        spring.addUpdateListener { _, t, _ ->
            val s = mix(from.width / large.width.toFloat(), 1f, t)
            large.scaleX = s
            large.scaleY = s
            large.translationX = (a[0] + from.width / 2f - b[0] - large.width / 2f) * (1f - t)
            large.translationY = (a[1] + from.height / 2f - b[1] - large.height / 2f) * (1f - t)
            large.alpha = part(t, 0f, 0.4f)
            column.alpha = 1f - part(t, 0f, 0.7f)
            column.scaleX = mix(1f, 0.92f, t)
            column.scaleY = column.scaleX
        }
        spring.addEndListener { _, _, value, _ ->
            if (value < 0.5f) {
                root.removeView(shade)
                expanded = null
            }
            GlassDrawable.invalidateTree(root)
        }
        large.alpha = 0f
        shade.post {
            from.getLocationOnScreen(a)
            large.getLocationOnScreen(b)
            spring.animateToFinalPosition(1f)
        }
        shade.setOnClickListener {
            spring.spring.dampingRatio = 1f
            spring.animateToFinalPosition(0f)
        }
    }

    // ---- Musik ----

    /** Sesi media butuh akses notifikasi; tanpa itu tertulis "Tidak Diputar". */
    private val controller: MediaController? by lazy {
        runCatching {
            ctx.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(ctx, NotifService::class.java))
                .firstOrNull()
        }.getOrNull()
    }
    private var showMedia: () -> Unit = {}
    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = showMedia()
        override fun onMetadataChanged(metadata: MediaMetadata?) = showMedia()
    }

    private fun media(): Pair<View, Int> {
        fun text(size: Float, color: Int) = TextView(ctx).apply {
            textSize = size
            setTextColor(color)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        fun button(icon: Int, name: String, action: () -> Unit) = ImageView(ctx).apply {
            setImageResource(icon)
            contentDescription = name
            setPadding(ctx.dp(9), ctx.dp(9), ctx.dp(9), ctx.dp(9))
            setOnClickListener { action() }
            pressable(0.8f)
        }
        val card = card().apply { setPadding(ctx.dp(14), ctx.dp(14), ctx.dp(14), ctx.dp(8)) }
        val art = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, ctx.dp(9).toFloat())
            }
        }
        val title = text(15f, Color.WHITE).apply { typeface = Tokens.semibold(ctx) }
        val artist = text(13f, Color.argb(170, 255, 255, 255))
        val controls = { controller?.transportControls }
        val play = button(R.drawable.ic_cc_play, "Putar atau jeda") {
            if (controller?.playbackState?.state == PlaybackState.STATE_PLAYING) controls()?.pause() else controls()?.play()
        }
        val buttons = LinearLayout(ctx)
        val each = { LinearLayout.LayoutParams(0, ctx.dp(42), 1f) }
        buttons.addView(button(R.drawable.ic_cc_prev, "Sebelumnya") { controls()?.skipToPrevious() }, each())
        buttons.addView(play, each())
        buttons.addView(button(R.drawable.ic_cc_next, "Berikutnya") { controls()?.skipToNext() }, each())

        card.addView(art, LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)))
        card.addView(View(ctx), LinearLayout.LayoutParams(1, 0, 1f))
        card.addView(title)
        card.addView(artist)
        card.addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        showMedia = {
            val data = controller?.metadata
            title.text = data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Tidak Diputar"
            artist.text = data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            artist.visibility = if (artist.text.isEmpty()) View.GONE else View.VISIBLE
            val image = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            art.setImageBitmap(image)
            art.background = if (image == null) panelCard(ctx, 9, 40) else null
            val playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING
            play.setImageResource(if (playing) R.drawable.ic_cc_pause else R.drawable.ic_cc_play)
            buttons.alpha = if (controller == null) 0.4f else 1f
        }
        showMedia()
        return card to double
    }

    /** Pil "Jangan ganggu" selebar dua kolom. */
    private fun focus(): View {
        val icon = ImageView(ctx)
        val pill = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
            isClickable = true
            pressable(1.05f)
        }
        val label = TextView(ctx).apply {
            text = "Jangan\nGanggu"
            textSize = 14f
            typeface = Tokens.semibold(ctx)
            setPadding(ctx.dp(10), 0, 0, 0)
        }
        icon.setImageResource(R.drawable.ic_cc_moon)
        icon.setPadding(ctx.dp(10), ctx.dp(10), ctx.dp(10), ctx.dp(10))
        fun show(on: Boolean) {
            pill.background = if (on) panelCard(ctx, 40, 240) else module(pill, unit / 2f)
            paint(icon, on, PURPLE, Color.WHITE, inCard = true)
            label.setTextColor(if (on) Color.BLACK else Color.WHITE)
        }
        pill.addView(icon, LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)))
        pill.addView(label)
        show(notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL)
        pill.setOnClickListener {
            if (!notificationManager.isNotificationPolicyAccessGranted) {
                open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            } else {
                val on = notificationManager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
                notificationManager.setInterruptionFilter(
                    if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
                )
                show(on)
            }
        }
        return pill
    }

    private fun card(radius: Int = Tokens.RADIUS_CARD) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        background = module(this, ctx.dp(radius).toFloat())
        isClickable = true // ketukan di kartu tidak menutup panel
    }

    private fun round(icon: Int, name: String, onClick: (ImageView) -> Unit) = ImageView(ctx).apply {
        setImageResource(icon)
        contentDescription = name
        scaleType = ImageView.ScaleType.FIT_CENTER
        val pad = unit / 4
        setPadding(pad, pad, pad, pad)
        paint(this, false, Color.WHITE, Color.WHITE)
        setOnClickListener { onClick(this) }
        pressable(1.1f)
    }

    /** Lingkaran tombol: warna latar dan ikon saat aktif, kaca saat mati (rata kalau sudah di dalam kartu kaca). */
    private fun paint(button: ImageView, on: Boolean, activeBack: Int, activeIcon: Int, inCard: Boolean = false) {
        button.background = when {
            on -> circle(activeBack)
            inCard -> circle(Color.argb(46, 255, 255, 255))
            else -> module(button, unit / 2f)
        }
        button.setColorFilter(if (on) activeIcon else Color.WHITE)
    }

    private fun line(vararg cells: Pair<View, Int>) = LinearLayout(ctx).apply {
        isBaselineAligned = false
        clipChildren = false
        cells.forEachIndexed { i, (view, width) ->
            val height = if (view is ImageView) width else ViewGroup.LayoutParams.WRAP_CONTENT
            val fixed = if (width == double && view is LinearLayout && view.isClickable) double else height
            addView(view, LinearLayout.LayoutParams(width, fixed).apply { marginStart = if (i == 0) 0 else gap })
        }
    }

    private fun below() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = gap }

    private fun toggleTorch() {
        val id = flashId
        if (id == null) {
            toast("HP ini tidak punya senter")
            return
        }
        runCatching { cameraManager.setTorchMode(id, !torchOn) }.onFailure { toast("Senter tidak bisa dinyalakan") }
    }

    private fun toggleRotation(button: ImageView) {
        if (!canWrite()) return
        val auto = Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
        Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (auto) 0 else 1)
        paint(button, auto, Color.WHITE, RED)
    }

    /** Kecerahan dan rotasi butuh izin "Ubah setelan sistem"; kalau belum, buka layarnya. */
    private fun canWrite(): Boolean {
        if (Settings.System.canWrite(ctx)) return true
        open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        return false
    }

    /** Membuka layar sistem lalu menutup panel, supaya layarnya tidak tertutup overlay. */
    private fun open(intent: Intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            onClose()
        } catch (e: Exception) {
            toast("Layar ini tidak tersedia di HP ini")
        }
    }

    private fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()

    private companion object {
        val ORANGE = Tokens.ORANGE
        val GREEN = Tokens.GREEN
        val BLUE = Tokens.BLUE
        val RED = Tokens.RED
        val PURPLE = Tokens.INDIGO
    }
}

/** Hotspot menyala kalau ada koneksi yang dibagikan selain lewat USB atau Bluetooth. Null kalau belum ada kabar dari sistem. */
fun hotspotOn(shared: List<String>?): Boolean? =
    shared?.any { name -> listOf("usb", "rndis", "ncm", "bt").none { name.startsWith(it) } }

/** Android menyimpan siaran terakhir soal koneksi yang dibagikan, jadi keadaannya bisa dibaca tanpa izin. */
private fun sharedConnections(context: Context): List<String>? =
    context.registerReceiver(null, IntentFilter("android.net.conn.TETHER_STATE_CHANGED"))?.getStringArrayListExtra("tetherArray")
