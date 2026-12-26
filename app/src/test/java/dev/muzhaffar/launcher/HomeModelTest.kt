package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeModelTest {

    private fun ids(model: HomeModel): List<String?> =
        model.pages.first().map { (it as? Slot.App)?.id }

    @Test
    fun aplikasiBaruMasukKotakKosongPertama() {
        val m = syncHome(HomeModel.empty(), setOf("a/A", "b/B"))
        assertEquals(listOf("a/A", "b/B"), m.dock.filterNotNull())
        assertEquals(null, m.pages.first()[0])
    }

    @Test
    fun aplikasiYangDicopotDikosongkan() {
        val start = syncHome(HomeModel.empty(), setOf("a/A", "b/B", "c/C"))
        val after = syncHome(start, setOf("a/A", "c/C"))
        assertEquals(listOf("a/A", null, "c/C"), after.dock.take(3))
    }

    @Test
    fun aplikasiYangTetapTidakPindah() {
        val start = syncHome(HomeModel.empty(), setOf("a/A", "b/B", "c/C", "d/D", "e/E"))
        val after = syncHome(start, setOf("a/A", "b/B", "c/C", "d/D", "e/E", "f/F"))
        assertEquals(start.dock, after.dock)
        assertEquals(start.pages.first()[0], after.pages.first()[0])
        assertEquals(Slot.App("f/F"), after.pages.first()[1])
    }

    @Test
    fun halamanBaruSaatKotakPenuh() {
        val many = (1..(HomeModel.PER_PAGE + HomeModel.DOCK_SIZE + 1)).map { "p/$it" }.toSet()
        val m = syncHome(HomeModel.empty(), many)
        assertEquals(2, m.pages.size)
        assertNull(m.pages[1].last())
        assertEquals(1, m.pages[1].count { it != null })
    }

    @Test
    fun folderKehilanganAnggotaJadiAplikasiTunggal() {
        val m = HomeModel(
            pages = listOf(listOf(Slot.Folder("Alat", listOf("a/A", "b/B")), null, null, null) + List(20) { null }),
            dock = List(HomeModel.DOCK_SIZE) { null }
        )
        val after = syncHome(m, setOf("a/A"))
        assertEquals(Slot.App("a/A"), after.pages.first()[0])
    }

    @Test
    fun aplikasiYangDicopotTidakDiisiUlang() {
        val start = syncHome(HomeModel.empty(), setOf("a/A", "b/B"))
        val removed = start.copy(
            dock = listOf("a/A", null, null, null),
            hidden = setOf("b/B")
        )
        val after = syncHome(removed, setOf("a/A", "b/B"))
        assertEquals(listOf("a/A", null, null, null), after.dock)
        assertEquals(setOf("b/B"), after.hidden)
    }

    @Test
    fun halamanKosongDibelakangDibuang() {
        val many = (1..HomeModel.PER_PAGE + HomeModel.DOCK_SIZE + 1).map { "p/$it" }.toSet()
        val full = syncHome(HomeModel.empty(), many)
        val after = syncHome(full, emptySet())
        assertEquals(1, after.pages.size)
    }

    @Test
    fun `susunan pertama mengisi dock lalu awal halaman satu`() {
        val installed = linkedSetOf("a", "kamera", "jam", "musik", "pesan", "telepon", "web")
        val home = syncHome(starterHome(installed, listOf("telepon", "web", "pesan", "musik", "kamera", "jam")), installed)
        assertEquals(listOf("telepon", "web", "pesan", "musik"), home.dock)
        assertEquals(listOf("kamera", "jam", "a"), home.pages[0].filterIsInstance<Slot.App>().map { it.id })
    }

    private val folderPage = listOf(Slot.Folder("Alat", listOf("a/A", "b/B")), Slot.App("c/C")) + List(HomeModel.PER_PAGE - 2) { null }

    @Test
    fun `app yang sedang nonaktif tetap di folder dan kotaknya`() {
        val m = HomeModel(pages = listOf(folderPage), dock = listOf("d/D", null, null, null))
        val after = syncHome(m, installed = setOf("a/A"), away = setOf("b/B", "c/C", "d/D"))
        assertEquals(m, after)
    }

    @Test
    fun `app nonaktif yang disembunyikan tetap tersembunyi`() {
        val m = HomeModel(pages = listOf(folderPage), dock = List(HomeModel.DOCK_SIZE) { null }, hidden = setOf("x/X"))
        val after = syncHome(m, installed = setOf("a/A", "b/B", "c/C"), away = setOf("x/X"))
        assertEquals(setOf("x/X"), after.hidden)
    }

    @Test
    fun `app baru tidak masuk ke dock yang sengaja dikosongkan`() {
        val m = HomeModel(pages = listOf(folderPage), dock = listOf("d/D", null, null, null))
        val after = syncHome(m, setOf("a/A", "b/B", "c/C", "d/D", "baru/B"))
        assertEquals(listOf("d/D", null, null, null), after.dock)
        assertEquals(Slot.App("baru/B"), after.pages[0][2])
    }
}
