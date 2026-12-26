package dev.muzhaffar.launcher

/** Isi satu kotak di grid home. */
sealed class Slot {
    /** Satu aplikasi, id = "paket/kelas" dari ComponentName. */
    data class App(val id: String) : Slot()

    /** Folder berisi beberapa aplikasi. */
    data class Folder(val name: String, val ids: List<String>) : Slot()

    /** Kotak yang tertutup widget. */
    object Blocked : Slot()
}

/**
 * Susunan home: halaman-halaman grid, lalu dock.
 * Kosong (null) berarti kotak tidak terisi.
 */
data class HomeModel(
    val pages: List<List<Slot?>>,
    val dock: List<String?>,
    /** Aplikasi yang sengaja dicopot dari home. Tidak dimasukkan lagi otomatis, tetap ada di Semua aplikasi. */
    val hidden: Set<String> = emptySet()
) {
    companion object {
        const val COLUMNS = 4
        const val ROWS = 6
        const val PER_PAGE = COLUMNS * ROWS
        const val DOCK_SIZE = 4

        fun empty(): HomeModel = HomeModel(
            pages = listOf(List(PER_PAGE) { null }),
            dock = List(DOCK_SIZE) { null }
        )
    }
}

/** Semua aplikasi yang disebut susunan ini, termasuk yang disembunyikan. */
fun HomeModel.ids(): Set<String> = buildSet {
    for (slot in pages.flatten()) when (slot) {
        is Slot.App -> add(slot.id)
        is Slot.Folder -> addAll(slot.ids)
        else -> {}
    }
    addAll(dock.filterNotNull())
    addAll(hidden)
}

/**
 * Susunan pertama kali: empat aplikasi terpenting di dock, sisa aplikasi bawaan di awal halaman satu.
 * [starters] urut dari yang paling penting; aplikasi lain menyusul lewat [syncHome].
 */
fun starterHome(installed: Set<String>, starters: List<String>): HomeModel {
    val apps = starters.filter { it in installed }.distinct()
    val dock = apps.take(HomeModel.DOCK_SIZE)
    val rest = apps.drop(HomeModel.DOCK_SIZE).take(HomeModel.PER_PAGE)
    return HomeModel(
        pages = listOf(List(HomeModel.PER_PAGE) { i -> rest.getOrNull(i)?.let { Slot.App(it) } }),
        dock = List(HomeModel.DOCK_SIZE) { dock.getOrNull(it) }
    )
}

/**
 * Menyesuaikan susunan dengan daftar aplikasi yang terpasang sekarang:
 * - aplikasi yang sudah dicopot dikosongkan dari grid dan dock,
 * - aplikasi baru ditaruh di kotak kosong pertama, membuat halaman baru bila perlu.
 * Aplikasi yang masih ada tetap di tempatnya, termasuk yang sedang dinonaktifkan ([away]).
 * Dock hanya diisi otomatis saat susunannya masih kosong sama sekali.
 */
fun syncHome(model: HomeModel, installed: Set<String>, away: Set<String> = emptySet()): HomeModel {
    val present = mutableSetOf<String>()
    val known = installed + away

    val pages = model.pages.map { page ->
        page.map { slot ->
            when (slot) {
                null -> null
                Slot.Blocked -> slot
                is Slot.App -> if (slot.id in known && present.add(slot.id)) slot else null
                is Slot.Folder -> {
                    val kept = slot.ids.filter { it in known && present.add(it) }
                    when {
                        kept.isEmpty() -> null
                        kept.size == 1 -> Slot.App(kept[0])
                        else -> Slot.Folder(slot.name, kept)
                    }
                }
            }
        }.toMutableList<Slot?>()
    }.toMutableList()

    val dock = model.dock.map { id ->
        if (id != null && id in known && present.add(id)) id else null
    }.toMutableList()

    // Aplikasi yang belum punya tempat di mana pun.
    val fresh = installed.filter { it !in present && it !in model.hidden }
    val queue = fresh.toMutableList()

    val blank = present.isEmpty()
    for (i in dock.indices) {
        if (blank && dock[i] == null && queue.isNotEmpty()) dock[i] = queue.removeAt(0)
    }

    for (page in pages) {
        for (i in page.indices) {
            if (page[i] == null && queue.isNotEmpty()) page[i] = Slot.App(queue.removeAt(0))
        }
    }
    while (queue.isNotEmpty()) {
        val page = MutableList<Slot?>(HomeModel.PER_PAGE) { null }
        for (i in page.indices) {
            if (queue.isEmpty()) break
            page[i] = Slot.App(queue.removeAt(0))
        }
        pages.add(page)
    }

    // Halaman kosong di belakang dibuang, supaya tidak ada halaman mati.
    while (pages.size > 1 && pages.last().all { it == null }) pages.removeAt(pages.size - 1)

    return HomeModel(
        pages = pages.map { it.toList() },
        dock = dock.toList(),
        hidden = model.hidden.filter { it in known }.toSet()
    )
}
