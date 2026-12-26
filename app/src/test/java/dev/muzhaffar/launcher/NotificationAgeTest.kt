package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationAgeTest {
    private fun age(minutes: Long) = notificationAge(minutes * 60_000, 0) { "jam" }

    @Test
    fun followsIosWording() {
        assertEquals("sekarang", age(0))
        assertEquals("1 mnt lalu", age(1))
        assertEquals("59 mnt lalu", age(59))
        assertEquals("1 jam lalu", age(60))
        assertEquals("3 jam lalu", age(239))
        assertEquals("jam", age(240))
    }

    @Test
    fun clockSkewCountsAsNow() = assertEquals("sekarang", age(-5))

    @Test
    fun clockIsIndonesian() {
        val zone = java.time.ZoneId.of("Asia/Jakarta")
        fun at(day: Int, hour: Int) = java.time.ZonedDateTime.of(2026, 12, day, hour, 17, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("2.17", notificationClock(at(26, 9), at(26, 2), false, zone))
        assertEquals("Kemarin 12.17", notificationClock(at(26, 9), at(25, 12), true, zone))
        assertEquals("20 Des", notificationClock(at(26, 9), at(20, 12), true, zone))
    }
}
