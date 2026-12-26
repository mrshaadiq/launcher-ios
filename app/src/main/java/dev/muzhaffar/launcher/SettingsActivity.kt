package dev.muzhaffar.launcher

import android.app.Activity
import android.app.UiModeManager
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * Pengaturan bergaya iOS. Satu Activity per halaman, jadi dorongan dan gestur kembali memakai animasi sistem.
 * Yang tidak boleh diubah aplikasi biasa membuka layar Android aslinya.
 */
class SettingsActivity : Activity() {

    companion object {
        const val REQ_WALLPAPER = 1
        const val REQ_TONE = 2
        const val REQ_HOME = 4
        const val REQ_BLUETOOTH = 3
        const val PAGE = "page"
    }

    private lateinit var look: IosColors
    private lateinit var page: SettingPage
    private lateinit var list: LinearLayout
    private val content = SettingsContent(this)

    /** Membaca ulang nilai dan saklar saat kembali dari layar Android. */
    private val updates = ArrayList<() -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = IosColors(this)
        page = intent.getStringExtra(PAGE)?.let { name -> SettingPage.entries.firstOrNull { it.name == name } } ?: SettingPage.ROOT
        window.setDecorFitsSystemWindows(false)
        window.navigationBarColor = Color.TRANSPARENT
        window.isNavigationBarContrastEnforced = false
        setContentView(build())
        hideStatusBar()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        // Wi-Fi dan Bluetooth baru melapor sesaat setelah lembar sistem ditutup.
        list.postDelayed({ refresh() }, 1200)
    }

    private fun refresh() = updates.toList().forEach { it() }

    // ---- Kerangka halaman ----

    private fun build(): View {
        val isRoot = page == SettingPage.ROOT
        val root = FrameLayout(this).apply { setBackgroundColor(look.back) }
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(24))
        }
        val scroll = ScrollView(this).apply {
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            addView(list)
        }
        root.addView(scroll)

        // Kepala: status bar, tombol kembali, judul kecil yang muncul setelah judul besar tergulung.
        val head = FrameLayout(this)
        val shade = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(look.back, look.back, Color.argb(0, Color.red(look.back), Color.green(look.back), Color.blue(look.back))))
        }
        head.addView(shade, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val status = StatusBar(this).apply { ink = look.text }
        head.addView(status, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
        val title = text(page.title, 17f).apply {
            typeface = Tokens.semibold(context)
            gravity = Gravity.CENTER
            maxLines = 1
        }
        val bar = FrameLayout(this)
        bar.addView(title, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            setMargins(dp(68), 0, dp(68), 0)
        })
        if (!isRoot) bar.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_back)
            setColorFilter(look.text)
            contentDescription = "Kembali"
            setPadding(dp(11), dp(11), dp(12), dp(11))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(look.card)
                setStroke(1, Color.argb(if (look.dark) 50 else 18, 128, 128, 128))
            }
            elevation = dp(if (look.dark) 0 else 3).toFloat()
            setOnClickListener { finish() }
            pressable(1.12f)
        }, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER_VERTICAL).apply { marginStart = dp(16) })
        head.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52), Gravity.BOTTOM))
        root.addView(head, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        val search = if (isRoot) searchPill() else null
        // Daftar memudar di belakang kolom cari supaya tulisannya tidak bertabrakan.
        val fade = if (isRoot) View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(look.back, Color.argb(0, Color.red(look.back), Color.green(look.back), Color.blue(look.back))))
        } else null
        if (fade != null) root.addView(fade, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.BOTTOM))
        if (search != null) root.addView(search, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48), Gravity.BOTTOM))

        // Judul kecil hanya dipakai kalau halaman punya judul besar atau kartu pembuka.
        val fades = isRoot || page.intro != null
        fun onScroll() {
            val y = scroll.scrollY.toFloat()
            title.alpha = if (fades) part(y, dp(24).toFloat(), dp(56).toFloat()) else 1f
            shade.alpha = part(y, 0f, dp(16).toFloat())
        }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> onScroll() }
        onScroll()

        root.setOnApplyWindowInsetsListener { _, insets ->
            val top = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            val nav = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.ime()).bottom
            status.layoutParams = status.layoutParams.apply { height = top }
            head.layoutParams = head.layoutParams.apply { height = top + dp(52) }
            scroll.setPadding(0, top + dp(if (isRoot) 40 else 60), 0, nav + dp(if (isRoot) 72 else 0))
            search?.layoutParams = (search?.layoutParams as FrameLayout.LayoutParams?)?.apply { setMargins(dp(24), 0, dp(24), nav + dp(8)) }
            fade?.layoutParams = fade?.layoutParams?.apply { height = nav + dp(88) }
            insets
        }
        fill(content.of(page))
        return root
    }

    private fun fill(groups: List<SettingGroup>) {
        list.removeAllViews()
        updates.clear()
        if (page == SettingPage.ROOT) list.addView(text(page.title, 34f).apply {
            typeface = Typeface.create(resources.getFont(R.font.inter), 700, false)
            setPadding(dp(4), dp(8), 0, dp(12))
        })
        page.intro?.let { list.addView(intro(it), spaced(20)) }
        groups.forEach { addGroup(it) }
        updates.forEach { it() }
    }

    private fun addGroup(group: SettingGroup) {
        group.header?.let {
            list.addView(text(it, 15f, look.second).apply {
                typeface = Tokens.semibold(context)
                setPadding(dp(16), 0, dp(16), dp(8))
            })
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(look.card)
                cornerRadius = dp(26).toFloat()
            }
            clipToOutline = true
            showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
            dividerDrawable = InsetDrawable(GradientDrawable().apply {
                setColor(look.line)
                setSize(0, 1)
            }, dp(if (group.rows.any { it.icon != 0 || it.image != null }) 60 else 16), 0, dp(16), 0)
        }
        group.rows.forEach { card.addView(rowView(it)) }
        list.addView(card, spaced(if (group.footer == null) 20 else 7))
        group.footer?.let {
            list.addView(text(it, 13f, look.second).apply { setPadding(dp(16), 0, dp(16), 0) }, spaced(20))
        }
    }

    private fun rowView(row: SettingRow): View {
        row.view?.let { make ->
            return make().apply {
                if (row.onClick != null) {
                    background = rowPress(look.pressed)
                    setOnClickListener { row.onClick.invoke() }
                }
            }
        }
        val line = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        if (row.icon != 0) line.addView(ImageView(this).apply {
            setImageDrawable(settingIcon(row.icon, row.color, dp(30)))
        }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(14) })
        row.image?.let { load ->
            line.addView(ImageView(this).apply { setImageBitmap(load()) }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(14) })
        }
        val label = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(row.title, 17f, if (row.button) Tokens.BLUE else look.text))
            row.detail?.let { addView(text(it, 13f, look.second)) }
        }
        line.addView(label,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.value?.let { read ->
            val value = text("", 17f, look.second).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxWidth = dp(200)
                setPadding(dp(8), 0, 0, 0)
            }
            updates += { value.text = runCatching(read).getOrDefault("") }
            line.addView(value)
        }
        if (row.isOn != null) {
            val switch = Switch(this).iosStyle(look.fill)
            var reading = false
            updates += {
                reading = true
                switch.isChecked = row.isOn.invoke()
                reading = false
            }
            switch.setOnCheckedChangeListener { _, on -> if (!reading) {
                    row.onToggle?.invoke(on)
                    // Kalau Android menolak atau minta konfirmasi, saklar kembali ke keadaan sebenarnya.
                    switch.postDelayed({ refresh() }, 450)
                }
            }
            line.addView(switch)
        } else if (row.onClick != null) {
            row.chosen?.let { chosen ->
                val check = ImageView(this).apply {
                    setImageResource(R.drawable.ic_check)
                    setColorFilter(Tokens.BLUE)
                }
                line.addView(check, LinearLayout.LayoutParams(dp(20), dp(20)))
                updates += { check.visibility = if (chosen()) View.VISIBLE else View.INVISIBLE }
            }
            if (!row.button && row.chosen == null) line.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_chevron)
                setColorFilter(look.chevron)
            }, LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginStart = dp(8) })
            line.background = rowPress(look.pressed)
            line.setOnClickListener {
                row.onClick.invoke()
                if (row.chosen != null) refresh()
            }
        }
        return line
    }

    /** Kartu pembuka subhalaman: ikon besar, judul, dan penjelasan di tengah. */
    private fun intro(about: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(20), dp(20), dp(20), dp(20))
        background = GradientDrawable().apply {
            setColor(look.card)
            cornerRadius = dp(26).toFloat()
        }
        addView(ImageView(context).apply { setImageDrawable(settingIcon(page.icon, page.color, dp(60))) }, LinearLayout.LayoutParams(dp(60), dp(60)))
        addView(text(page.title, 22f).apply {
            typeface = Typeface.create(resources.getFont(R.font.inter), 700, false)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
        })
        addView(text(about, 15f).apply { gravity = Gravity.CENTER })
    }

    // ---- Pencarian ----

    private fun searchPill(): View {
        val pill = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            background = GradientDrawable().apply {
                setColor(if (look.dark) Color.argb(235, 44, 44, 46) else Color.argb(240, 255, 255, 255))
                cornerRadius = dp(24).toFloat()
                setStroke(1, Color.argb(if (look.dark) 70 else 25, 128, 128, 128))
            }
            elevation = dp(14).toFloat()
        }
        pill.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_search)
            setColorFilter(look.text)
        }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(10) })
        val field = EditText(this).apply {
            hint = "Cari"
            textSize = 17f
            background = null
            setTextColor(look.text)
            setHintTextColor(look.second)
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(0, 0, 0, 0)
        }
        field.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) = search(s.toString().trim())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        pill.addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        pill.setOnClickListener { field.requestFocus() }
        return pill
    }

    /** Semua baris dari semua halaman, dikumpulkan sekali saat mulai mencari. Daftar app cukup dari satu halaman. */
    private val index by lazy {
        SettingPage.entries.filter { it != SettingPage.APPNOTIF }
            .flatMap { p -> content.of(p).flatMap { it.rows }.map { p to it } }
    }

    /** Mencari di semua halaman. Baris saklar atau slider membuka halamannya. */
    private fun search(query: String) {
        if (query.isEmpty()) {
            fill(content.of(page))
            return
        }
        val found = LinkedHashMap<String, SettingRow>()
        for ((p, row) in index) {
            if (!row.title.contains(query, ignoreCase = true) || row.title in found) continue
            val inside = p != SettingPage.ROOT
            found[row.title] = SettingRow(
                row.title,
                if (row.image != null) 0 else if (row.icon != 0) row.icon else p.icon.takeIf { it != 0 } ?: R.drawable.ic_set_info,
                if (row.icon != 0) row.color else p.color.takeIf { it != 0 } ?: SettingColors.GRAY,
                detail = if (inside) p.title else null,
                image = row.image,
                onClick = if (inside && (row.onClick == null || row.button)) ({ push(p) }) else row.onClick
            )
        }
        fill(if (found.isEmpty()) emptyList() else listOf(SettingGroup(found.values.toList())))
        if (found.isEmpty()) list.addView(text("Tidak ada hasil untuk “$query”", 17f, look.second).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(60), 0, 0)
        })
    }

    // ---- Tampilan khusus ----

    fun profileCard(name: String): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        addView(text(name.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }, 24f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            typeface = Tokens.semibold(context)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(166, 171, 184), Color.rgb(133, 138, 149))).apply { shape = GradientDrawable.OVAL }
        }, LinearLayout.LayoutParams(dp(60), dp(60)).apply { marginEnd = dp(14) })
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(name, 20f).apply { typeface = Tokens.semibold(context) })
        texts.addView(text("HP ini, versi Android, dan penyimpanan", 14f, look.second))
        addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_chevron)
            setColorFilter(look.chevron)
        }, LinearLayout.LayoutParams(dp(15), dp(15)))
    }

    /** Dua ponsel mini, terang dan gelap, dengan centang di bawah yang terpilih. */
    fun appearancePicker(): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER
        setPadding(0, dp(20), 0, dp(16))
        for (dark in listOf(false, true)) {
            val choice = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                contentDescription = if (dark) "Gelap" else "Terang"
                setOnClickListener { setAppearance(if (dark) 2 else 1) }
            }
            choice.addView(MiniPhone(context, home = false, darkUi = dark), LinearLayout.LayoutParams(dp(74), dp(156)))
            choice.addView(text(if (dark) "Gelap" else "Terang", 16f).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(8))
            })
            val chosen = dark == look.dark
            choice.addView(ImageView(context).apply {
                if (chosen) setImageResource(R.drawable.ic_check)
                setPadding(dp(5), dp(5), dp(5), dp(5))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    if (chosen) setColor(Tokens.BLUE) else setStroke(dp(2), look.chevron)
                }
            }, LinearLayout.LayoutParams(dp(24), dp(24)))
            addView(choice, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    /** 0 = ikut sistem, 1 = terang, 2 = gelap. Android membuat ulang layar Beranda dengan warna barunya. */
    fun setAppearance(mode: Int) {
        Prefs.get(this).edit().putInt(Prefs.APPEARANCE, mode).apply()
        getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (mode) {
                1 -> UiModeManager.MODE_NIGHT_NO
                2 -> UiModeManager.MODE_NIGHT_YES
                else -> UiModeManager.MODE_NIGHT_AUTO
            }
        )
        fill(content.of(page))
    }

    /** Judul, keterangan, dan batang isi, seperti kepala halaman Baterai dan Penyimpanan. */
    fun meter(title: String, about: String, fraction: Float, color: Int): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(18))
        val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(text(title, 20f).apply { typeface = Tokens.semibold(context) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(text(about, 14f, look.second))
        addView(head)
        val bar = LinearLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(look.fill)
                cornerRadius = dp(6).toFloat()
            }
            clipToOutline = true
        }
        bar.addView(View(context).apply { setBackgroundColor(color) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fraction.coerceIn(0f, 1f)))
        bar.addView(View(context), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - fraction.coerceIn(0f, 1f)))
        addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)).apply { topMargin = dp(12) })
    }

    fun volumeSlider(stream: Int): View {
        val audio = getSystemService(android.media.AudioManager::class.java)
        return slider(R.drawable.ic_cc_volume, audio.getStreamMaxVolume(stream), audio.getStreamVolume(stream)) { value ->
            // Nada dering tidak boleh dibisukan tanpa izin Jangan Ganggu.
            runCatching { audio.setStreamVolume(stream, maxOf(value, audio.getStreamMinVolume(stream)), 0) }.isSuccess
        }
    }

    fun pickRingtone(type: Int) {
        if (!allowWrite()) return
        toneType = type
        val now = android.media.RingtoneManager.getActualDefaultRingtoneUri(this, type)
        runCatching {
            startActivityForResult(Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, type)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, now), REQ_TONE)
        }.onFailure { toast("Pemilih nada tidak tersedia di HP ini") }
    }

    private var toneType = 0

    /** True kalau Beranda boleh mengubah setelan sistem; kalau belum, layar izinnya dibuka. */
    fun allowWrite(): Boolean {
        if (Settings.System.canWrite(this)) return true
        openFirst(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        return false
    }

    fun bluetoothAllowed() =
        checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun withBluetooth(action: () -> Unit) {
        if (bluetoothAllowed()) action()
        else requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), REQ_BLUETOOTH)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray) {
        if (requestCode == REQ_BLUETOOTH && bluetoothAllowed()) fill(content.of(page))
    }

    fun brightnessSlider(): View = slider(
        R.drawable.ic_cc_sun, 255, Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    ) { value ->
        if (allowWrite()) {
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, maxOf(1, value))
            true
        } else {
            false
        }
    }

    fun glassSlider(): View = slider(R.drawable.ic_set_control, 60, Prefs.glassTint(this)) { value ->
        Prefs.get(this).edit().putInt(Prefs.GLASS_TINT, value).apply()
        true
    }

    /** Slider dengan ikon kecil di kiri dan besar di kanan. onChange mengembalikan false untuk berhenti. */
    private fun slider(icon: Int, max: Int, value: Int, onChange: (Int) -> Boolean): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(8), dp(16), dp(8))
        fun glyph(size: Int) = addView(ImageView(context).apply {
            setImageResource(icon)
            setColorFilter(look.second)
        }, LinearLayout.LayoutParams(dp(size), dp(size)))
        glyph(18)
        addView(SeekBar(context).iosStyle(look).apply {
            this.max = max
            progress = value
            var stopped = false
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser && !stopped) stopped = !onChange(value)
                }
                override fun onStartTrackingTouch(bar: SeekBar) { stopped = false }
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }, LinearLayout.LayoutParams(0, dp(40), 1f))
        glyph(26)
    }

    fun wallpaperPreview(): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER
        setPadding(dp(16), dp(20), dp(16), dp(20))
        for (home in listOf(false, true)) {
            val item = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            item.addView(MiniPhone(context, home), LinearLayout.LayoutParams(dp(128), dp(276)))
            item.addView(text(if (home) "Layar Utama" else "Layar Kunci", 14f, look.second).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, 0)
            })
            addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    // ---- Tindakan ----

    fun push(page: SettingPage) = startActivity(Intent(this, SettingsActivity::class.java).putExtra(PAGE, page.name))

    /** Membuka layar pertama yang ada di HP ini; tiap merek menamai layarnya berbeda. */
    fun openFirst(vararg intents: Intent) {
        for (intent in intents) if (runCatching { startActivity(intent) }.isSuccess) return
        toast("Layar ini tidak tersedia di HP ini")
    }

    /** Dialog Android "jadikan aplikasi layar utama"; kalau HP tidak punya, buka layar pilihannya. */
    fun askHome() {
        val ask = getSystemService(android.app.role.RoleManager::class.java)
            .createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME)
        if (runCatching { startActivityForResult(ask, REQ_HOME) }.isFailure) openFirst(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    /** Pemilih foto Android, tanpa izin akses file. */
    fun pickWallpaper() {
        val intent = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES) else Intent(Intent.ACTION_GET_CONTENT)
        try {
            startActivityForResult(intent.setType("image/*"), REQ_WALLPAPER)
        } catch (e: Exception) {
            toast("Pemilih foto tidak tersedia di HP ini")
        }
    }

    fun matchSystemWallpaper() {
        toast("Memasang wallpaper…")
        background("Wallpaper Android sudah sama", "HP ini menolak mengganti wallpaper") {
            WallpaperManager.getInstance(applicationContext).setBitmap(Wallpaper.sharp(applicationContext))
        }
    }

    @Deprecated("Dipakai untuk pemilih foto")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_TONE && resultCode == RESULT_OK && data != null) {
            @Suppress("DEPRECATION")
            val tone = data.getParcelableExtra<Uri>(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            runCatching { android.media.RingtoneManager.setActualDefaultRingtoneUri(this, toneType, tone) }
            return
        }
        val uri = data?.data
        if (requestCode != REQ_WALLPAPER || resultCode != RESULT_OK || uri == null) return
        toast("Memasang wallpaper…")
        background("Wallpaper terpasang", "Gambar tidak bisa dipakai") { Wallpaper.set(applicationContext, uri) }
    }

    private fun background(done: String, failed: String, work: () -> Unit) {
        Thread {
            val ok = runCatching(work).isSuccess
            runOnUiThread {
                toast(if (ok) done else failed)
                if (ok && !isDestroyed && page == SettingPage.WALLPAPER) fill(content.of(page))
            }
        }.start()
    }

    private fun toast(message: String) = Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()

    private fun text(value: String, size: Float, color: Int = look.text) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    private fun spaced(bottom: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { bottomMargin = dp(bottom) }
}
