package dev.muzhaffar.launcher

/**
 * Blur kotak beberapa kali (mendekati Gaussian). Dipakai sekali pada gambar yang sudah dikecilkan,
 * jadi murah. Alpha hasil selalu penuh.
 */
fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int, passes: Int = 3): IntArray {
    var src = pixels.copyOf()
    if (radius <= 0) return src
    var dst = IntArray(src.size)
    repeat(passes) {
        blurLine(src, dst, width, height, radius, horizontal = true)
        blurLine(dst, src, width, height, radius, horizontal = false)
    }
    return src
}

private fun blurLine(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int, horizontal: Boolean) {
    val lines = if (horizontal) height else width
    val length = if (horizontal) width else height
    val step = if (horizontal) 1 else width
    val div = radius * 2 + 1
    for (line in 0 until lines) {
        val base = if (horizontal) line * width else line
        var r = 0
        var g = 0
        var b = 0
        for (i in -radius..radius) {
            val c = src[base + i.coerceIn(0, length - 1) * step]
            r += c shr 16 and 0xFF
            g += c shr 8 and 0xFF
            b += c and 0xFF
        }
        for (i in 0 until length) {
            dst[base + i * step] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            val add = src[base + (i + radius + 1).coerceAtMost(length - 1) * step]
            val drop = src[base + (i - radius).coerceAtLeast(0) * step]
            r += (add shr 16 and 0xFF) - (drop shr 16 and 0xFF)
            g += (add shr 8 and 0xFF) - (drop shr 8 and 0xFF)
            b += (add and 0xFF) - (drop and 0xFF)
        }
    }
}
