package me.kavishdevar.librepods.presentation.navigation

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.kavishdevar.librepods.core.devices.ConnectionState
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

class ConnectionLostTest {
    private val wait = 300.milliseconds

    /** How often the connection counted as lost after going through [states], each held for a moment. */
    private fun lostAfter(vararg states: ConnectionState): Int = runBlocking {
        val connection = MutableStateFlow(states.first())
        var lost = 0
        val job = launch(start = CoroutineStart.UNDISPATCHED) { connection.collectConnectionLost(wait) { lost++ } }
        for (state in states.drop(1)) {
            delay(20.milliseconds)
            connection.value = state
        }
        delay(wait * 2)
        job.cancel()
        lost
    }

    @Test
    fun aShortDropDoesNotCount() {
        assertEquals(
            0,
            lostAfter(ConnectionState.CONNECTED, ConnectionState.DISCONNECTED, ConnectionState.CONNECTING, ConnectionState.CONNECTED),
        )
    }

    @Test
    fun stayingAwayCountsOnce() {
        assertEquals(1, lostAfter(ConnectionState.CONNECTED, ConnectionState.DISCONNECTED))
        assertEquals(1, lostAfter(ConnectionState.CONNECTED, ConnectionState.DISCONNECTING, ConnectionState.DISCONNECTED))
        assertEquals(1, lostAfter(ConnectionState.CONNECTED, ConnectionState.DISCONNECTED, ConnectionState.CONNECTING, ConnectionState.DISCONNECTED))
    }

    @Test
    fun aDeviceThatWasNeverConnectedIsNotLost() {
        assertEquals(0, lostAfter(ConnectionState.DISCONNECTED, ConnectionState.CONNECTING, ConnectionState.DISCONNECTED))
    }
}
