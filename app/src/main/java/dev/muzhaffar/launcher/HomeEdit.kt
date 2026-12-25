package dev.muzhaffar.launcher

/** Posisi satu kotak di home. */
sealed class Pos {
    data class Grid(val page: Int, val index: Int) : Pos()
    data class Dock(val index: Int) : Pos()
}

fun HomeModel.slotAt(pos: Pos): Slot? = when (pos) {
    is Pos.Grid -> pages.getOrNull(pos.page)?.getOrNull(pos.index)
    is Pos.Dock -> dock.getOrNull(pos.index)?.let { Slot.App(it) }
}

private fun HomeModel.put(pos: Pos, slot: Slot?): HomeModel = when (pos) {
    is Pos.Grid -> {
        val all = pages.toMutableList()
        while (all.size <= pos.page) all.add(List(HomeModel.PER_PAGE) { null })
        all[pos.page] = all[pos.page].toMutableList().also { it[pos.index] = slot }
        copy(pages = all)
    }
    is Pos.Dock -> copy(dock = dock.toMutableList().also { it[pos.index] = (slot as? Slot.App)?.id })
}

/**
 * Memindahkan isi satu kotak ke kotak lain. merge = dijatuhkan tepat di atas ikon,
 * sehingga jadi folder (atau masuk folder). Selain itu isi kedua kotak bertukar.
 */
fun HomeModel.move(from: Pos, to: Pos, merge: Boolean): HomeModel {
    if (from == to) return this
    val source = slotAt(from) ?: return this
    val target = slotAt(to)
    if (source == Slot.Blocked || target == Slot.Blocked) return this

    if (merge && to is Pos.Grid && source is Slot.App && target != null) {
        val folder = when (target) {
            is Slot.App -> Slot.Folder("Folder", listOf(target.id, source.id))
            is Slot.Folder -> target.copy(ids = target.ids + source.id)
            Slot.Blocked -> return this
        }
        return put(from, null).put(to, folder)
    }

    // Dock hanya boleh berisi aplikasi tunggal.
    if (to is Pos.Dock && source !is Slot.App) return this
    if (from is Pos.Dock && target != null && target !is Slot.App) return this
    return put(from, target).put(to, source)
}

/** Mengeluarkan satu aplikasi dari folder ke kotak kosong pertama di halaman yang sama atau sesudahnya. */
fun HomeModel.takeOutOfFolder(pos: Pos.Grid, id: String): HomeModel {
    val folder = slotAt(pos) as? Slot.Folder ?: return this
    val rest = folder.ids - id
    var out = put(pos, if (rest.size == 1) Slot.App(rest[0]) else folder.copy(ids = rest))
    var page = pos.page
    while (true) {
        val free = out.pages.getOrNull(page)?.indexOfFirst { it == null } ?: 0
        if (free >= 0) return out.put(Pos.Grid(page, free), Slot.App(id))
        page++
    }
}

fun HomeModel.renameFolder(pos: Pos.Grid, name: String): HomeModel {
    val folder = slotAt(pos) as? Slot.Folder ?: return this
    return put(pos, folder.copy(name = name.ifBlank { folder.name }))
}

/**
 * Menyisihkan baris teratas halaman pertama untuk widget. Isi yang tergeser (termasuk folder)
 * dipindah utuh ke kotak kosong berikutnya.
 */
fun HomeModel.reserveRows(rows: Int): HomeModel {
    val count = rows.coerceIn(0, HomeModel.ROWS - 1) * HomeModel.COLUMNS
    val displaced = pages.first().take(count).filter { it != null && it != Slot.Blocked }
    val first = pages.first().mapIndexed { i, slot ->
        when {
            i < count -> Slot.Blocked
            slot == Slot.Blocked -> null
            else -> slot
        }
    }
    var out = copy(pages = listOf(first) + pages.drop(1))
    var page = 0
    for (slot in displaced) {
        var free = out.pages.getOrNull(page)?.indexOfFirst { it == null } ?: 0
        while (free < 0) {
            page++
            free = out.pages.getOrNull(page)?.indexOfFirst { it == null } ?: 0
        }
        out = out.put(Pos.Grid(page, free), slot)
    }
    return out
}
