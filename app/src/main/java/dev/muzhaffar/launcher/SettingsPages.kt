package dev.muzhaffar.launcher

import android.content.Context
import android.content.Intent
import android.app.NotificationManager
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
    val onClick: (() -> Unit)? = null
)

class SettingGroup(val rows: List<SettingRow>, val header: String? = null, val footer: String? = null)

enum class SettingPage(val title: String, val icon: Int = 0, val color: Int = 0, val intro: String? = null) {
    ROOT("Pengaturan"),
    GENERAL("Umum", R.drawable.ic_set_general, SettingColors.GRAY,
        "Kelola pengaturan keseluruhan HP, seperti pembaruan perangkat lunak, bahasa, papan ketik, dan lainnya."),
    ABOUT("Mengenai", R.drawable.ic_set_info, SettingColors.GRAY),
    CONTROL("Pusat Kontrol", R.drawable.ic_set_control, SettingColors.GRAY,
        "Geser ke bawah dari kanan atas untuk membuka Pusat Kontrol. Tahan kartu konektivitas untuk melihat sakelar lainnya."),
    DISPLAY("Layar & Kecerahan", R.drawable.ic_cc_sun, 0xFF0088FF.toInt()),
    HOME("Layar Utama & Pemindah App", R.drawable.ic_set_home, SettingColors.INDIGO,
        "Atur Beranda sebagai layar utama dan cara berpindah antar-app."),
    WALLPAPER("Wallpaper", R.drawable.ic_set_wallpaper, SettingColors.CYAN),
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
    private fun page(p: SettingPage) =
        SettingRow(p.title, p.icon, p.color) { host.push(p) }
    private fun info(title: String, value: () -> String) = SettingRow(title, value = value)
    private fun prefToggle(title: String, key: String, get: (Context) -> Boolean) = SettingRow(
        title, isOn = { get(host) }, onToggle = { Prefs.get(host).edit().putBoolean(key, it).apply() }
    )

    fun of(page: SettingPage): List<SettingGroup> = when (page) {
        SettingPage.ROOT -> root()
        SettingPage.GENERAL -> general()
        SettingPage.ABOUT -> about()
        SettingPage.CONTROL -> control()
        SettingPage.DISPLAY -> display()
        SettingPage.HOME -> home()
        SettingPage.WALLPAPER -> wallpaper()
        SettingPage.NOTIFICATIONS -> notifications()
        SettingPage.LOCK -> lock()
    }

