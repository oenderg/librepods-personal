package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus.IN_CASE
import me.kavishdevar.librepods.core.devices.ComponentStatus.IN_EAR
import me.kavishdevar.librepods.core.devices.ComponentStatus.OUT_OF_EAR
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import me.kavishdevar.librepods.services.HeldAudio.HOLD
import me.kavishdevar.librepods.services.HeldAudio.LEAVE
import me.kavishdevar.librepods.services.HeldAudio.UP
import org.junit.Assert.assertEquals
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
    ) = caseOpenAudio(buds, reported, advert, earDetection, disconnectWhenNotWearing, putInExpected, late)

    @Test
    fun holdsOnlyWithNoBudInAnEar() {
        assertTrue(holdsAtCaseOpen(inCase))
        assertTrue(holdsAtCaseOpen(oneOut))
        assertTrue(holdsAtCaseOpen(emptySet()))
        assertFalse(holdsAtCaseOpen(oneInEar))
    }

    @Test
    fun budsInTheCaseStayHeld() {
        assertEquals(HOLD, up(inCase))
        assertEquals(HOLD, up(inCase, late = true))
    }

    @Test
    fun aBudOutOfTheCaseWaitsForTheEar() {
        assertEquals(HOLD, up(oneOut))
        assertEquals(HOLD, up(oneOut, late = true))
    }

    @Test
    fun withNothingWaitingForTheEarABudOutOfTheCaseIsEnough() {
        assertEquals(UP, up(oneOut, earDetection = false))
        assertEquals(UP, up(oneOut, disconnectWhenNotWearing = false))
        assertEquals(HOLD, up(inCase, earDetection = false))
        assertEquals(HOLD, up(inCase, disconnectWhenNotWearing = false))
    }

    @Test
    fun aDisconnectedBudIsAsleepInTheCase() {
        val asleep = buds(ComponentStatus.DISCONNECTED, IN_CASE)
        assertEquals(HOLD, up(asleep, disconnectWhenNotWearing = false))
        assertTrue(bothInCase(asleep))
        assertFalse(bothInCase(oneOut))
        assertFalse(bothInCase(emptySet()))
    }

    @Test
    fun theAdvertsOutOfTheCaseDoesNotCount() {
        assertEquals(HOLD, up(oneOut, reported = false, disconnectWhenNotWearing = false))
    }

    @Test
    fun aBudGoingInIsLeftToThePutInRules() {
        assertEquals(HOLD, up(oneInEar))
        assertEquals(HOLD, up(oneInEar, reported = false, late = true))
    }

    @Test
    fun aBudInAnEarThatNoPutInWillHandleBringsTheAudioUp() {
        assertEquals(UP, up(oneInEar, putInExpected = false))
        assertEquals(UP, up(oneInEar, earDetection = false))
    }

    @Test
    fun atTheDeadlineWithBothInTheCaseTheHoldEndsQuietly() {
        assertEquals(HOLD, up(inCase, reported = false, advert = inCase))
        assertEquals(LEAVE, up(inCase, reported = false, advert = inCase, late = true))
    }

    @Test
    fun atTheDeadlineWithThePositionUnknownOrOutTheAudioComesUp() {
        assertEquals(HOLD, up(oneOut, reported = false, advert = oneOut))
        assertEquals(UP, up(oneOut, reported = false, advert = oneOut, late = true))
        assertEquals(UP, up(emptySet(), reported = false, advert = emptySet(), late = true))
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
        assertEquals(UP, afterFailedConnect(retried = true, advert = oneOut))
        assertEquals(UP, afterFailedConnect(retried = true, advert = emptySet()))
        assertEquals(LEAVE, afterFailedConnect(retried = true, advert = inCase))
        assertEquals(LEAVE, afterFailedConnect(retried = false, advert = oneOut))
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
