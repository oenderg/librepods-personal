package dev.oenderg.librepods.ui

import me.kavishdevar.librepods.ui.SettingSpecs
import me.kavishdevar.librepods.ui.SubRoute
import me.kavishdevar.librepods.ui.alerts.AlertPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoSettingsTest {
    @Test
    fun liveAlertTestFitsInWithTheSharedSettings() {
        assertEquals(SubRoute.AppOverlays, LiveAlertTest.page)
        assertFalse(LiveAlertTest.key in SettingSpecs.all.map { it.key })
        assertTrue(SettingSpecs.all.any { it.opens == LiveAlertTest.page })
    }

    @Test
    fun platformOptionsMarkCurrentWithoutDuplicating() {
        val colorOs = AlertPlatform(fluidCloud = true, sdk = 37)
        val options = demoPlatformOptions(colorOs)
        assertEquals(4, options.size)
        assertEquals(options.size, options.map { it.platform }.toSet().size)
        assertEquals("ColorOS Fluid Cloud (This Phone)", demoPlatformLabel(colorOs, colorOs))
        assertEquals("Android 16", demoPlatformLabel(AlertPlatform(fluidCloud = false, sdk = 36), colorOs))
        assertEquals("Fluid Cloud (SDK 35)", demoPlatformLabel(AlertPlatform(fluidCloud = true, sdk = 35), colorOs))
        assertEquals("Android (SDK 34)", demoPlatformLabel(AlertPlatform(fluidCloud = false, sdk = 34), colorOs))
    }

    @Test
    fun platformOptionsIncludeUnlistedCurrentPhone() {
        val android14 = AlertPlatform(fluidCloud = false, sdk = 34)
        val options = demoPlatformOptions(android14)
        assertEquals(5, options.size)
        assertEquals(android14, options.first().platform)
        assertEquals("This Phone", demoPlatformLabel(android14, android14))
        assertEquals("ColorOS Fluid Cloud", demoPlatformLabel(AlertPlatform(fluidCloud = true, sdk = 37), android14))
    }
}
