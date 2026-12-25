package me.kavishdevar.librepods.presentation.airpods

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.att.ATTException
import me.kavishdevar.librepods.core.bluetooth.att.types.TransparencyBlock
import me.kavishdevar.librepods.core.devices.AppleMetadata
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.ui.SettingChange
import me.kavishdevar.librepods.ui.TransparencyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class HearingSettingsTest {
    /** AirPods that keep the two values and take 100 ms to open the channel, and 10 ms for each request. */
    private class FakeAirPods : AirPodsLink, HearingChannel {
        override val macAddress = MacAddress("00:00:00:00:00:01")
        override val state = MutableStateFlow(AppleState())
        override val settings = MutableStateFlow(AppleSettings())
        override val metadata = MutableStateFlow(AppleMetadata())
        override val connectionState = MutableStateFlow(ConnectionState.CONNECTED)
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun rename(name: String) = Unit
        override fun send(change: ControlChange) = error("Not on this channel")
        override fun sendEqualizer(low: Int, mid: Int, high: Int) = Unit
        override fun turnOnEqualizer(on: Boolean) = Unit
        override fun updateSettings(change: (AppleSettings) -> AppleSettings) = Unit

        var reduction = true
        var block = TransparencyBlock.parse(ByteArray(104))!!.withOwnVoice(0.5f)
        var opened = 0
        var reads = 0
        val written = mutableListOf<Any>()

        /** Thrown by what comes next, once for each entry. */
        val openingFails = ArrayDeque<ATTException>()
        val writingFails = ArrayDeque<ATTException>()
        var refusesTransparency = false
        private val oneAtATime = Mutex()

        override suspend fun openHearing(block: suspend HearingChannel.() -> Unit) = oneAtATime.withLock {
            opened++
            delay(100.milliseconds)
            openingFails.removeFirstOrNull()?.let { throw it }
            block()
        }

        override suspend fun readLoudSoundReduction(): Boolean {
            reads++
            delay(10.milliseconds)
            return reduction
        }

        override suspend fun readTransparency(): TransparencyBlock {
            delay(10.milliseconds)
            if (refusesTransparency) throw ATTException.Refused(1)
            return block
        }

        override suspend fun writeLoudSoundReduction(on: Boolean) {
            delay(10.milliseconds)
            writingFails.removeFirstOrNull()?.let { throw it }
            written += on
            reduction = on
        }

        override suspend fun writeTransparency(block: TransparencyBlock) {
            delay(10.milliseconds)
            writingFails.removeFirstOrNull()?.let { throw it }
            written += block
            this.block = block
        }
    }

    private val airPods = FakeAirPods()
    private var shown = HearingValues()

    private fun TestScope.hearing(scope: CoroutineScope = backgroundScope) = HearingSettings(airPods, scope).also { hearing ->
        backgroundScope.launch { hearing.values.collect { shown = it } }
        runCurrent()
    }

    private fun TestScope.open(hearing: HearingSettings): Job = backgroundScope.launch { hearing.watch().collect {} }.also { runCurrent() }

    private fun TestScope.wait(time: kotlin.time.Duration) {
        advanceTimeBy(time)
        runCurrent()
    }

    private fun tone(value: Float) = SettingChange.Transparency(TransparencyLevel.Tone, value)
    private val writtenTones get() = airPods.written.map { (it as TransparencyBlock).tone }

    @Test
    fun readsNothingUntilAPageOpens() = runTest {
        val hearing = hearing()
        airPods.connectionState.value = ConnectionState.DISCONNECTED
        wait(1.seconds)
        airPods.connectionState.value = ConnectionState.CONNECTED
        wait(10.seconds)
        assertEquals(0, airPods.opened)
        assertEquals(HearingValues(), shown)
        open(hearing)
        assertEquals("Unknown, not off", HearingValues(), shown)
        wait(200.milliseconds)
        assertEquals(HearingValues(true, airPods.block), shown)
        wait(60.seconds)
        assertEquals("Only once", 1, airPods.reads)
    }

    @Test
    fun theNextPageHasTheValuesRightAwayAndReadsAgain() = runTest {
        val hearing = hearing()
        val first = open(hearing)
        wait(1.seconds)
        first.cancel()
        wait(1.seconds)
        assertEquals(true, shown.loudSoundReduction)
        airPods.reduction = false
        open(hearing)
        assertEquals(true, shown.loudSoundReduction)
        wait(1.seconds)
        assertEquals(false, shown.loudSoundReduction)
        wait(10.seconds)
        assertEquals(false, shown.loudSoundReduction)
        assertEquals(2, airPods.reads)
    }

    @Test
    fun forgetsThemAfterThePageCloses() = runTest {
        val hearing = hearing()
        val page = open(hearing)
        wait(1.seconds)
        page.cancel()
        wait(3.seconds)
        assertEquals(HearingValues(), shown)
    }

    @Test
    fun aDisconnectMakesThemUnknownAndAReconnectReadsAgain() = runTest {
        open(hearing())
        wait(1.seconds)
        airPods.connectionState.value = ConnectionState.DISCONNECTED
        runCurrent()
        assertEquals(HearingValues(), shown)
        airPods.connectionState.value = ConnectionState.CONNECTED
        wait(1.seconds)
        assertEquals(true, shown.loudSoundReduction)
        assertEquals(2, airPods.reads)
    }

    @Test
    fun triesThreeTimesAndThenWaitsForThePageToOpenAgain() = runTest {
        repeat(3) { airPods.openingFails += ATTException.TimedOut("test") }
        val hearing = hearing()
        val page = open(hearing)
        wait(60.seconds)
        assertEquals(3, airPods.opened)
        assertEquals(HearingValues(), shown)
        page.cancel()
        open(hearing)
        wait(1.seconds)
        assertEquals(true, shown.loudSoundReduction)
    }

    @Test
    fun oneRefusedValueLeavesTheOther() = runTest {
        airPods.refusesTransparency = true
        open(hearing())
        wait(1.seconds)
        assertEquals(HearingValues(true, null), shown)
        assertEquals(1, airPods.opened)
    }

    @Test
    fun aChangeShowsAtOnceAndIsWritten() = runTest {
        val hearing = hearing()
        open(hearing)
        wait(1.seconds)
        hearing.change(SettingChange.LoudSoundReduction(false))
        runCurrent()
        assertEquals(false, shown.loudSoundReduction)
        assertEquals(true, airPods.reduction)
        wait(1.seconds)
        assertEquals(listOf(false), airPods.written)
        assertEquals(false, shown.loudSoundReduction)
    }

    @Test
    fun aDragSendsAFewStepsAndEndsOnTheLast() = runTest {
        val hearing = hearing()
        open(hearing)
        wait(1.seconds)
        airPods.opened = 0
        for (step in 1..100) {
            hearing.change(tone(step / 100f))
            wait(16.milliseconds)
        }
        wait(1.seconds)
        assertEquals(1f, airPods.block.tone)
        assertEquals(1f, shown.transparency?.tone)
        assertTrue("${airPods.written.size} writes in 1.6 s", airPods.written.size in 3..8)
        assertEquals(writtenTones.sorted(), writtenTones)
        assertEquals("In one go", 1, airPods.opened)
    }

    @Test
    fun aChangeWhileTheChannelClosesIsntLost() = runTest {
        val hearing = hearing()
        open(hearing)
        wait(1.seconds)
        // Every point in time around the end of the first write
        for (gap in 0..500 step 5) {
            hearing.change(tone(0.5f))
            wait(gap.milliseconds)
            hearing.change(tone(-0.5f))
            wait(2.seconds)
            assertEquals("after $gap ms", -0.5f, airPods.block.tone)
        }
    }

    @Test
    fun keepsWhatAnotherDeviceChangedMeanwhile() = runTest {
        val hearing = hearing()
        open(hearing)
        wait(1.seconds)
        airPods.block = airPods.block.withAmbientNoiseReduction(0.75f).withOn(true)
        hearing.change(tone(0.5f))
        hearing.change(SettingChange.ConversationBoost(true))
        wait(1.seconds)
        val expected = airPods.block
        assertEquals(0.75f, expected.ambientNoiseReduction)
        assertTrue(expected.isOn && expected.conversationBoost)
        assertEquals(0.5f, expected.tone)
        assertEquals(expected, shown.transparency)
        assertEquals("Both at once", 1, airPods.written.size)
    }

    @Test
    fun aFailedWriteGoesBackToWhatTheAirPodsHave() = runTest {
        val hearing = hearing()
        open(hearing)
        wait(1.seconds)
        airPods.writingFails += ATTException.Refused(3)
        hearing.change(tone(0.5f))
        runCurrent()
        assertEquals(0.5f, shown.transparency?.tone)
        wait(1.seconds)
        assertEquals(0f, shown.transparency?.tone)
        assertEquals(emptyList<Any>(), airPods.written)
        // The next one works again
        hearing.change(tone(1f))
        wait(1.seconds)
        assertEquals(1f, airPods.block.tone)
    }

    @Test
    fun aFailedWriteWithoutAnAnswerAfterwardsIsUnknown() = runTest {
        val hearing = hearing()
        open(hearing)
        wait(1.seconds)
        repeat(4) { airPods.openingFails += ATTException.Closed() }
        hearing.change(SettingChange.LoudSoundReduction(false))
        wait(10.seconds)
        assertNull(shown.loudSoundReduction)
        assertNull(shown.transparency)
    }

    @Test
    fun aChangeSurvivesClosingThePage() = runTest {
        val hearing = hearing()
        val page = open(hearing)
        wait(1.seconds)
        hearing.change(tone(0.5f))
        page.cancel()
        wait(5.seconds)
        assertEquals(0.5f, airPods.block.tone)
        assertEquals("Forgotten again", HearingValues(), shown)
    }

    @Test
    fun aWriteThatOutlivesThePageLeavesNothingBehind() = runTest {
        val hearing = hearing()
        val page = open(hearing)
        wait(1.seconds)
        page.cancel()
        wait(1_990.milliseconds)
        hearing.change(tone(0.5f))
        wait(5.seconds)
        assertEquals(0.5f, airPods.block.tone)
        assertEquals(HearingValues(), shown)
    }

    @Test
    fun nothingIsWrittenForTheSameValue() = runTest {
        val hearing = hearing()
        open(hearing)
        wait(1.seconds)
        hearing.change(tone(0f))
        wait(1.seconds)
        assertEquals(emptyList<Any>(), airPods.written)
    }

    @Test
    fun everyLevelReachesItsValue() = runTest {
        val hearing = hearing()
        open(hearing)
        wait(1.seconds)
        TransparencyLevel.entries.forEach { hearing.change(SettingChange.Transparency(it, 0.25f)) }
        hearing.change(SettingChange.CustomizeTransparency(true))
        wait(1.seconds)
        val custom = shown.transparency!!.toCustomTransparency()
        assertEquals(TransparencyLevel.entries.associateWith { 0.25f }, custom.levels)
        assertTrue(custom.on)
        assertEquals(airPods.block, shown.transparency)
        val shorter = TransparencyBlock.parse(ByteArray(100))!!.toCustomTransparency()
        assertEquals(TransparencyLevel.entries - TransparencyLevel.OwnVoice, shorter.levels.keys.toList())
    }
}
