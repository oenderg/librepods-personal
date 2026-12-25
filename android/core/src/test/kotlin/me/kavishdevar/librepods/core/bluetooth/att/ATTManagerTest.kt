package me.kavishdevar.librepods.core.bluetooth.att

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val TRANSPARENCY = 0x18
private const val LOUD_SOUND_REDUCTION = 0x1B

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

private sealed interface Request {
    val handle: Int

    data class Read(override val handle: Int) : Request
    data class Write(override val handle: Int, val value: List<Byte>) : Request
}

/** AirPods that open the channel with [opening] and answer with what [answer] does for a request. */
private class FakeClient(
    private val opening: ATTClient.Events.() -> Unit = { onOpened() },
    private val answer: ATTClient.Events.(Request) -> Unit = {},
) : ATTClient {
    private lateinit var events: ATTClient.Events
    val requests = mutableListOf<Request>()
    var timesClosed = 0
        private set
    var acceptsRequests = true

    override fun open(events: ATTClient.Events) {
        this.events = events
        events.opening()
    }

    override fun read(handle: Int) = request(Request.Read(handle))
    override fun write(handle: Int, value: ByteArray) = request(Request.Write(handle, value.toList()))

    private fun request(request: Request): Boolean {
        if (!acceptsRequests) return false
        requests += request
        events.answer(request)
        return true
    }

    override fun close() {
        timesClosed++
    }
}

class ATTManagerTest {
    private fun manager(client: ATTClient, isConnected: () -> Boolean = { true }) = manager(isConnected) { client }

    private fun manager(isConnected: () -> Boolean = { true }, createClient: () -> ATTClient) = ATTManager(
        tag = "test",
        isConnected = isConnected,
        createClient = createClient,
        connectTimeout = 200.milliseconds,
        answerTimeout = 200.milliseconds,
    )

    private inline fun <reified T : ATTException> fails(manager: ATTManager, crossinline request: suspend ATTManager.() -> Unit): T =
        assertThrows(T::class.java) { runBlocking { manager.request() } }

