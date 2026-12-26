package dev.muzhaffar.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class TakeoverFlagsTest {
    @Test fun panelBawaanMati() = assertEquals(TakeoverFlags(0x10000, 0x1), panelFlags(panelOn = true, notifOn = true, locked = false))
    @Test fun terkunciSelaluLepas() = assertEquals(TakeoverFlags.NONE, panelFlags(panelOn = true, notifOn = true, locked = true))
    @Test fun tanpaIzinNotifikasi() = assertEquals(TakeoverFlags.NONE, panelFlags(panelOn = true, notifOn = false, locked = false))
    @Test fun panelDimatikanPengguna() = assertEquals(TakeoverFlags.NONE, panelFlags(panelOn = false, notifOn = true, locked = false))
    @Test fun mendatarSelaluLepas() = assertEquals(TakeoverFlags.NONE, panelFlags(true, true, false, landscape = true))

    @Test fun gesturBawaanMati() = assertEquals(TakeoverFlags(0x1200000, 0),
        gestureFlags(switcherOn = true, isHome = true, swipeNavigation = true, locked = false, landscape = false))
    @Test fun navigasiTigaTombolTidakDisentuh() = assertEquals(TakeoverFlags.NONE,
        gestureFlags(switcherOn = true, isHome = true, swipeNavigation = false, locked = false, landscape = false))
    @Test fun bukanLauncherUtamaTidakMenyentuhGestur() = assertEquals(TakeoverFlags.NONE,
        gestureFlags(switcherOn = true, isHome = false, swipeNavigation = true, locked = false, landscape = false))
    @Test fun gesturLepasSaatTerkunciAtauMendatar() {
        assertEquals(TakeoverFlags.NONE, gestureFlags(true, true, true, locked = true, landscape = false))
        assertEquals(TakeoverFlags.NONE, gestureFlags(true, true, true, locked = false, landscape = true))
    }
    @Test fun panelDanGesturDigabung() = assertEquals(TakeoverFlags(0x1210000, 0x1),
        TakeoverFlags(0x10000, 0x1) + TakeoverFlags(0x1200000, 0))

    @Test fun kembaliBawaanMatiSelamaPanelTerbuka() = assertEquals(TakeoverFlags(0x1610000, 0x1),
        backFlags(TakeoverFlags(0x1210000, 0x1), covered = true))
    @Test fun kembaliBawaanHidupTanpaPanel() = assertEquals(TakeoverFlags(0x1210000, 0x1),
        backFlags(TakeoverFlags(0x1210000, 0x1), covered = false))
    @Test fun navigasiTigaTombolTetapPunyaKembali() = assertEquals(TakeoverFlags(0x10000, 0x1),
        backFlags(TakeoverFlags(0x10000, 0x1), covered = true))
}
