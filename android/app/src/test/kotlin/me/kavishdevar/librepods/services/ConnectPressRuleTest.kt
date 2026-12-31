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
        assertFalse(rule.confirm())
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
    fun aConfirmedTakeoverEndsThePress() {
        rule.pressed(0)
        rule.takesOver(1_000, another = true)
        assertTrue(rule.confirm())
        assertFalse(rule.confirm())
        // A report from before it can still follow
        assertEquals(Reply.WAIT, rule.otherDevice(1_270))
        assertEquals(Reply.YIELD, rule.otherDevice(4_000))
        assertNull(rule.ranOut(30_000))
    }

    @Test
    fun aConfirmationBeforeAnyTakeoverCountsForNothing() {
        rule.pressed(0)
        assertFalse(rule.confirm())
        assertTrue(rule.takesOver(1_000, another = true))
        assertEquals(Reply.TAKE_OVER, rule.otherDevice(3_000))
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
