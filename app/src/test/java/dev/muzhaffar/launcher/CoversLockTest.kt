package dev.muzhaffar.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoversLockTest {
    private val own = "dev.muzhaffar.launcher"

    @Test fun teleponDanMenuDayaDiberiJalan() {
        assertTrue(coversLock("com.google.android.dialer", "android.widget.FrameLayout", own))
        assertTrue(coversLock("com.android.systemui", "com.android.systemui.statusbar.phone.SystemUIDialog", own))
    }

    @Test fun sensorBilahSampingDanMilikSendiriTidak() {
        assertFalse(coversLock("com.transsion.systemserver", "android.widget.ImageView", own))
        assertFalse(coversLock("com.transsion.smartpanel", "android.widget.FrameLayout", own))
        assertFalse(coversLock(own, "android.widget.FrameLayout", own))
        assertFalse(coversLock(null, null, own))
    }

    @Test fun kunciAsliDanAodTidak() {
        assertFalse(coversLock("com.android.systemui", "android.widget.FrameLayout", own))
        assertFalse(coversLock("com.transsion.aod", "android.widget.FrameLayout", own))
    }
}
