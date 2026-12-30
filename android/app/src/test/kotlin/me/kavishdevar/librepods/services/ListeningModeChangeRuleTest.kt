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
        rule.connected(0)
        rule.reported(off, 100, elsewhere = false)
        rule.reported(noiseCancellation, 2_000, elsewhere = false)
    }

    @Test
    fun aSqueezeIsTold() {
        settled()
        assertTrue(rule.reported(transparency, 20_000, elsewhere = false))
        assertTrue(rule.stillStands(20_000))
        assertTrue(rule.reported(noiseCancellation, 21_000, elsewhere = false))
    }

    @Test
    fun theReportsAfterConnectingAreNot() {
        rule.connected(0)
        assertFalse(rule.reported(off, 100, elsewhere = false))
        assertFalse(rule.reported(noiseCancellation, 5_000, elsewhere = false))
        assertTrue(rule.reported(transparency, 8_000, elsewhere = false))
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
        // Before it was told
        assertTrue(rule.budsChanged(20_100))
        assertFalse(rule.stillStands(20_000))
        // Only once
        assertFalse(rule.budsChanged(20_200))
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

    @Test
    fun aNewConnectionStartsOver() {
        settled()
        rule.connected(30_000)
        assertFalse(rule.reported(off, 30_100, elsewhere = false))
        assertFalse(rule.reported(noiseCancellation, 31_000, elsewhere = false))
    }
}
