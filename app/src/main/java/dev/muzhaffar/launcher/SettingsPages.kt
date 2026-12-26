package dev.muzhaffar.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.NotificationManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.view.View
import java.util.Locale

/** Satu baris pengaturan. Kerjanya salah satu: saklar, membuka sesuatu, atau tampilan khusus. */
class SettingRow(
    val title: String,
    val icon: Int = 0,
    val color: Int = 0,
    /** Tulisan abu-abu di kanan, dibaca ulang tiap layar tampil. */
    val value: (() -> String)? = null,
    val isOn: (() -> Boolean)? = null,
    val onToggle: ((Boolean) -> Unit)? = null,
    /** Tulisan biru tanpa panah, seperti tombol di iOS. */
    val button: Boolean = false,
    val view: (() -> View)? = null,
    /** Baris kecil di bawah judul, dipakai hasil pencarian untuk nama halamannya. */
    val detail: String? = null,
    /** Ikon aplikasi, menggantikan ikon berwarna. */
    val image: (() -> Bitmap?)? = null,
    /** Pilihan tunggal: centang biru di kanan kalau terpilih. */
    val chosen: (() -> Boolean)? = null,
    val onClick: (() -> Unit)? = null
)

class SettingGroup(val rows: List<SettingRow>, val header: String? = null, val footer: String? = null)

enum class SettingPage(val title: String, val icon: Int = 0, val color: Int = 0, val intro: String? = null) {
    ROOT("Pengaturan"),
    SETUP("Siapkan Beranda", R.drawable.ic_set_home, SettingColors.INDIGO,
        "Jadikan layar utama, nyalakan Shizuku atau Aksesibilitas, dan izinkan notifikasi supaya gestur pulang, Pusat Kontrol, panel notifikasi, dan pemindah app bekerja."),
    GENERAL("Umum", R.drawable.ic_set_general, SettingColors.GRAY,
        "Kelola pengaturan keseluruhan HP, seperti pembaruan perangkat lunak, bahasa, papan ketik, dan lainnya."),
    ABOUT("Mengenai", R.drawable.ic_set_info, SettingColors.GRAY),
    CONTROL("Pusat Kontrol", R.drawable.ic_set_control, SettingColors.GRAY,
        "Geser ke bawah dari kanan atas untuk membuka Pusat Kontrol. Tahan kartu konektivitas untuk melihat sakelar lainnya."),
    DISPLAY("Layar & Kecerahan", R.drawable.ic_cc_sun, 0xFF0088FF.toInt()),
    HOME("Layar Utama & Pemindah App", R.drawable.ic_set_home, SettingColors.INDIGO,
        "Atur Beranda sebagai layar utama dan cara berpindah antar-app."),
    WALLPAPER("Wallpaper", R.drawable.ic_set_wallpaper, SettingColors.CYAN),
    WIFI("Wi-Fi", R.drawable.ic_cc_wifi, 0xFF0088FF.toInt(), "Sambungkan ke Wi-Fi dan lihat jaringan yang sedang dipakai."),
    BLUETOOTH("Bluetooth", R.drawable.ic_cc_bluetooth, 0xFF0088FF.toInt(), "Sambungkan aksesori untuk memutar audio, mengetik, dan lainnya."),
    BATTERY("Baterai", R.drawable.ic_set_battery, 0xFF34C759.toInt()),
    STORAGE("Penyimpanan HP", R.drawable.ic_set_storage, SettingColors.GRAY),
    SOUND("Suara & Haptik", R.drawable.ic_cc_volume, SettingColors.PINK),
    FOCUS("Fokus", R.drawable.ic_cc_moon, SettingColors.INDIGO, "Fokus membisukan pemberitahuan dan panggilan saat kamu perlu tenang."),
    AUTOLOCK("Kunci Otomatis", R.drawable.ic_set_lock, SettingColors.BLACK),
    TEXTSIZE("Ukuran Teks", R.drawable.ic_cc_sun, 0xFF0088FF.toInt()),
    DATETIME("Tanggal & Waktu", R.drawable.ic_set_clock, 0xFF0088FF.toInt()),
    APPS("App", R.drawable.ic_set_apps, SettingColors.INDIGO),
    APPNOTIF("Notifikasi per App", R.drawable.ic_set_bell, 0xFFFF383C.toInt()),
    NOTIFICATIONS("Notifikasi", R.drawable.ic_set_bell, 0xFFFF383C.toInt()),
    LOCK("Layar Kunci", R.drawable.ic_set_lock, SettingColors.BLACK,
        "Tampilan jam, notifikasi, senter, dan kamera saat layar baru menyala. PIN atau sidik jari asli tetap dipakai.")
}

