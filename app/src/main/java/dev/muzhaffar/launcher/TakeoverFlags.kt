package dev.muzhaffar.launcher

/** Bagian SystemUI yang dimatikan, dalam angka StatusBarManager.disable dan disable2. */
data class TakeoverFlags(val what: Int, val what2: Int) {
    companion object {
        val NONE = TakeoverFlags(0, 0)
        const val EXPAND = 0x10000
        const val QUICK_SETTINGS = 0x1
    }
}

/**
 * Panel bawaan hanya mati kalau panel Beranda benar-benar bisa menggantikannya. Saat terkunci selalu dilepas,
 * supaya layar PIN tidak pernah terganggu. Saat mendatar juga, karena garis penarik Beranda tidak dipasang di sana.
 */
fun panelFlags(panelOn: Boolean, notifOn: Boolean, locked: Boolean, landscape: Boolean = false): TakeoverFlags =
    if (panelOn && notifOn && !locked && !landscape) TakeoverFlags(TakeoverFlags.EXPAND, TakeoverFlags.QUICK_SETTINGS) else TakeoverFlags.NONE
