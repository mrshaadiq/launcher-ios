package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioTest {
    @Test
    fun `tiap saklar punya perintahnya sendiri`() {
        assertEquals(listOf("cmd", "wifi", "set-wifi-enabled", "enabled"), Radio.WIFI.command(true))
        assertEquals(listOf("cmd", "wifi", "set-wifi-enabled", "disabled"), Radio.WIFI.command(false))
        assertEquals(listOf("cmd", "bluetooth_manager", "enable"), Radio.BLUETOOTH.command(true))
        assertEquals(listOf("cmd", "connectivity", "airplane-mode", "disable"), Radio.PESAWAT.command(false))
    }

    @Test
    fun `nilai 3 berarti Wi-Fi dimatikan mode pesawat, bukan menyala`() {
        assertTrue(radioOn(1))
        assertTrue(radioOn(2))
        assertFalse(radioOn(0))
        assertFalse(radioOn(3))
    }
}
