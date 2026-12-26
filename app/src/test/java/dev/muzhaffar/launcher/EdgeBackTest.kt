package dev.muzhaffar.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lebar layar 400, tepi 24, jarak 32. */
class EdgeBackTest {
    private fun back(from: Float, dx: Float, dy: Float = 0f) = edgeBack(from, dx, dy, width = 400, edge = 24, slop = 32)

    @Test fun dariKiriKeDalam() = assertTrue(back(5f, 40f))
    @Test fun dariKananKeDalam() = assertTrue(back(395f, -40f))
    @Test fun dariTengahBukanKembali() = assertFalse(back(200f, 80f))
    @Test fun belumCukupJauh() = assertFalse(back(5f, 20f))
    @Test fun keLuarLayar() = assertFalse(back(395f, 40f))
    @Test fun lebihTegakDaripadaMendatar() = assertFalse(back(5f, 40f, dy = 60f))
}
