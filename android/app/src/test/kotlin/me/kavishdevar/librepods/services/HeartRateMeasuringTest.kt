package me.kavishdevar.librepods.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.kavishdevar.librepods.core.data.apple.BuddyState
import me.kavishdevar.librepods.core.data.heartrate.HeartRateSample
import me.kavishdevar.librepods.core.devices.AppleState
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Instant

class HeartRateMeasuringTest {
    @Test
    fun theValueThatEndsARoundComesBeforeTheStop() = runTest {
        val state = MutableStateFlow(AppleState())
        val events = mutableListOf<String>()
        backgroundScope.launch {
            state.collectHeartRate(
                onValue = { sample ->
                    events += "value ${sample.timestamp.epochSeconds}"
                    // What the coordinator does with the last value of a round
                    if (sample.timestamp.epochSeconds == 5L) {
                        state.update { it.copy(hrmState = BuddyState.INACTIVE, currentHeartRate = null) }
                    }
                },
                onStopped = { events += "stopped" },
            )
        }
        runCurrent()
        repeat(2) {
            state.update { it.copy(hrmState = BuddyState.WAITING) }
            runCurrent()
            for (second in 1L..5L) {
                val sample = HeartRateSample(bpm = 70, timestamp = Instant.fromEpochSeconds(second))
                state.update { it.copy(hrmState = BuddyState.ACTIVE, currentHeartRate = sample) }
                runCurrent()
                // Something else changed
                state.update { it.copy(caseLidOpen = !it.caseLidOpen) }
                runCurrent()
            }
        }
        val round = (1..5).map { "value $it" } + "stopped"
        assertEquals(round + round, events)
    }
}
