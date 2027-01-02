package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus.DISCONNECTED
import me.kavishdevar.librepods.core.devices.ComponentStatus.IN_CASE
import me.kavishdevar.librepods.core.devices.ComponentStatus.IN_EAR
import me.kavishdevar.librepods.core.devices.ComponentStatus.OUT_OF_EAR
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

private const val PODS = "pods"
private const val ON = 100
private const val OFF = 0

class LyingOutRuleTest {
    private fun buds(left: ComponentStatus, right: ComponentStatus) = setOf(
        DeviceComponentState(DeviceComponent.LEFT, left),
        DeviceComponentState(DeviceComponent.RIGHT, right)
    )

    // The left one on the table, the right one in the case
    private val lyingOut = buds(OUT_OF_EAR, IN_CASE)

    @Test
    fun aBudOutOfTheCaseAndNoneInAnEarKeepsTheAudioOff() {
        assertTrue(staysOffAfterLinkEnd(lyingOut, true, true))
        assertTrue(staysOffAfterLinkEnd(buds(OUT_OF_EAR, OUT_OF_EAR), true, true))
        assertTrue(staysOffAfterLinkEnd(buds(DISCONNECTED, OUT_OF_EAR), true, true))
    }

    @Test
    fun withABudInAnEarOrBothInTheCaseItGoesBackOn() {
        assertFalse(staysOffAfterLinkEnd(buds(IN_EAR, OUT_OF_EAR), true, true))
        assertFalse(staysOffAfterLinkEnd(buds(IN_EAR, IN_CASE), true, true))
        assertFalse(staysOffAfterLinkEnd(buds(IN_CASE, IN_CASE), true, true))
        assertFalse(staysOffAfterLinkEnd(buds(DISCONNECTED, IN_CASE), true, true))
        assertFalse(staysOffAfterLinkEnd(emptySet(), true, true))
    }

    @Test
    fun withoutEarDetectionOrDisconnectWhenNotWearingItGoesBackOn() {
        assertFalse(staysOffAfterLinkEnd(lyingOut, false, true))
        assertFalse(staysOffAfterLinkEnd(lyingOut, true, false))
    }

    private val start = 1_000_000L
    private val block = LyingOutBlock(start)

    private fun ends(
        after: Long,
        linked: Boolean = false,
        heardAgo: Long = 5_000,
        buds: Set<DeviceComponentState> = lyingOut,
        earDetection: Boolean = true,
        disconnectWhenNotWearing: Boolean = true,
        turnedOn: Boolean = false
    ) = block.ends(start + after, linked, start + after - heardAgo, buds, earDetection, disconnectWhenNotWearing, turnedOn)

    @Test
    fun itGoesOnWhileTheBudLiesThere() {
        assertNull(ends(after = 0))
        assertNull(ends(after = LYING_OUT_QUIET_MS - 1))
    }

    @Test
    fun aBudGoingInEndsItAtOnce() {
        assertEquals(BlockEnd.PUT_IN, ends(after = 1, buds = buds(IN_EAR, IN_CASE)))
        assertEquals(BlockEnd.PUT_IN, ends(after = 1, buds = buds(OUT_OF_EAR, IN_EAR)))
    }

    @Test
    fun bothInTheCaseEndsIt() {
        assertEquals(BlockEnd.IN_CASE, ends(after = 1, buds = buds(IN_CASE, IN_CASE)))
        assertEquals(BlockEnd.IN_CASE, ends(after = 1, buds = buds(IN_CASE, DISCONNECTED)))
    }

    @Test
    fun turningASettingOffEndsIt() {
        assertEquals(BlockEnd.SETTING_OFF, ends(after = 1, earDetection = false))
        assertEquals(BlockEnd.SETTING_OFF, ends(after = 1, disconnectWhenNotWearing = false))
    }

    @Test
    fun somethingElseTurningTheProfilesOnEndsIt() {
        assertEquals(BlockEnd.TURNED_ON, ends(after = 1, turnedOn = true))
    }

    @Test
    fun aMinuteWithoutALinkEndsIt() {
        assertEquals(BlockEnd.QUIET, ends(after = LYING_OUT_QUIET_MS))
    }

    @Test
    fun aLinkHoldsTheQuietTimeAndItStartsAgainWhenTheLinkEnds() {
        // The AirPods link up by themselves and stay for some minutes
        assertNull(ends(after = 2_000, linked = true))
        assertNull(ends(after = 3 * LYING_OUT_QUIET_MS, linked = true))
        val dropped = 3 * LYING_OUT_QUIET_MS + 800
        block.linked(start + dropped)
        assertNull(ends(after = dropped + LYING_OUT_QUIET_MS - 1))
        assertEquals(BlockEnd.QUIET, ends(after = dropped + LYING_OUT_QUIET_MS))
    }

    @Test
    fun aLinkTooShortToBeSeenStillStartsTheQuietTimeAgain() {
        block.linked(start + 40_000)
        assertNull(ends(after = LYING_OUT_QUIET_MS + 1))
        assertEquals(BlockEnd.QUIET, ends(after = 40_000 + LYING_OUT_QUIET_MS))
    }

    @Test
    fun aLinkWithNothingHeardForAMinuteEndsIt() {
        assertNull(ends(after = 5 * LYING_OUT_QUIET_MS, linked = true, heardAgo = LYING_OUT_QUIET_MS - 1))
        assertEquals(BlockEnd.UNHEARD, ends(after = 5 * LYING_OUT_QUIET_MS, linked = true, heardAgo = LYING_OUT_QUIET_MS))
    }

