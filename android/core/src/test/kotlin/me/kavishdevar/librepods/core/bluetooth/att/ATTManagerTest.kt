package me.kavishdevar.librepods.core.bluetooth.att

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

/** AirPods that answer with what [answer] returns for a request. */
private class FakeSocket(
    private val connecting: () -> Unit = {},
    private val answer: FakeSocket.(ByteArray) -> Unit = {},
) : ATTSocket {
    private val incoming = LinkedBlockingQueue<ByteArray>()
    private val closing = CountDownLatch(1)
    val sent = mutableListOf<ByteArray>()
    val isClosed get() = closing.count == 0L

    fun send(vararg values: Int) = incoming.put(bytes(*values))
    fun waitUntilClosed() = closing.await()

    override fun connect() = connecting()

    override fun read(): ByteArray? {
        while (!isClosed) incoming.poll(5, TimeUnit.MILLISECONDS)?.let { return it }
        return null
    }

    override fun write(message: ByteArray) {
        if (isClosed) throw IOException("closed")
        sent += message
        answer(message)
    }

    override fun close() = closing.countDown()
}

class ATTManagerTest {
    private fun manager(socket: ATTSocket, isConnected: () -> Boolean = { true }) = manager(isConnected) { socket }

    private fun manager(isConnected: () -> Boolean = { true }, createSocket: () -> ATTSocket) = ATTManager(
        tag = "test",
        isConnected = isConnected,
        createSocket = createSocket,
        connectTimeout = 200.milliseconds,
        answerTimeout = 200.milliseconds,
    )

    private inline fun <reified T : ATTException> fails(manager: ATTManager, crossinline request: suspend ATTManager.() -> Unit): T =
        assertThrows(T::class.java) { runBlocking { manager.request() } }

    @Test
    fun readsAValueAndClosesTheChannel() = runBlocking {
        val socket = FakeSocket { send(0x0B, 0x01) }
        assertArrayEquals(bytes(1), manager(socket).read(ATTHandle.LOUD_SOUND_REDUCTION))
        assertArrayEquals(bytes(0x0A, 0x1B, 0x00), socket.sent.single())
        assertTrue(socket.isClosed)
    }

    @Test
    fun writesAValueAndClosesTheChannel() = runBlocking {
        val socket = FakeSocket { send(0x13) }
        manager(socket).write(ATTHandle.TRANSPARENCY, bytes(1, 2, 3))
        assertArrayEquals(bytes(0x12, 0x18, 0x00, 1, 2, 3), socket.sent.single())
        assertTrue(socket.isClosed)
    }

    @Test
    fun anErrorIsNeitherAValueNorASuccess() {
        val refusing = { FakeSocket { send(0x01, it[0].toInt(), it[1].toInt(), 0x00, 0x0E) } }
        val reading = refusing()
        assertEquals(0x0E, fails<ATTException.Refused>(manager(reading)) { read(ATTHandle.TRANSPARENCY) }.code)
        assertTrue(reading.isClosed)
        fails<ATTException.Refused>(manager(refusing())) { write(ATTHandle.LOUD_SOUND_REDUCTION, bytes(0)) }
    }

    @Test
    fun skipsWhatIsNotTheAnswer() = runBlocking {
        val socket = FakeSocket {
            send(0x1B, 0x18, 0x00, 0x05) // A notification
            send(0x02, 0x00, 0x02) // A request of the AirPods
            send(0x01, 0x12, 0x18, 0x00, 0x03) // An error for a write
            send(0x0B, 0x07)
        }
        assertArrayEquals(bytes(7), manager(socket).read(ATTHandle.TRANSPARENCY))
    }

    @Test
    fun givesUpWithoutAnAnswer() {
        val socket = FakeSocket()
        fails<ATTException.TimedOut>(manager(socket)) { read(ATTHandle.TRANSPARENCY) }
        assertTrue(socket.isClosed)
    }

    @Test
    fun givesUpWhenConnectingHangs() {
        lateinit var socket: FakeSocket
        socket = FakeSocket(connecting = { socket.waitUntilClosed(); throw IOException("closed") })
        fails<ATTException.TimedOut>(manager(socket)) { read(ATTHandle.TRANSPARENCY) }
        assertTrue(socket.isClosed)
    }

    @Test
    fun saysWhenTheAirPodsDontOpenTheChannel() {
        val socket = FakeSocket(connecting = { throw IOException("refused") })
        fails<ATTException.NotOpen>(manager(socket)) { read(ATTHandle.TRANSPARENCY) }
        assertTrue(socket.isClosed)
        fails<ATTException.NotOpen>(manager { throw IllegalStateException("no such constructor") }) { read(ATTHandle.TRANSPARENCY) }
    }

    @Test
    fun noticesThatTheChannelClosedDuringARequest() {
        fails<ATTException.Closed>(manager(FakeSocket { close() })) { write(ATTHandle.TRANSPARENCY, bytes(1)) }
    }

    @Test
    fun disconnectingEndsARunningRequest() {
        lateinit var manager: ATTManager
        manager = manager(FakeSocket { manager.disconnect() })
        fails<ATTException.Closed>(manager) { read(ATTHandle.TRANSPARENCY) }
    }

    @Test
    fun neverOpensTheChannelToAirPodsThatArentConnected() {
        val opened = AtomicInteger()
        val manager = manager(isConnected = { false }) { opened.incrementAndGet(); FakeSocket() }
        fails<ATTException.NotOpen>(manager) { read(ATTHandle.LOUD_SOUND_REDUCTION) }
        assertEquals(0, opened.get())
    }

    @Test
    fun opensOneChannelAtATime() = runBlocking {
        val open = AtomicInteger()
        val most = AtomicInteger()
        val manager = manager {
            FakeSocket { send(0x0B, 0x01) }
        }
        List(8) {
            async {
                manager.session {
                    most.accumulateAndGet(open.incrementAndGet(), ::maxOf)
                    read(ATTHandle.LOUD_SOUND_REDUCTION)
                    delay(5)
                    open.decrementAndGet()
                }
            }
        }.awaitAll()
        assertEquals(1, most.get())
    }

    @Test
    fun oneSessionReadsAndWrites() = runBlocking {
        var value = 1
        val socket = FakeSocket {
            if (it[0].toInt() == 0x0A) send(0x0B, value) else { value = it[3].toInt(); send(0x13) }
        }
        manager(socket).session {
            assertArrayEquals(bytes(1), read(ATTHandle.LOUD_SOUND_REDUCTION))
            write(ATTHandle.LOUD_SOUND_REDUCTION, bytes(0))
            assertArrayEquals(bytes(0), read(ATTHandle.LOUD_SOUND_REDUCTION))
        }
        assertEquals(3, socket.sent.size)
    }

    @Test
    fun neverTouchesTheHearingAid() {
        val socket = FakeSocket { send(0x0B, 0x00) }
        assertThrows(IllegalStateException::class.java) { runBlocking { manager(socket).read(ATTHandle.HEARING_AID) } }
        assertThrows(IllegalStateException::class.java) { runBlocking { manager(socket).write(ATTHandle.HEARING_AID, bytes(0)) } }
        assertTrue(socket.sent.isEmpty())
    }
}
