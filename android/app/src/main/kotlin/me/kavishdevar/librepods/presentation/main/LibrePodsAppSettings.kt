package me.kavishdevar.librepods.presentation.main

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.core.bluetooth.ble.chosenReportDelay
import me.kavishdevar.librepods.data.app.IslandSettings
import me.kavishdevar.librepods.data.app.NightTheme
import me.kavishdevar.librepods.data.app.OverlayBatteryStyle as AppOverlayBatteryStyle
import me.kavishdevar.librepods.data.app.ProximityCardSettings
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.repository.AppDataRepository
import me.kavishdevar.librepods.services.AirPodsQSService
import me.kavishdevar.librepods.services.LibrePodsService
import me.kavishdevar.librepods.services.withSavedAlerts
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.AppSettingsStore
import me.kavishdevar.librepods.ui.BatteryTileLook
import me.kavishdevar.librepods.ui.BleScanMode
import me.kavishdevar.librepods.ui.IslandConfig
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.OverlayBatteryStyle
import me.kavishdevar.librepods.ui.ProximityCardConfig
import me.kavishdevar.librepods.ui.QsTileDisconnectedAction
import me.kavishdevar.librepods.ui.QsTileHoldAction
import me.kavishdevar.librepods.ui.QsTileTapAction
import me.kavishdevar.librepods.ui.ThemeColorMode
import me.kavishdevar.librepods.ui.alerts.AlertPreferences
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
    private val onNotificationsChanged: () -> Unit,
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
        val rawBehavior = prefs.getString(AirPodsQSService.PREF_QS_TILE_BEHAVIOR, null)
        return AppSettings(
            themeMode = saved.nightMode.themeMode,
            batteryNotification = prefs.getBoolean(LibrePodsService.PREF_DEVICE_NOTIFICATION, true),
            notificationModeButtons = prefs.getBoolean(LibrePodsService.PREF_NOTIFICATION_MODE_BUTTONS, true),
            takeoverNonMediaSession = prefs.getBoolean(MediaController.PREF_TAKEOVER_NON_MEDIA_SESSION_AUDIO, false),
            tileTapAction = when (rawBehavior) {
                AirPodsQSService.BEHAVIOR_CYCLE_ALL, AirPodsQSService.BEHAVIOR_CYCLE_SELECTED -> QsTileTapAction.CycleModes
                AirPodsQSService.BEHAVIOR_CONNECT_TOGGLE -> QsTileTapAction.ConnectOrDisconnect
                AirPodsQSService.BEHAVIOR_OPEN_APP -> QsTileTapAction.OpenApp
                else -> QsTileTapAction.OpenSheet
            },
            tileDisconnectedAction = when (prefs.getString(AirPodsQSService.PREF_QS_TILE_DISCONNECTED_BEHAVIOR, null)) {
                AirPodsQSService.DISCONNECTED_FOLLOW_TAP -> QsTileDisconnectedAction.FollowTap
                else -> QsTileDisconnectedAction.Connect
            },
            tileHoldAction = when (prefs.getString(AirPodsQSService.PREF_QS_TILE_HOLD_BEHAVIOR, null)) {
                AirPodsQSService.BEHAVIOR_DIALOG -> QsTileHoldAction.OpenSheet
                AirPodsQSService.BEHAVIOR_CONNECT_TOGGLE -> QsTileHoldAction.ConnectOrDisconnect
                else -> QsTileHoldAction.OpenApp
            },
            tileModes = if (rawBehavior == AirPodsQSService.BEHAVIOR_CYCLE_ALL) {
                ListeningMode.entries.toSet()
            } else {
                tileMask().let { mask -> ListeningMode.entries.filter { mask and it.tileBit != 0 }.toSet() }
            },
            batteryTile = BatteryTileLook.read(prefs),
            actAsAppleDevice = hook.isOn,
            canActAsAppleDevice = hook.isAvailable,
            // The same numbers as Android's
            bleScanMode = BleScanMode.entries.getOrElse(saved.bleScanMode) { BleScanMode.Balanced },
            bleReportDelayMs = chosenReportDelay(saved.bleReportDelay).toInt(),
            island = saved.islandSettings.toUi(),
            card = saved.proximityCardSettings.toUi(),
            newDesign = prefs.newDesign,
        ).withSavedAlerts(prefs)
    }

    private fun tileMask() = prefs.getInt(AirPodsQSService.PREF_QS_TILE_CYCLE_MODES, AirPodsQSService.DEFAULT_CYCLE_MODES_MASK)

    override fun update(change: (AppSettings) -> AppSettings) {
        val old = values
        val new = change(old)

        prefs.edit {
            if (new.batteryNotification != old.batteryNotification) {
                putBoolean(LibrePodsService.PREF_DEVICE_NOTIFICATION, new.batteryNotification)
            }
            if (new.notificationModeButtons != old.notificationModeButtons) {
                putBoolean(LibrePodsService.PREF_NOTIFICATION_MODE_BUTTONS, new.notificationModeButtons)
            }
            if (new.takeoverNonMediaSession != old.takeoverNonMediaSession) {
                putBoolean(MediaController.PREF_TAKEOVER_NON_MEDIA_SESSION_AUDIO, new.takeoverNonMediaSession)
            }
            if (new.tileTapAction != old.tileTapAction) {
                putString(
                    AirPodsQSService.PREF_QS_TILE_BEHAVIOR,
                    when (new.tileTapAction) {
                        QsTileTapAction.OpenSheet -> AirPodsQSService.BEHAVIOR_DIALOG
                        QsTileTapAction.CycleModes -> AirPodsQSService.BEHAVIOR_CYCLE_SELECTED
                        QsTileTapAction.ConnectOrDisconnect -> AirPodsQSService.BEHAVIOR_CONNECT_TOGGLE
                        QsTileTapAction.OpenApp -> AirPodsQSService.BEHAVIOR_OPEN_APP
                    },
                )
            }
            if (new.tileDisconnectedAction != old.tileDisconnectedAction) {
                putString(
                    AirPodsQSService.PREF_QS_TILE_DISCONNECTED_BEHAVIOR,
                    when (new.tileDisconnectedAction) {
                        QsTileDisconnectedAction.Connect -> AirPodsQSService.DISCONNECTED_CONNECT
                        QsTileDisconnectedAction.FollowTap -> AirPodsQSService.DISCONNECTED_FOLLOW_TAP
                    },
                )
            }
            if (new.tileHoldAction != old.tileHoldAction) {
                putString(
                    AirPodsQSService.PREF_QS_TILE_HOLD_BEHAVIOR,
                    when (new.tileHoldAction) {
                        QsTileHoldAction.OpenSheet -> AirPodsQSService.BEHAVIOR_DIALOG
                        QsTileHoldAction.ConnectOrDisconnect -> AirPodsQSService.BEHAVIOR_CONNECT_TOGGLE
                        QsTileHoldAction.OpenApp -> AirPodsQSService.BEHAVIOR_OPEN_APP
                    },
                )
            }
            if (new.tileModes != old.tileModes) {
                // Switch legacy cycle_all to cycle_selected so AirPodsQSService respects the edited mask
                if (new.tileTapAction == old.tileTapAction &&
                    prefs.getString(AirPodsQSService.PREF_QS_TILE_BEHAVIOR, null) == AirPodsQSService.BEHAVIOR_CYCLE_ALL
                ) {
                    putString(AirPodsQSService.PREF_QS_TILE_BEHAVIOR, AirPodsQSService.BEHAVIOR_CYCLE_SELECTED)
                }
                putInt(AirPodsQSService.PREF_QS_TILE_CYCLE_MODES, new.tileModes.sumOf { it.tileBit })
            }
            if (new.batteryTile != old.batteryTile) BatteryTileLook.write(this, new.batteryTile)
            AlertPreferences.write(this, old, new)
        }
        if (new.newDesign != old.newDesign) prefs.newDesign = new.newDesign
        if (new.batteryNotification != old.batteryNotification || new.notificationModeButtons != old.notificationModeButtons) {
            onNotificationsChanged()
        }

        if (new.themeMode != old.themeMode ||
            new.bleScanMode != old.bleScanMode || new.bleReportDelayMs != old.bleReportDelayMs ||
            new.island != old.island || new.card != old.card
        ) {
            appData.updateSettings {
                it.copy(
                    nightMode = if (new.themeMode != old.themeMode) new.themeMode.nightMode else it.nightMode,
                    bleScanMode = if (new.bleScanMode != old.bleScanMode) new.bleScanMode.ordinal else it.bleScanMode,
                    bleReportDelay = if (new.bleReportDelayMs != old.bleReportDelayMs) new.bleReportDelayMs.toLong() else it.bleReportDelay,
                    islandSettings = if (new.island != old.island) new.island.applyTo(it.islandSettings) else it.islandSettings,
                    proximityCardSettings = if (new.card != old.card) new.card.applyTo(it.proximityCardSettings) else it.proximityCardSettings,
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
     * Also resets how the Island and the card look, and the old design's Debug Mode. The colors and fonts of the old
     * design stay: they still use them, and the new design has nothing to set them again. So does the switch for games
     * and social apps, which is on a page of the AirPods.
     */
    override fun reset() {
        prefs.edit {
            remove(LibrePodsService.PREF_DEVICE_NOTIFICATION)
            remove(LibrePodsService.PREF_NOTIFICATION_MODE_BUTTONS)
            remove(AirPodsQSService.PREF_QS_TILE_BEHAVIOR)
            remove(AirPodsQSService.PREF_QS_TILE_DISCONNECTED_BEHAVIOR)
            remove(AirPodsQSService.PREF_QS_TILE_HOLD_BEHAVIOR)
            remove(AirPodsQSService.PREF_QS_TILE_CYCLE_MODES)
            remove(LibrePodsService.PREF_ISLAND)
            remove(LibrePodsService.PREF_PROXIMITY_CARD)
            AlertPreferences.keys.forEach(::remove)
            BatteryTileLook.keys.forEach(::remove)
        }
        onNotificationsChanged()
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

private fun AppOverlayBatteryStyle.toUi(): OverlayBatteryStyle = when (this) {
    AppOverlayBatteryStyle.NONE -> OverlayBatteryStyle.None
    AppOverlayBatteryStyle.CIRCLE -> OverlayBatteryStyle.Ring
    AppOverlayBatteryStyle.TEXT -> OverlayBatteryStyle.Text
    AppOverlayBatteryStyle.CIRCLE_TEXT -> OverlayBatteryStyle.Both
}

private fun OverlayBatteryStyle.toApp(): AppOverlayBatteryStyle = when (this) {
    OverlayBatteryStyle.None -> AppOverlayBatteryStyle.NONE
    OverlayBatteryStyle.Ring -> AppOverlayBatteryStyle.CIRCLE
    OverlayBatteryStyle.Text -> AppOverlayBatteryStyle.TEXT
    OverlayBatteryStyle.Both -> AppOverlayBatteryStyle.CIRCLE_TEXT
}

private fun IslandSettings.toUi(): IslandConfig = IslandConfig(
    keepCompactVisible = keepCompactVisible,
    offsetX = offsetX,
    offsetY = offsetY,
    showListeningModeControl = showListeningModeControl,
    expandedHeight = expandedHeight,
    expandedWidth = expandedWidth,
    expandedBorderRadius = expandedBorderRadius,
    expandedBorderWidth = expandedBorderWidth,
    expandedBackgroundAlpha = expandedBackgroundAlpha,
    expandedUseMonochrome = expandedUseMonochrome,
    expandedOpenAppOnTap = expandedOpenAppOnTap,
    expandedBatteryStyle = expandedBatteryStyle.toUi(),
    fontSize = fontSize,
    compactHeight = compactHeight,
    compactWidth = compactWidth,
    compactBorderRadius = compactBorderRadius,
    compactBorderWidth = compactBorderWidth,
    compactUseMonochrome = compactUseMonochrome,
    compactOpenAppOnTap = compactOpenAppOnTap,
    compactBatteryStyle = compactBatteryStyle.toUi(),
)

private fun IslandConfig.applyTo(current: IslandSettings): IslandSettings = current.copy(
    keepCompactVisible = keepCompactVisible,
    offsetX = offsetX,
    offsetY = offsetY,
    showListeningModeControl = showListeningModeControl,
    expandedHeight = expandedHeight,
    expandedWidth = expandedWidth,
    expandedBorderRadius = expandedBorderRadius,
    expandedBorderWidth = expandedBorderWidth,
    expandedBackgroundAlpha = expandedBackgroundAlpha,
    expandedUseMonochrome = expandedUseMonochrome,
    expandedOpenAppOnTap = expandedOpenAppOnTap,
    expandedBatteryStyle = expandedBatteryStyle.toApp(),
    fontSize = fontSize,
    compactHeight = compactHeight,
    compactWidth = compactWidth,
    compactBorderRadius = compactBorderRadius,
    compactBorderWidth = compactBorderWidth,
    compactUseMonochrome = compactUseMonochrome,
    compactOpenAppOnTap = compactOpenAppOnTap,
    compactBatteryStyle = compactBatteryStyle.toApp(),
)

private fun ProximityCardSettings.toUi(): ProximityCardConfig = ProximityCardConfig(
    width = width,
    height = height,
    borderRadius = borderRadius,
    borderWidth = borderWidth,
    backgroundAlpha = backgroundAlpha,
    showConnectButton = showConnectButton,
    offsetY = offsetY,
    useVideo = useVideo,
    showCloseButton = showCloseButton,
)

private fun ProximityCardConfig.applyTo(current: ProximityCardSettings): ProximityCardSettings = current.copy(
    width = width,
    height = height,
    borderRadius = borderRadius,
    borderWidth = borderWidth,
    backgroundAlpha = backgroundAlpha,
    showConnectButton = showConnectButton,
    offsetY = offsetY,
    useVideo = useVideo,
    showCloseButton = showCloseButton,
)
