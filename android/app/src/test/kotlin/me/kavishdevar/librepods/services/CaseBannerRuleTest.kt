package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.ui.alerts.CaseConnect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseBannerRuleTest {
    private val rule = CaseBannerRule()
    private val plain = CaseBanner()
    private val offer = CaseBanner(connect = CaseConnect.Offer)
    private val connecting = CaseBanner(connect = CaseConnect.Connecting)
    private val modes = CaseBanner(modes = true)

    private var lid = true
    private var inCase: Int? = 2
    private var inEar = false
    private var audio = false

    /** A bud going in would connect the phone. */
    private var brings = true
    private var modeKnown = true
    private var buttons = true

    private fun at(now: Long) = rule.update(lid, inCase, inEar, audio, brings, modeKnown, buttons, now)

    /** Opened at 0 with both in the case. */
    private fun open(): CaseBanner? {
        rule.opened()
        return at(0)
    }

    private fun takeBothOut(now: Long): CaseBanner? {
        inCase = 1
        at(now - 500)
        inCase = 0
        return at(now)
    }

    @Test
    fun openingWithBothInTheCaseShowsOnlyTheCase() {
        assertEquals(plain, open())
    }

    @Test
    fun itStaysThroughTakingOneOutConnectingAndTheEar() {
        open()
        inCase = 1
        assertEquals(plain, at(1_000))
        inEar = true
        assertEquals(plain, at(2_000))
        audio = true
        assertEquals(modes, at(3_000))
        assertEquals(modes, at(60_000))
        lid = false
        assertNull(at(61_000))
    }

    @Test
    fun theModesGoWithTheAudioOrTheEar() {
        open()
        inCase = 1
        inEar = true
        audio = true
        assertEquals(modes, at(1_000))
        inEar = false
        assertEquals(plain, at(2_000))
    }

    @Test
    fun connectIsOfferedAtOnceWhenThePhoneWontConnectByItself() {
        brings = false
        assertEquals(plain, open())
        inCase = 1
        assertEquals(offer, at(1_000))
        inCase = 2
        assertEquals(plain, at(2_000))
    }

    @Test
    fun otherwiseOnlyAfterThreeSecondsInAnEarWithoutAudio() {
        open()
        inCase = 1
        inEar = true
        assertEquals(plain, at(1_000))
        assertEquals(4_000L, rule.wakeAt)
        assertEquals(plain, at(3_999))
        assertEquals(offer, at(4_000))
        inEar = false
        assertEquals(plain, at(5_000))
    }

    @Test
    fun connectPressedAndConnected() {
        brings = false
        open()
        inCase = 1
        inEar = true
        at(1_000)
        rule.connect(2_000)
        assertEquals(connecting, at(2_000))
        audio = true
        assertEquals(modes, at(4_000))
    }

    /** Pressed at 2 s with one bud in an ear; the AirPods haven't said their mode on this connection. */
    private fun pressedWithoutMode() {
        brings = false
        modeKnown = false
        open()
        inCase = 1
        inEar = true
        at(1_000)
        rule.connect(2_000)
        assertEquals(connecting, at(2_000))
    }

    @Test
    fun connectingStaysUntilTheModeIsKnown() {
        pressedWithoutMode()
        audio = true
        assertEquals(connecting, at(4_000))
        assertEquals(7_000L, rule.wakeAt)
        assertEquals(connecting, at(4_700))
        modeKnown = true
        assertEquals(modes, at(4_800))
    }

    @Test
    fun aModeKnownBeforeTheAudioGivesTheButtonsAtOnce() {
        pressedWithoutMode()
        modeKnown = true
        assertEquals(connecting, at(3_000))
        audio = true
        assertEquals(modes, at(4_000))
    }

    /** Also past the ten seconds of the connect itself, which succeeded. */
    @Test
    fun withoutTheModeConnectingGivesUpAndDoesNotCountAsFailed() {
        pressedWithoutMode()
        audio = true
        assertEquals(connecting, at(11_000))
        assertEquals(connecting, at(13_999))
        assertEquals(plain, at(14_000))
        brings = true
        audio = false
        inEar = false
        assertEquals(plain, at(15_000))
    }

    @Test
    fun noWaitWithoutButtonsToCome() {
        pressedWithoutMode()
        buttons = false
        audio = true
        assertEquals(plain, at(4_000))
    }

    @Test
    fun noWaitWithoutABudInAnEar() {
        pressedWithoutMode()
        inEar = false
        audio = true
        assertEquals(plain, at(4_000))
    }

    @Test
    fun connectedByItselfTheButtonsComeWithTheModeAndNothingBefore() {
        modeKnown = false
        open()
        inCase = 1
        inEar = true
        audio = true
        assertEquals(plain, at(1_000))
        modeKnown = true
        assertEquals(modes, at(1_800))
    }

    @Test
    fun connectWithoutSuccessIsOfferedAgain() {
        open()
        inCase = 1
        inEar = true
        at(1_000)
        rule.connect(5_000)
        assertEquals(connecting, at(5_000))
        assertEquals(15_000L, rule.wakeAt)
        assertEquals(connecting, at(14_999))
        // Also with the bud out of the ear again
        inEar = false
        assertEquals(offer, at(15_000))
    }

    @Test
    fun bothOutWithoutConnectClosesAfterFiveSeconds() {
        open()
        assertEquals(plain, takeBothOut(1_000))
        assertEquals(6_000L, rule.wakeAt)
        assertEquals(plain, at(5_999))
        assertNull(at(6_000))
    }

    @Test
    fun bothOutWithConnectClosesAfterTenSeconds() {
        brings = false
        open()
        assertEquals(offer, takeBothOut(1_000))
        assertEquals(offer, at(10_999))
        assertNull(at(11_000))
    }

    @Test
    fun connectThatComesUpWhileBothAreOutKeepsItLonger() {
        open()
        takeBothOut(1_000)
        inEar = true
        assertEquals(plain, at(1_500))
        // Due at 4500, before the five seconds are over, which then are ten
        assertEquals(offer, at(4_500))
        assertEquals(offer, at(8_000))
        assertNull(at(11_000))
    }

    @Test
    fun aConnectionGivesFiveSecondsMore() {
        brings = false
        open()
        takeBothOut(1_000)
        inEar = true
        rule.connect(9_000)
        assertEquals(connecting, at(9_000))
        audio = true
        assertEquals(modes, at(10_500))
        assertEquals(modes, at(15_499))
        assertNull(at(15_500))
    }

    @Test
    fun oneBackBeforeItClosesKeepsIt() {
        open()
        takeBothOut(1_000)
        inCase = 1
        assertEquals(plain, at(4_000))
        assertEquals(plain, at(20_000))
    }

    @Test
    fun oneBackAfterItClosedBringsNothing() {
        open()
        takeBothOut(1_000)
        assertNull(at(6_000))
        inCase = 1
        assertNull(at(20_000))
        // It reads like the case being opened
        rule.opened()
        assertNull(at(20_100))
    }

    @Test
    fun bothBackBringItBack() {
        open()
        takeBothOut(1_000)
        at(6_000)
        inCase = 1
        at(20_000)
        inCase = 2
        assertEquals(plain, at(21_000))
    }

    /** Opening the case with both in the ears and putting them in one by one. */
    @Test
    fun afterListeningItShowsWithTheSecondOne() {
        lid = false
        inCase = 0
        inEar = true
        audio = true
        assertNull(at(0))
        lid = true
        inCase = 1
        rule.opened()
        assertNull(at(60_000))
        inCase = 2
        inEar = false
        assertEquals(plain, at(62_000))
    }

    @Test
    fun aRealOpeningWithOneInTheCaseShowsIt() {
        open()
        takeBothOut(1_000)
        at(6_000)
        inCase = 1
        at(10_000)
        lid = false
        assertNull(at(11_000))
        lid = true
        rule.opened()
        assertEquals(plain, at(12_000))
    }

    @Test
    fun swipedAwayItStaysAwayUntilTheCaseIsOpenedAgain() {
        open()
        rule.swiped()
        assertNull(at(1_000))
        takeBothOut(2_000)
        at(8_000)
        inCase = 2
        assertNull(at(9_000))
        rule.opened()
        assertNull(at(9_100))
        lid = false
        at(10_000)
        lid = true
        rule.opened()
        assertEquals(plain, at(11_000))
    }

    @Test
    fun swipedAwayItStaysAwayWithBothBackWithinThirtySeconds() {
        open()
        rule.swiped()
        takeBothOut(2_000)
        inCase = 2
        assertNull(at(31_999))
    }

    /** Nothing hears the lid closing with both out, such as before an hour of listening. */
    @Test
    fun aSwipeIsForgottenOnceBothWereOutForThirtySeconds() {
        open()
        rule.swiped()
        takeBothOut(2_000)
        // No report in between
        inCase = 2
        assertEquals(plain, at(32_000))
    }

    @Test
    fun alsoWhenTheFirstOneGoesBackLongBeforeTheSecond() {
        open()
        rule.swiped()
        takeBothOut(2_000)
        inCase = 1
        assertNull(at(40_000))
        inCase = 2
        assertEquals(plain, at(41_000))
    }

    @Test
    fun aClosedLidBeforeAnythingWasSeenOpenChangesNothing() {
        lid = false
        inCase = 0
        at(0)
        // The first back, before anything said the lid is open
        inCase = 1
        at(1_000)
        lid = true
        rule.opened()
        assertNull(at(1_100))
    }

    /** Such as a second report of the same opening: it must not post the banner again. */
    @Test
    fun openingWhileItIsShowingBeginsNothing() {
        assertTrue(rule.opened())
        at(0)
        assertFalse(rule.opened())
    }

    @Test
    fun whereTheyAreNotKnownYet() {
        inCase = null
        brings = false
        assertEquals(plain, open())
    }
}
