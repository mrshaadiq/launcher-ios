package dev.muzhaffar.launcher

import java.util.Locale

/**
 * Teks info perangkat untuk layar uji. Kotlin murni, tanpa impor Android,
 * supaya bisa diuji lewat JVM.
 *
 * navMode: nilai Settings.Secure "navigation_mode" (0 = 3 tombol, 1 = 2 tombol, 2 = gestur).
 * Nilai lain, termasuk -1 saat tidak terbaca, ditulis sebagai "tidak diketahui".
 */
fun infoText(release: String, sdk: Int, navMode: Int, totalRamBytes: Long): String {
    val nav = when (navMode) {
        0 -> "3 tombol"
        1 -> "2 tombol"
        2 -> "gestur"
        else -> "tidak diketahui"
    }
    val gb = totalRamBytes / (1024.0 * 1024.0 * 1024.0)
    val ram = String.format(Locale.forLanguageTag("id-ID"), "%.1f GB", gb)
    return "Android $release (SDK $sdk)\nNavigasi: $nav\nRAM: $ram"
}
