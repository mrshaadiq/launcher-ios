package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationOrderTest {

    private data class N(val name: String, val ongoing: Boolean, val time: Long)

    private fun order(vararg items: N) = notificationOrder(items.toList(), { it.ongoing }, { it.time }).map { it.name }

    @Test
    fun `yang berjalan dulu, lalu terbaru dulu`() = assertEquals(
        listOf("unduhan", "baru", "lama"),
        order(N("lama", false, 1), N("baru", false, 5), N("unduhan", true, 2))
    )

    @Test
    fun `dua unduhan tidak bertukar tempat tiap kemajuannya diperbarui`() = assertEquals(
        listOf("pertama", "kedua"),
        order(N("pertama", true, 3), N("kedua", true, 9))
    )

    @Test
    fun `notifikasi Beranda sendiri dan pemutar musik tidak ditampilkan`() {
        assertFalse(listed(own = true, media = false))
        assertFalse(listed(own = false, media = true))
        assertTrue(listed(own = false, media = false))
    }

    @Test
    fun `kemajuan dihitung dari nilai dan batasnya`() {
        assertEquals(0.4f, progressOf(40, 100, false)!!, 0.001f)
        assertEquals(1f, progressOf(120, 100, false)!!, 0.001f)
        assertEquals(null, progressOf(0, 0, false))
        assertEquals(null, progressOf(40, 100, true))
    }
}
