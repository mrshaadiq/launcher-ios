package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeEditTest {
    private fun model(vararg slots: Slot?, dock: List<String?> = List(4) { null }): HomeModel {
        val page = MutableList<Slot?>(HomeModel.PER_PAGE) { null }
        slots.forEachIndexed { i, s -> page[i] = s }
        return HomeModel(listOf(page), dock)
    }

    private fun grid(i: Int, page: Int = 0) = Pos.Grid(page, i)
    private val a = Slot.App("a")
    private val b = Slot.App("b")
    private val c = Slot.App("c")

    @Test fun pindahKeKotakKosong() {
        val out = model(a).move(grid(0), grid(5), merge = false)
        assertNull(out.pages[0][0])
        assertEquals(a, out.pages[0][5])
    }

    @Test fun tukarKalauTidakDigabung() {
        val out = model(a, b).move(grid(0), grid(1), merge = false)
        assertEquals(b, out.pages[0][0])
        assertEquals(a, out.pages[0][1])
    }

    @Test fun tumpukDuaAplikasiJadiFolder() {
        val out = model(a, b).move(grid(0), grid(1), merge = true)
        assertNull(out.pages[0][0])
        assertEquals(Slot.Folder("Folder", listOf("b", "a")), out.pages[0][1])
    }

    @Test fun aplikasiMasukFolderYangSudahAda() {
        val out = model(a, Slot.Folder("Kerja", listOf("b", "c"))).move(grid(0), grid(1), merge = true)
        assertEquals(Slot.Folder("Kerja", listOf("b", "c", "a")), out.pages[0][1])
    }

    @Test fun dariGridKeDockKosong() {
        val out = model(a).move(grid(0), Pos.Dock(2), merge = false)
        assertEquals("a", out.dock[2])
        assertNull(out.pages[0][0])
    }

    @Test fun folderTidakBisaMasukDock() {
        val m = model(Slot.Folder("F", listOf("a", "b")))
        assertEquals(m, m.move(grid(0), Pos.Dock(0), merge = false))
    }

    @Test fun keHalamanBaru() {
        val out = model(a, b).move(grid(0), grid(3, page = 1), merge = false)
        assertEquals(2, out.pages.size)
        assertEquals(a, out.pages[1][3])
    }

    @Test fun keluarkanDariFolder() {
        val out = model(Slot.Folder("F", listOf("a", "b", "c"))).takeOutOfFolder(grid(0), "b")
        assertEquals(Slot.Folder("F", listOf("a", "c")), out.pages[0][0])
        assertEquals(b, out.pages[0][1])
    }

    @Test fun gantiNamaFolder() {
        val out = model(Slot.Folder("F", listOf("a", "b"))).renameFolder(grid(0), "Main")
        assertEquals(Slot.Folder("Main", listOf("a", "b")), out.pages[0][0])
    }

    @Test fun cadanganBarisWidgetMenggeserAplikasi() {
        val out = syncHome(model(a, b, c).reserveRows(1), setOf("a", "b", "c"))
        assertEquals(Slot.Blocked, out.pages[0][0])
        assertEquals(Slot.Blocked, out.pages[0][3])
        assertEquals(setOf("a", "b", "c"), (out.pages[0].filterIsInstance<Slot.App>().map { it.id } + out.dock.filterNotNull()).toSet())
    }

    @Test fun folderYangTergeserTetapUtuh() {
        val f = Slot.Folder("Kerja", listOf("a", "b"))
        val out = model(f).reserveRows(1)
        assertEquals(f, out.pages[0][4])
    }

    @Test fun cadanganBarisDilepasLagi() {
        val out = model().reserveRows(2).reserveRows(0)
        assertEquals(0, out.pages[0].count { it == Slot.Blocked })
    }
}
