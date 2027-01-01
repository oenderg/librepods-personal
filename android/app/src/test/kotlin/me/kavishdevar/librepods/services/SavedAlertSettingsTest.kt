package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.FakePreferences
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.OverlayStyle
import me.kavishdevar.librepods.ui.alerts.AlertPreferences
import me.kavishdevar.librepods.ui.alerts.AlertStyle
import me.kavishdevar.librepods.ui.alerts.CaseAlert
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedAlertSettingsTest {
    private val prefs = FakePreferences()
    private fun saved() = AppSettings().withSavedAlerts(prefs)

    @Test
    fun theDefaultsForANewInstall() {
        assertEquals(AppSettings(), saved())
    }

    @Test
    fun anIslandThatWasOffStaysOff() {
        prefs.edit().putBoolean(LibrePodsService.PREF_ISLAND, false).apply()
        assertEquals(AlertStyle.Off to AlertStyle.Off, saved().connectedAlert to saved().movedAlert)
        assertEquals(CaseAlert.Banner, saved().caseAlert)
    }

    @Test
    fun aCardThatWasOffStaysOff() {
        prefs.edit().putBoolean(LibrePodsService.PREF_PROXIMITY_CARD, false).apply()
        assertEquals(CaseAlert.Off, saved().caseAlert)
        assertEquals(AlertStyle.Pill, saved().connectedAlert)
    }

    /** The Proximity Card is gone, the banner does what it did. */
    @Test
    fun aSavedCardReadsAsBanner() {
        prefs.edit().putString("case_alert", "Card").apply()
        assertEquals(CaseAlert.Banner, saved().caseAlert)
        // Chosen after the old switch was turned off
        prefs.edit().putBoolean(LibrePodsService.PREF_PROXIMITY_CARD, false).apply()
        assertEquals(CaseAlert.Banner, saved().caseAlert)
    }

    @Test
    fun aSavedOffStaysOff() {
        prefs.edit().putString("case_alert", "Off").apply()
        assertEquals(CaseAlert.Off, saved().caseAlert)
    }

    @Test
    fun liveAlertsDrawTheAlertsUntilTheOtherStyleIsChosen() {
        // Also for someone who had the Island before it was replaced
        prefs.edit().putBoolean(LibrePodsService.PREF_ISLAND, true).apply()
        assertEquals(OverlayStyle.LiveAlerts, saved().overlayStyle)
        prefs.edit().putString(AlertPreferences.Style, "IslandAndCard").apply()
        assertEquals(OverlayStyle.IslandAndCard, saved().overlayStyle)
    }

    @Test
    fun aNewChoiceWinsOverTheOldSwitch() {
        prefs.edit().putBoolean(LibrePodsService.PREF_ISLAND, false).putBoolean(LibrePodsService.PREF_PROXIMITY_CARD, false).apply()
        val before = saved()
        val after = before.copy(connectedAlert = AlertStyle.Banner, caseAlert = CaseAlert.Banner)
        prefs.edit().also { AlertPreferences.write(it, before, after) }.apply()
        assertEquals(after, saved())
    }
}
