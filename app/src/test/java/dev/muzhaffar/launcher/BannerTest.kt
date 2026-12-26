package dev.muzhaffar.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerTest {
    private fun shows(high: Boolean = true, quiet: Boolean = false, update: Boolean = false, once: Boolean = false, muted: Boolean = false) =
        bannerWorthy(high, quiet, update, once, muted)

    @Test fun `notifikasi penting baru tampil`() = assertTrue(shows())
    @Test fun `yang tidak penting tidak tampil`() = assertFalse(shows(high = false))
    @Test fun `ditahan Jangan Ganggu tidak tampil`() = assertFalse(shows(quiet = true))
    @Test fun `perubahan senyap tidak tampil lagi`() = assertFalse(shows(update = true, once = true))
    @Test fun `pesan baru di notifikasi yang sama tampil lagi`() = assertTrue(shows(update = true, once = false))
    @Test fun `yang pertama kali tampil walau hanya bersuara sekali`() = assertTrue(shows(update = false, once = true))
    @Test fun `anggota grup yang diwakili ringkasannya tidak tampil sendiri`() = assertFalse(shows(muted = true))

    /** Notification.GROUP_ALERT_ALL = 0, SUMMARY = 1, CHILDREN = 2. */
    @Test fun `aturan suara grup`() {
        assertFalse(groupMuted(grouped = false, summary = false, behavior = 1))
        assertFalse(groupMuted(grouped = true, summary = false, behavior = 0))
        assertTrue(groupMuted(grouped = true, summary = false, behavior = 1))
        assertFalse(groupMuted(grouped = true, summary = true, behavior = 1))
        assertTrue(groupMuted(grouped = true, summary = true, behavior = 2))
    }
}
