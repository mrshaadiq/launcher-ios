package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class TakeoverFlagsTest {
    @Test fun panelBawaanMati() = assertEquals(TakeoverFlags(0x10000, 0x1), panelFlags(panelOn = true, notifOn = true, locked = false))
    @Test fun terkunciSelaluLepas() = assertEquals(TakeoverFlags.NONE, panelFlags(panelOn = true, notifOn = true, locked = true))
    @Test fun tanpaIzinNotifikasi() = assertEquals(TakeoverFlags.NONE, panelFlags(panelOn = true, notifOn = false, locked = false))
    @Test fun panelDimatikanPengguna() = assertEquals(TakeoverFlags.NONE, panelFlags(panelOn = false, notifOn = true, locked = false))
    @Test fun mendatarSelaluLepas() = assertEquals(TakeoverFlags.NONE, panelFlags(true, true, false, landscape = true))
}
