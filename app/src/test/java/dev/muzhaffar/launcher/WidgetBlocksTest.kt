package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetBlocksTest {
    private val clock = PlacedWidget(-1, "builtin:clock", 1)
    private val calendar = PlacedWidget(-2, "builtin:calendar", 2)
    private val other = PlacedWidget(7, "a/b", 3)

    @Test fun jamDanKalenderBerdampinganDuaBaris() {
        val blocks = widgetBlocks(listOf(clock, calendar))
        assertEquals(listOf(listOf(clock, calendar)), blocks)
        assertEquals(2, blockRows(blocks[0]))
    }

    @Test fun widgetAplikasiLainTetapSendiri() {
        val blocks = widgetBlocks(listOf(clock, other, calendar))
        assertEquals(listOf(listOf(clock), listOf(other), listOf(calendar)), blocks)
        assertEquals(listOf(2, 3, 2), blocks.map(::blockRows))
    }
}