    @Test
    fun readsAValueAndClosesTheChannel() = runBlocking {
        val client = FakeClient { onRead(it.handle, bytes(1), 0) }
        assertArrayEquals(bytes(1), manager(client).read(ATTHandle.LOUD_SOUND_REDUCTION))
        assertEquals(Request.Read(LOUD_SOUND_REDUCTION), client.requests.single())
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun writesAValueAndClosesTheChannel() = runBlocking {
        val client = FakeClient { onWritten(it.handle, 0) }
        manager(client).write(ATTHandle.TRANSPARENCY, bytes(1, 2, 3))
        assertEquals(Request.Write(TRANSPARENCY, listOf(1, 2, 3)), client.requests.single())
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun anErrorIsNeitherAValueNorASuccess() {
        val reading = FakeClient { onRead(it.handle, bytes(), 0x0E) }
        assertEquals(0x0E, fails<ATTException.Refused>(manager(reading)) { read(ATTHandle.TRANSPARENCY) }.code)
        assertEquals(1, reading.timesClosed)
        val writing = FakeClient { onWritten(it.handle, 0x0E) }
        fails<ATTException.Refused>(manager(writing)) { write(ATTHandle.LOUD_SOUND_REDUCTION, bytes(0)) }
        assertEquals(1, writing.timesClosed)
    }

    @Test
    fun skipsWhatIsNotTheAnswer() = runBlocking {
        val client = FakeClient {
            onOpened()
            onRead(LOUD_SOUND_REDUCTION, bytes(1), 0)
            onWritten(TRANSPARENCY, 0x0E)
            onRead(TRANSPARENCY, bytes(7), 0)
        }
        assertArrayEquals(bytes(7), manager(client).read(ATTHandle.TRANSPARENCY))
    }

    @Test
    fun givesUpWithoutAnAnswer() {
        val client = FakeClient()
        fails<ATTException.TimedOut>(manager(client)) { read(ATTHandle.TRANSPARENCY) }
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun aLateAnswerIsNotTakenForTheNextOne() {
        val client = FakeClient()
        fails<ATTException.Closed>(manager(client)) {
            session {
                assertThrows(ATTException.TimedOut::class.java) { runBlocking { read(ATTHandle.TRANSPARENCY) } }
                read(ATTHandle.TRANSPARENCY)
            }
        }
        assertEquals(1, client.requests.size)
    }

    @Test
    fun givesUpWhenOpeningHangs() {
        val client = FakeClient(opening = {})
        fails<ATTException.TimedOut>(manager(client)) { read(ATTHandle.TRANSPARENCY) }
        assertEquals(1, client.timesClosed)
        assertTrue(client.requests.isEmpty())
    }

    @Test
    fun saysWhenTheChannelDoesntOpen() {
        val refused = FakeClient(opening = { onClosed(133) })
        fails<ATTException.NotOpen>(manager(refused)) { read(ATTHandle.TRANSPARENCY) }
        assertEquals(1, refused.timesClosed)
        val broken = FakeClient(opening = { throw IOException("no GATT client") })
        fails<ATTException.NotOpen>(manager(broken)) { read(ATTHandle.TRANSPARENCY) }
        assertEquals(1, broken.timesClosed)
    }

    @Test
    fun noticesThatTheChannelClosedDuringARequest() {
        val client = FakeClient { onClosed(19) }
        fails<ATTException.Closed>(manager(client)) { write(ATTHandle.TRANSPARENCY, bytes(1)) }
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun noticesThatARequestCouldntBeSent() {
        val client = FakeClient().apply { acceptsRequests = false }
        fails<ATTException.Closed>(manager(client)) { read(ATTHandle.TRANSPARENCY) }
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun disconnectingEndsARunningRequest() {
        lateinit var manager: ATTManager
        val client = FakeClient { manager.disconnect() }
        manager = manager(client)
        fails<ATTException.Closed>(manager) { read(ATTHandle.TRANSPARENCY) }
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun disconnectingEndsTheOpening() {
        lateinit var manager: ATTManager
        val client = FakeClient(opening = { manager.disconnect() })
        manager = manager(client)
        fails<ATTException.NotOpen>(manager) { read(ATTHandle.TRANSPARENCY) }
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun closesTheChannelWhenTheCallerIsCancelled() = runBlocking {
        val client = FakeClient()
        val manager = ATTManager("test", { true }, { client }, connectTimeout = 10.seconds, answerTimeout = 10.seconds)
        assertNull(withTimeoutOrNull(100.milliseconds) { manager.read(ATTHandle.TRANSPARENCY) })
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun neverOpensTheChannelToAirPodsThatArentConnected() {
        val opened = AtomicInteger()
        val manager = manager(isConnected = { false }) { opened.incrementAndGet(); FakeClient() }
        fails<ATTException.NotOpen>(manager) { read(ATTHandle.LOUD_SOUND_REDUCTION) }
        assertEquals(0, opened.get())
    }

    @Test
    fun opensOneChannelAtATime() = runBlocking {
        val open = AtomicInteger()
        val most = AtomicInteger()
        val manager = manager { FakeClient { onRead(it.handle, bytes(1), 0) } }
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
        val client = FakeClient {
            when (it) {
                is Request.Read -> onRead(it.handle, bytes(value), 0)
                is Request.Write -> { value = it.value.single().toInt(); onWritten(it.handle, 0) }
            }
        }
        manager(client).session {
            assertArrayEquals(bytes(1), read(ATTHandle.LOUD_SOUND_REDUCTION))
            write(ATTHandle.LOUD_SOUND_REDUCTION, bytes(0))
            assertArrayEquals(bytes(0), read(ATTHandle.LOUD_SOUND_REDUCTION))
        }
        assertEquals(3, client.requests.size)
        assertEquals(1, client.timesClosed)
    }

    @Test
    fun neverTouchesTheHearingAid() {
        val client = FakeClient { onRead(it.handle, bytes(0), 0) }
        assertThrows(IllegalStateException::class.java) { runBlocking { manager(client).read(ATTHandle.HEARING_AID) } }
        assertThrows(IllegalStateException::class.java) { runBlocking { manager(client).write(ATTHandle.HEARING_AID, bytes(0)) } }
        assertTrue(client.requests.isEmpty())
    }
}
