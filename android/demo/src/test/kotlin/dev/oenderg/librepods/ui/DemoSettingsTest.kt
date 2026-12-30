package dev.oenderg.librepods.ui

import me.kavishdevar.librepods.ui.SettingSpecs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoSettingsTest {
    @Test
    fun liveAlertTestFitsInWithTheSharedSettings() {
        assertFalse(LiveAlertTest.key in SettingSpecs.all.map { it.key })
        assertTrue(SettingSpecs.all.any { it.opens == LiveAlertTest.page })
    }
}
