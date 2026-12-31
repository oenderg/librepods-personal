package me.kavishdevar.librepods.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningModeChangeRuleTest {
    private val rule = ListeningModeChangeRule()
    private val off: Byte = 1
    private val noiseCancellation: Byte = 2
    private val transparency: Byte = 3

    /** Connected at 0 in noise cancellation, long enough ago. */
    private fun settled() {
        rule.startOver()
        rule.reported(off, 100, elsewhere = false)
        rule.reported(noiseCancellation, 2_000, elsewhere = false)
    }

    @Test
    fun aSqueezeIsTold() {
        settled()
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false))
        assertTrue(rule.reported(noiseCancellation, 21_000, elsewhere = false))
    }

    @Test
    fun theReportsAfterConnectingAreNot() {
        rule.startOver()
        assertFalse(rule.reported(off, 100, elsewhere = false))
        assertFalse(rule.reported(noiseCancellation, 5_000, elsewhere = false))
        assertTrue(rule.reported(transparency, 8_100, elsewhere = false))
    }

    /** The messages start over as the last connection ends, long before the next one. */
    @Test
    fun theReportsAfterConnectingLaterAreNot() {
        settled()
        rule.startOver()
        assertFalse(rule.reported(off, 600_000, elsewhere = false))
        assertFalse(rule.reported(transparency, 601_500, elsewhere = false))
        assertTrue(rule.reported(noiseCancellation, 610_000, elsewhere = false))
    }

    @Test
    fun theSameModeAgainIsNot() {
        settled()
        assertFalse(rule.reported(noiseCancellation, 20_000, elsewhere = false))
    }

    @Test
    fun theFirstReportIsNot() {
        assertFalse(rule.reported(transparency, 20_000, elsewhere = false))
    }

    @Test
    fun theAnswerToWhatLibrePodsSentIsNot() {
        settled()
        rule.sent(20_000)
        assertFalse(rule.reported(transparency, 23_000, elsewhere = false))
        assertTrue(rule.reported(noiseCancellation, 24_000, elsewhere = false))
    }

    @Test
    fun aChangeWithABudGoingInOrOutIsNot() {
        settled()
        assertFalse(rule.budsChanged(20_000))
        assertFalse(rule.reported(transparency, 20_100, elsewhere = false))
        assertTrue(rule.reported(noiseCancellation, 23_000, elsewhere = false))
    }

    @Test
    fun aBudReportedRightAfterTakesTheChangeBack() {
        settled()
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false))
        assertTrue(rule.budsChanged(20_030))
        // Only once
        assertFalse(rule.budsChanged(20_200))
    }

    @Test
    fun aBudTakesBackTheNewerOfTwoChanges() {
        settled()
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false))
        assertTrue(rule.reported(noiseCancellation, 24_000, elsewhere = false))
        assertTrue(rule.budsChanged(24_030))
    }

    @Test
    fun aBudLongAfterTakesNothingBack() {
        settled()
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false))
        assertFalse(rule.budsChanged(23_000))
    }

    @Test
    fun aChangeWhileAnotherDeviceHasThemIsNot() {
        settled()
        assertFalse(rule.reported(transparency, 20_000, elsewhere = true))
        // And counts as the mode from then on
        assertFalse(rule.reported(transparency, 30_000, elsewhere = false))
    }

    /** The other device hears about talking, this phone doesn't. */
    @Test
    fun aChangeWhileAnotherDeviceOwnsThemIsNot() {
        settled()
        rule.owner(owns = false, shared = true, now = 19_000)
        assertFalse(rule.reported(transparency, 20_000, elsewhere = false, shared = true))
        assertFalse(rule.reported(noiseCancellation, 30_000, elsewhere = false, shared = true))
    }

    @Test
    fun itIsWhenThePhoneIsTheOnlyDevice() {
        settled()
        rule.owner(owns = false, shared = false, now = 19_000)
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false, shared = false))
    }

    @Test
    fun itIsWhenTheAirPodsNeverSaidWhoOwnsThem() {
        settled()
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false, shared = true))
    }

    @Test
    fun itIsWhileThisPhoneOwnsThem() {
        settled()
        rule.owner(owns = true, shared = true, now = 19_000)
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false, shared = true))
    }

    @Test
    fun theFirstReportsAfterOwningThemAgainAreNot() {
        settled()
        rule.owner(owns = false, shared = true, now = 19_000)
        rule.owner(owns = true, shared = true, now = 25_000)
        assertFalse(rule.reported(transparency, 25_100, elsewhere = false, shared = true))
        assertFalse(rule.reported(noiseCancellation, 27_999, elsewhere = false, shared = true))
        assertTrue(rule.reported(transparency, 28_000, elsewhere = false, shared = true))
    }

    @Test
    fun ownershipComingAndGoingWithoutAnotherDeviceSilencesNothing() {
        settled()
        rule.owner(owns = false, shared = false, now = 19_000)
        rule.owner(owns = true, shared = false, now = 19_500)
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false, shared = false))
    }

    @Test
    fun aNewLinkForgetsWhoOwnedThem() {
        settled()
        rule.owner(owns = false, shared = true, now = 19_000)
        rule.ownerUnknown()
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false, shared = true))
        rule.owner(owns = false, shared = true, now = 21_000)
        rule.startOver()
        rule.reported(noiseCancellation, 30_000, elsewhere = false, shared = true)
        assertTrue(rule.reported(transparency, 40_000, elsewhere = false, shared = true))
    }

    @Test
    fun talkingIsNot() {
        settled()
        rule.awareness(1, 20_000)
        assertFalse(rule.reported(transparency, 20_400, elsewhere = false))
        rule.awareness(2, 21_000)
        rule.awareness(3, 47_000)
        rule.awareness(11, 50_000)
        rule.awareness(8, 50_200)
        assertFalse(rule.reported(noiseCancellation, 50_300, elsewhere = false))
        rule.awareness(9, 50_350)
        assertTrue(rule.reported(transparency, 51_000, elsewhere = false))
    }

    @Test
    fun aSqueezeWithItsOwnLevelsIsTold() {
        settled()
        rule.awareness(8, 20_000)
        assertTrue(rule.reported(transparency, 20_900, elsewhere = false))
        rule.awareness(9, 20_920)
    }

    @Test
    fun talkingWithoutItsLastLevelEnds() {
        settled()
        rule.awareness(1, 20_000)
        assertFalse(rule.reported(transparency, 20_400, elsewhere = false))
        rule.awareness(6, 23_000)
        rule.awareness(8, 23_010)
        assertFalse(rule.reported(noiseCancellation, 23_200, elsewhere = false))
        assertTrue(rule.reported(transparency, 26_000, elsewhere = false))
    }

    @Test
    fun aNewConnectionForgetsTheTalking() {
        settled()
        rule.awareness(1, 20_000)
        rule.startOver()
        rule.reported(noiseCancellation, 31_000, elsewhere = false)
        assertTrue(rule.reported(transparency, 40_000, elsewhere = false))
    }

    @Test
    fun aNewConnectionStartsOver() {
        settled()
        rule.startOver()
        assertFalse(rule.reported(off, 30_100, elsewhere = false))
        assertFalse(rule.reported(noiseCancellation, 31_000, elsewhere = false))
    }
}
