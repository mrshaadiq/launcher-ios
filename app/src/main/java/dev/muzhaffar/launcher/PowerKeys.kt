package dev.muzhaffar.launcher

/** Mengenali cara membuka menu daya dari kejadian tombol. Selain tombol daya dan volume atas diabaikan. */
class PowerKeys {
    enum class Press { WAIT, CANCEL, MENU }

    private var power = false
    private var volume = false

    fun read(type: Int, code: Int, value: Int): Press? {
        // Nilai 2 berarti tombolnya masih ditahan, bukan ditekan lagi.
        if (type != 1 || value !in 0..1) return null
        when (code) {
            POWER -> power = value == 1
            VOLUME_UP -> volume = value == 1
            else -> return null
        }
        return when {
            power && volume -> Press.MENU
            code != POWER -> null
            power -> Press.WAIT
            else -> Press.CANCEL
        }
    }

    private companion object {
        const val POWER = 116
        const val VOLUME_UP = 115
    }
}
