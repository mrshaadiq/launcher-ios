package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTextTest {
    @Test
    fun storageUsesDecimalUnitsAndIndonesianComma() {
        assertEquals("256 GB", gigabytes(256_000_000_000))
        assertEquals("6,1 GB", gigabytes(6_130_000_000))
    }

    @Test
    fun lockDateIsIndonesian() {
        assertEquals("Sabtu, 26 Desember", lockDate(java.time.LocalDate.of(2026, 12, 26)))
    }
}
