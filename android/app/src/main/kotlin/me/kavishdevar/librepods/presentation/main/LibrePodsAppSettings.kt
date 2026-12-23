package me.kavishdevar.librepods.presentation.main

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.data.app.NightTheme
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.repository.AppDataRepository
import me.kavishdevar.librepods.services.AirPodsQSService
import me.kavishdevar.librepods.services.LibrePodsService
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.AppSettingsStore
import me.kavishdevar.librepods.ui.BleScanMode
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.QsTileBehavior
import me.kavishdevar.librepods.ui.ThemeColorMode
import me.kavishdevar.librepods.utils.MediaController

/** "Act as an Apple Device", which LSPosed keeps. */
internal interface AppleDeviceHook {
    val isAvailable: Boolean
    var isOn: Boolean
}

/**
 * LibrePods's own settings for the Settings tab of the new design. Each stays where the old design and the service
 * read it, and only what was changed is written.
 */
internal class LibrePodsAppSettings(
    private val prefs: SharedPreferences,
    private val appData: AppDataRepository,
    private val hook: AppleDeviceHook,
    scope: CoroutineScope,
    private val onNotificationButtonsChanged: () -> Unit,
    private val onHookChanged: () -> Unit,
) : AppSettingsStore {
    override var values by mutableStateOf(read())
        private set

    // Kept here: the preferences hold their listeners weakly
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        scope.launch { appData.settings.collect { refresh() } }
    }

    /** LSPosed doesn't tell when it becomes available, so this has to be called then. */
    fun refresh() {
        values = read()
    }

    private fun read(): AppSettings {
        val saved = appData.settings.value
        return AppSettings(
            themeMode = saved.nightMode.themeMode,
            notificationModeButtons = prefs.getBoolean(LibrePodsService.PREF_NOTIFICATION_MODE_BUTTONS, true),
            takeoverNonMediaSession = prefs.getBoolean(MediaController.PREF_TAKEOVER_NON_MEDIA_SESSION_AUDIO, false),
            tileBehavior = when (prefs.getString(AirPodsQSService.PREF_QS_TILE_BEHAVIOR, null)) {
                AirPodsQSService.BEHAVIOR_CYCLE_ALL -> QsTileBehavior.CycleAll
                AirPodsQSService.BEHAVIOR_CYCLE_SELECTED -> QsTileBehavior.CycleSelected
                else -> QsTileBehavior.Dialog
            },
            tileModes = tileMask().let { mask -> ListeningMode.entries.filter { mask and it.tileBit != 0 }.toSet() },
            island = prefs.getBoolean(LibrePodsService.PREF_ISLAND, true),
            // Not built yet
            liveUpdateChip = false,
            proximityCard = prefs.getBoolean(LibrePodsService.PREF_PROXIMITY_CARD, true),
            actAsAppleDevice = hook.isOn,
            canActAsAppleDevice = hook.isAvailable,
            debugMode = saved.debugMode,
            // The same numbers as Android's
            bleScanMode = BleScanMode.entries.getOrElse(saved.bleScanMode) { BleScanMode.Balanced },
            bleReportDelayMs = saved.bleReportDelay.toInt(),
            newDesign = prefs.newDesign,
        )
    }

    private fun tileMask() = prefs.getInt(AirPodsQSService.PREF_QS_TILE_CYCLE_MODES, AirPodsQSService.DEFAULT_CYCLE_MODES_MASK)

    override fun update(change: (AppSettings) -> AppSettings) {
        val old = values
        val new = change(old)

        prefs.edit {
            if (new.notificationModeButtons != old.notificationModeButtons) {
                putBoolean(LibrePodsService.PREF_NOTIFICATION_MODE_BUTTONS, new.notificationModeButtons)
            }
            if (new.takeoverNonMediaSession != old.takeoverNonMediaSession) {
                putBoolean(MediaController.PREF_TAKEOVER_NON_MEDIA_SESSION_AUDIO, new.takeoverNonMediaSession)
            }
            if (new.tileBehavior != old.tileBehavior) {
                putString(
                    AirPodsQSService.PREF_QS_TILE_BEHAVIOR,
                    when (new.tileBehavior) {
                        QsTileBehavior.Dialog -> AirPodsQSService.BEHAVIOR_DIALOG
                        QsTileBehavior.CycleAll -> AirPodsQSService.BEHAVIOR_CYCLE_ALL
                        QsTileBehavior.CycleSelected -> AirPodsQSService.BEHAVIOR_CYCLE_SELECTED
                    },
                )
            }
            if (new.tileModes != old.tileModes) {
                putInt(AirPodsQSService.PREF_QS_TILE_CYCLE_MODES, new.tileModes.sumOf { it.tileBit })
            }
            if (new.island != old.island) putBoolean(LibrePodsService.PREF_ISLAND, new.island)
            if (new.proximityCard != old.proximityCard) putBoolean(LibrePodsService.PREF_PROXIMITY_CARD, new.proximityCard)
        }
        if (new.newDesign != old.newDesign) prefs.newDesign = new.newDesign
        if (new.notificationModeButtons != old.notificationModeButtons) onNotificationButtonsChanged()

        if (new.themeMode != old.themeMode || new.debugMode != old.debugMode ||
            new.bleScanMode != old.bleScanMode || new.bleReportDelayMs != old.bleReportDelayMs
        ) {
            appData.updateSettings {
                it.copy(
                    nightMode = if (new.themeMode != old.themeMode) new.themeMode.nightMode else it.nightMode,
                    debugMode = if (new.debugMode != old.debugMode) new.debugMode else it.debugMode,
                    bleScanMode = if (new.bleScanMode != old.bleScanMode) new.bleScanMode.ordinal else it.bleScanMode,
                    bleReportDelay = if (new.bleReportDelayMs != old.bleReportDelayMs) new.bleReportDelayMs.toLong() else it.bleReportDelay,
                )
            }
        }

        if (new.actAsAppleDevice != old.actAsAppleDevice && hook.isAvailable) {
            hook.isOn = new.actAsAppleDevice
            onHookChanged()
        }
        refresh()
    }

    /**
     * Also resets how the Island and the Proximity Card look. The colors and fonts of the old design stay: they still
     * use them, and the new design has nothing to set them again.
     */
    override fun reset() {
        prefs.edit {
            remove(LibrePodsService.PREF_NOTIFICATION_MODE_BUTTONS)
            remove(MediaController.PREF_TAKEOVER_NON_MEDIA_SESSION_AUDIO)
            remove(AirPodsQSService.PREF_QS_TILE_BEHAVIOR)
            remove(AirPodsQSService.PREF_QS_TILE_CYCLE_MODES)
            remove(LibrePodsService.PREF_ISLAND)
            remove(LibrePodsService.PREF_PROXIMITY_CARD)
        }
        onNotificationButtonsChanged()
        val default = AppSettingsEntity()
        appData.updateSettings {
            it.copy(
                nightMode = default.nightMode,
                debugMode = default.debugMode,
                bleScanMode = default.bleScanMode,
                bleReportDelay = default.bleReportDelay,
                islandSettings = default.islandSettings,
                proximityCardSettings = default.proximityCardSettings,
            )
        }
        refresh()
    }
}

private val NightTheme.themeMode: ThemeColorMode
    get() = when (this) {
        NightTheme.System -> ThemeColorMode.System
        NightTheme.Light -> ThemeColorMode.Light
        NightTheme.Dark -> ThemeColorMode.Dark
    }

private val ThemeColorMode.nightMode: NightTheme
    get() = when (this) {
        ThemeColorMode.System -> NightTheme.System
        ThemeColorMode.Light -> NightTheme.Light
        ThemeColorMode.Dark -> NightTheme.Dark
    }

private val ListeningMode.tileBit: Int
    get() = when (this) {
        ListeningMode.Off -> AirPodsQSService.MODE_BIT_OFF
        ListeningMode.NoiseCancellation -> AirPodsQSService.MODE_BIT_ANC
        ListeningMode.Transparency -> AirPodsQSService.MODE_BIT_TRANSPARENCY
        ListeningMode.Adaptive -> AirPodsQSService.MODE_BIT_ADAPTIVE
    }
