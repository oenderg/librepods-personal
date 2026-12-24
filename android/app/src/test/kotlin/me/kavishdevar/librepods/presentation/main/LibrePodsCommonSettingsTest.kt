package me.kavishdevar.librepods.presentation.main

import me.kavishdevar.librepods.FakePreferences
import me.kavishdevar.librepods.data.xposed.XposedRemotePref
import me.kavishdevar.librepods.services.AirPodsPreferences
import me.kavishdevar.librepods.services.HiResMicManager
import me.kavishdevar.librepods.ui.CommonSettings
import me.kavishdevar.librepods.ui.HeartRateBackground
import me.kavishdevar.librepods.ui.HeartRateSettings
import me.kavishdevar.librepods.ui.HiResMicSettings
import me.kavishdevar.librepods.ui.PhoneAccess
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrePodsCommonSettingsTest {
    private class ModulePrefs(vararg saved: Pair<String, Boolean>) : XposedRemotePref {
        val values = mutableMapOf(*saved)
        var writes = 0
        override fun isAvailable() = true
        override fun getBoolean(key: String, def: Boolean) = values[key] ?: def
        override fun putBoolean(key: String, value: Boolean) {
            values[key] = value
            writes++
        }
    }

    private var access = PhoneAccess()
    private val module = ModulePrefs()
    private var hasHealthConnect = true
    private val airPodsPrefs = FakePreferences()

    private fun settings(prefs: FakePreferences, module: ModulePrefs = this.module) =
        LibrePodsCommonSettings(prefs, airPodsPrefs, module, { access }, { hasHealthConnect })

    @Test
    fun nothingSavedMeansTheDefaultsOfTheMicManager() {
        val prefs = FakePreferences()
        val expected = HiResMicSettings(
            enabled = false,
            onlyBluetoothApps = true,
            appCalls = false,
            noiseReduction = false,
            silentStart = true,
            waitForQuiet = true,
            maxWaitSeconds = 10,
            keepOnSeconds = 0,
        )
        assertEquals(CommonSettings(rulesWhenBluetoothTurnsOn = false, hiResMic = expected), settings(prefs).values)
        // Reading writes nothing
        assertEquals(emptyList<String>(), prefs.writes)
        assertEquals(0, module.writes)
    }

    @Test
    fun theLongestWaitStaysTenSecondsUntilItIsChanged() {
        assertEquals(10, HiResMicManager.DEFAULT_QUIET_MAX_S)
        assertEquals(10, HiResMicSettings().maxWaitSeconds)
        assertEquals(10, settings(FakePreferences()).values.hiResMic.maxWaitSeconds)
        for ((saved, read) in listOf(5 to 5, 10 to 10, 60 to 60, 1 to 5, 90 to 60)) {
            assertEquals(read, settings(FakePreferences("quiet_max_s" to saved)).values.hiResMic.maxWaitSeconds)
        }
        // Down to the new lowest step and back
        val prefs = FakePreferences()
        val settings = settings(prefs)
        settings.update { it.copy(hiResMic = it.hiResMic.copy(maxWaitSeconds = 5)) }
        assertEquals(5, prefs.values["quiet_max_s"])
        settings.update { it.copy(hiResMic = it.hiResMic.copy(maxWaitSeconds = 10)) }
        assertEquals(10, prefs.values["quiet_max_s"])
    }

    @Test
    fun readsWhatTheOldPagesSaved() {
        val prefs = FakePreferences(
            "enabled" to true, "only_bt_apps" to false, "voip" to true, "noise_reduction" to true, "silent_start" to false,
            "wait_for_quiet" to false, "quiet_max_s" to 25, "linger_s" to 7,
        )
        val settings = settings(prefs, ModulePrefs("hold_bt_autoconnect" to true))
        assertEquals(CommonSettings(true, HiResMicSettings(true, false, true, true, false, false, 25, 7)), settings.values)
        assertEquals("A value between two steps stays", emptyList<String>(), prefs.writes)
    }

    @Test
    fun aChangeWritesOnlyItsOwnValue() {
        val changes: List<Triple<(HiResMicSettings) -> HiResMicSettings, String, Any>> = listOf(
            Triple({ it.copy(enabled = true) }, "enabled", true),
            Triple({ it.copy(onlyBluetoothApps = false) }, "only_bt_apps", false),
            Triple({ it.copy(appCalls = true) }, "voip", true),
            Triple({ it.copy(noiseReduction = true) }, "noise_reduction", true),
            Triple({ it.copy(silentStart = false) }, "silent_start", false),
            Triple({ it.copy(waitForQuiet = false) }, "wait_for_quiet", false),
            Triple({ it.copy(maxWaitSeconds = 45) }, "quiet_max_s", 45),
            Triple({ it.copy(keepOnSeconds = 5) }, "linger_s", 5),
        )
        for ((change, key, value) in changes) {
            val prefs = FakePreferences()
            val settings = settings(prefs)
            val expected = change(settings.values.hiResMic)
            settings.update { it.copy(hiResMic = change(it.hiResMic)) }
            assertEquals(mapOf<String, Any>(key to value), prefs.values)
            assertEquals(key, expected, settings.values.hiResMic)
        }
        assertEquals(0, module.writes)
    }

    @Test
    fun theBluetoothRuleGoesToTheModule() {
        val prefs = FakePreferences()
        val settings = settings(prefs)
        settings.update { it.copy(rulesWhenBluetoothTurnsOn = true) }
        assertEquals(mapOf("hold_bt_autoconnect" to true), module.values)
        assertEquals(true, settings.values.rulesWhenBluetoothTurnsOn)
        assertEquals(emptyList<String>(), prefs.writes)
    }

    @Test
    fun chargingNotificationsAreOffUntilTurnedOn() {
        val micPrefs = FakePreferences()
        val settings = settings(micPrefs)
        assertEquals(false, settings.values.chargingNotifications)
        assertEquals(emptyList<String>(), airPodsPrefs.writes)
        settings.update { it.copy(chargingNotifications = true) }
        assertEquals(mapOf("charging_notifications" to true), airPodsPrefs.values)
        assertEquals(true, settings.values.chargingNotifications)
        assertEquals(emptyList<String>(), micPrefs.writes)
    }

    @Test
    fun eachHeartRateSettingIsSavedByItself() {
        assertEquals(HeartRateSettings(), settings(FakePreferences()).values.heartRate)
        val changes = listOf<Triple<HeartRateSettings, String, Any>>(
            Triple(HeartRateSettings(measure = true), "measure_heart_rate", true),
            Triple(HeartRateSettings(background = HeartRateBackground.Every5Minutes), "heart_rate_background", "every_5_minutes"),
            Triple(HeartRateSettings(healthConnect = false), "save_to_health_connect", false),
            Triple(HeartRateSettings(allowApps = true), "allow_apps_to_measure", true),
        )
        for ((value, key, saved) in changes) {
            airPodsPrefs.values.clear()
            settings(FakePreferences()).update { it.copy(heartRate = value) }
            assertEquals(mapOf(key to saved), airPodsPrefs.values)
            assertEquals(value, settings(FakePreferences()).values.heartRate)
        }
    }

    @Test
    fun savingToHealthConnectIsOnOnceItIsAllowed() {
        hasHealthConnect = false
        val settings = settings(FakePreferences())
        assertEquals(false, settings.values.heartRate.healthConnect)
        hasHealthConnect = true
        settings.refresh()
        assertEquals(true, settings.values.heartRate.healthConnect)
        settings.update { it.copy(heartRate = it.heartRate.copy(measure = true)) }
        assertEquals("Not decided by that", setOf("measure_heart_rate"), airPodsPrefs.values.keys)
        settings.update { it.copy(heartRate = it.heartRate.copy(healthConnect = false)) }
        assertEquals(false, settings.values.heartRate.healthConnect)
        // Turned on without the permission: it asks, and stays on
        hasHealthConnect = false
        settings.update { it.copy(heartRate = it.heartRate.copy(healthConnect = true)) }
        assertEquals(true, settings.values.heartRate.healthConnect)
    }

    @Test
    fun anAlertThatWasOnKeepsMeasuringOnce() {
        AirPodsPreferences.keepAlertWorking(airPodsPrefs)
        val moved = AirPodsPreferences(measureHeartRate = true, heartRateBackground = HeartRateBackground.Always)
        assertEquals(moved, AirPodsPreferences.read(airPodsPrefs))
        // Turned off by the user since
        moved.copy(measureHeartRate = false).save(airPodsPrefs, moved)
        AirPodsPreferences.keepAlertWorking(airPodsPrefs)
        assertEquals(moved.copy(measureHeartRate = false), AirPodsPreferences.read(airPodsPrefs))
    }

    @Test
    fun accessIsLookedUpAgain() {
        val settings = settings(FakePreferences())
        access = PhoneAccess(audioRouting = false, bluetoothHook = false, systemHook = false)
        settings.refresh()
        assertEquals(access, settings.values.access)
        settings.update { it.copy(access = PhoneAccess()) }
        assertEquals(access, settings.values.access)
    }
}
