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

    private class Advert(val sender: Int, val isLeft: Boolean, val byte: Int, val at: Long)

    private fun left(sender: Int, byte: Int, at: Long) = Advert(sender, true, byte, at)
    private fun right(sender: Int, byte: Int, at: Long) = Advert(sender, false, byte, at)

    private fun address(sender: Int) = MacAddress("00:00:00:00:01:%02d".format(sender))

    private fun lidAfter(vararg adverts: Advert): List<String> {
        val order = LidOrder()
        var lid = "closed"
        return adverts.map {
            if (order.take(pair, address(it.sender), it.isLeft, it.byte, it.at)) {
                lid = if (it.byte and 0x08 == 0) "open" else "closed"
            }
            lid
        }
    }

    @Test
    fun oldLidSignalsDoNotOpenTheCaseAgain() {
        // Heard at 00:13: the right AirPod hands over old signals after the left one's newer ones
        val lid = lidAfter(
            left(1, 0x51, 8_000), left(1, 0x59, 14_600), left(1, 0x52, 21_100),
            right(2, 0x59, 27_200), right(2, 0x59, 30_200), left(1, 0x53, 30_200),
            right(2, 0x52, 30_700), right(2, 0x5a, 34_200), right(2, 0x53, 37_200),
        )
        assertEquals(listOf("open", "closed") + List(7) { "open" }, lid)
    }

    @Test
    fun newAddressesStartTheCountOver() {
        // Heard at 00:17: senders 4 and 5, then 7 and 8 with the count from 1 again
        val lid = lidAfter(
            left(4, 0x59, 54_500), right(5, 0x59, 54_600),
            left(7, 0x51, 64_100), right(8, 0x51, 64_200), right(5, 0x59, 64_300),
            left(7, 0x59, 70_000), right(8, 0x59, 70_100),
            right(8, 0x52, 77_157), right(8, 0x59, 77_157),
            left(7, 0x5a, 83_210), left(7, 0x52, 83_210), right(8, 0x52, 83_300),
        )
        assertEquals(
            listOf("closed", "closed") +
                listOf("open", "open", "open") +
                listOf("closed", "closed") +
                listOf("open", "open") +
                listOf("closed", "closed", "closed"),
            lid,
        )
    }

    @Test
    fun theOtherAirPodsNewAddressDoesNotUndoTheFirstOne() {
        val lid = lidAfter(
            left(4, 0x59, 0), right(5, 0x59, 100),
            left(7, 0x51, 10_000), left(7, 0x59, 12_000), right(8, 0x51, 12_100), right(8, 0x59, 12_200),
            // Also the old addresses say nothing anymore, not even something ahead
            left(4, 0x54, 12_300), right(5, 0x52, 12_400),
        )
        assertEquals(listOf("closed", "closed", "open") + List(5) { "closed" }, lid)
    }

    @Test
    fun theLidCountGoesAroundAndAnOpeningMayBeMissed() {
        // The seventh opening closes, the next one counts from 0 again
        assertEquals(listOf("open", "closed", "open"), lidAfter(left(1, 0x57, 0), left(1, 0x5f, 100), left(1, 0x50, 200)))
        // Two openings and their closings unheard
        assertEquals(listOf("closed", "open"), lidAfter(left(1, 0x59, 0), left(1, 0x54, 100)))
    }

    @Test
    fun anyLidValueCountsAfterHalfAMinuteWithoutACurrentOne() {
        // The old value doesn't keep the newer one alive
        val lid = lidAfter(left(1, 0x55, 0), left(1, 0x59, 29_999), left(1, 0x59, 30_000))
        assertEquals(listOf("open", "open", "closed"), lid)
    }

    @Test
    fun onlyAirPodsAndCaseMessagesAreRead() {
        fun data(vararg bytes: Int) = ByteArray(bytes.size) { bytes[it].toByte() }
        assertTrue(isAirPodsOrCaseAdvert(data(0x07, 0x19, 0x01)))
        assertTrue(isAirPodsOrCaseAdvert(data(0x07, 0x11, 0x06)))
        assertFalse(isAirPodsOrCaseAdvert(data(0x07, 0x19, 0x07)))
        assertFalse(isAirPodsOrCaseAdvert(data(0x10, 0x19, 0x01)))
        assertFalse(isAirPodsOrCaseAdvert(data(0x07, 0x19)))
    }
}
