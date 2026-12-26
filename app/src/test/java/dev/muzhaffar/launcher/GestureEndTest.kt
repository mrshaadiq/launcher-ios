package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

/** Jarak dalam dp, kecepatan dalam dp per detik. up positif ke atas, side positif ke kanan. */
class GestureEndTest {

    private fun end(up: Float = 0f, side: Float = 0f, vUp: Float = 0f, vSide: Float = 0f, held: Boolean = false) =
        gestureEnd(up, side, vUp, vSide, held)

    @Test fun `usap cepat ke atas pulang`() = assertEquals(GestureEnd.HOME, end(up = 40f, vUp = 900f))
    @Test fun `ditarik jauh lalu dilepas pulang`() = assertEquals(GestureEnd.HOME, end(up = 200f))
    @Test fun `ditahan membuka pemindah app`() = assertEquals(GestureEnd.SWITCHER, end(up = 200f, held = true))
    @Test fun `ditahan lalu dilempar tetap pulang`() = assertEquals(GestureEnd.HOME, end(up = 300f, vUp = 1800f, held = true))
    @Test fun `ditarik lalu dikembalikan batal`() = assertEquals(GestureEnd.STAY, end(up = 120f, vUp = -500f))
    @Test fun `sentuhan kecil batal`() = assertEquals(GestureEnd.STAY, end(up = 12f, vUp = 40f))
    @Test fun `geser ke kanan ke app sebelumnya`() = assertEquals(GestureEnd.OLDER, end(up = 8f, side = 120f))
    @Test fun `sentakan ke kanan ke app sebelumnya`() = assertEquals(GestureEnd.OLDER, end(up = 4f, side = 30f, vSide = 900f))
    @Test fun `geser ke kiri tidak ke mana-mana`() = assertEquals(GestureEnd.STAY, end(up = 4f, side = -120f))
}
