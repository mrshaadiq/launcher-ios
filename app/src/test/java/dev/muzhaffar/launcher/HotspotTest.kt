package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class HotspotTest {
    @Test
    fun `koneksi yang dibagikan lewat Wi-Fi berarti hotspot menyala`() {
        for (name in listOf("wlan0", "wlan1", "ap0", "swlan0", "softap0", "ap_br_wlan1"))
            assertEquals(name, true, hotspotOn(listOf(name)))
    }

    @Test
    fun `berbagi lewat USB atau Bluetooth saja bukan hotspot`() =
        assertEquals(false, hotspotOn(listOf("rndis0", "usb0", "ncm0", "bt-pan")))

    @Test
    fun `tidak ada yang dibagikan berarti mati`() = assertEquals(false, hotspotOn(emptyList()))

    @Test
    fun `belum ada kabar dari sistem berarti tidak diketahui`() = assertEquals(null, hotspotOn(null))
}
