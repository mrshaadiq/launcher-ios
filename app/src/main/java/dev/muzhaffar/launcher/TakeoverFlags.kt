package dev.muzhaffar.launcher

/** Bagian SystemUI yang dimatikan, dalam angka StatusBarManager.disable dan disable2. */
data class TakeoverFlags(val what: Int, val what2: Int) {
    operator fun plus(other: TakeoverFlags) = TakeoverFlags(what or other.what, what2 or other.what2)

    val takesPanel get() = what and EXPAND != 0
    val takesGestures get() = what and GESTURES == GESTURES

    companion object {
        val NONE = TakeoverFlags(0, 0)
        const val EXPAND = 0x10000
        const val QUICK_SETTINGS = 0x1

        /** DISABLE_HOME dan DISABLE_RECENT: gestur bawah bawaan mati, geser kembali dari samping tetap jalan. */
        const val GESTURES = 0x200000 or 0x1000000
        const val BACK = 0x400000
    }
}

/**
 * Panel bawaan hanya mati kalau panel Beranda benar-benar bisa menggantikannya. Saat terkunci selalu dilepas,
 * supaya layar PIN tidak pernah terganggu. Saat mendatar juga, karena garis penarik Beranda tidak dipasang di sana.
 */
fun panelFlags(panelOn: Boolean, notifOn: Boolean, locked: Boolean, landscape: Boolean = false): TakeoverFlags =
    if (panelOn && notifOn && !locked && !landscape) TakeoverFlags(TakeoverFlags.EXPAND, TakeoverFlags.QUICK_SETTINGS) else TakeoverFlags.NONE

/**
 * Gestur bawah hanya diambil selama Beranda bisa menggantinya. HP bernavigasi tiga tombol tidak disentuh:
 * di sana tanda yang sama menghilangkan tombolnya.
 */
fun gestureFlags(switcherOn: Boolean, isHome: Boolean, swipeNavigation: Boolean, locked: Boolean, landscape: Boolean): TakeoverFlags =
    if (switcherOn && isHome && swipeNavigation && !locked && !landscape) TakeoverFlags(TakeoverFlags.GESTURES, 0) else TakeoverFlags.NONE

/** Selama tertutup panel, geser dari samping harus menutup panelnya, bukan memundurkan app di bawahnya. */
fun backFlags(flags: TakeoverFlags, covered: Boolean): TakeoverFlags =
    if (covered && flags.takesGestures) flags + TakeoverFlags(TakeoverFlags.BACK, 0) else flags
