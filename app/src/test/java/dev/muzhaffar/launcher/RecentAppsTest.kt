package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentAppsTest {
    @Test
    fun usedAppMovesToFrontWithoutDuplicates() {
        val list = mutableListOf("a", "b", "c")
        bringToFront(list, "c", 3) { x, y -> x == y }
        assertEquals(listOf("c", "a", "b"), list)
    }

    @Test
    fun oldestFallsOffWhenFull() {
        val list = mutableListOf("a", "b")
        bringToFront(list, "c", 2) { x, y -> x == y }
        assertEquals(listOf("c", "a"), list)
    }

    @Test
    fun olderCardsStackLeftAndPassedCardsLeaveRight() {
        val x = listOf(-4f, -3f, -2f, -1f, 0f, 1f).map { switcherOffset(it) }
        assertEquals(x.sorted(), x)
        assertTrue("kartu lama tetap terlihat", x.first() > -0.5f)
        assertTrue("kartu yang dilewati keluar layar", x.last() - 0.32f > 0.5f)
    }
}
