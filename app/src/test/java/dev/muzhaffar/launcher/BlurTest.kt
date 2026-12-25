package dev.muzhaffar.launcher

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test fun warnaRataTidakBerubah() {
        val px = IntArray(25) { 0xFF336699.toInt() }
        assertArrayEquals(px, boxBlur(px, 5, 5, 2))
    }

    @Test fun titikTerangMenyebar() {
        val px = IntArray(25) { black }
        px[12] = white
        val out = boxBlur(px, 5, 5, 1)
        assertTrue((out[12] and 0xFF) < 255)
        assertTrue((out[11] and 0xFF) > 0)
        assertEquals(255, out[0] ushr 24)
    }

    @Test fun radiusNolSalinanSama() {
        val px = intArrayOf(black, white, white, black)
        assertArrayEquals(px, boxBlur(px, 2, 2, 0))
    }
}
