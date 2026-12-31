package me.kavishdevar.librepods.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectedAlertRuleTest {
    private val rule = ConnectedAlertRule(startedAt = 0)

    private fun update(now: Long, worn: Boolean = true, audioHere: Boolean = true, handedOver: Boolean = false) =
        rule.update(worn, audioHere, handedOver, now)

    @Test
    fun dueOnceABudIsInAndTheSoundIsHere() {
        assertFalse(update(0, worn = false, audioHere = false))
        assertFalse(update(1_000, audioHere = false))
        assertTrue(update(2_000))
        assertFalse(update(3_000))
    }

    @Test
    fun dueWhenWornAirPodsConnect() {
        assertFalse(update(0, audioHere = false))
        assertTrue(update(1_000))
    }

    @Test
    fun notAsLibrePodsStarts() {
        assertFalse(update(3_000))
        assertFalse(update(30_000))
    }

    @Test
    fun dueForWornAirPodsFirstSeenLater() {
        assertTrue(update(60_000))
    }

    @Test
    fun dueAgainAfterAShortBreak() {
        update(0, worn = false)
        assertTrue(update(2_000))
        update(10_000, worn = false)
        assertTrue(update(16_500))
        assertFalse(update(17_000))
    }

    @Test
    fun dueAgainOnceTheSoundIsBackAfterAShortBreak() {
        update(0, worn = false)
        assertTrue(update(2_000))
        update(10_000, worn = false)
        update(11_000, worn = false, audioHere = false)
        assertFalse(update(16_500, audioHere = false))
        assertTrue(update(17_500))
    }

    @Test
    fun notAgainForAnAirPodThatWasOnlyMoved() {
        update(0, worn = false)
        assertTrue(update(2_000))
        update(10_000, worn = false)
        assertFalse(update(10_600))
        assertFalse(update(12_000))
    }

    @Test
    fun notAgainAfterAShortGapInTheConnection() {
        update(0, worn = false)
        assertTrue(update(2_000))
        update(10_000, audioHere = false)
        assertFalse(update(24_000))
        update(30_000, audioHere = false)
        assertTrue(update(50_000))
    }

    @Test
    fun aTakeoverRightAfterPuttingThemInSaysItOnce() {
        update(0, worn = false)
        assertFalse(update(2_000, handedOver = true))
        rule.takenOver()
        assertFalse(update(2_500))
        update(4_000, audioHere = false)
        assertFalse(update(5_000))
    }

    @Test
    fun notWhileAnotherDeviceUsesThem() {
        update(0, worn = false)
        assertFalse(update(1_000, handedOver = true))
    }

    @Test
    fun dueAsAHandoverEndsAndNotAgainWithTheNextBudMove() {
        update(0, handedOver = true)
        assertTrue(update(30_000))
        // One of two taken out: the other is still in
        assertFalse(update(60_000))
    }

    @Test
    fun aTakeoverSaysItInstead() {
        update(0, handedOver = true)
        rule.takenOver()
        assertFalse(update(30_000))
    }
}