    @Test
    fun advertsFromBeforeTheBlockAreNotYetSilence() {
        assertNull(ends(after = 30_000, linked = true, heardAgo = 10 * LYING_OUT_QUIET_MS))
    }

    @Test
    fun aPutInConnectsAfterABlockWhileOnlyThisPhoneIsLinked() {
        assertTrue(connectsAfterBlock(blocked = true, linked = true, advert = AccessoryState.Idle))
    }

    @Test
    fun withoutALinkOfItsOwnThePutInRulesDecide() {
        assertFalse(connectsAfterBlock(blocked = true, linked = false, advert = AccessoryState.Idle))
    }

    @Test
    fun withAnotherDeviceOnThemOrPlayingThePutInRulesDecide() {
        AccessoryState.entries.filter { it != AccessoryState.Idle }.forEach {
            assertFalse(it.name, connectsAfterBlock(blocked = true, linked = true, advert = it))
        }
    }

    @Test
    fun withoutABlockThePutInRulesDecide() {
        assertFalse(connectsAfterBlock(blocked = false, linked = true, advert = AccessoryState.Idle))
    }

    // The profiles on the phone, and the marks as the service uses them
    private val released = Collections.synchronizedSet(mutableSetOf<String>())
    private val order = ReleaseOrder(released)
    private var a2dp = ON
    private var hfp = ON
    private val restore = {
        if (a2dp == OFF) a2dp = ON
        if (hfp == OFF) hfp = ON
    }

    private fun release() = order.release(PODS, { true }) {
        a2dp = OFF
        hfp = OFF
    }

    // As onDeviceDisconnected and the connection observer
    private fun linkEnds(buds: Set<DeviceComponentState>) = order.end(PODS) {
        if (staysOffAfterLinkEnd(buds, true, true)) {
            a2dp = OFF
            hfp = OFF
            order.block(PODS)
        } else {
            restore()
        }
    }

    /** Whether the AirPods, connecting by themselves, get the phone's sound. */
    private fun airPodsGetSound() = a2dp == ON

    private fun blockEnds() = order.endBlock(PODS, restore)

    @Test
    fun theAirPodsLeftOnTheTableGetNoSoundWhenTheyComeBack() {
        release()                       // 11:13:32, the left one taken out, the right one in the case
        assertFalse(airPodsGetSound())  // 11:13:45, they try to open A2DP themselves
        linkEnds(lyingOut)              // 11:14:14, they end the link
        linkEnds(lyingOut)              // the second of the two places that see it end
        assertTrue(order.isBlocked(PODS))
        assertFalse(PODS in released)   // Nothing says this phone has them
        assertFalse(airPodsGetSound())  // 11:14:16, they connect again by themselves

        val block = LyingOutBlock(start)
        fun tick(after: Long, linked: Boolean) =
            block.ends(start + after, linked, start + after, lyingOut, true, true, false)
        assertNull(tick(1_400, linked = true))
        assertNull(tick(20 * LYING_OUT_QUIET_MS, linked = true))
        val dropped = 20 * LYING_OUT_QUIET_MS + 500
        block.linked(start + dropped)
        assertNull(tick(dropped + 30_000, linked = false))
        assertEquals(BlockEnd.QUIET, tick(dropped + LYING_OUT_QUIET_MS, linked = false))
        assertTrue(blockEnds())
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
    }

    @Test
    fun aReleaseThatLeftA2dpAllowedStillBlocksBoth() {
        order.release(PODS, { true }) { hfp = OFF }
        linkEnds(lyingOut)
        assertFalse(airPodsGetSound())
        assertEquals(OFF, hfp)
    }

    @Test
    fun aLinkEndingWithBothInTheCaseIsRestoredAtOnce() {
        release()
        linkEnds(buds(IN_CASE, IN_CASE))
        assertFalse(order.isBlocked(PODS))
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
    }

    @Test
    fun aBlockEndsOnce() {
        release()
        linkEnds(lyingOut)
        assertTrue(blockEnds())
        assertFalse(blockEnds())
        assertFalse(order.isBlocked(PODS))
    }

    @Test
    fun connectPressedTurnsTheProfilesOn() {
        release()
        linkEnds(lyingOut)
        order.allow(PODS) { a2dp = ON; hfp = ON }
        assertFalse(order.isBlocked(PODS))
        assertFalse(blockEnds())
        assertTrue(airPodsGetSound())
    }

    @Test
    fun aHoldTakingOverEndsTheBlockWithoutARestore() {
        release()
        linkEnds(lyingOut)
        assertTrue(order.endBlock(PODS) {})
        assertEquals(listOf(OFF, OFF), listOf(a2dp, hfp))
        assertFalse(order.isBlocked(PODS))
    }

    @Test
    fun aNewReleaseTakesOverFromABlock() {
        release()
        linkEnds(lyingOut)
        release()
        assertFalse(order.isBlocked(PODS))
        assertTrue(PODS in released)
    }

    @Test
    fun aLateWriteFromACallbackDoesNotEndABlock() {
        release()
        linkEnds(lyingOut)
        order.undoIfOver(PODS, restore)
        assertEquals(listOf(OFF, OFF), listOf(a2dp, hfp))
    }

    @Test
    fun aBlockIsNotAReleaseForThePutInRules() {
        release()
        linkEnds(lyingOut)
        assertFalse(PODS in released)
        assertFalse(order.end(PODS, restore))
        assertEquals(listOf(OFF, OFF), listOf(a2dp, hfp))
    }
}
