package me.kavishdevar.librepods.presentation.airpods

import android.content.SharedPreferences
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacketLog
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.ControlCommandPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommand
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AirPodsModel
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.PacketDestination
import me.kavishdevar.librepods.ui.ConnectionRule
import me.kavishdevar.librepods.ui.DeviceSettings
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.MicrophoneMode
import me.kavishdevar.librepods.ui.PressDuration
import me.kavishdevar.librepods.ui.PressGesture
import me.kavishdevar.librepods.ui.PressSpeed
import me.kavishdevar.librepods.ui.SettingChange
import me.kavishdevar.librepods.ui.SwipeWait
import me.kavishdevar.librepods.ui.TakeoverChoice
import me.kavishdevar.librepods.ui.TakeoverRule
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class AirPodsSettingsTest {
    private fun controls(vararg values: Pair<ControlCommandIdentifier, ByteArray>): ControlValues = mapOf(*values)

    private fun settings(
        controls: ControlValues = emptyMap(),
        model: AirPodsModel = AirPodsModel.AIRPODS_PRO_3,
        saved: AppleSettings = AppleSettings(),
        isPremium: Boolean = true,
        canDisconnectAudio: Boolean = true,
    ): DeviceSettings =
        deviceSettings(AirPodsSpecs.getSpec(model).baseCapabilities, controls, saved, isPremium, canDisconnectAudio)

    /** Sends [change] and reads the page again, as if the AirPods had taken it. */
    private fun after(change: SettingChange, controls: ControlValues = emptyMap(), saved: AppleSettings = AppleSettings()) =
        settings(
            controls = change.toControlChange()?.let { controls + (it.identifier to it.value) } ?: controls,
            saved = change.savedIn(saved) ?: saved,
        )

    private fun assertSends(change: SettingChange, identifier: ControlCommandIdentifier, vararg bytes: Int) {
        val control = change.toControlChange()!!
        assertEquals(identifier, control.identifier)
        assertArrayEquals(ByteArray(bytes.size) { bytes[it].toByte() }, control.value)
    }

    private fun assertSwitch(identifier: ControlCommandIdentifier, change: (Boolean) -> SettingChange, read: DeviceSettings.() -> Boolean?) {
        assertSends(change(true), identifier, 1)
        assertSends(change(false), identifier, 2)
        assertEquals(true, settings(controls(identifier to byteArrayOf(1))).read())
        assertEquals(false, settings(controls(identifier to byteArrayOf(2))).read())
        assertEquals(false, settings(controls(identifier to byteArrayOf(0))).read())
        assertNull("Nobody has reported it", settings().read())
    }

    // Audio & Routing

    @Test
    fun audioSwitches() {
        assertSwitch(ControlCommandIdentifier.ADAPTIVE_VOLUME_CONFIG, SettingChange::PersonalizedVolume) { personalizedVolume }
        assertSwitch(ControlCommandIdentifier.SLEEP_DETECTION_CONFIG, SettingChange::PauseWhenAsleep) { pauseWhenAsleep }
    }

    @Test
    fun earDetectionIsOnIfEitherSideSaysSo() {
        val on = controls(ControlCommandIdentifier.EAR_DETECTION_CONFIG to byteArrayOf(1))
        val off = controls(ControlCommandIdentifier.EAR_DETECTION_CONFIG to byteArrayOf(2))
        val savedOff = AppleSettings(earDetectionEnabled = false)
        assertEquals(true, settings(on, saved = savedOff).earDetection)
        assertEquals(true, settings(off).earDetection)
        assertEquals(false, settings(off, saved = savedOff).earDetection)
        // LibrePodsService treats an unknown value as on
        assertEquals(true, settings(saved = savedOff).earDetection)
    }

    @Test
    fun earDetectionChangesBothSides() {
        assertSends(SettingChange.EarDetection(false), ControlCommandIdentifier.EAR_DETECTION_CONFIG, 2)
        assertEquals(false, after(SettingChange.EarDetection(false)).earDetection)
        assertEquals(true, after(SettingChange.EarDetection(true), saved = AppleSettings(earDetectionEnabled = false)).earDetection)
    }

    @Test
    fun disconnectWhenNotWearingStaysInLibrePods() {
        assertEquals(true, settings().disconnectWhenNotWearing)
        assertNull(SettingChange.DisconnectWhenNotWearing(false).toControlChange())
        assertEquals(false, after(SettingChange.DisconnectWhenNotWearing(false)).disconnectWhenNotWearing)
        assertFalse(settings(canDisconnectAudio = false).canDisconnectAudio)
    }

    @Test
    fun microphone() {
        assertSends(SettingChange.Microphone(MicrophoneMode.Automatic), ControlCommandIdentifier.MIC_MODE, 0)
        assertSends(SettingChange.Microphone(MicrophoneMode.AlwaysRight), ControlCommandIdentifier.MIC_MODE, 1)
        assertSends(SettingChange.Microphone(MicrophoneMode.AlwaysLeft), ControlCommandIdentifier.MIC_MODE, 2)
        MicrophoneMode.entries.forEach { assertEquals(it, after(SettingChange.Microphone(it)).microphone) }
        assertEquals(MicrophoneMode.Automatic, settings().microphone)
    }

    // Connect to This Phone

    @Test
    fun connectionRuleIsUnknownUntilSomeoneSaysIt() {
        assertSends(SettingChange.Connection(ConnectionRule.Automatically), ControlCommandIdentifier.SMART_ROUTING_MODE, 1)
        assertSends(SettingChange.Connection(ConnectionRule.WhenLastConnected), ControlCommandIdentifier.SMART_ROUTING_MODE, 2)
        ConnectionRule.entries.forEach { assertEquals(it, after(SettingChange.Connection(it)).connectionRule) }
        assertNull(settings().connectionRule)
        assertNull(settings(controls(ControlCommandIdentifier.SMART_ROUTING_MODE to byteArrayOf(0))).connectionRule)
        assertNull(SettingChange.Connection(ConnectionRule.Automatically).savedIn(AppleSettings()))
    }

    private val rules = listOf(false, true).let { values ->
        values.flatMap { free -> values.flatMap { idle -> values.map { playing -> TakeoverRule(free, idle, playing) } } }
    }

    private fun saved(calls: TakeoverRule, media: TakeoverRule) = AppleSettings(
        connectOnPhoneWhenAccessoryDisconnected = calls.whenFree,
        connectOnPhoneWhenAccessoryIdle = calls.whenIdle,
        connectOnPhoneWhenAccessoryMusic = calls.whenPlaying,
        connectOnMediaWhenAccessoryDisconnected = media.whenFree,
        connectOnMediaWhenAccessoryIdle = media.whenIdle,
        connectOnMediaWhenAccessoryMusic = media.whenPlaying,
    )

    @Test
    fun allCombinationsOfTheRulesAreRead() {
        for (calls in rules) for (media in rules) {
            val read = settings(saved = saved(calls, media))
            assertEquals(calls, read.incomingCalls)
            assertEquals(media, read.media)
        }
    }

    @Test
    fun aChoiceWritesItsThreeValuesAndLeavesTheOthers() {
        for (choice in TakeoverChoice.entries) for (other in rules) for (before in rules) {
            val calls = SettingChange.IncomingCalls(choice)
            assertNull(calls.toControlChange())
            assertEquals(saved(choice.rule, other), calls.savedIn(saved(before, other)))
            val media = SettingChange.Media(choice)
            assertNull(media.toControlChange())
            assertEquals(saved(other, choice.rule), media.savedIn(saved(other, before)))
        }
    }

    @Test
    fun customStaysWhenSomethingElseChanges() {
        for (custom in rules.filter { it.choice == null }) {
            val before = saved(custom, custom)
            val changes = listOf(
                SettingChange.ConnectWhenFree(false), SettingChange.HeadGestures(false), SettingChange.EarDetection(false),
                SettingChange.DisconnectWhenNotWearing(false),
            )
            for (change in changes) {
                val read = settings(saved = change.savedIn(before)!!)
                assertEquals(custom to custom, read.incomingCalls to read.media)
            }
        }
    }

    @Test
    fun theDefaultsAreChoices() {
        assertEquals(TakeoverChoice.WhenPlaying, settings().incomingCalls?.choice)
        assertEquals(TakeoverChoice.WhenIdle, settings().media?.choice)
        assertEquals(true, settings().connectWhenFree)
        assertNull(SettingChange.HeartRateAlert(true).toControlChange())
        assertEquals(true, after(SettingChange.HeartRateAlert(true)).heartRateAlert)
        assertNull(SettingChange.HeartRateLimit(135).toControlChange())
        assertEquals(135, after(SettingChange.HeartRateLimit(135)).heartRateLimit)
        assertNull(SettingChange.ConnectWhenFree(false).toControlChange())
        assertEquals(false, after(SettingChange.ConnectWhenFree(false)).connectWhenFree)
    }

    // Controls & Gestures

    @Test
    fun mutingAndEndingACallShareOneSetting() {
        assertSends(SettingChange.MuteGesture(PressGesture.PressOnce), ControlCommandIdentifier.CALL_MANAGEMENT_CONFIG, 0, 3)
        assertSends(SettingChange.MuteGesture(PressGesture.PressTwice), ControlCommandIdentifier.CALL_MANAGEMENT_CONFIG, 0, 2)
        PressGesture.entries.forEach { assertEquals(it, after(SettingChange.MuteGesture(it)).muteGesture) }
        assertEquals(PressGesture.PressOnce, settings().muteGesture)
    }

    @Test
    fun holdModes() {
        val all = ListeningMode.entries.toSet()
        assertSends(SettingChange.HoldModes(all), ControlCommandIdentifier.LISTENING_MODE_CONFIGS, 0x0F)
        assertSends(
            SettingChange.HoldModes(setOf(ListeningMode.Transparency, ListeningMode.Adaptive)),
            ControlCommandIdentifier.LISTENING_MODE_CONFIGS,
            0x0C,
        )
        assertSends(
            SettingChange.HoldModes(setOf(ListeningMode.Off, ListeningMode.NoiseCancellation)),
            ControlCommandIdentifier.LISTENING_MODE_CONFIGS,
            0x03,
        )
        assertEquals(all, after(SettingChange.HoldModes(all)).holdModes)
    }

    @Test
    fun fewerThanTwoHoldModesAreNeverSent() {
        assertNull(SettingChange.HoldModes(emptySet()).toControlChange())
        ListeningMode.entries.forEach { assertNull(SettingChange.HoldModes(setOf(it)).toControlChange()) }
    }

    @Test
    fun unknownHoldModesAreNotNone() {
        assertEquals("Supported, but unknown", emptySet<ListeningMode>(), settings().holdModes)
        assertNull("Not supported", settings(model = AirPodsModel.AIRPODS_MAX_2).holdModes)
    }

    @Test
    fun headGesturesStayInLibrePods() {
        assertNull(SettingChange.HeadGestures(false).toControlChange())
        assertEquals(true, settings().headGestures)
        assertEquals(false, after(SettingChange.HeadGestures(false)).headGestures)
        assertNull(settings(model = AirPodsModel.AIRPODS_MAX_2).headGestures)
        // Without premium it can be turned off, but not on again
        assertEquals(true, settings(isPremium = false).headGestures)
        assertNull(settings(saved = AppleSettings(headGesturesEnabled = false), isPremium = false).headGestures)
    }

    // Accessibility and Battery

    @Test
    fun accessibilitySwitches() {
        assertSwitch(ControlCommandIdentifier.ONE_BUD_ANC_MODE, SettingChange::OneAirPodAnc) { oneAirPodAnc }
        assertSwitch(ControlCommandIdentifier.VOLUME_SWIPE_MODE, SettingChange::VolumeSwipe) { volumeSwipe }
        assertSwitch(ControlCommandIdentifier.DYNAMIC_END_OF_CHARGE, SettingChange::OptimizedChargeLimit) { optimizedChargeLimit }
    }

    @Test
    fun speedDurationAndWait() {
        PressSpeed.entries.forEachIndexed { i, speed ->
            assertSends(SettingChange.Speed(speed), ControlCommandIdentifier.DOUBLE_CLICK_INTERVAL, i)
            assertEquals(speed, after(SettingChange.Speed(speed)).pressSpeed)
        }
        PressDuration.entries.forEachIndexed { i, duration ->
            assertSends(SettingChange.Duration(duration), ControlCommandIdentifier.CLICK_HOLD_INTERVAL, i)
            assertEquals(duration, after(SettingChange.Duration(duration)).pressDuration)
        }
        // This one starts at 1, like on the old page
        SwipeWait.entries.forEachIndexed { i, wait ->
            assertSends(SettingChange.Wait(wait), ControlCommandIdentifier.VOLUME_SWIPE_INTERVAL, i)
            assertEquals(wait, after(SettingChange.Wait(wait)).swipeWait)
        }
    }

    @Test
    fun toneVolume() {
        assertSends(SettingChange.ToneVolume(33.4f), ControlCommandIdentifier.CHIME_VOLUME, 33, 0x50)
        assertEquals(33f, settings(controls(ControlCommandIdentifier.CHIME_VOLUME to byteArrayOf(0x21, 0x50))).toneVolume)
        assertNull(settings().toneVolume)
    }

    // Hearing Protection

    @Test
    fun en352() {
        assertSwitch(ControlCommandIdentifier.PPE_TOGGLE_CONFIG, SettingChange::En352) { en352 }
        assertNull(
            settings(
                controls(ControlCommandIdentifier.PPE_TOGGLE_CONFIG to byteArrayOf(2)),
                model = AirPodsModel.AIRPODS_PRO_2_USBC,
            ).en352,
        )
    }

    // Values the AirPods never report

    private fun packet(mode: Int, destination: PacketDestination = PacketDestination.DEVICE) =
        ControlCommandPacket(ControlCommand(ControlCommandIdentifier.MIC_MODE, byteArrayOf(mode.toByte())), destination)

    @Test
    fun onlyWhatWentOutIsRemembered() {
        val reports = AirPodsReports()
        // Written into the state, but never sent
        reports.update(AppleState(controlStates = controls(ControlCommandIdentifier.MIC_MODE to byteArrayOf(2))))
        assertTrue(reports.unreported.isEmpty())
        reports.update(AppleState(aacpPackets = AACPPacketLog() + packet(1) + packet(2)))
        assertArrayEquals(byteArrayOf(2), reports.unreported[ControlCommandIdentifier.MIC_MODE])
        reports.update(AppleState())
        assertArrayEquals(byteArrayOf(2), reports.unreported[ControlCommandIdentifier.MIC_MODE])
    }

    @Test
    fun rememberedValuesSurviveARestartAndBelongToOnePair() {
        val prefs = memoryPreferences()
        val address = MacAddress("00:00:00:00:00:01")
        RememberedControls(prefs, address).remember(
            controls(
                ControlCommandIdentifier.LISTENING_MODE_CONFIGS to byteArrayOf(0x0E),
                ControlCommandIdentifier.MIC_MODE to byteArrayOf(2),
                ControlCommandIdentifier.SMART_ROUTING_MODE to byteArrayOf(2),
                ControlCommandIdentifier.CHIME_VOLUME to byteArrayOf(50, 0x50),
            ),
        )
        val restored = RememberedControls(prefs, address).values
        assertEquals(NeverReported, restored.keys)
        assertEquals(ListeningMode.entries.toSet() - ListeningMode.Off, settings(restored).holdModes)
        assertEquals(MicrophoneMode.AlwaysLeft, settings(restored).microphone)
        assertEquals(ConnectionRule.WhenLastConnected, settings(restored).connectionRule)
        assertTrue(RememberedControls(prefs, MacAddress("00:00:00:00:00:02")).values.isEmpty())
    }

    // Models and premium

    @Test
    fun settingsTheModelDoesNotHaveAreLeftOut() {
        val everything = ControlCommandIdentifier.entries.associateWith { byteArrayOf(1, 3) }
        val pro1 = settings(everything, AirPodsModel.AIRPODS_PRO_1)
        assertNull(pro1.personalizedVolume)
        assertNull(pro1.pauseWhenAsleep)
        assertNull(pro1.holdModes)
        assertNull(pro1.volumeSwipe)
        assertNull(pro1.swipeWait)
        assertEquals(true, pro1.earDetection)
    }

    @Test
    fun premiumSettingsAreLeftOutWithoutIt() {
        val everything = ControlCommandIdentifier.entries.associateWith { byteArrayOf(1, 3) }
        val free = settings(everything, isPremium = false)
        assertNull(free.personalizedVolume)
        assertNull(free.pauseWhenAsleep)
        assertNull(free.en352)
        assertNull(free.oneAirPodAnc)
        assertNull(free.toneVolume)
        assertNull(free.volumeSwipe)
        assertEquals(SwipeWait.Longer, free.swipeWait)
        assertEquals(true, free.optimizedChargeLimit)
        assertEquals(true, free.earDetection)
        assertEquals(MicrophoneMode.AlwaysRight, free.microphone)
    }
}

/** Preferences that only live in memory. */
private fun memoryPreferences(): SharedPreferences {
    val values = mutableMapOf<String, Any?>()
    lateinit var editor: SharedPreferences.Editor
    val loader = SharedPreferences::class.java.classLoader
    editor = Proxy.newProxyInstance(loader, arrayOf(SharedPreferences.Editor::class.java)) { _, method, args ->
        if (method.name.startsWith("put")) values[args[0] as String] = args[1]
        if (method.name == "apply") null else editor
    } as SharedPreferences.Editor
    return Proxy.newProxyInstance(loader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
        when (method.name) {
            "edit" -> editor
            "contains" -> args[0] in values
            else -> values[args[0]] ?: args[1]
        }
    } as SharedPreferences
}
