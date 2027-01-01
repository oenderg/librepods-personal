package me.kavishdevar.librepods.ui.alerts

import android.content.SharedPreferences
import me.kavishdevar.librepods.ui.AppSettings

/** Where the settings of the alerts are saved, the same in every host app. */
object AlertPreferences {
    private const val Connected = "connected_alert"
    private const val ModeButtons = "alert_mode_buttons"
    private const val Moved = "moved_alert"
    private const val ModeChanges = "mode_change_alerts"
    private const val PillSymbols = "alert_pill_symbols"
    private const val Case = "case_alert"

    /** Who draws the alerts. */
    const val Style = "overlay_style"

    val keys = listOf(Connected, ModeButtons, Moved, ModeChanges, PillSymbols, Case, Style)

    /** [defaults] with what was saved. */
    fun read(prefs: SharedPreferences, defaults: AppSettings) = defaults.copy(
        connectedAlert = prefs.choice(Connected, defaults.connectedAlert),
        listeningModeButtons = prefs.getBoolean(ModeButtons, defaults.listeningModeButtons),
        movedAlert = prefs.choice(Moved, defaults.movedAlert),
        modeChangeAlerts = prefs.getBoolean(ModeChanges, defaults.modeChangeAlerts),
        pillSymbols = prefs.getBoolean(PillSymbols, defaults.pillSymbols),
        // "Card" was the Proximity Card, which the banner replaced
        caseAlert = if (prefs.getString(Case, null) == "Card") CaseAlert.Banner else prefs.choice(Case, defaults.caseAlert),
        overlayStyle = prefs.choice(Style, defaults.overlayStyle),
    )

    /** Saves what changed from [before] to [after], and only that. */
    fun write(edit: SharedPreferences.Editor, before: AppSettings, after: AppSettings) {
        if (after.connectedAlert != before.connectedAlert) edit.putString(Connected, after.connectedAlert.name)
        if (after.listeningModeButtons != before.listeningModeButtons) edit.putBoolean(ModeButtons, after.listeningModeButtons)
        if (after.movedAlert != before.movedAlert) edit.putString(Moved, after.movedAlert.name)
        if (after.modeChangeAlerts != before.modeChangeAlerts) edit.putBoolean(ModeChanges, after.modeChangeAlerts)
        if (after.pillSymbols != before.pillSymbols) edit.putBoolean(PillSymbols, after.pillSymbols)
        if (after.caseAlert != before.caseAlert) edit.putString(Case, after.caseAlert.name)
        if (after.overlayStyle != before.overlayStyle) edit.putString(Style, after.overlayStyle.name)
    }

    private inline fun <reified T : Enum<T>> SharedPreferences.choice(key: String, default: T) =
        enumValues<T>().firstOrNull { it.name == getString(key, null) } ?: default
}
