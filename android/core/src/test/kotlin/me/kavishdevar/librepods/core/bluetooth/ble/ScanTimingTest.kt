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

    /** What the lid is after each of these, as (lid byte, heard at). */
    private fun lidAfter(vararg adverts: Pair<Int, Long>): List<String> {
        val order = LidOrder()
        var lid = "closed"
        return adverts.map { (byte, at) ->
            if (order.take(pair, byte, at)) lid = if (byte and 0x08 == 0) "open" else "closed"
            lid
        }
    }

    @Test
    fun oldLidSignalsDoNotOpenTheCaseAgain() {
        // Heard on the phone: the right AirPod hands over old signals after the left one's newer ones
        val lid = lidAfter(
            0x51 to 8_000, 0x59 to 14_600, 0x52 to 21_100,
            0x59 to 27_200, 0x59 to 30_200, 0x53 to 30_200, 0x52 to 30_700, 0x5a to 34_200, 0x53 to 37_200,
        )
        assertEquals(listOf("open", "closed") + List(7) { "open" }, lid)
    }

    @Test
    fun theLidCountGoesAroundAndAnOpeningMayBeMissed() {
        // The seventh opening closes, the next one counts from 0 again
        assertEquals(listOf("open", "closed", "open"), lidAfter(0x57 to 0, 0x5f to 100, 0x50 to 200))
        // Two openings and their closings unheard
        assertEquals(listOf("closed", "open"), lidAfter(0x59 to 0, 0x54 to 100))
    }

    @Test
    fun anyLidValueCountsAfterHalfAMinuteWithoutACurrentOne() {
        // The old value doesn't keep the newer one alive
        assertEquals(listOf("open", "open", "closed"), lidAfter(0x55 to 0, 0x59 to 29_999, 0x59 to 30_000))
    }
}
