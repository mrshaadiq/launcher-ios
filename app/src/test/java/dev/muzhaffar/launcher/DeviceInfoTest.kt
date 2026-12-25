package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceInfoTest {
    private val gb8 = 8L * 1024 * 1024 * 1024

    @Test
    fun gestur() = assertEquals(
        "Android 15 (SDK 35)\nNavigasi: gestur\nRAM: 8,0 GB",
        infoText("15", 35, 2, gb8)
    )

    @Test
    fun tigaTombol() = assertTrue(infoText("15", 35, 0, gb8).contains("Navigasi: 3 tombol"))

    @Test
    fun duaTombol() = assertTrue(infoText("15", 35, 1, gb8).contains("Navigasi: 2 tombol"))

    @Test
    fun tidakTerbaca() = assertTrue(infoText("15", 35, -1, gb8).contains("Navigasi: tidak diketahui"))
}
