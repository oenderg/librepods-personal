package me.kavishdevar.librepods.presentation.airpods

import kotlin.time.Instant
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.kavishdevar.librepods.FakePreferences
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ConnectedDevice
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.bluetooth.att.ATTException
import me.kavishdevar.librepods.core.data.apple.BuddyState
import me.kavishdevar.librepods.core.data.heartrate.HeartRateSample
import me.kavishdevar.librepods.core.devices.AirPodsModel
import me.kavishdevar.librepods.core.devices.AppleMetadata
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import me.kavishdevar.librepods.ui.EqualizerBand
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.LiveHeartRate
import me.kavishdevar.librepods.ui.PressSpeed
import me.kavishdevar.librepods.ui.SettingChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class AllAirPodsTest {
    private class FakeLink(address: String, connection: ConnectionState = ConnectionState.CONNECTED) : AirPodsLink {
        override val macAddress = MacAddress(address)
        override val state = MutableStateFlow(
            AppleState(controlStates = mapOf(ControlCommandIdentifier.LISTENING_MODE to byteArrayOf(2))),
        )
        override val settings = MutableStateFlow(AppleSettings())
        override val metadata = MutableStateFlow(AppleMetadata(name = address, model = AirPodsModel.AIRPODS_PRO_3))
        override val connectionState = MutableStateFlow(connection)
        val calls = mutableListOf<String>()

        override fun connect() {
            calls += "connect"
            connectionState.value = ConnectionState.CONNECTING
        }
        override fun disconnect() {
            calls += "disconnect"
        }
        override fun rename(name: String) {
            calls += "rename $name"
        }
        override fun send(change: ControlChange): Boolean {
            calls += "${change.identifier} ${change.value.joinToString()}"
            state.update { it.copy(controlStates = it.controlStates + (change.identifier to change.value)) }
            return true
        }
        override fun sendEqualizer(low: Int, mid: Int, high: Int) {
            calls += "equalizer $low $mid $high"
        }
        override fun turnOnEqualizer(on: Boolean) {
            calls += "equalizer $on"
        }
        override fun updateSettings(change: (AppleSettings) -> AppleSettings) {
            val before = settings.value
            settings.update(change)
            if (settings.value != before) calls += "settings"
        }
        override suspend fun openHearing(block: suspend HearingChannel.() -> Unit) {
            calls += "hearing"
            throw ATTException.NotOpen("not here")
        }
    }

    private val one = FakeLink("00:00:00:00:00:01")
    private val two = FakeLink("00:00:00:00:00:02")
    private val links = MutableStateFlow<List<AirPodsLink>>(listOf(one, two))
    private val idOne = one.macAddress.value
    private val idTwo = two.macAddress.value
    private val saved = mutableListOf<String>()
    private var openedSettings = 0

    private var measuring = 0
    private val canClaim = MutableStateFlow(false)
    private var takenOver = 0

    private fun TestScope.airPods(last: String? = idOne) = AllAirPods(
        links = links,
        scope = backgroundScope,
        io = StandardTestDispatcher(testScheduler),
        now = { testScheduler.currentTime.milliseconds },
        isPremium = MutableStateFlow(true),
        remembered = { RememberedControls(FakePreferences(), it) },
        canDisconnectAudio = { true },
        notice = MutableStateFlow(null),
        resolveNotice = {},
        shown = ShownAirPods(last),
        saveLast = { saved += it },
        openBluetoothSettings = { openedSettings++ },
        measuring = flow {
            measuring++
            try {
                awaitCancellation()
            } finally {
                measuring--
            }
        },
        canClaim = canClaim,
        takeOver = { takenOver++ },
    )

    private fun TestScope.show(airPods: AllAirPods) = backgroundScope.launch { airPods.state.collect {} }.also { runCurrent() }

    @Test
    fun theHeartRatePageShowsWhatItsPairMeasures() = runTest {
        val airPods = airPods()
        show(airPods)
        assertEquals("Nobody looks", 0, measuring)
        val seen = mutableListOf<LiveHeartRate?>()
        val page = backgroundScope.launch { airPods.heartRate(idOne).collect { seen += it } }
        runCurrent()
        assertEquals(1, measuring)
        fun change(change: (AppleState) -> AppleState) {
            one.state.update(change)
            runCurrent()
        }
        change { it.copy(componentState = setOf(DeviceComponentState(DeviceComponent.LEFT, ComponentStatus.IN_EAR))) }
        change { it.copy(hrmState = BuddyState.ACTIVE, currentHeartRate = HeartRateSample(bpm = 72, timestamp = Instant.fromEpochSeconds(1))) }
        // It started over: the last value isn't live anymore
        change { it.copy(hrmState = BuddyState.WAITING) }
        assertEquals(listOf(LiveHeartRate.NotInEar, LiveHeartRate.Waiting, LiveHeartRate.Value(72), LiveHeartRate.Waiting), seen)
        seen.clear()
        // Another device connects while it measures, then nothing comes, then the phone gets them back and loses them
        val two = listOf("00:00:00:00:00:0A", "00:00:00:00:00:0B").map { ConnectedDevice(MacAddress(it), 0, 0, null) }
        change { it.copy(connectedDevices = two) }
        assertEquals(emptyList<LiveHeartRate?>(), seen)
        change { it.copy(hrmState = BuddyState.INACTIVE, currentHeartRate = null) }
        change { it.copy(reportedOwner = true) }
        change { it.copy(reportedOwner = false) }
        change { it.copy(connectedDevices = two.take(1)) }
        assertEquals(listOf(LiveHeartRate.OtherDevice, LiveHeartRate.Waiting, LiveHeartRate.OtherDevice, LiveHeartRate.Waiting), seen)
        seen.clear()
        // LibrePods gets them by itself, then that didn't help
        canClaim.value = true
        change { it.copy(connectedDevices = two) }
        assertEquals(emptyList<LiveHeartRate?>(), seen)
        canClaim.value = false
        runCurrent()
        assertEquals(listOf(LiveHeartRate.OtherDevice), seen)
        assertEquals("Only the button does that", 0, takenOver)
        airPods.measureHere(idOne)
        runCurrent()
        assertEquals(1, takenOver)
        page.cancel()
        runCurrent()
        assertEquals(0, measuring)
    }

    @Test
    fun onlyThePairOfTheHearingPageIsAsked() = runTest {
        val airPods = airPods()
        show(airPods)
        advanceTimeBy(10.seconds)
        assertEquals("Nobody looks", emptyList<String>(), one.calls + two.calls)
        val page = backgroundScope.launch { airPods.hearing(idTwo).collect {} }
        advanceTimeBy(10.seconds)
        assertEquals(emptyList<String>(), one.calls)
        assertEquals(List(3) { "hearing" }, two.calls)
        // A change doesn't take the way of the others
        airPods.change(idTwo, SettingChange.LoudSoundReduction(true))
        page.cancel()
        advanceTimeBy(10.seconds)
        assertEquals(setOf("hearing"), two.calls.toSet())
        // LibrePodsService restarted
        val again = FakeLink(idTwo)
        val other = backgroundScope.launch { airPods.hearing(idTwo).collect {} }
        runCurrent()
        links.value = listOf(one, again)
        advanceTimeBy(10.seconds)
        assertEquals(List(3) { "hearing" }, again.calls)
        other.cancel()
    }

    @Test
    fun allPairsAreListedWithTheirOwnState() = runTest {
        val airPods = airPods()
        show(airPods)
        two.connectionState.value = ConnectionState.AVAILABLE
        two.state.update { it.copy(controlStates = mapOf(ControlCommandIdentifier.LISTENING_MODE to byteArrayOf(3))) }
        runCurrent()
        val (first, second) = airPods.state.value.devices
        assertEquals(idOne, first.id)
        assertTrue(first.connected)
        assertEquals(ListeningMode.NoiseCancellation, first.listeningMode?.mode)
        assertTrue(second.nearby)
        assertEquals(emptyList<String>(), one.calls + two.calls)
    }

    @Test
    fun aChangeReachesOnlyItsOwnPair() = runTest {
        val airPods = airPods()
        show(airPods)
        val before = airPods.state.value.device(idOne)
        with(airPods) {
            rename(idTwo, "New")
            setListeningMode(idTwo, ListeningMode.Transparency)
            setAdaptiveLevel(idTwo, 0.3f)
            setOffModeAllowed(idTwo, true)
            setConversationAwareness(idTwo, true)
            change(idTwo, SettingChange.Speed(PressSpeed.Slowest))
            change(idTwo, SettingChange.ToneVolume(40f))
            change(idTwo, SettingChange.HoldModes(setOf(ListeningMode.Adaptive, ListeningMode.Transparency)))
            change(idTwo, SettingChange.HeadGestures(false))
            disconnect(idTwo)
        }
        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(emptyList<String>(), one.calls)
        assertEquals(before, airPods.state.value.device(idOne))
        assertEquals(
            setOf(
                "rename New", "LISTENING_MODE 3", "AUTO_ANC_STRENGTH 30", "ALLOW_OFF_OPTION 1", "CONVERSATION_DETECT_CONFIG 1",
                "DOUBLE_CLICK_INTERVAL 2", "CHIME_VOLUME 40, 80", "LISTENING_MODE_CONFIGS 12", "settings", "disconnect",
            ),
            two.calls.toSet(),
        )
    }

    @Test
    fun draggingOnePairDoesNotCancelTheOther() = runTest {
        val airPods = airPods()
        show(airPods)
        airPods.setAdaptiveLevel(idOne, 0.2f)
        airPods.setAdaptiveLevel(idTwo, 0.6f)
        airPods.setAdaptiveLevel(idTwo, 0.8f)
        advanceTimeBy(1.seconds)
        assertEquals(listOf("AUTO_ANC_STRENGTH 20"), one.calls)
        assertEquals(listOf("AUTO_ANC_STRENGTH 80"), two.calls)
    }

    @Test
    fun aPairThatIsGoneIsIgnored() = runTest {
        val airPods = airPods()
        show(airPods)
        links.value = listOf(one)
        runCurrent()
        airPods.setListeningMode(idTwo, ListeningMode.Transparency)
        airPods.setEqualizerBand(idTwo, EqualizerBand.Low, 1f)
        airPods.connect(idTwo)
        advanceTimeBy(1.seconds)
        assertEquals(emptyList<String>(), one.calls + two.calls)
        assertEquals(listOf(idOne), airPods.state.value.devices.map { it.id })
    }

    @Test
    fun aDropSwitchesAfterFiveSeconds() = runTest {
        val airPods = airPods()
        show(airPods)
        assertEquals(idOne, airPods.state.value.activeDevice?.id)
        one.connectionState.value = ConnectionState.DISCONNECTED
        advanceTimeBy(4.seconds)
        runCurrent()
        assertEquals(idOne, airPods.state.value.activeDevice?.id)
        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(idTwo, airPods.state.value.activeDevice?.id)
        assertEquals(listOf(idTwo), saved)
    }

    @Test
    fun pickingSwitchesAtOnceAndIsRemembered() = runTest {
        val airPods = airPods()
        show(airPods)
        airPods.select(idTwo)
        runCurrent()
        assertEquals(idTwo, airPods.state.value.activeDevice?.id)
        assertEquals(listOf(idTwo), saved)
    }

    @Test
    fun connectingShowsWhichPair() = runTest {
        two.connectionState.value = ConnectionState.AVAILABLE
        val airPods = airPods()
        show(airPods)
        airPods.connect(idTwo)
        runCurrent()
        assertEquals(listOf("connect"), two.calls)
        assertEquals(idTwo, airPods.state.value.connectingDeviceId)
        assertEquals(idTwo, airPods.state.value.activeDevice?.id)
        assertEquals(emptyList<String>(), one.calls)
    }

    @Test
    fun theFirstLookLeavesTheListeningModeToAnAnswer() = runTest {
        val airPods = airPods()
        show(airPods)
        airPods.setListeningMode(idOne, ListeningMode.Transparency)
        runCurrent()
        assertEquals(ListeningMode.Transparency, airPods.state.value.device(idOne)?.listeningMode?.mode)
        // They never answer
        advanceTimeBy(5.seconds)
        runCurrent()
        assertEquals(ListeningMode.NoiseCancellation, airPods.state.value.device(idOne)?.listeningMode?.mode)
    }

    @Test
    fun nothingIsReadWhileNoPageIsVisible() = runTest {
        val airPods = airPods()
        val page = show(airPods)
        page.cancel()
        advanceTimeBy(3.seconds)
        assertEquals(0, one.state.subscriptionCount.value)
        one.state.update { it.copy(battery = setOf<Battery>()) }
        // The last state is still there for the next page
        assertNotNull(airPods.state.value.device(idOne))
        show(airPods)
        assertEquals(1, one.state.subscriptionCount.value)
    }

    @Test
    fun forgettingOnlyOpensBluetoothSettings() = runTest {
        val airPods = airPods()
        show(airPods)
        airPods.forget(idOne)
        advanceTimeBy(1.seconds)
        assertEquals(1, openedSettings)
        assertEquals(emptyList<String>(), one.calls + two.calls)
        assertEquals(2, airPods.state.value.devices.size)
    }
}
