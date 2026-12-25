package me.kavishdevar.librepods.core.bluetooth.att

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration

/** The Bluetooth side of the channel. Every call returns at once, and [Events] says how it ended. */
interface ATTClient : Closeable {
    interface Events {
        fun onOpened()

        /** The channel closed, or never opened. */
        fun onClosed(status: Int)
        fun onRead(handle: Int, value: ByteArray, status: Int)
        fun onWritten(handle: Int, status: Int)
    }

    fun open(events: Events)

    /** False if the request couldn't be sent. */
    fun read(handle: Int): Boolean
    fun write(handle: Int, value: ByteArray): Boolean
}

sealed class ATTException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    /** The AirPods aren't connected, or didn't open the channel. */
    class NotOpen(message: String, cause: Throwable? = null) : ATTException(message, cause)
    class TimedOut(what: String) : ATTException("no answer in time: $what")
    class Closed : ATTException("the channel closed before the answer")

    /** An error of the AirPods, or above 0x7F mostly one of Android. */
    class Refused(val code: Int) : ATTException("refused with error 0x%02X".format(code))
}

/** One open channel. Requests go one after another, as ATT wants it; the caller makes sure of that. */
class ATTChannel(private val client: ATTClient) : Closeable {
    private val received = Channel<Event>(Channel.UNLIMITED)
    private val closed = AtomicBoolean(false)

    private sealed interface Event {
        data object Opened : Event
        class Closed(val status: Int?) : Event
        class Read(val handle: Int, val value: ByteArray, val status: Int) : Event
        class Written(val handle: Int, val status: Int) : Event
    }

    private val events = object : ATTClient.Events {
        override fun onOpened() = received(Event.Opened)
        override fun onClosed(status: Int) = received(Event.Closed(status))
        override fun onRead(handle: Int, value: ByteArray, status: Int) = received(Event.Read(handle, value, status))
        override fun onWritten(handle: Int, status: Int) = received(Event.Written(handle, status))

        private fun received(event: Event) {
            received.trySend(event)
        }
    }

    suspend fun open(timeout: Duration) {
        try {
            client.open(events)
        } catch (e: Exception) {
            close()
            throw ATTException.NotOpen("couldn't open the channel", e)
        }
        waitFor("open", timeout, onClosed = { ATTException.NotOpen("the AirPods didn't open the channel, status $it") }) { event ->
            Unit.takeIf { event is Event.Opened }
        }
    }

    suspend fun read(handle: Int, timeout: Duration): ByteArray {
        send { client.read(handle) }
        return waitFor("read 0x%02X".format(handle), timeout) { event ->
            if (event is Event.Read && event.handle == handle) event.value.also { checkStatus(event.status) } else null
        }
    }

    suspend fun write(handle: Int, value: ByteArray, timeout: Duration) {
        send { client.write(handle, value) }
        waitFor("write 0x%02X".format(handle), timeout) { event ->
            if (event is Event.Written && event.handle == handle) checkStatus(event.status) else null
        }
    }

    private fun send(request: () -> Boolean) {
        if (closed.get() || !request()) {
            close()
            throw ATTException.Closed()
        }
    }

    private fun checkStatus(status: Int) {
        if (status != 0) throw ATTException.Refused(status)
    }

    private suspend fun <T : Any> waitFor(
        what: String,
        timeout: Duration,
        onClosed: (status: Int?) -> ATTException = { ATTException.Closed() },
        find: (Event) -> T?,
    ): T {
        val found = withTimeoutOrNull(timeout) {
            var result: T? = null
            while (result == null) {
                val event = received.receive()
                if (event is Event.Closed) {
                    close()
                    throw onClosed(event.status)
                }
                result = find(event)
            }
            result
        }
        if (found == null) {
            // The answer could still come, and would be taken for that of the next request
            close()
            throw ATTException.TimedOut(what)
        }
        return found
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { client.close() }
        received.trySend(Event.Closed(null))
    }
}