    private fun root() = listOf(
        SettingGroup(listOf(SettingRow(deviceName(), view = { host.profileCard(deviceName()) }) { host.push(SettingPage.ABOUT) })),
        SettingGroup(listOf(
            link("Mode Pesawat", R.drawable.ic_cc_airplane, Tokens.ORANGE, setting(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) {
                flag(Settings.Global.AIRPLANE_MODE_ON)
            },
            link("Wi-Fi", R.drawable.ic_cc_wifi, Tokens.BLUE, setting(Settings.ACTION_WIFI_SETTINGS)) { flag(Settings.Global.WIFI_ON) },
            link("Bluetooth", R.drawable.ic_cc_bluetooth, Tokens.BLUE, setting(Settings.ACTION_BLUETOOTH_SETTINGS)) { flag(Settings.Global.BLUETOOTH_ON) },
            link("Seluler", R.drawable.ic_cc_data, Tokens.GREEN, setting(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), setting(Settings.ACTION_WIRELESS_SETTINGS)),
            link("Hotspot Pribadi", R.drawable.ic_cc_hotspot, Tokens.GREEN, setting("android.settings.TETHER_SETTINGS"), setting(Settings.ACTION_WIRELESS_SETTINGS)),
            link("Baterai", R.drawable.ic_set_battery, Tokens.GREEN, setting(Intent.ACTION_POWER_USAGE_SUMMARY)) {
                "${host.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%"
            }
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
            link("Suara & Haptik", R.drawable.ic_cc_volume, SettingColors.PINK, setting(Settings.ACTION_SOUND_SETTINGS)),
            link("Fokus", R.drawable.ic_cc_moon, SettingColors.INDIGO, setting("android.settings.ZEN_MODE_SETTINGS"), setting(Settings.ACTION_SOUND_SETTINGS))
        )),
        SettingGroup(listOf(
            page(SettingPage.LOCK),
            link("Sidik Jari & Kode Sandi", R.drawable.ic_set_finger, Tokens.GREEN, setting(Settings.ACTION_SECURITY_SETTINGS)),
            link("Privasi & Keamanan", R.drawable.ic_set_hand, Tokens.BLUE, setting(Settings.ACTION_PRIVACY_SETTINGS), setting(Settings.ACTION_SECURITY_SETTINGS))
        )),
        SettingGroup(listOf(
            link("App", R.drawable.ic_set_apps, SettingColors.INDIGO, setting(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS), setting(Settings.ACTION_APPLICATION_SETTINGS))
        ))
    )

    private fun general() = listOf(
        SettingGroup(listOf(
            page(SettingPage.ABOUT),
            link("Pembaruan Perangkat Lunak", R.drawable.ic_set_update, SettingColors.GRAY,
                setting("android.settings.SYSTEM_UPDATE_SETTINGS"), setting(Settings.ACTION_DEVICE_INFO_SETTINGS)),
            link("Penyimpanan HP", R.drawable.ic_set_storage, SettingColors.GRAY, setting(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        )),
        SettingGroup(listOf(
            link("Tanggal & Waktu", R.drawable.ic_set_clock, Tokens.BLUE, setting(Settings.ACTION_DATE_SETTINGS)),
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
        SettingGroup(listOf(accessibility(), SettingRow("Ubah Kecerahan & Rotasi", value = { given(Settings.System.canWrite(host)) }) {
            host.openFirst(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${host.packageName}")))
        }, SettingRow("Jangan Ganggu", value = {
            given(host.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted)
        }) { host.openFirst(setting(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }),
            header = "Izin", footer = "Tanpa izin aksesibilitas, geseran dari tepi atas tidak berfungsi.")
    )

    private fun display() = listOf(
        SettingGroup(listOf(
            SettingRow("Tampilan Terang dan Gelap", view = { host.appearancePicker() }),
            SettingRow("Otomatis", isOn = { Prefs.appearance(host) == 0 }, onToggle = { on ->
                host.setAppearance(if (on) 0 else if (IosColors(host).dark) 2 else 1)
            })
        ), header = "Tampilan", footer = "Berlaku untuk layar milik Beranda. Otomatis mengikuti mode gelap Android."),
        SettingGroup(listOf(SettingRow("Kecerahan", view = { host.brightnessSlider() })), header = "Kecerahan"),
        SettingGroup(listOf(SettingRow("Liquid Glass", view = { host.glassSlider() })), header = "Liquid Glass",
            footer = "Kiri lebih bening, kanan lebih buram supaya tulisan mudah dibaca."),
        SettingGroup(listOf(SettingRow("Ukuran Teks, Kunci Otomatis & Lainnya") { host.openFirst(setting(Settings.ACTION_DISPLAY_SETTINGS)) }))
    )

    private fun home() = listOf(
        SettingGroup(listOf(SettingRow("App Layar Utama") { host.openFirst(setting(Settings.ACTION_HOME_SETTINGS)) }),
            footer = "Pilih Beranda supaya tombol dan gestur pulang membukanya."),
        SettingGroup(listOf(prefToggle("Pemindah App Gaya iOS", Prefs.SWITCHER_ENABLED, Prefs::switcherEnabled), accessibility()),
            footer = "Usap ke atas dari tepi bawah lalu tahan. Beranda mencatat app yang baru dibuka dan memotret layarnya untuk kartu. Urutan app disimpan di HP. Potret hanya ada di memori dan tidak dikirim.")
    )

    private fun wallpaper() = listOf(
        SettingGroup(listOf(SettingRow("Pratinjau Wallpaper", view = { host.wallpaperPreview() }))),
        SettingGroup(listOf(SettingRow("Tambah Wallpaper Baru", button = true) { host.pickWallpaper() })),
        SettingGroup(listOf(SettingRow("Samakan Wallpaper Android", button = true) { host.matchSystemWallpaper() }),
            footer = "Wallpaper Android terlihat sekejap saat pulang dari app. Kalau sama dengan Beranda, perpindahannya menyatu.")
    )

    private fun notifications() = listOf(
        SettingGroup(listOf(SettingRow("Akses Notifikasi", value = { given(host.listens(NotifService::class.java, "enabled_notification_listeners")) }) {
            host.openFirst(setting(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }), footer = "Dibutuhkan supaya notifikasi dan pemutar musik tampil di Beranda."),
        SettingGroup(listOf(
            SettingRow("Notifikasi per App") { host.openFirst(setting("android.settings.ALL_APPS_NOTIFICATION_SETTINGS"), setting("android.settings.NOTIFICATION_SETTINGS")) }
        ))
    )

    private fun lock() = listOf(
        SettingGroup(listOf(prefToggle("Layar Kunci Beranda", Prefs.LOCK_ENABLED, Prefs::lockEnabled))),
        SettingGroup(listOf(accessibility()), footer = "Dibutuhkan supaya layar kunci muncul saat layar dinyalakan.")
    )

    private fun accessibility() = SettingRow("Aksesibilitas", value = {
        given(host.listens(PanelService::class.java, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES))
    }) { host.openFirst(setting(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

    private fun given(on: Boolean) = if (on) "Diizinkan" else "Belum"

    private fun deviceName(): String =
        Settings.Global.getString(host.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL
}
