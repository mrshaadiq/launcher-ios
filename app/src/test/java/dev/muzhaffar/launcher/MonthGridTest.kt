package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class MonthGridTest {
    @Test fun desember2026MulaiSelasa() {
        val cells = monthCells(YearMonth.of(2026, 12))
        assertEquals(null, cells[0])
        assertEquals(1, cells[1])
        assertEquals(31, cells.last())
        assertEquals(32, cells.size)
    }
}
