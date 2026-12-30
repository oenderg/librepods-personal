package me.kavishdevar.librepods.core.bluetooth.ble

import me.kavishdevar.librepods.core.bluetooth.MacAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanTimingTest {
    private val pair = MacAddress("00:00:00:00:00:01")
    private val other = MacAddress("00:00:00:00:00:02")

    @Test
    fun resultsComeAtOnceUpToTheOldDefault() {
        for (saved in listOf(0L, 50L, 100L, 250L)) assertEquals(0L, scanReportDelay(saved, screenOff = false))
        assertEquals(500L, scanReportDelay(500, screenOff = false))
        assertEquals(2_500L, scanReportDelay(2_500, screenOff = false))
    }

    @Test
    fun theyAreBundledWhileTheScreenIsOff() {
        assertEquals(5_000L, scanReportDelay(0, screenOff = true))
        assertEquals(6_000L, scanReportDelay(6_000, screenOff = true))
    }

    @Test
    fun anOlderAdvertIsNotTaken() {
        val newest = NewestAdvert()
        assertTrue(newest.take(pair, 1_000))
        assertTrue(newest.take(pair, 1_000))
        assertTrue(newest.take(pair, 1_002))
        assertFalse(newest.take(pair, 1_001))
        assertTrue(newest.take(pair, 1_002))
    }

    @Test
    fun eachPairHasItsOwnOrder() {
        val newest = NewestAdvert()
        assertTrue(newest.take(pair, 2_000))
        assertTrue(newest.take(other, 1_000))
        assertFalse(newest.take(other, 999))
    }
}
