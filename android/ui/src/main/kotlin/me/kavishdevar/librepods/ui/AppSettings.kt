package me.kavishdevar.librepods.ui

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kavishdevar.librepods.ui.alerts.AlertPreferences
import me.kavishdevar.librepods.ui.alerts.AlertStyle
import me.kavishdevar.librepods.ui.alerts.CaseAlert

/** What shows the alerts. */
enum class OverlayStyle(@param:StringRes val label: Int, @param:StringRes val description: Int) {
    /** Android's live notifications. */
    LiveAlerts(R.string.lpui_live_alerts, R.string.lpui_style_live_alerts_description),

    /** The app's own windows over other apps. */
    IslandAndCard(R.string.lpui_style_island, R.string.lpui_style_island_description),
}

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
    val caseAlert: CaseAlert = CaseAlert.Banner,
    /** With the Island and the card, their rows show the same choices as the live alerts', under other names. */
    val overlayStyle: OverlayStyle = OverlayStyle.LiveAlerts,
    val actAsAppleDevice: Boolean = false,
    /** False if what it needs isn't there. */
    val canActAsAppleDevice: Boolean = true,
    val bleScanMode: BleScanMode = BleScanMode.Balanced,
    val bleReportDelayMs: Int = 0,
    /** Off leaves this design. Only for a host that still has its old one. */
    val newDesign: Boolean = true,
)

/** Keeps the [AppSettings] of the host app. */
interface AppSettingsStore {
    /** Backed by Compose state, so that pages follow a change from anywhere. */
    val values: AppSettings

    fun update(change: (AppSettings) -> AppSettings)

    /**
     * Back to the defaults, except for [AppSettings.actAsAppleDevice], [AppSettings.newDesign] and
     * [AppSettings.takeoverNonMediaSession], which is among the settings of the AirPods.
     */
    fun reset()
}

private const val StyleKey = "overlay_style"

/** Settings that don't do anything. Only the theme, the style and the live alerts, for the demo's test alerts, are saved. */
class SimulatedAppSettings(private val prefs: SharedPreferences) : AppSettingsStore {
    override var values by mutableStateOf(saved())
        private set

    private fun saved() = AlertPreferences.read(
        prefs,
        AppSettings(themeMode = savedTheme(), actAsAppleDevice = true, overlayStyle = savedStyle()),
    )

    private fun savedStyle() =
        OverlayStyle.entries.firstOrNull { it.name == prefs.getString(StyleKey, null) } ?: OverlayStyle.LiveAlerts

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
        AlertPreferences.write(edit, before, values)
        if (values.overlayStyle != before.overlayStyle) edit.putString(StyleKey, values.overlayStyle.name)
        edit.apply()
    }

    override fun reset() = update {
        AppSettings(
            actAsAppleDevice = it.actAsAppleDevice,
            newDesign = it.newDesign,
            takeoverNonMediaSession = it.takeoverNonMediaSession,
        )
    }
}