object SettingColors {
    const val GRAY = 0xFF8E8E93.toInt()
    const val BLACK = 0xFF1C1C1E.toInt()
    const val INDIGO = 0xFF5856D6.toInt()
    const val CYAN = 0xFF32ADE6.toInt()
    const val PINK = 0xFFFF2D55.toInt()
}

/** Ukuran penyimpanan seperti di iOS: satuan 1000, koma Indonesia. */
fun gigabytes(bytes: Long): String {
    val gb = bytes / 1e9
    return String.format(Locale.forLanguageTag("id-ID"), if (gb < 10) "%.1f GB" else "%.0f GB", gb)
}

/** Isi tiap halaman. Dipisah dari tampilannya supaya kolom cari bisa membaca semua baris. */
class SettingsContent(private val host: SettingsActivity) {

    private fun setting(action: String) = Intent(action)
    private fun flag(key: String) = if (Settings.Global.getInt(host.contentResolver, key, 0) != 0) "Nyala" else "Mati"
    private fun link(title: String, icon: Int, color: Int, vararg intents: Intent, value: (() -> String)? = null) =
        SettingRow(title, icon, color, value) { host.openFirst(*intents) }
    private fun page(p: SettingPage, value: (() -> String)? = null) =
        SettingRow(p.title, p.icon, p.color, value) { host.push(p) }
    private fun info(title: String, value: () -> String) = SettingRow(title, value = value)
    private fun prefToggle(title: String, key: String, get: (Context) -> Boolean) = SettingRow(
        title, isOn = { get(host) }, onToggle = { Prefs.get(host).edit().putBoolean(key, it).apply() }
    )

    fun of(page: SettingPage): List<SettingGroup> = when (page) {
        SettingPage.ROOT -> root()
        SettingPage.SETUP -> setup()
        SettingPage.GENERAL -> general()
        SettingPage.ABOUT -> about()
        SettingPage.CONTROL -> control()
        SettingPage.DISPLAY -> display()
        SettingPage.HOME -> home()
        SettingPage.WALLPAPER -> wallpaper()
        SettingPage.NOTIFICATIONS -> notifications()
        SettingPage.LOCK -> lock()
        SettingPage.WIFI -> wifi()
        SettingPage.BLUETOOTH -> bluetooth()
        SettingPage.BATTERY -> battery()
        SettingPage.STORAGE -> storage()
        SettingPage.SOUND -> sound()
        SettingPage.FOCUS -> focus()
        SettingPage.AUTOLOCK -> autoLock()
        SettingPage.TEXTSIZE -> textSize()
        SettingPage.DATETIME -> dateTime()
        SettingPage.APPS -> apps { pkg -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")) }
        SettingPage.APPNOTIF -> apps { pkg -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg) }
    }

