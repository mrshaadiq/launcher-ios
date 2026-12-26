package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

/** Sebagian HP mengabari layar mati beberapa detik terlambat, bahkan setelah layarnya menyala lagi. */
class ScreenOffTest {
    @Test fun layarMemangMati() = assertEquals(true, screenWentOff(awake = false, locked = false, keyguard = false))
    @Test fun matiLagiSelagiTerkunci() = assertEquals(true, screenWentOff(awake = false, locked = true, keyguard = true))
    @Test fun terlambatDanBelumDitangani() = assertEquals(true, screenWentOff(awake = true, locked = false, keyguard = true))
    @Test fun terlambatDanSudahDitanganiTidakMenutupiPin() = assertEquals(false, screenWentOff(awake = true, locked = true, keyguard = true))
    @Test fun terlambatDanSudahDibuka() = assertEquals(false, screenWentOff(awake = true, locked = false, keyguard = false))
}
