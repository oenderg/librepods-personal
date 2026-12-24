package me.kavishdevar.librepods.core.bluetooth.att

import java.io.Closeable
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.time.Duration

/** The Bluetooth side of the channel. [connect] and [read] block until [close] is called. */
interface ATTSocket : Closeable {
    fun connect()

    /** One message, or null once the channel is closed. */
    fun read(): ByteArray?
    fun write(message: ByteArray)
}

sealed class ATTException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    /** The AirPods aren't connected, or didn't open the channel. */
    class NotOpen(message: String, cause: Throwable? = null) : ATTException(message, cause)
    class TimedOut(what: String) : ATTException("no answer in time: $what")
    class Closed : ATTException("the channel closed before the answer")

    /** The AirPods refused the request, `01 <request> <handle> <code>`. */
    class Refused(val code: Int) : ATTException("the AirPods refused it with error 0x%02X".format(code))
}

/**
 * One open channel. Requests go one after another, as ATT wants it; the caller makes sure of that.
 *
 * Android's connect and read calls block and can't be interrupted, only closing the socket ends them. So both run on a
 * thread of their own, and the caller waits for at most the time it allows.
 */
class ATTChannel private constructor(private val socket: ATTSocket) : Closeable {
    private val received = LinkedBlockingQueue<Message>()
    private val closed = AtomicBoolean(false)

    private sealed interface Message {
        class Answer(val bytes: ByteArray) : Message
        data object End : Message
    }

    val isOpen: Boolean get() = !closed.get()

    fun read(handle: Int, timeout: Duration): ByteArray {
        val answer = request(byteArrayOf(READ_REQUEST, handle.toByte(), (handle shr 8).toByte()), READ_RESPONSE, timeout)
        return answer.copyOfRange(1, answer.size)
    }

    fun write(handle: Int, value: ByteArray, timeout: Duration) {
        request(byteArrayOf(WRITE_REQUEST, handle.toByte(), (handle shr 8).toByte()) + value, WRITE_RESPONSE, timeout)
    }

    private fun request(message: ByteArray, response: Byte, timeout: Duration): ByteArray {
        if (!isOpen) throw ATTException.Closed()
        try {
            socket.write(message)
        } catch (_: IOException) {
            close()
            throw ATTException.Closed()
        }
        val deadline = System.nanoTime() + timeout.inWholeNanoseconds
        while (true) {
            val next = received.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
            if (next == null) {
                // Its answer could still come and would be taken for that of the next request
                close()
                throw ATTException.TimedOut("request 0x%02X".format(message[0]))
            }
            val answer = when (next) {
                is Message.Answer -> next.bytes
                Message.End -> throw ATTException.Closed()
            }
            if (answer.size >= 5 && answer[0] == ERROR_RESPONSE && answer[1] == message[0]) {
                throw ATTException.Refused(answer[4].toInt() and 0xFF)
            }
            // Anything else is a notification or a request from the AirPods
            if (answer.isNotEmpty() && answer[0] == response) return answer
        }
    }

    private fun readUntilClosed() {
        try {
            while (isOpen) {
                val message = socket.read() ?: break
                received.put(Message.Answer(message))
            }
        } catch (_: IOException) {
            // Closed, by either side
        } finally {
            close()
            received.put(Message.End)
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) runCatching { socket.close() }
    }

    companion object {
        /** The Bluetooth channel number (PSM) of ATT. */
        const val PSM = 31

        private const val ERROR_RESPONSE: Byte = 0x01
        private const val READ_REQUEST: Byte = 0x0A
        private const val READ_RESPONSE: Byte = 0x0B
        private const val WRITE_REQUEST: Byte = 0x12
        private const val WRITE_RESPONSE: Byte = 0x13

        /** Waits for the connection for at most [timeout]. */
        fun open(socket: ATTSocket, timeout: Duration): ATTChannel {
            val channel = ATTChannel(socket)
            val connected = LinkedBlockingQueue<Result<Unit>>()
            thread(name = "ATT", isDaemon = true) {
                val result = runCatching { socket.connect() }
                connected.put(result)
                if (result.isSuccess) channel.readUntilClosed()
            }
            val result = connected.poll(timeout.inWholeNanoseconds, TimeUnit.NANOSECONDS)
            if (result == null) {
                channel.close()
                throw ATTException.TimedOut("connect")
            }
            result.onFailure {
                channel.close()
                throw ATTException.NotOpen("the AirPods didn't open the channel", it)
            }
            return channel
        }
    }
}
