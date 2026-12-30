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

    private class Advert(val sender: Int, val byte: Int, val at: Long, val fromCase: Boolean = true)

    private fun heard(sender: Int, byte: Int, at: Long) = Advert(sender, byte, at)

    /** From an AirPod that doesn't know of the case, such as one taken out. */
    private fun outside(sender: Int, at: Long) = Advert(sender, 0x11, at, fromCase = false)

    private fun address(sender: Int) = MacAddress("00:00:00:00:01:%02d".format(sender))

    private fun lidAfter(vararg adverts: Advert): List<String> {
        val order = LidOrder()
        var lid = "closed"
        return adverts.map {
            order.read(pair, address(it.sender), it.byte, it.fromCase, it.at)?.let { open -> lid = if (open) "open" else "closed" }
            lid
        }
    }

    private fun lids(vararg spans: Pair<String, Int>) = spans.flatMap { (lid, count) -> List(count) { lid } }

    @Test
    fun newAddressesStartTheirOwnCount() {
        // Heard at 00:17: senders 4 and 5, then 7 and 8 with the count from 1 again
        val lid = lidAfter(
            heard(4, 0x59, 54_500), heard(5, 0x59, 54_600),
            heard(7, 0x51, 64_100), heard(8, 0x51, 64_200), heard(5, 0x59, 64_300),
            heard(7, 0x59, 70_000), heard(8, 0x59, 70_100),
            heard(8, 0x52, 77_157), heard(8, 0x59, 77_157),
            heard(7, 0x5a, 83_210), heard(7, 0x52, 83_210), heard(8, 0x52, 83_300),
        )
        assertEquals(lids("closed" to 2, "open" to 3, "closed" to 2, "open" to 2, "closed" to 3), lid)
    }

    @Test
    fun oneAirPodsNewAddressDoesNotSilenceTheOther() {
        // As at 00:28: the right one goes from sender 3 to 6 and counts anew, the left one, sender 4, keeps counting up to 5
        val lid = lidAfter(
            heard(4, 0x33, 1_000), heard(3, 0x32, 1_020), heard(4, 0x3b, 4_000), heard(3, 0x3a, 4_020),
            heard(6, 0x31, 9_000), heard(4, 0x34, 9_030),
            // Then only the left one is heard
            heard(4, 0x3c, 12_000), heard(4, 0x35, 15_000), heard(4, 0x3d, 18_000),
        )
        assertEquals(lids("open" to 2, "closed" to 2, "open" to 2, "closed" to 1, "open" to 1, "closed" to 1), lid)
    }

    @Test
    fun oneAirPodAloneIsEnough() {
        val lid = lidAfter(
            heard(1, 0x51, 0), heard(1, 0x51, 100), heard(1, 0x59, 3_000), heard(1, 0x51, 3_100),
            heard(1, 0x52, 6_000), heard(1, 0x5a, 9_000),
        )
        assertEquals(lids("open" to 2, "closed" to 2, "open" to 1, "closed" to 1), lid)
    }

    @Test
    fun aRepeatedClosedDoesNotUndoTheOtherAirPodsOpen() {
        val lid = lidAfter(heard(1, 0x59, 0), heard(2, 0x59, 10), heard(1, 0x52, 3_000), heard(2, 0x59, 3_010))
        assertEquals(lids("closed" to 2, "open" to 2), lid)
    }

    @Test
    fun takingOneAirPodOutLeavesTheLidOpen() {
        val lid = lidAfter(
            heard(1, 0x51, 0), heard(2, 0x51, 10),
            // Sender 2 is out of the case, sender 1 still in it
            outside(2, 1_000), heard(1, 0x51, 1_020), outside(2, 3_900), heard(1, 0x51, 4_000), outside(2, 6_900),
        )
        assertEquals(lids("open" to 7), lid)
    }

    @Test
    fun takingBothOutClosesTheLidShortlyAfter() {
        val lid = lidAfter(heard(1, 0x51, 0), outside(2, 100), outside(1, 2_900), outside(1, 3_000))
        assertEquals(lids("open" to 3, "closed" to 1), lid)
    }

    @Test
    fun bundlesCanShowALaggingAirPodsOldStepsAgain() {
        // Heard at 00:13 with bundles, not at once: the right one, sender 2, handed over old signals late. Its own
        // steps count, so it closes and opens the lid once more. A scan at once doesn't lag like this.
        val lid = lidAfter(
            heard(1, 0x51, 8_000), heard(1, 0x59, 14_600), heard(1, 0x52, 21_100),
            heard(2, 0x59, 27_200), heard(2, 0x59, 30_200), heard(1, 0x53, 30_200),
            heard(2, 0x52, 30_700), heard(2, 0x5a, 34_200), heard(2, 0x53, 37_200),
        )
        assertEquals(lids("open" to 1, "closed" to 1, "open" to 1, "closed" to 2, "open" to 2, "closed" to 1, "open" to 1), lid)
    }

    @Test
    fun theLidCountGoesAroundAndAnOpeningMayBeMissed() {
        // The seventh opening closes, the next one counts from 0 again
        assertEquals(listOf("open", "closed", "open"), lidAfter(heard(1, 0x57, 0), heard(1, 0x5f, 100), heard(1, 0x50, 200)))
        // Two openings and their closings unheard
        assertEquals(listOf("closed", "open"), lidAfter(heard(1, 0x59, 0), heard(1, 0x54, 100)))
    }

    @Test
    fun aSenderIsForgottenAfterHalfAMinuteOfSilence() {
        // Heard all along, its old value stays old. Silent for that long, it says its first again.
        val lid = lidAfter(heard(1, 0x55, 0), heard(1, 0x59, 29_999), heard(1, 0x59, 59_999))
        assertEquals(listOf("open", "open", "closed"), lid)
    }
}
