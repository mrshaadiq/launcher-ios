package dev.muzhaffar.launcher

import android.view.MotionEvent

/**
 * Merangkai kejadian mentah layar sentuh menjadi sentuhan biasa. Hanya jari pertama, dan hanya kalau mulainya di
 * [zone] piksel terbawah; sentuhan lain tidak pernah keluar dari sini.
 */
class TouchReader(private val maxX: Int, private val maxY: Int, private val width: Int, private val height: Int, private val zone: Int) {
    data class Touch(val action: Int, val x: Float, val y: Float)

    /** Layar hanya mengirim yang berubah, jadi letak terakhir tiap jari harus diingat walau jarinya sudah lepas. */
    private val xs = IntArray(FINGERS)
    private val ys = IntArray(FINGERS)
    private val down = BooleanArray(FINGERS)
    private var slot = 0

    /** Jari yang diikuti, dan apakah Beranda sudah diberi tahu. */
    private var finger = -1
    private var told = false
    private var moved = false

    fun read(type: Int, code: Int, value: Int): Touch? {
        if (type == SYN) return if (code == DROPPED) lose() else if (code == 0) frame() else null
        if (type != ABS) return null
        if (code == SLOT) slot = value.coerceIn(0, FINGERS - 1)
        when (code) {
            X -> xs[slot] = value
            Y -> ys[slot] = value
            ID -> {
                if (value >= 0 && down.none { it }) finger = slot
                down[slot] = value >= 0
            }
            else -> return null
        }
        if (slot == finger) moved = true
        return null
    }

    private fun frame(): Touch? {
        if (finger < 0 || !moved) return null
        moved = false
        val x = xs[finger] * width / (maxX + 1f)
        val y = ys[finger] * height / (maxY + 1f)
        return when {
            !down[finger] -> {
                finger = -1
                if (told) Touch(MotionEvent.ACTION_UP, x, y).also { told = false } else null
            }
            told -> Touch(MotionEvent.ACTION_MOVE, x, y)
            y >= height - zone -> Touch(MotionEvent.ACTION_DOWN, x, y).also { told = true }
            else -> {
                finger = -1
                null
            }
        }
    }

    /** Ada kejadian yang terlewat, jadi keadaan jarinya tidak bisa dipercaya lagi. */
    private fun lose(): Touch? {
        down.fill(false)
        val last = if (told) Touch(MotionEvent.ACTION_CANCEL, xs[finger] * width / (maxX + 1f), ys[finger] * height / (maxY + 1f)) else null
        finger = -1
        told = false
        return last
    }

    private companion object {
        const val FINGERS = 16
        const val SYN = 0
        const val DROPPED = 3
        const val ABS = 3
        const val SLOT = 0x2f
        const val X = 0x35
        const val Y = 0x36
        const val ID = 0x39
    }
}

data class TouchScreen(val path: String, val maxX: Int, val maxY: Int)

/** Memilih layar sentuh dari keluaran `getevent -p`. Panel sentuh yang menggerakkan penunjuk tidak ikut. */
fun touchScreens(listing: String): List<TouchScreen> = listing.split("add device").mapNotNull { device ->
    fun max(code: String) = Regex("""\b$code\s+: value -?\d+, min -?\d+, max (\d+)""").find(device)?.groupValues?.get(1)?.toInt()
    val path = Regex("""/dev/input/\w+""").find(device)?.value
    val x = max("0035")
    val y = max("0036")
    if (path == null || x == null || y == null || max("0039") == null || "INPUT_PROP_DIRECT" !in device) null else TouchScreen(path, x, y)
}
