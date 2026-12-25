package me.kavishdevar.librepods.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the Settings tab sets for the host app itself. The look of the shared UI is in [LibrePodsUiState]. */
@Immutable
data class AppSettings(
    val themeMode: ThemeColorMode = ThemeColorMode.System,
    val notificationModeButtons: Boolean = true,
    val takeoverNonMediaSession: Boolean = false,
    val tileBehavior: QsTileBehavior = QsTileBehavior.Dialog,
    /** Two at least. */
    val tileModes: Set<ListeningMode> = setOf(ListeningMode.Transparency, ListeningMode.Adaptive, ListeningMode.NoiseCancellation),
    val island: Boolean = true,
    val liveUpdateChip: Boolean = true,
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

/** Settings that don't do anything. Only the theme is saved in [prefs]. */
class SimulatedAppSettings(private val prefs: SharedPreferences) : AppSettingsStore {
    override var values by mutableStateOf(AppSettings(themeMode = savedTheme(), actAsAppleDevice = true))
        private set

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
        if (values.themeMode != before.themeMode) {
            prefs.edit().putString("theme_color_mode", values.themeMode.key).apply()
        }
    }

    override fun reset() = update { AppSettings(actAsAppleDevice = it.actAsAppleDevice, newDesign = it.newDesign) }
}
