package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

/** Kejadian tombol: jenis 1; daya 116, volume atas 115. */
class PowerKeysTest {
    private val keys = PowerKeys()

    @Test fun dayaDitekanMulaiDihitung() = assertEquals(PowerKeys.Press.WAIT, keys.read(1, 116, 1))
    @Test fun dayaDilepasBatal() {
        keys.read(1, 116, 1)
        assertEquals(PowerKeys.Press.CANCEL, keys.read(1, 116, 0))
    }
    @Test fun dayaDanVolumeAtasLangsung() {
        keys.read(1, 116, 1)
        assertEquals(PowerKeys.Press.MENU, keys.read(1, 115, 1))
    }
    @Test fun volumeDuluLaluDaya() {
        keys.read(1, 115, 1)
        assertEquals(PowerKeys.Press.MENU, keys.read(1, 116, 1))
    }
    @Test fun volumeSajaDiabaikan() = assertEquals(null, keys.read(1, 115, 1))
    @Test fun ulanganTombolTidakMenghitungUlang() {
        keys.read(1, 116, 1)
        assertEquals(null, keys.read(1, 116, 2))
    }
    @Test fun sentuhanDanTombolLainDiabaikan() {
        assertEquals(null, keys.read(3, 53, 532))
        assertEquals(null, keys.read(1, 114, 1))
    }
}
