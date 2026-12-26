package dev.muzhaffar.launcher

/** Saklar yang butuh hak shell. Hanya perintah tetap ini yang bisa dijalankan KuasaService. */
enum class Radio {
    WIFI, BLUETOOTH, PESAWAT;

    fun command(on: Boolean): List<String> = when (this) {
        WIFI -> listOf("cmd", "wifi", "set-wifi-enabled", if (on) "enabled" else "disabled")
        BLUETOOTH -> listOf("cmd", "bluetooth_manager", if (on) "enable" else "disable")
        PESAWAT -> listOf("cmd", "connectivity", "airplane-mode", if (on) "enable" else "disable")
    }
}

/** Isi wifi_on dan bluetooth_on: 1 menyala, 2 menyala walau mode pesawat, 0 dan 3 mati. */
fun radioOn(value: Int): Boolean = value == 1 || value == 2
