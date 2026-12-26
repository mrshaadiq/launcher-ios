package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class StandTest {
    @Test fun tanpaAksesibilitasMemakaiKuasa() = assertEquals(StandKind.KUASA, standFor(access = false, kuasa = true, sdk = 36))
    @Test fun aksesibilitasYangMenyalaDipakai() = assertEquals(StandKind.ACCESS, standFor(access = true, kuasa = true, sdk = 36))
    @Test fun androidLamaTetapButuhAksesibilitas() = assertEquals(StandKind.NONE, standFor(access = false, kuasa = true, sdk = 32))
    @Test fun tanpaKeduanya() = assertEquals(StandKind.NONE, standFor(access = false, kuasa = false, sdk = 36))
}
