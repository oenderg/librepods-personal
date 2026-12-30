package me.kavishdevar.librepods.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kavishdevar.librepods.ui.alerts.AlertStyle

/** What the Settings tab sets for the host app itself. The look of the shared UI is in [LibrePodsUiState]. */
@Immutable
data class AppSettings(
    val themeMode: ThemeColorMode = ThemeColorMode.System,
    val notificationModeButtons: Boolean = true,
    val takeoverNonMediaSession: Boolean = false,
    val tileBehavior: QsTileBehavior = QsTileBehavior.Dialog,
    /** Two at least. */
    val tileModes: Set<ListeningMode> = setOf(ListeningMode.Transparency, ListeningMode.Adaptive, ListeningMode.NoiseCancellation),
    /** Also for taking the AirPods over from another device. */
    val connectedAlert: AlertStyle = AlertStyle.Pill,
    val listeningModeButtons: Boolean = true,
    val movedAlert: AlertStyle = AlertStyle.Banner,
    val modeChangeAlerts: Boolean = true,
    /** Symbols instead of pictures in the pills. */
    val pillSymbols: Boolean = false,
    val proximityCard: Boolean = true,
    val actAsAppleDevice: Boolean = false,
    /** False if what it needs isn't there. */
    val canActAsAppleDevice: Boolean = true,
    val debugMode: Boolean = false,
    val bleScanMode: BleScanMode = BleScanMode.Balanced,
    val bleReportDelayMs: Int = 250,
    /** Off leaves this design. Only for a host that still has its old one. */
    val newDesign: Boolean = true,
)

/** Keeps the [AppSettings] of the host app. */
interface AppSettingsStore {
    /** Backed by Compose state, so that pages follow a change from anywhere. */
    val values: AppSettings

    fun update(change: (AppSettings) -> AppSettings)

    /** Back to the defaults, except for [AppSettings.actAsAppleDevice] and [AppSettings.newDesign]. */
    fun reset()
}

/** Settings that don't do anything. Only the theme and the live alerts, for the demo's test alerts, are saved. */
class SimulatedAppSettings(private val prefs: SharedPreferences) : AppSettingsStore {
    override var values by mutableStateOf(saved())
        private set

    private fun saved() = AppSettings(
        themeMode = savedTheme(),
        actAsAppleDevice = true,
        connectedAlert = savedStyle(ConnectedAlertKey, AlertStyle.Pill),
        listeningModeButtons = prefs.getBoolean(ModeButtonsKey, true),
        movedAlert = savedStyle(MovedAlertKey, AlertStyle.Banner),
        modeChangeAlerts = prefs.getBoolean(ModeChangesKey, true),
        pillSymbols = prefs.getBoolean(PillSymbolsKey, false),
    )

    private fun savedStyle(key: String, default: AlertStyle) =
        AlertStyle.entries.firstOrNull { it.name == prefs.getString(key, null) } ?: default

    private fun savedTheme(): ThemeColorMode {
        val key = prefs.getString("theme_color_mode", null)
        return when {
            key != null -> ThemeColorMode.fromKey(key)
            prefs.contains("dark_mode") ->
                if (prefs.getBoolean("dark_mode", true)) ThemeColorMode.Dark else ThemeColorMode.Light
            else -> ThemeColorMode.System
        }
    }

    override fun update(change: (AppSettings) -> AppSettings) {
        val before = values
        values = change(before)
        val edit = prefs.edit()
        if (values.themeMode != before.themeMode) edit.putString("theme_color_mode", values.themeMode.key)
        if (values.connectedAlert != before.connectedAlert) edit.putString(ConnectedAlertKey, values.connectedAlert.name)
        if (values.listeningModeButtons != before.listeningModeButtons) {
            edit.putBoolean(ModeButtonsKey, values.listeningModeButtons)
        }
        if (values.movedAlert != before.movedAlert) edit.putString(MovedAlertKey, values.movedAlert.name)
        if (values.modeChangeAlerts != before.modeChangeAlerts) edit.putBoolean(ModeChangesKey, values.modeChangeAlerts)
        if (values.pillSymbols != before.pillSymbols) edit.putBoolean(PillSymbolsKey, values.pillSymbols)
        edit.apply()
    }

    override fun reset() = update { AppSettings(actAsAppleDevice = it.actAsAppleDevice, newDesign = it.newDesign) }

    private companion object {
        const val ConnectedAlertKey = "connected_alert"
        const val ModeButtonsKey = "alert_mode_buttons"
        const val MovedAlertKey = "moved_alert"
        const val ModeChangesKey = "mode_change_alerts"
        const val PillSymbolsKey = "alert_pill_symbols"
    }
}
