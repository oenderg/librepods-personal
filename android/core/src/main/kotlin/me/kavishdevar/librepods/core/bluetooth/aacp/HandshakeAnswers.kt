package me.kavishdevar.librepods.core.bluetooth.aacp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** How long the AirPods get to answer a handshake before it is sent again, and then before going on without. */
internal val HANDSHAKE_ANSWER_TIMEOUT = 1.seconds

/** The AirPods' answers to the handshake on one socket. */
internal class HandshakeAnswers {
    private val count = MutableStateFlow(0)

    fun received() = count.update { it + 1 }

    /**
     * Sends the handshake and waits for an answer that comes in after that, sending it once more if none does.
     * Returns whether one came.
     */
    suspend fun sendAndAwait(send: () -> Unit): Boolean {
        val before = count.value
        repeat(2) {
            send()
            if (withTimeoutOrNull(HANDSHAKE_ANSWER_TIMEOUT) { count.first { it > before } } != null) return true
        }
        return false
    }
}
