package me.kavishdevar.librepods.presentation.main

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.kavishdevar.librepods.FakePreferences
import me.kavishdevar.librepods.data.app.DesignSystem
import me.kavishdevar.librepods.data.app.IslandSettings
import me.kavishdevar.librepods.data.app.NightTheme
import me.kavishdevar.librepods.data.app.ProximityCardSettings
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.repository.AppDataRepository
import me.kavishdevar.librepods.repository.FakeAppData
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.BleScanMode
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.OverlayStyle
import me.kavishdevar.librepods.ui.QsTileDisconnectedAction
import me.kavishdevar.librepods.ui.QsTileHoldAction
import me.kavishdevar.librepods.ui.QsTileTapAction
import me.kavishdevar.librepods.ui.ThemeColorMode
import me.kavishdevar.librepods.ui.TileText
import me.kavishdevar.librepods.ui.alerts.AlertStyle
import me.kavishdevar.librepods.ui.alerts.CaseAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrePodsAppSettingsTest {
    private class Hook(override var isAvailable: Boolean = true, private var on: Boolean = false) : AppleDeviceHook {
        var writes = 0
        override var isOn: Boolean
            get() = on
            set(value) {
                on = value
                writes++
            }
    }

    private val hook = Hook()
    private var notificationsRefreshed = 0
    private var hookNotes = 0
    private lateinit var appData: AppDataRepository

    private fun TestScope.settings(prefs: FakePreferences = FakePreferences(), data: FakeAppData = FakeAppData()): LibrePodsAppSettings {
        appData = AppDataRepository(data.settingsDao, data.stateDao, StandardTestDispatcher(testScheduler))
        runCurrent()
        return LibrePodsAppSettings(
            prefs = prefs,
            appData = appData,
            hook = hook,
            scope = backgroundScope,
            onNotificationsChanged = { notificationsRefreshed++ },
            onHookChanged = { hookNotes++ },
        ).also { runCurrent() }
    }

    @Test
    fun nothingSavedMeansTheDefaults() = runTest {
        val prefs = FakePreferences()
        val data = FakeAppData()
        val settings = settings(prefs, data)
        assertEquals(AppSettings(), settings.values)
        assertTrue(settings.values.newDesign)
        // Reading writes nothing
        assertEquals(emptyList<String>(), prefs.writes)
        assertEquals(emptyList<AppSettingsEntity>(), data.savedSettings)
        assertEquals(0, hook.writes)
    }

    @Test
    fun theOldSwitchDoesNotDecideAboutTheNewDesign() {
        for (old in listOf(true, false)) {
            val prefs = FakePreferences("new_airpods_page" to old)
            assertTrue(prefs.newDesign)
            prefs.newDesign = false
            assertFalse(prefs.newDesign)
            assertEquals(old, prefs.values["new_airpods_page"])
        }
    }

    @Test
    fun readsWhatLibrePodsHasSaved() = runTest {
        hook.isOn = true
        val settings = settings(
            FakePreferences(
                "device_notification" to false,
                "notification_mode_buttons" to false,
                "takeover_non_media_session_audio" to true,
                "qs_tile_behavior" to "cycle_selected",
                "qs_tile_disconnected_behavior" to "follow_tap",
                "qs_tile_hold_behavior" to "dialog",
                "qs_tile_cycle_modes" to 0x05,
                "island_enabled" to false,
                "proximity_card_enabled" to false,
                "new_design" to false,
            ),
            FakeAppData(AppSettingsEntity(nightMode = NightTheme.Dark, debugMode = true, bleScanMode = 2, bleReportDelay = 730)),
        )
        assertEquals(
            AppSettings(
                themeMode = ThemeColorMode.Dark,
                batteryNotification = false,
                notificationModeButtons = false,
                takeoverNonMediaSession = true,
                tileTapAction = QsTileTapAction.CycleModes,
                tileDisconnectedAction = QsTileDisconnectedAction.FollowTap,
                tileHoldAction = QsTileHoldAction.OpenSheet,
                tileModes = setOf(ListeningMode.Off, ListeningMode.Transparency),
                // The old switches for the Island and the card were off
                connectedAlert = AlertStyle.Off,
                movedAlert = AlertStyle.Off,
                caseAlert = CaseAlert.Off,
                actAsAppleDevice = true,
                bleScanMode = BleScanMode.LowLatency,
                bleReportDelayMs = 730,
                newDesign = false,
            ),
            settings.values,
        )
    }

    @Test
    fun legacyCycleAllAndTileTextMigrateWithoutWritingOnRead() = runTest {
        val prefs = FakePreferences(
            "qs_tile_behavior" to "cycle_all",
            "qs_tile_cycle_modes" to 0x05,
            "tile_levels_name" to false,
        )
        val settings = settings(prefs)
        assertEquals(QsTileTapAction.CycleModes, settings.values.tileTapAction)
        assertEquals(ListeningMode.entries.toSet(), settings.values.tileModes)
        assertEquals(TileText.ListeningMode, settings.values.batteryTile.text)
        assertEquals(emptyList<String>(), prefs.writes)

        // Editing modes from legacy cycle_all also switches behavior to cycle_selected so the mask applies
        val edited = setOf(ListeningMode.Transparency, ListeningMode.Adaptive, ListeningMode.NoiseCancellation)
        settings.update { it.copy(tileModes = edited) }
        assertEquals("cycle_selected", prefs.values["qs_tile_behavior"])
        assertEquals(0x0E, prefs.values["qs_tile_cycle_modes"])
        assertEquals(edited, settings.values.tileModes)
    }

    @Test
    fun aChangeWritesOnlyItsOwnValue() = runTest {
        val changes: List<Triple<(AppSettings) -> AppSettings, String, Any>> = listOf(
            Triple({ it.copy(batteryNotification = false) }, "device_notification", false),
            Triple({ it.copy(notificationModeButtons = false) }, "notification_mode_buttons", false),
            Triple({ it.copy(takeoverNonMediaSession = true) }, "takeover_non_media_session_audio", true),
            Triple({ it.copy(tileTapAction = QsTileTapAction.CycleModes) }, "qs_tile_behavior", "cycle_selected"),
            Triple({ it.copy(tileTapAction = QsTileTapAction.ConnectOrDisconnect) }, "qs_tile_behavior", "connect_toggle"),
            Triple({ it.copy(tileTapAction = QsTileTapAction.OpenApp) }, "qs_tile_behavior", "open_app"),
            Triple({ it.copy(tileDisconnectedAction = QsTileDisconnectedAction.FollowTap) }, "qs_tile_disconnected_behavior", "follow_tap"),
            Triple({ it.copy(tileHoldAction = QsTileHoldAction.OpenSheet) }, "qs_tile_hold_behavior", "dialog"),
            Triple({ it.copy(tileHoldAction = QsTileHoldAction.ConnectOrDisconnect) }, "qs_tile_hold_behavior", "connect_toggle"),
            Triple({ it.copy(tileModes = setOf(ListeningMode.Off, ListeningMode.Adaptive)) }, "qs_tile_cycle_modes", 0x09),
            Triple({ it.copy(caseAlert = CaseAlert.Off) }, "case_alert", "Off"),
            Triple({ it.copy(connectedAlert = AlertStyle.Off) }, "connected_alert", "Off"),
            Triple({ it.copy(pillSymbols = true) }, "alert_pill_symbols", true),
            Triple({ it.copy(overlayStyle = OverlayStyle.IslandAndCard) }, "overlay_style", "IslandAndCard"),
            Triple({ it.copy(newDesign = false) }, "new_design", false),
        )
        for ((change, key, value) in changes) {
            val prefs = FakePreferences()
            val data = FakeAppData()
            val settings = settings(prefs, data)
            val expected = change(settings.values)
            settings.update(change)
            runCurrent()
            assertEquals(mapOf<String, Any>(key to value), prefs.values)
            assertEquals(key, expected, settings.values)
            assertEquals(key, emptyList<AppSettingsEntity>(), data.savedSettings)
        }
        assertEquals("Only the first two are about notifications", 2, notificationsRefreshed)
    }

    @Test
    fun databaseSettingsKeepEverythingElse() = runTest {
        val before = AppSettingsEntity(designSystem = DesignSystem.Apple, amoledMode = true, bleReportDelay = 730)
        val changes: List<Pair<(AppSettings) -> AppSettings, AppSettingsEntity>> = listOf(
            Pair({ it.copy(themeMode = ThemeColorMode.Light) }, before.copy(nightMode = NightTheme.Light)),
            Pair({ it.copy(bleScanMode = BleScanMode.LowPower) }, before.copy(bleScanMode = 0)),
            Pair({ it.copy(bleReportDelayMs = 2_000) }, before.copy(bleReportDelay = 2_000)),
        )
        for ((change, expected) in changes) {
            val prefs = FakePreferences()
            val data = FakeAppData(before)
            settings(prefs, data).update(change)
            runCurrent()
            assertEquals(expected, data.settings)
            assertEquals(emptyList<String>(), prefs.writes)
        }
    }

    @Test
    fun lightAndDarkGoBothWays() = runTest {
        val data = FakeAppData(AppSettingsEntity(nightMode = NightTheme.Dark))
        val settings = settings(data = data)
        assertEquals(ThemeColorMode.Dark, settings.values.themeMode)
        // From the old design
        appData.updateSettings { it.copy(nightMode = NightTheme.Light) }
        runCurrent()
        assertEquals(ThemeColorMode.Light, settings.values.themeMode)
        // From the new one, which the Island and the card follow
        settings.update { it.copy(themeMode = ThemeColorMode.System) }
        assertEquals(NightTheme.System, appData.settings.value.nightMode)
        assertEquals(ThemeColorMode.System, settings.values.themeMode)
    }

    @Test
    fun anEarlyChangeKeepsWhatIsStillLoading() = runTest {
        val saved = AppSettingsEntity(nightMode = NightTheme.Dark, designSystem = DesignSystem.Apple, bleReportDelay = 730)
        val data = FakeAppData(saved, loaded = CompletableDeferred())
        val settings = settings(data = data)
        settings.update { it.copy(themeMode = ThemeColorMode.Light) }
        runCurrent()
        data.loaded.complete(Unit)
        runCurrent()
        assertEquals(saved.copy(nightMode = NightTheme.Light), data.settings)
        assertEquals(ThemeColorMode.Light, settings.values.themeMode)
    }

    @Test
    fun changesFromElsewhereShowUp() = runTest {
        val prefs = FakePreferences()
        val settings = settings(prefs)
        prefs.edit().putBoolean("notification_mode_buttons", false).apply()
        assertFalse(settings.values.notificationModeButtons)
    }

    @Test
    fun actAsAppleDeviceNeedsLSPosed() = runTest {
        val settings = settings()
        settings.update { it.copy(actAsAppleDevice = true) }
        assertTrue(hook.isOn)
        assertTrue(settings.values.actAsAppleDevice)
        assertEquals(1, hookNotes)

        hook.isAvailable = false
        settings.refresh()
        assertFalse(settings.values.canActAsAppleDevice)
        settings.update { it.copy(actAsAppleDevice = false) }
        assertEquals(1, hook.writes)
    }

    @Test
    fun resetKeepsWhatTheNewDesignCanNotSet() = runTest {
        hook.isOn = true
        val prefs = FakePreferences(
            "device_notification" to false,
            "notification_mode_buttons" to false,
            "qs_tile_behavior" to "cycle_all",
            "qs_tile_disconnected_behavior" to "follow_tap",
            "qs_tile_hold_behavior" to "dialog",
            "qs_tile_cycle_modes" to 0x03,
            "tile_levels_name" to false,
            "tile_levels" to "All",
            "tile_text" to "ModelName",
            "island_enabled" to false,
            "proximity_card_enabled" to false,
            "overlay_style" to "IslandAndCard",
            // Not part of it
            "takeover_non_media_session_audio" to true,
            "new_design" to false,
            "new_airpods_page" to true,
            "bypass_device_check.v2" to true,
            "show_phone_battery_in_widget" to true,
        )
        val oldLook = AppSettingsEntity(
            designSystem = DesignSystem.Apple,
            overrideMaterialColor = Color.Red,
            amoledMode = true,
            contrastLevel = 0.5,
            swipeAnywhereForBack = false,
            useHighestRefreshRate = true,
        )
        val data = FakeAppData(
            oldLook.copy(
                nightMode = NightTheme.Dark,
                debugMode = true,
                bleScanMode = 2,
                bleReportDelay = 730,
                islandSettings = IslandSettings(offsetY = 99f),
                proximityCardSettings = ProximityCardSettings(offsetY = 99f),
            ),
        )
        val settings = settings(prefs, data)
        settings.reset()
        runCurrent()
        assertEquals(
            mapOf<String, Any>(
                "takeover_non_media_session_audio" to true,
                "new_design" to false,
                "new_airpods_page" to true,
                "bypass_device_check.v2" to true,
                "show_phone_battery_in_widget" to true,
            ),
            prefs.values,
        )
        assertEquals(oldLook, data.settings)
        assertTrue(hook.isOn)
        assertEquals(
            AppSettings(actAsAppleDevice = true, newDesign = false, takeoverNonMediaSession = true),
            settings.values,
        )
    }
}
