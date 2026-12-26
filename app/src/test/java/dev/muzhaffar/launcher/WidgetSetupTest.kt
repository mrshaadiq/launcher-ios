package dev.muzhaffar.launcher

import android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL
import android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSetupTest {

    @Test
    fun `widget dengan layar pengaturan dibuka dulu sebelum dipasang`() =
        assertTrue(needsSetup(hasScreen = true, features = 0))

    @Test
    fun `widget tanpa layar pengaturan langsung dipasang`() =
        assertFalse(needsSetup(hasScreen = false, features = 0))

    @Test
    fun `pengaturan opsional dilewati kalau bisa diatur belakangan`() =
        assertFalse(needsSetup(true, WIDGET_FEATURE_RECONFIGURABLE or WIDGET_FEATURE_CONFIGURATION_OPTIONAL))

    @Test
    fun `opsional tanpa bisa diatur ulang tetap dibuka`() =
        assertTrue(needsSetup(true, WIDGET_FEATURE_CONFIGURATION_OPTIONAL))
}
