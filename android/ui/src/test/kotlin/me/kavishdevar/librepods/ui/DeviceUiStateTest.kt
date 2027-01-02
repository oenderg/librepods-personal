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
    )

    private val offline = device("offline", DeviceConnectionState.Offline)
    private val nearby = device("nearby", DeviceConnectionState.Nearby)
    private val connected = device("connected", DeviceConnectionState.Connected)
    private val connectedToo = device("connectedToo", DeviceConnectionState.Connected)

    @Test
    fun activeDeviceIsTheSelectedOne() {
        assertEquals(nearby, DevicesUiState(listOf(offline, nearby, connected), "nearby").activeDevice)
        assertEquals(connectedToo, DevicesUiState(listOf(connected, connectedToo), "connectedToo").activeDevice)
    }

    @Test
    fun aPageOfOnePairNeverShowsAnother() {
        val both = DevicesUiState(listOf(connected, connectedToo), "connected")
        assertEquals(connectedToo, both.only("connectedToo").activeDevice)
        assertNull(both.only("gone").activeDevice)
    }

    @Test
    fun activeDeviceFallsBackToConnectedThenNearby() {
        assertEquals(connected, DevicesUiState(listOf(offline, nearby, connected), "gone").activeDevice)
        assertEquals(nearby, DevicesUiState(listOf(offline, nearby)).activeDevice)
        assertEquals(offline, DevicesUiState(listOf(offline)).activeDevice)
        assertNull(DevicesUiState().activeDevice)
    }

    @Test
    fun podsShareARingOnlyWhenTheyMatch() {
        assertTrue(DeviceBattery(BatteryReading(94), BatteryReading(96)).podsCombined)
        assertEquals(94, DeviceBattery(BatteryReading(96), BatteryReading(94)).combinedPods.percent)
        assertFalse(DeviceBattery(BatteryReading(90), BatteryReading(96)).podsCombined)
        assertFalse(DeviceBattery(BatteryReading(94, BatteryCharge.Charging), BatteryReading(96)).podsCombined)
    }

    @Test
    fun optimizedChargingHasItsOwnRing() {
        val optimized = BatteryReading(76, BatteryCharge.Optimized)
        val charging = BatteryReading(76, BatteryCharge.Charging)
        assertTrue(optimized.charging)
        assertFalse(DeviceBattery(optimized, charging).podsCombined)
        assertTrue(DeviceBattery(optimized, optimized).podsCombined)
    }

    @Test
    fun theTickBelongsToOptimizedChargingAndStaysPut() {
        for (percent in listOf(1, 11, 50, 84, 100)) {
            assertTrue(BatteryReading(percent, BatteryCharge.Optimized).showsLimit)
            assertFalse(BatteryReading(percent, BatteryCharge.Charging).showsLimit)
            assertFalse(BatteryReading(percent).showsLimit)
        }
        assertFalse(BatteryReading(50, BatteryCharge.Optimized, stale = true).showsLimit)
    }

    @Test
    fun optimizedChargingFillsTheRingOnlyUpToTheTick() {
        assertEquals(0.76f, BatteryReading(76, BatteryCharge.Optimized).ringFraction())
        assertEquals(OptimizedLimitPosition, BatteryReading(84, BatteryCharge.Optimized).ringFraction())
        assertEquals(OptimizedLimitPosition, BatteryReading(100, BatteryCharge.Optimized).ringFraction())
        assertEquals(1f, BatteryReading(100, BatteryCharge.Charging).ringFraction())
    }

    @Test
    fun modesFitTheModel() {
        val pro1 = ListeningModeState(ListeningMode.Transparency, adaptiveSupported = false)
        assertEquals(listOf(ListeningMode.Transparency, ListeningMode.NoiseCancellation), pro1.modes)
        assertFalse(ListeningMode.Off in ListeningModeState(ListeningMode.Adaptive).modes)
        assertTrue(ListeningMode.Off in ListeningModeState(ListeningMode.Adaptive, offAllowed = true).modes)
        // The AirPods can be in Off although it's hidden; the selector must not show another mode instead
        assertTrue(ListeningMode.Off in ListeningModeState(ListeningMode.Off).modes)
    }

    @Test
    fun anUnknownLevelHasNoNumberAndItsOwnRing() {
        val onePod = DeviceBattery(left = BatteryReading(4))
        assertFalse(onePod.podsCombined)
        assertEquals("", onePod.right.orMissing().number)
        assertFalse(onePod.left.orMissing().isUnknown)
        // Close to 0% and just as old, but known
        assertFalse(DeviceBattery(left = BatteryReading(3, stale = true)).podsCombined)
        assertTrue(DeviceBattery().podsCombined)
        assertTrue(DeviceBattery().combinedPods.isUnknown)
        assertFalse(DeviceBattery().isKnown)
        assertTrue(DeviceBattery(case = BatteryReading(3, stale = true)).isKnown)
    }

    @Test
    fun longTitlesShrinkOnlyAsFarAsNeeded() {
        val min = minTitleScale(sizeRatio = 1.8f)
        assertEquals(0.7f, min)
        assertEquals(1f, titleScale(width = 300, available = 900, min))
        assertEquals(1f, titleScale(width = 900, available = 900, min))
        assertEquals(0.9f, titleScale(width = 1000, available = 900, min))
        assertEquals(0.7f, titleScale(width = 3000, available = 900, min))
        // The small title isn't touched
        assertEquals(1f, titleScale(width = 3000, available = 900, minTitleScale(sizeRatio = 1f)))
    }

    @Test
    fun everyRouteSurvivesAnIntent() {
        val routes = listOf(
            SubRoute.AudioAndRouting, SubRoute.Equalizer, SubRoute.AutomaticConnections, SubRoute.Microphone,
             SubRoute.HiResMicrophone,
            SubRoute.HearingHealth, SubRoute.HearingProtection, SubRoute.HearingAssistance,
            SubRoute.TransparencyCustomization, SubRoute.ControlsAndGestures, SubRoute.PressAndHold(true),
            SubRoute.PressAndHold(false), SubRoute.Accessibility, SubRoute.Battery, SubRoute.PrivacyAndSensors,
            SubRoute.AppAppearance, SubRoute.AppOverlays, SubRoute.AppCustomizeIsland, SubRoute.AppCustomizeCard,
            SubRoute.AppNotifications, SubRoute.AppBleSettings,
            SubRoute.AppUiExperiments, SubRoute.AppAbout, SubRoute.AppLicenses, SubRoute.Search,
        )
        routes.forEach { route ->
            val (key, flag) = route.encode()
            assertEquals(route, decodeSubRoute(key, flag))
        }
        assertNull(decodeSubRoute(null, false))
    }

    @Test
    fun transparencySlidersSnapToTheirMiddle() {
        val balance = TransparencyLevel.Balance
        assertEquals(0f, balance.snapped(0.04f))
        assertEquals(0f, balance.snapped(-0.04f))
        assertEquals(0.06f, balance.snapped(0.06f))
        assertEquals(1f, balance.snapped(1.5f))
        assertEquals(0.5f, TransparencyLevel.OwnVoice.snapped(0.49f))
        // No middle to snap to
        assertEquals(0.01f, TransparencyLevel.Amplification.snapped(0.01f))
        assertEquals("What comes back is the same", 0.123f, TransparencyLevel.Amplification.snapped(0.12300003f))
        assertEquals(0.5f, TransparencyLevel.Amplification.positionOf(0f))
        assertEquals(0.25f, TransparencyLevel.AmbientNoiseReduction.positionOf(0.25f))
        TransparencyLevel.entries.forEach { assertTrue(it.shown(null) in it.range) }
    }

    @Test
    fun transparencyChangesOnlyTheirOwnValue() {
        val before = fullDevice.settings
        val after = before.with(SettingChange.Transparency(TransparencyLevel.Tone, 0.5f)).with(SettingChange.CustomizeTransparency(false))
        val custom = before.customTransparency!!
        assertEquals(before.copy(customTransparency = custom.copy(on = false, levels = custom.levels + (TransparencyLevel.Tone to 0.5f))), after)
        // Still unknown
        assertNull(DeviceSettings().with(SettingChange.ConversationBoost(true)).customTransparency)
    }

    @Test
    fun pressAndHoldNeedsTwoModes() {
        val two = setOf(ListeningMode.Transparency, ListeningMode.Adaptive)
        assertNull(two.toggled(ListeningMode.Adaptive))
        assertEquals(two + ListeningMode.NoiseCancellation, two.toggled(ListeningMode.NoiseCancellation))
        assertEquals(two, (two + ListeningMode.Off).toggled(ListeningMode.Off))
        // Still choosing: nothing is known yet
        assertEquals(setOf(ListeningMode.Off), emptySet<ListeningMode>().toggled(ListeningMode.Off))
        assertEquals(emptySet<ListeningMode>(), setOf(ListeningMode.Off).toggled(ListeningMode.Off))
    }

    @Test
    fun pressAndHoldOffersOffOnlyIfAllowed() {
        val off = ListeningModeState(ListeningMode.Off)
        assertFalse(ListeningMode.Off in off.holdModes)
        assertTrue(ListeningMode.Off in off.copy(offAllowed = true).holdModes)
        assertFalse(ListeningMode.Adaptive in off.copy(adaptiveSupported = false).holdModes)
    }

    @Test
    fun aChangeTouchesOneSetting() {
        val before = fullDevice.settings
        assertEquals(before.copy(swipeWait = SwipeWait.Longest), before.with(SettingChange.Wait(SwipeWait.Longest)))
        assertEquals(before.copy(en352 = true), before.with(SettingChange.En352(true)))
    }
}
