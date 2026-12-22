package me.kavishdevar.librepods.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceUiStateTest {
    private fun device(id: String, connection: DeviceConnectionState) = DeviceUiState(
        id = id,
        info = DeviceInfo(id, "", "", "", "DEMO00000001", DeviceImages(0)),
        connection = connection,
        lastConnectedLabel = "",
    )

    private val offline = device("offline", DeviceConnectionState.Offline)
    private val nearby = device("nearby", DeviceConnectionState.Nearby)
    private val connected = device("connected", DeviceConnectionState.Connected)
    private val connectedToo = device("connectedToo", DeviceConnectionState.Connected)

    @Test
    fun activeDevicePrefersConnectedOverSelected() {
        assertEquals(connected, DevicesUiState(listOf(offline, nearby, connected), "nearby").activeDevice)
        assertEquals(connectedToo, DevicesUiState(listOf(connected, connectedToo), "connectedToo").activeDevice)
    }

    @Test
    fun activeDeviceFallsBackToSelectedThenNearbyThenMostRecent() {
        assertEquals(offline, DevicesUiState(listOf(nearby, offline), "offline").activeDevice)
        assertEquals(nearby, DevicesUiState(listOf(offline, nearby)).activeDevice)
        assertEquals(offline, DevicesUiState(listOf(offline)).activeDevice)
        assertNull(DevicesUiState().activeDevice)
    }

    @Test
    fun podsShareARingOnlyWhenTheyMatch() {
        assertTrue(DeviceBattery(BatteryReading(94), BatteryReading(96)).podsCombined)
        assertEquals("94%", DeviceBattery(BatteryReading(96), BatteryReading(94)).combinedPods.label)
        assertFalse(DeviceBattery(BatteryReading(90), BatteryReading(96)).podsCombined)
        assertFalse(DeviceBattery(BatteryReading(94, charging = true), BatteryReading(96)).podsCombined)
    }

    @Test
    fun missingBatteryIsShownAsUnknown() {
        val onePod = DeviceBattery(left = BatteryReading(4))
        assertFalse(onePod.podsCombined)
        assertEquals("–", onePod.right.orMissing().label)
        assertEquals("–", DeviceBattery().combinedPods.label)
    }

    @Test
    fun everyRouteSurvivesAnIntent() {
        val routes = listOf(
            SubRoute.AudioAndRouting, SubRoute.Equalizer, SubRoute.AutomaticConnections, SubRoute.Microphone,
            SubRoute.HearingHealth, SubRoute.HearingProtection, SubRoute.HearingAssistance,
            SubRoute.TransparencyCustomization, SubRoute.ControlsAndGestures, SubRoute.PressAndHold(true),
            SubRoute.PressAndHold(false), SubRoute.Accessibility, SubRoute.Battery, SubRoute.PrivacyAndSensors,
            SubRoute.AppAppearance, SubRoute.AppOverlays, SubRoute.AppQuickSettingsTile, SubRoute.AppBleSettings,
            SubRoute.AppUiExperiments, SubRoute.AppAbout, SubRoute.AppLicenses, SubRoute.Search,
        )
        routes.forEach { route ->
            val (key, flag) = route.encode()
            assertEquals(route, decodeSubRoute(key, flag))
        }
        assertNull(decodeSubRoute(null, false))
    }
}
