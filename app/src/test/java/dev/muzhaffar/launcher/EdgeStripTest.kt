package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EdgeStripTest {

    @Test
    fun `garis berakhir tepat di tepi bawah status bar`() {
        assertEquals(69 until 132, edgeStrip(statusBar = 132, wanted = 63, landscape = false))
    }

    @Test
    fun `status bar pendek tetap menyisakan sepertiga atas untuk panel sistem`() {
        assertEquals(20 until 60, edgeStrip(statusBar = 60, wanted = 63, landscape = false))
    }

    @Test
    fun `layar mendatar tidak memakai garis`() {
        assertNull(edgeStrip(statusBar = 132, wanted = 63, landscape = true))
    }

    @Test
    fun `panel bawaan mati, garis memenuhi status bar dari tepi teratas`() {
        assertEquals(0 until 132, edgeStrip(statusBar = 132, wanted = 63, landscape = false, taken = true))
    }

    @Test
    fun `layar mendatar tetap tanpa garis walau panel bawaan mati`() {
        assertNull(edgeStrip(statusBar = 132, wanted = 63, landscape = true, taken = true))
    }
}
