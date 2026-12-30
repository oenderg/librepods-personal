package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus.IN_CASE
import me.kavishdevar.librepods.core.devices.ComponentStatus.IN_EAR
import me.kavishdevar.librepods.core.devices.ComponentStatus.OUT_OF_EAR
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseOpenHoldRuleTest {
    private fun buds(left: ComponentStatus, right: ComponentStatus) = setOf(
        DeviceComponentState(DeviceComponent.LEFT, left),
        DeviceComponentState(DeviceComponent.RIGHT, right)
    )

    private val inCase = buds(IN_CASE, IN_CASE)
    private val oneOut = buds(OUT_OF_EAR, IN_CASE)
    private val oneInEar = buds(IN_EAR, IN_CASE)

    private fun up(
        buds: Set<DeviceComponentState>,
        reported: Boolean = true,
        advert: Set<DeviceComponentState> = inCase,
        earDetection: Boolean = true,
        disconnectWhenNotWearing: Boolean = true,
        putInExpected: Boolean = true,
        late: Boolean = false
    ) = caseOpenAudioUp(buds, reported, advert, earDetection, disconnectWhenNotWearing, putInExpected, late)

    @Test
    fun holdsOnlyWithNoBudInAnEar() {
        assertTrue(holdsAtCaseOpen(inCase))
        assertTrue(holdsAtCaseOpen(oneOut))
        assertTrue(holdsAtCaseOpen(emptySet()))
        assertFalse(holdsAtCaseOpen(oneInEar))
    }

    @Test
    fun budsInTheCaseStayHeld() {
        assertFalse(up(inCase))
        assertFalse(up(inCase, late = true))
    }

    @Test
    fun aBudOutOfTheCaseWaitsForTheEar() {
        assertFalse(up(oneOut))
        assertFalse(up(oneOut, late = true))
    }

    @Test
    fun withNothingWaitingForTheEarABudOutOfTheCaseIsEnough() {
        assertTrue(up(oneOut, earDetection = false))
        assertTrue(up(oneOut, disconnectWhenNotWearing = false))
        assertFalse(up(inCase, earDetection = false))
        assertFalse(up(inCase, disconnectWhenNotWearing = false))
    }

    @Test
    fun aDisconnectedBudIsAsleepInTheCase() {
        val asleep = buds(ComponentStatus.DISCONNECTED, IN_CASE)
        assertFalse(up(asleep, disconnectWhenNotWearing = false))
        assertTrue(bothInCase(asleep))
        assertFalse(bothInCase(oneOut))
        assertFalse(bothInCase(emptySet()))
    }

    @Test
    fun theAdvertsOutOfTheCaseDoesNotCount() {
        assertFalse(up(oneOut, reported = false, disconnectWhenNotWearing = false))
    }

    @Test
    fun aBudGoingInIsLeftToThePutInRules() {
        assertFalse(up(oneInEar))
        assertFalse(up(oneInEar, reported = false, late = true))
    }

    @Test
    fun aBudInAnEarThatNoPutInWillHandleBringsTheAudioUp() {
        assertTrue(up(oneInEar, putInExpected = false))
        assertTrue(up(oneInEar, earDetection = false))
    }

    @Test
    fun pastTheDeadlineWithBothInTheCaseTheHoldGoesOn() {
        assertFalse(up(inCase, reported = false, advert = inCase, late = true))
    }

    @Test
    fun afterThatALaterReportOrAdvertDecidesAsUsual() {
        assertTrue(up(oneOut, reported = false, advert = oneOut, late = true))
        assertFalse(up(oneOut, reported = true, advert = inCase, late = true))
        assertTrue(up(oneOut, reported = true, advert = inCase, disconnectWhenNotWearing = false, late = true))
    }

    @Test
    fun atTheDeadlineWithThePositionUnknownOrOutTheAudioComesUp() {
        assertFalse(up(oneOut, reported = false, advert = oneOut))
        assertTrue(up(oneOut, reported = false, advert = oneOut, late = true))
        assertTrue(up(emptySet(), reported = false, advert = emptySet(), late = true))
    }

    @Test
    fun aFailedLinkIsTriedAgainOnlyWithNothingConnectedAndNotAfterMakingRoom() {
        assertTrue(retriesHeldConnect(AccessoryState.Disconnected, dropReason = null))
        assertTrue(retriesHeldConnect(AccessoryState.Disconnected, DISCONNECT_REASON_TIMEOUT))
        assertFalse(retriesHeldConnect(AccessoryState.Disconnected, DISCONNECT_REASON_UNKNOWN))
        assertFalse(retriesHeldConnect(AccessoryState.Idle, dropReason = null))
        assertFalse(retriesHeldConnect(AccessoryState.Music, dropReason = null))
    }

    @Test
    fun aLinkThatFailedForGoodBringsTheAudioUpOnlyAfterARetryAndWithABudPossiblyOut() {
        assertTrue(upAfterFailedConnect(retried = true, advert = oneOut))
        assertTrue(upAfterFailedConnect(retried = true, advert = emptySet()))
        assertFalse(upAfterFailedConnect(retried = true, advert = inCase))
        assertFalse(upAfterFailedConnect(retried = false, advert = oneOut))
    }

    @Test
    fun phoneMediaTakesHeldPodsOnlyWithABudInAnEar() {
        assertFalse(mayClaimFor(held = true, buds = inCase))
        assertFalse(mayClaimFor(held = true, buds = oneOut))
        // Held still after a put-in that left the phone alone, because another device had them
        assertTrue(mayClaimFor(held = true, buds = oneInEar))
        assertTrue(mayClaimFor(held = false, buds = inCase))
    }
}
