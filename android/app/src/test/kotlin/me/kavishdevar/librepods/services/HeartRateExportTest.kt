package me.kavishdevar.librepods.services

import kotlinx.coroutines.test.runTest
import me.kavishdevar.librepods.core.data.heartrate.HeartRateSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Instant

class HeartRateExportTest {
    private var accepts = true
    private val calls = mutableListOf<List<HeartRateMinute>>()

    /** Like Health Connect: a higher version replaces the record. */
    private val stored = linkedMapOf<String, HeartRateMinute>()
    private val export = HeartRateExport { minutes ->
        calls += minutes
        if (accepts) minutes.forEach { if (it.version >= (stored[it.id]?.version ?: 0)) stored[it.id] = it }
        accepts
    }

    private suspend fun add(seconds: IntRange, forApps: Boolean = false) = seconds.forEach {
        export.add(HeartRateSample(bpm = 70, timestamp = Instant.fromEpochSeconds(it.toLong())), forApps)
    }

    private val seconds get() = stored.values.flatMap { minute -> minute.samples.map { it.timestamp.epochSeconds.toInt() } }

    @Test
    fun oneRecordAndOneCallPerMinute() = runTest {
        add(30..239)
        assertEquals(3, calls.size)
        assertTrue(calls.all { it.size == 1 })
        assertTrue(export.finish())
        assertEquals(listOf(30, 60, 60, 60), stored.values.map { it.samples.size })
        assertEquals((30..239).toList(), seconds)
        assertTrue(export.finish())
        assertEquals("Nothing left to write", 4, calls.size)
    }

    @Test
    fun appsGetTheValuesEveryTwelveSeconds() = runTest {
        add(0..59, forApps = true)
        assertEquals(listOf(12, 24, 36, 48), calls.map { it.single().samples.last().timestamp.epochSeconds.toInt() })
        export.finish()
        assertEquals("The same record grows", 1, stored.size)
        assertEquals((0..59).toList(), seconds)
    }

    @Test
    fun aMinuteThatIsWrittenAlreadyIsNotWrittenAgain() = runTest {
        add(0..12, forApps = true)
        export.finish()
        assertEquals(1, calls.size)
    }

    @Test
    fun aRefusedMinuteComesWithTheNext() = runTest {
        accepts = false
        add(0..125)
        assertEquals(listOf(1, 2), calls.map { it.size })
        assertFalse(export.finish())
        assertFalse(export.retry())
        assertTrue(stored.isEmpty())
        accepts = true
        assertTrue(export.retry())
        assertEquals((0..125).toList(), seconds)
        val before = calls.size
        assertTrue(export.retry())
        assertEquals(before, calls.size)
    }

    @Test
    fun aRefusedWriteForAppsWaitsToo() = runTest {
        accepts = false
        add(0..30, forApps = true)
        assertEquals("Not every second", 2, calls.size)
        accepts = true
        export.finish()
        assertEquals((0..30).toList(), seconds)
    }

    @Test
    fun whatWaitsHasALimit() = runTest {
        accepts = false
        repeat(HeartRateExport.MAX_REFUSED + 20) { add(it * 60..it * 60) }
        accepts = true
        export.finish()
        assertEquals(HeartRateExport.MAX_REFUSED, stored.size)
        assertEquals((HeartRateExport.MAX_REFUSED + 19) * 60, seconds.last())
    }
}