    private fun setup() = listOf(
        SettingGroup(listOf(homeApp("Jadikan Layar Utama")),
            footer = "Tombol dan gestur pulang membuka Beranda, bukan launcher bawaan HP."),
        takeover(),
        SettingGroup(listOf(SettingRow("Aksesibilitas", value = { if (Setup.accessOn(host)) "Nyala" else "Mati" }) {
            host.openFirst(Setup.accessibility(host))
        }), footer = if (Build.VERSION.SDK_INT >= 33) "Cadangan kalau tidak memakai Shizuku. Dengan Shizuku, biarkan mati: sebagian app bank menolak jalan selama ada layanan aksesibilitas yang menyala."
            else "Buka Pusat kontrol Beranda di daftar app terpasang, lalu nyalakan. Wajib di Android 12 supaya panel bisa tampil di atas app lain."),
        SettingGroup(listOf(notifAccess("Notifikasi & Musik")),
            footer = "Notifikasi dan lagu yang diputar tampil di panel dan layar kunci."),
        SettingGroup(listOf(SettingRow("Ubah Setelan Sistem", value = { given(Settings.System.canWrite(host)) }) {
            host.openFirst(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${host.packageName}")))
        }), footer = "Opsional. Untuk kecerahan, rotasi, dan kunci otomatis.")
    )

    private fun takeover() = SettingGroup(listOf(SettingRow("Panel lewat Shizuku", value = {
        when (Kuasa.state(host)) {
            Kuasa.State.TIDAK_TERPASANG -> "Pasang Shizuku"
            Kuasa.State.TIDAK_JALAN -> "Shizuku Mati"
            Kuasa.State.BELUM_DIIZINKAN -> "Beri Izin"
            Kuasa.State.SIAP -> if (Kuasa.holding || Panel.active) "Aktif" else "Siap"
        }
    }) {
        val next = Kuasa.next(host)
        if (next.isEmpty()) Kuasa.askPermission() else host.openFirst(*next.toTypedArray())
    }), footer = "Pusat kontrol, notifikasi, pemindah app, dan layar kunci jalan tanpa aksesibilitas, dan panel bawaan HP tidak ikut muncul. Semuanya kembali seperti semula kalau Beranda atau Shizuku berhenti. Shizuku memerlukan debugging, dan sebagian app bank menolak jalan selama debugging aktif.")

    private fun homeApp(title: String) = SettingRow(title, value = { if (Setup.isHome(host)) "Aktif" else "Belum" }) {
        if (Setup.isHome(host)) host.openFirst(setting(Settings.ACTION_HOME_SETTINGS)) else host.askHome()
    }

    private fun notifAccess(title: String) = SettingRow(title, value = { given(Setup.notifOn(host)) }) {
        host.openFirst(Setup.notifications(host), setting(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun root() = listOfNotNull(
        SettingGroup(listOf(SettingRow(deviceName(), view = { host.profileCard(deviceName()) }) { host.push(SettingPage.ABOUT) })),
        if (Setup.complete(host)) null else SettingGroup(listOf(page(SettingPage.SETUP))),
        SettingGroup(listOf(
            link("Mode Pesawat", R.drawable.ic_cc_airplane, Tokens.ORANGE, setting(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) {
                flag(Settings.Global.AIRPLANE_MODE_ON)
            },
            page(SettingPage.WIFI) { flag(Settings.Global.WIFI_ON) },
            page(SettingPage.BLUETOOTH) { flag(Settings.Global.BLUETOOTH_ON) },
            link("Seluler", R.drawable.ic_cc_data, Tokens.GREEN, setting(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), setting(Settings.ACTION_WIRELESS_SETTINGS)),
            link("Hotspot Pribadi", R.drawable.ic_cc_hotspot, Tokens.GREEN, setting("android.settings.TETHER_SETTINGS"), setting(Settings.ACTION_WIRELESS_SETTINGS)),
            page(SettingPage.BATTERY) { "${batteryLevel()}%" }
        )),
        SettingGroup(listOf(
            page(SettingPage.GENERAL),
            link("Aksesibilitas", R.drawable.ic_set_access, Tokens.BLUE, setting(Settings.ACTION_ACCESSIBILITY_SETTINGS)),
            page(SettingPage.DISPLAY),
            page(SettingPage.HOME),
            page(SettingPage.CONTROL),
            page(SettingPage.WALLPAPER)
        )),
        SettingGroup(listOf(
            page(SettingPage.NOTIFICATIONS),
            page(SettingPage.SOUND),
            page(SettingPage.FOCUS) { if (quiet()) "Nyala" else "Mati" }
        )),
        SettingGroup(listOf(
            page(SettingPage.LOCK),
            link("Sidik Jari & Kode Sandi", R.drawable.ic_set_finger, Tokens.GREEN, setting(Settings.ACTION_SECURITY_SETTINGS)),
            link("Privasi & Keamanan", R.drawable.ic_set_hand, Tokens.BLUE, setting(Settings.ACTION_PRIVACY_SETTINGS), setting(Settings.ACTION_SECURITY_SETTINGS))
        )),
        SettingGroup(listOf(
            page(SettingPage.APPS)
        ))
    )

    private fun general() = listOf(
        SettingGroup(listOf(
            page(SettingPage.ABOUT),
            link("Pembaruan Perangkat Lunak", R.drawable.ic_set_update, SettingColors.GRAY,
                setting("android.settings.SYSTEM_UPDATE_SETTINGS"), setting(Settings.ACTION_DEVICE_INFO_SETTINGS)),
            page(SettingPage.STORAGE)
        )),
        SettingGroup(listOf(
            page(SettingPage.DATETIME),
            link("Papan Ketik", R.drawable.ic_set_keyboard, SettingColors.GRAY, setting(Settings.ACTION_INPUT_METHOD_SETTINGS)),
            link("Bahasa & Wilayah", R.drawable.ic_set_globe, Tokens.BLUE, setting(Settings.ACTION_LOCALE_SETTINGS)),
            link("VPN", R.drawable.ic_cc_hotspot, Tokens.BLUE, setting(Settings.ACTION_VPN_SETTINGS))
        )),
        SettingGroup(listOf(
            SettingRow("Info Uji") { host.startActivity(Intent(host, UjiActivity::class.java)) },
            SettingRow("Pengaturan Android") { host.openFirst(setting(Settings.ACTION_SETTINGS)) }
        ))
    )

    private fun about(): List<SettingGroup> {
        val disk = StatFs(Environment.getDataDirectory().path)
        return listOf(
            SettingGroup(listOf(
                info("Nama") { deviceName() },
                info("Versi Android") { Build.VERSION.RELEASE },
                info("Nama Model") { "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}" },
                info("Patch Keamanan") { Build.VERSION.SECURITY_PATCH }
            )),
            SettingGroup(listOf(
                info("Kapasitas") { gigabytes(disk.totalBytes) },
                info("Tersedia") { gigabytes(disk.availableBytes) }
            )),
            SettingGroup(listOf(
                info("Versi Beranda") { host.packageManager.getPackageInfo(host.packageName, 0).versionName ?: "-" }
            ))
        )
    }

    private fun control() = listOf(
        SettingGroup(listOf(prefToggle("Pusat Kontrol & Notifikasi", Prefs.PANEL_ENABLED, Prefs::panelEnabled)),
            footer = "Geser dari kanan atas untuk Pusat Kontrol, dari kiri atas untuk Pusat Notifikasi."),
        SettingGroup(listOf(panelAccess(), SettingRow("Ubah Kecerahan & Rotasi", value = { given(Settings.System.canWrite(host)) }) {
            host.openFirst(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${host.packageName}")))
        }, SettingRow("Jangan Ganggu", value = {
            given(host.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted)
        }) { host.openFirst(setting(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }),
            header = "Izin", footer = "Tanpa izin aksesibilitas, geseran dari tepi atas tidak berfungsi."),
        takeover()
    )

    private fun display() = listOf(
        SettingGroup(listOf(
            SettingRow("Tampilan Terang dan Gelap", view = { host.appearancePicker() }),
            SettingRow("Otomatis", isOn = { Prefs.appearance(host) == 0 }, onToggle = { on ->
                host.setAppearance(if (on) 0 else if (IosColors(host).dark) 2 else 1)
            })
        ), header = "Tampilan", footer = "Berlaku untuk layar milik Beranda. Otomatis mengikuti mode gelap Android."),
        SettingGroup(listOf(
            SettingRow("Kecerahan", view = { host.brightnessSlider() }),
            systemToggle("Kecerahan Otomatis", Settings.System.SCREEN_BRIGHTNESS_MODE)
        ), header = "Kecerahan"),
        SettingGroup(listOf(SettingRow("Liquid Glass", view = { host.glassSlider() })), header = "Liquid Glass",
            footer = "Kiri lebih bening, kanan lebih buram supaya tulisan mudah dibaca."),
        SettingGroup(listOf(
            plain(SettingPage.TEXTSIZE) { SCALES.minBy { kotlin.math.abs(it.first - fontScale()) }.second },
            plain(SettingPage.AUTOLOCK) { TIMEOUTS.firstOrNull { it.first == timeout() }?.second ?: "${timeout() / 60_000} Menit" },
            SettingRow("Kunci Orientasi Potret", isOn = { system(Settings.System.ACCELEROMETER_ROTATION, 1) == 0 },
                onToggle = { put(Settings.System.ACCELEROMETER_ROTATION, if (it) 0 else 1) })
        ))
    )

    private fun home() = listOf(
        SettingGroup(listOf(homeApp("App Layar Utama")),
            footer = "Pilih Beranda supaya tombol dan gestur pulang membukanya."),
        SettingGroup(listOf(prefToggle("Pemindah App Gaya iOS", Prefs.SWITCHER_ENABLED, Prefs::switcherEnabled), panelAccess()),
            footer = "Usap ke atas dari tepi bawah lalu tahan. Dengan Shizuku, gestur bawah sepenuhnya milik Beranda, jadi pemindah bawaan tidak ikut muncul. Beranda mencatat app yang baru dibuka dan memotret layarnya untuk kartu. Urutan app disimpan di HP. Potret hanya ada di memori dan tidak dikirim.")
    )

    private fun wallpaper() = listOf(
        SettingGroup(listOf(SettingRow("Pratinjau Wallpaper", view = { host.wallpaperPreview() }))),
        SettingGroup(listOf(SettingRow("Tambah Wallpaper Baru", button = true) { host.pickWallpaper() })),
        SettingGroup(listOf(SettingRow("Samakan Wallpaper Android", button = true) { host.matchSystemWallpaper() }),
            footer = "Wallpaper Android terlihat sekejap saat pulang dari app. Kalau sama dengan Beranda, perpindahannya menyatu.")
    )

    private fun notifications() = listOf(
        SettingGroup(listOf(notifAccess("Akses Notifikasi")), footer = "Dibutuhkan supaya notifikasi dan pemutar musik tampil di Beranda. Tahan kartu notifikasi, atau tarik banner ke bawah, untuk membalas, menunda, atau memilih tombolnya."),
        SettingGroup(listOf(
            plain(SettingPage.APPNOTIF)
        ))
    )

    private fun lock() = listOf(
        SettingGroup(listOf(prefToggle("Layar Kunci Beranda", Prefs.LOCK_ENABLED, Prefs::lockEnabled))),
        SettingGroup(listOf(panelAccess()), footer = "Dibutuhkan supaya layar kunci muncul saat layar dinyalakan.")
    )

    private fun plain(p: SettingPage, value: (() -> String)? = null) = SettingRow(p.title, value = value) { host.push(p) }

    // ---- Nilai sistem yang boleh diubah lewat izin "ubah setelan sistem" ----

    private fun system(key: String, default: Int) = Settings.System.getInt(host.contentResolver, key, default)
    private fun fontScale() = Settings.System.getFloat(host.contentResolver, Settings.System.FONT_SCALE, 1f)
    private fun timeout() = system(Settings.System.SCREEN_OFF_TIMEOUT, 60_000)

    private fun put(key: String, value: Int) {
        if (host.allowWrite()) runCatching { Settings.System.putInt(host.contentResolver, key, value) }
    }

    private fun systemToggle(title: String, key: String) =
        SettingRow(title, isOn = { system(key, 1) == 1 }, onToggle = { put(key, if (it) 1 else 0) })

    private fun wifi(): List<SettingGroup> {
        val net = host.getSystemService(android.net.ConnectivityManager::class.java)
        fun link() = net.activeNetwork?.takeIf {
            net.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        }?.let { net.getLinkProperties(it) }
        return listOf(
            SettingGroup(listOf(
                SettingRow("Wi-Fi", isOn = { Settings.Global.getInt(host.contentResolver, Settings.Global.WIFI_ON, 0) != 0 },
                    onToggle = { host.openFirst(setting(Settings.Panel.ACTION_WIFI), setting(Settings.ACTION_WIFI_SETTINGS)) }),
                info("Status") { if (link() != null) "Terhubung" else "Tidak terhubung" }
            )),
            SettingGroup(listOf(
                info("Alamat IP") { link()?.linkAddresses?.firstOrNull { it.address is java.net.Inet4Address }?.address?.hostAddress ?: "-" },
                info("Router") { link()?.routes?.firstOrNull { it.isDefaultRoute && it.gateway is java.net.Inet4Address }?.gateway?.hostAddress ?: "-" },
                info("DNS") { link()?.dnsServers?.firstOrNull()?.hostAddress ?: "-" }
            ), header = "Jaringan"),
            SettingGroup(listOf(SettingRow("Pilih Jaringan", button = true) { host.openFirst(setting(Settings.Panel.ACTION_WIFI), setting(Settings.ACTION_WIFI_SETTINGS)) }),
                footer = "Android hanya mengizinkan Wi-Fi dinyalakan dan dipilih lewat lembar miliknya.")
        )
    }

    private fun bluetooth(): List<SettingGroup> {
        val adapter = host.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter
        val power = SettingRow("Bluetooth", isOn = { Settings.Global.getInt(host.contentResolver, Settings.Global.BLUETOOTH_ON, 0) != 0 }, onToggle = { on ->
            host.withBluetooth {
                host.openFirst(
                    setting(if (on) "android.bluetooth.adapter.action.REQUEST_ENABLE" else "android.bluetooth.adapter.action.REQUEST_DISABLE"),
                    setting(Settings.ACTION_BLUETOOTH_SETTINGS)
                )
            }
        })
        val paired = if (host.bluetoothAllowed()) runCatching { adapter?.bondedDevices?.map { it.name ?: it.address } }.getOrNull().orEmpty() else null
        return listOf(
            SettingGroup(listOf(power)),
            SettingGroup(when {
                paired == null -> listOf(SettingRow("Tampilkan Perangkat Saya", button = true) { host.withBluetooth {} })
                paired.isEmpty() -> listOf(info("Belum ada perangkat") { "" })
                else -> paired.sorted().map { SettingRow(it) { host.openFirst(setting(Settings.ACTION_BLUETOOTH_SETTINGS)) } }
            }, header = "Perangkat Saya"),
            SettingGroup(listOf(SettingRow("Sambungkan Perangkat Baru", button = true) {
                host.openFirst(setting("android.settings.BLUETOOTH_PAIRING_SETTINGS"), setting(Settings.ACTION_BLUETOOTH_SETTINGS))
            }))
        )
    }

    private fun batteryLevel() = host.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    private fun battery(): List<SettingGroup> {
        fun state() = host.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        fun charging() = (state()?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val power = host.getSystemService(android.os.PowerManager::class.java)
        val cycles = if (Build.VERSION.SDK_INT >= 34) state()?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1 else -1
        return listOf(
            SettingGroup(listOf(SettingRow("Tingkat Baterai", view = {
                host.meter("${batteryLevel()}%", if (charging()) "Sedang mengisi daya" else "Tidak mengisi daya", batteryLevel() / 100f,
                    if (batteryLevel() <= 20 && !charging()) Tokens.RED else Tokens.GREEN)
            }))),
            SettingGroup(listOf(SettingRow("Mode Daya Rendah", isOn = { power.isPowerSaveMode }, onToggle = {
                host.openFirst(setting(Settings.ACTION_BATTERY_SAVER_SETTINGS), setting(Intent.ACTION_POWER_USAGE_SUMMARY))
            })), footer = "Mengurangi aktivitas latar belakang sampai baterai terisi lagi. Android meminta konfirmasi di layarnya."),
            SettingGroup(listOfNotNull(
                info("Kesehatan Baterai") {
                    when (state()?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
                        BatteryManager.BATTERY_HEALTH_GOOD -> "Normal"
                        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Terlalu Panas"
                        BatteryManager.BATTERY_HEALTH_COLD -> "Terlalu Dingin"
                        BatteryManager.BATTERY_HEALTH_DEAD, BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Perlu Servis"
                        else -> "Tidak diketahui"
                    }
                },
                info("Suhu") { String.format(Locale.forLanguageTag("id-ID"), "%.1f °C", (state()?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f) },
                if (cycles > 0) info("Jumlah Siklus") { "$cycles" } else null
            )),
            SettingGroup(listOf(SettingRow("Penggunaan Baterai per App") { host.openFirst(setting(Intent.ACTION_POWER_USAGE_SUMMARY)) }))
        )
    }

    private fun storage(): List<SettingGroup> {
        val disk = StatFs(Environment.getDataDirectory().path)
        val used = disk.totalBytes - disk.availableBytes
        return listOf(
            SettingGroup(listOf(SettingRow("Penyimpanan Terpakai", view = {
                host.meter("HP Ini", "${gigabytes(used)} dari ${gigabytes(disk.totalBytes)} Digunakan", used.toFloat() / disk.totalBytes, Tokens.BLUE)
            }))),
            SettingGroup(listOf(info("Terpakai") { gigabytes(used) }, info("Tersedia") { gigabytes(disk.availableBytes) })),
            SettingGroup(listOf(
                SettingRow("Kosongkan Ruang", button = true) { host.openFirst(setting(android.os.storage.StorageManager.ACTION_MANAGE_STORAGE), setting(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
            ))
        )
    }

    private fun sound(): List<SettingGroup> {
        fun volume(title: String, stream: Int) = SettingGroup(listOf(SettingRow(title, view = { host.volumeSlider(stream) })), header = title)
        fun tone(title: String, type: Int) = SettingRow(title, value = {
            RingtoneManager.getActualDefaultRingtoneUri(host, type)?.let { RingtoneManager.getRingtone(host, it)?.getTitle(host) } ?: "Tidak Ada"
        }) { host.pickRingtone(type) }
        return listOf(
            volume("Nada Dering dan Peringatan", AudioManager.STREAM_RING),
            volume("Media", AudioManager.STREAM_MUSIC),
            volume("Alarm", AudioManager.STREAM_ALARM),
            SettingGroup(listOf(
                tone("Nada Dering", RingtoneManager.TYPE_RINGTONE),
                tone("Nada Pesan", RingtoneManager.TYPE_NOTIFICATION),
                tone("Alarm", RingtoneManager.TYPE_ALARM)
            )),
            SettingGroup(listOf(
                systemToggle("Suara Sentuhan", Settings.System.SOUND_EFFECTS_ENABLED),
                systemToggle("Nada Papan Angka", Settings.System.DTMF_TONE_WHEN_DIALING)
            )),
            SettingGroup(listOf(SettingRow("Getaran & Lainnya") { host.openFirst(setting(Settings.ACTION_SOUND_SETTINGS)) }))
        )
    }

    private fun quiet() = host.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL

    private fun focus() = listOf(
        SettingGroup(listOf(SettingRow("Jangan Ganggu", isOn = { quiet() }, onToggle = { on ->
            val manager = host.getSystemService(NotificationManager::class.java)
            if (manager.isNotificationPolicyAccessGranted) {
                manager.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
            } else host.openFirst(setting(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        })), footer = "Panggilan dan pesan dibisukan, kecuali dari orang dan app yang diizinkan."),
        SettingGroup(listOf(SettingRow("Orang, App & Jadwal") { host.openFirst(setting("android.settings.ZEN_MODE_SETTINGS"), setting(Settings.ACTION_SOUND_SETTINGS)) }))
    )

    private fun autoLock() = listOf(SettingGroup(TIMEOUTS.map { (ms, name) ->
        SettingRow(name, chosen = { timeout() == ms }) { put(Settings.System.SCREEN_OFF_TIMEOUT, ms) }
    }))

    private fun textSize() = listOf(SettingGroup(SCALES.map { (scale, name) ->
        SettingRow(name, chosen = { kotlin.math.abs(fontScale() - scale) < 0.01f }) {
            if (host.allowWrite()) runCatching { Settings.System.putFloat(host.contentResolver, Settings.System.FONT_SCALE, scale) }
        }
    }, footer = "Berlaku untuk semua app yang mengikuti ukuran teks sistem."))

    private fun dateTime() = listOf(
        SettingGroup(listOf(SettingRow("Waktu 24 Jam", isOn = { android.text.format.DateFormat.is24HourFormat(host) }, onToggle = { on ->
            if (host.allowWrite()) runCatching { Settings.System.putString(host.contentResolver, Settings.System.TIME_12_24, if (on) "24" else "12") }
        }))),
        SettingGroup(listOf(
            info("Zona Waktu") { java.util.TimeZone.getDefault().let { it.id.substringAfterLast('/').replace('_', ' ') } },
            SettingRow("Atur Tanggal, Waktu & Zona") { host.openFirst(setting(Settings.ACTION_DATE_SETTINGS)) }
        ))
    )

    private fun apps(target: (String) -> Intent): List<SettingGroup> {
        val size = host.dp(30)
        return listOf(SettingGroup(loadInstalled(host).values.distinctBy { it.componentName.packageName }.map { app ->
            val pkg = app.componentName.packageName
            SettingRow(app.name(host).takeIf { pkg != host.packageName } ?: "Beranda", image = {
                homeIcon(host, if (pkg == host.packageName) ComponentName(host, SettingsActivity::class.java) else app.componentName, size)
            }) { host.openFirst(target(pkg)) }
        }))
    }

    private companion object {
        val TIMEOUTS = listOf(15_000 to "15 Detik", 30_000 to "30 Detik", 60_000 to "1 Menit", 120_000 to "2 Menit", 300_000 to "5 Menit", 600_000 to "10 Menit", Int.MAX_VALUE to "Tidak Pernah")
        val SCALES = listOf(0.85f to "Kecil", 1f to "Bawaan", 1.15f to "Besar", 1.3f to "Lebih Besar")
    }

    private fun panelAccess() = SettingRow("Izin Panel", value = { given(Setup.panelOn(host)) }) { host.push(SettingPage.SETUP) }

    private fun given(on: Boolean) = if (on) "Diizinkan" else "Belum"

    private fun deviceName(): String =
        Settings.Global.getString(host.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL
}
