package me.kavishdevar.librepods.services

import android.content.SharedPreferences
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.alerts.AlertPreferences
import me.kavishdevar.librepods.ui.alerts.AlertStyle
import me.kavishdevar.librepods.ui.alerts.CaseAlert

/**
 * These settings with the saved ones of the alerts. They replace a switch for the Island and one for the Proximity
 * Card: what was off then stays off until it's chosen anew.
 */
internal fun AppSettings.withSavedAlerts(prefs: SharedPreferences): AppSettings {
    val island = prefs.getBoolean(LibrePodsService.PREF_ISLAND, true)
    val card = prefs.getBoolean(LibrePodsService.PREF_PROXIMITY_CARD, true)
    return AlertPreferences.read(
        prefs,
        copy(
            connectedAlert = if (island) AlertStyle.Pill else AlertStyle.Off,
            movedAlert = if (island) AlertStyle.Banner else AlertStyle.Off,
            caseAlert = if (card) CaseAlert.Banner else CaseAlert.Off,
        ),
    )
}
