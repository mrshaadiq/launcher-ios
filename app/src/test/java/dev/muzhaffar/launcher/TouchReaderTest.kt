package dev.muzhaffar.launcher

import dev.muzhaffar.launcher.TouchReader.Touch
import org.junit.Assert.assertEquals
import org.junit.Test

/** Layar 1000 x 2000, sensornya 10 kali lebih halus. Yang dilihat hanya 100 piksel terbawah. */
class TouchReaderTest {
    private val reader = TouchReader(9999, 19999, 1000, 2000, 100)

    /** Mengirim satu bingkai: pasangan kode dan nilai, ditutup tanda selesai. */
    private fun frame(vararg abs: Pair<Int, Int>): Touch? {
        for ((code, value) in abs) assertEquals(null, reader.read(3, code, value))
        return reader.read(0, 0, 0)
    }

    @Test fun usapanDariTepiBawah() {
        assertEquals(Touch(0, 500f, 1950f), frame(ID to 7, X to 5000, Y to 19500))
        assertEquals(Touch(2, 500f, 1200f), frame(Y to 12000))
        assertEquals(Touch(1, 500f, 1200f), frame(ID to -1))
    }

    @Test fun sentuhanDiAtasTepiDiabaikanSampaiLepas() {
        assertEquals(null, frame(ID to 7, X to 5000, Y to 10000))
        assertEquals(null, frame(Y to 19500))
        assertEquals(null, frame(ID to -1))
    }

    @Test fun letakYangSamaTidakDikirimUlangOlehLayar() {
        frame(ID to 7, X to 5000, Y to 19500)
        frame(ID to -1)
        assertEquals(Touch(0, 500f, 1950f), frame(ID to 8))
    }

    @Test fun jariKeduaTidakMengganggu() {
        frame(ID to 7, X to 5000, Y to 19500)
        assertEquals(null, frame(SLOT to 1, ID to 8, X to 1000, Y to 3000))
        assertEquals(Touch(2, 500f, 1500f), frame(SLOT to 0, Y to 15000))
        assertEquals(null, frame(SLOT to 1, ID to -1))
        assertEquals(Touch(1, 500f, 1500f), frame(SLOT to 0, ID to -1))
    }

    @Test fun jariDiTepiSelagiJariLainMenempelDiabaikan() {
        frame(ID to 7, X to 5000, Y to 10000)
        assertEquals(null, frame(SLOT to 1, ID to 8, X to 5000, Y to 19500))
        assertEquals(null, frame(SLOT to 0, ID to -1))
        assertEquals(null, frame(SLOT to 1, Y to 10000))
    }

    @Test fun kejadianHilangMembatalkan() {
        frame(ID to 7, X to 5000, Y to 19500)
        assertEquals(Touch(3, 500f, 1950f), reader.read(0, 3, 0))
        assertEquals(null, frame(Y to 12000))
    }

    @Test fun bingkaiTanpaPerubahanDiam() {
        frame(ID to 7, X to 5000, Y to 19500)
        assertEquals(null, frame())
    }

    @Test fun hanyaLayarSentuhYangDipilih() = assertEquals(listOf(TouchScreen("/dev/input/event4", 17279, 38975)), touchScreens(DEVICES))

    private companion object {
        const val SLOT = 0x2f
        const val X = 0x35
        const val Y = 0x36
        const val ID = 0x39

        val DEVICES = """
            add device 1: /dev/input/event7
              name:     "Tetikus sentuh"
              events:
                ABS (0003): 0035  : value 0, min 0, max 1079, fuzz 0, flat 0, resolution 0
                            0036  : value 0, min 0, max 2399, fuzz 0, flat 0, resolution 0
                            0039  : value 0, min 0, max 65535, fuzz 0, flat 0, resolution 0
              input props:
                INPUT_PROP_POINTER
            add device 5: /dev/input/event4
              name:     "mtk-tpd"
              events:
                KEY (0001): 0011  0012  0035  0036
                ABS (0003): 002f  : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0
                            0035  : value 0, min 0, max 17279, fuzz 0, flat 0, resolution 0
                            0036  : value 0, min 0, max 38975, fuzz 0, flat 0, resolution 0
                            0039  : value 0, min 0, max 65535, fuzz 0, flat 0, resolution 0
              input props:
                INPUT_PROP_DIRECT
            add device 6: /dev/input/event3
              name:     "Tombol"
              input props:
                <none>
        """.trimIndent()
    }
}
