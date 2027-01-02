package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.services.ConnectPressRule.Reply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectPressRuleTest {
    private val rule = ConnectPressRule()

    @Test
    fun withoutAPressNothingChanges() {
        assertFalse(rule.takesOver(1_000, another = true))
        assertEquals(Reply.YIELD, rule.otherDevice(1_000))
        assertFalse(rule.phoneHasThem(1_000))
        assertNull(rule.ranOut(100_000))
    }

    @Test
    fun aPressTakesOverOnceAnotherDeviceIsListed() {
        rule.pressed(0)
        assertFalse(rule.takesOver(500, another = false))
        // Connecting took 11 s
        assertTrue(rule.takesOver(11_000, another = true))
        assertFalse(rule.takesOver(11_100, another = true))
    }

    /** Pressed with the case closed, which opened 8 s later (2027-01-02). */
    @Test
    fun aFailedConnectOutOfReachEndsThePress() {
        rule.pressed(1_000)
        assertTrue(rule.failed(1_000, heardAt = 0, linked = false))
        assertFalse(rule.takesOver(15_000, another = true))
        assertEquals(Reply.YIELD, rule.otherDevice(15_000))
    }

    @Test
    fun aFailedConnectToAirPodsInReachGoesOn() {
        rule.pressed(1_000)
        assertFalse(rule.failed(1_000, heardAt = 4_000, linked = false))
        assertFalse(rule.failed(1_000, heardAt = 0, linked = true))
        assertTrue(rule.takesOver(12_000, another = true))
    }

    @Test
    fun aFailedConnectLeavesANewerPressAlone() {
        rule.pressed(1_000)
        rule.pressed(5_000)
        assertFalse(rule.failed(1_000, heardAt = 0, linked = false))
        assertTrue(rule.takesOver(6_000, another = true))
    }

    @Test
    fun withNoOtherDeviceThereIsNothingToTakeOver() {
        rule.pressed(0)
        assertFalse(rule.takesOver(1_000, another = false))
        assertEquals(0, rule.ranOut(30_000))
    }

    /** The other device named as the source 0.3 s after the list, and possibly as the owner too. */
    @Test
    fun theReportsRightAfterATakeoverAreAnswered() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        assertEquals(Reply.WAIT, rule.otherDevice(1_270))
        assertEquals(Reply.WAIT, rule.otherDevice(1_300))
    }

    @Test
    fun namedBeforeItIsListedTheTakeoverStillGoesOut() {
        rule.pressed(0)
        assertEquals(Reply.WAIT, rule.otherDevice(900))
        assertTrue(rule.takesOver(1_000, another = true))
    }

    @Test
    fun theThirdReportAfterTwoTakeoversYields() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        assertEquals(Reply.TAKE_OVER, rule.otherDevice(3_000))
        assertEquals(Reply.WAIT, rule.otherDevice(3_500))
        assertEquals(Reply.GIVE_UP, rule.otherDevice(5_000))
        assertEquals(Reply.YIELD, rule.otherDevice(6_000))
        assertNull(rule.ranOut(30_000))
    }

    /** Such as play on the other device a few seconds later. */
    @Test
    fun aTakeoverThePhoneKeptForThreeSecondsEndsThePress() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        assertTrue(rule.phoneHasThem(1_300))
        assertFalse(rule.phoneHasThem(1_400))
        assertEquals(4_300L, rule.confirmsAt)
        assertFalse(rule.isConfirmed(4_299))
        assertTrue(rule.isConfirmed(4_300))
        assertEquals(Reply.YIELD, rule.otherDevice(4_300))
        assertNull(rule.ranOut(30_000))
    }

    @Test
    fun aReportAgainstItBeforeThatIsAnsweredWithTheSecondTakeover() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        rule.phoneHasThem(1_300)
        assertEquals(Reply.TAKE_OVER, rule.otherDevice(4_299))
        // The new takeover has to be confirmed anew
        assertNull(rule.confirmsAt)
    }

    @Test
    fun theAirPodsSayingSoBeforeAnyTakeoverCountsForNothing() {
        rule.pressed(0)
        assertFalse(rule.phoneHasThem(500))
        assertTrue(rule.takesOver(1_000, another = true))
        assertEquals(Reply.TAKE_OVER, rule.otherDevice(3_000))
    }

    @Test
    fun aDroppedReportIsLookedAtAgainAfterASecond() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        assertNull(rule.lookAgainAt)
        rule.otherDevice(1_270)
        assertEquals(2_000L, rule.lookAgainAt)
        assertEquals(Reply.WAIT, rule.lookAgain(1_999, elsewhere = true))
        assertEquals(Reply.TAKE_OVER, rule.lookAgain(2_000, elsewhere = true))
        // Once
        assertNull(rule.lookAgainAt)
        assertEquals(Reply.WAIT, rule.lookAgain(3_500, elsewhere = true))
    }

    @Test
    fun aDroppedReportThatNoLongerHoldsChangesNothing() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        rule.otherDevice(1_270)
        assertEquals(Reply.WAIT, rule.lookAgain(2_000, elsewhere = false))
        assertNull(rule.lookAgainAt)
    }

    @Test
    fun lookingAgainAfterBothTakeoversGivesUp() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        rule.otherDevice(3_000)
        rule.otherDevice(3_100)
        assertEquals(Reply.GIVE_UP, rule.lookAgain(4_000, elsewhere = true))
    }

    /**
     * 2026-12-31 14:42, the Mac playing and the phone silent, in ms after 14:42:00. The AirPods said the phone has
     * them, and 1.7 s later that the Mac does: LibrePods yielded, as that counted as confirmed.
     */
    @Test
    fun phoneTest4() {
        rule.pressed(20_000)
        // The Mac is listed, registered with, and the takeover sent
        assertTrue(rule.takesOver(22_048, another = true))
        // OWNS_CONNECTION 01
        assertTrue(rule.phoneHasThem(22_363))
        assertNull(rule.lookAgainAt)
        assertFalse(rule.isConfirmed(24_040))
        // OWNS_CONNECTION 00: the Mac claimed them again
        assertEquals(Reply.TAKE_OVER, rule.otherDevice(24_040))
        // The Mac as the source, which belongs to the same claim
        assertEquals(Reply.WAIT, rule.otherDevice(24_041))
        // The source goes to none at 24.200, which names no device. Assumed from here: the AirPods answer the second
        // takeover as they did the first.
        assertTrue(rule.phoneHasThem(24_350))
        assertEquals(Reply.WAIT, rule.lookAgain(25_040, elsewhere = false))
        assertTrue(rule.isConfirmed(27_350))
        // Play on the Mac later is its user's
        assertEquals(Reply.YIELD, rule.otherDevice(30_000))
        assertNull(rule.ranOut(52_000))
    }

    @Test
    fun aPressIsOverThirtySecondsAfterIt() {
        rule.pressed(0)
        assertFalse(rule.takesOver(30_000, another = true))
        assertEquals(Reply.YIELD, rule.otherDevice(30_000))
    }

    @Test
    fun andFifteenSecondsAfterTheAudioGotHere() {
        rule.pressed(0)
        rule.audioHere(2_000)
        rule.takesOver(2_500, another = true)
        // Only the first time counts
        rule.audioHere(12_000)
        assertEquals(Reply.TAKE_OVER, rule.otherDevice(16_999))
        rule.pressed(20_000)
        rule.audioHere(22_000)
        rule.takesOver(22_500, another = true)
        assertEquals(Reply.YIELD, rule.otherDevice(37_000))
        assertEquals(1, rule.ranOut(37_000))
        assertNull(rule.ranOut(38_000))
    }

    @Test
    fun aDisconnectByTheUserEndsIt() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        rule.cancel()
        assertEquals(Reply.YIELD, rule.otherDevice(1_100))
        assertFalse(rule.takesOver(2_000, another = true))
    }

    /** As Undo sends it, while already linked. */
    @Test
    fun aTakeoverSentAtThePressCounts() {
        rule.pressed(0, takingOver = true)
        assertFalse(rule.takesOver(100, another = true))
        assertEquals(Reply.WAIT, rule.otherDevice(300))
        assertEquals(Reply.TAKE_OVER, rule.otherDevice(2_000))
        assertEquals(Reply.GIVE_UP, rule.otherDevice(4_000))
    }

    @Test
    fun pressingAgainStartsOver() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        rule.otherDevice(3_000)
        rule.pressed(10_000)
        assertTrue(rule.takesOver(10_500, another = true))
        assertEquals(Reply.TAKE_OVER, rule.otherDevice(12_000))
    }
}
