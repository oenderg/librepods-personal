package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val UNKNOWN_REASON = Int.MAX_VALUE

class OwnSpotRuleTest {
    private val connected = OwnSpot().audioConnected().audioHeld(budsOut = false)
    private val out = connected.budsOut(now = 1_000, audioHere = true, handedOver = false)
    private val lost = out.disconnected(DISCONNECT_REASON_TIMEOUT, now = 2_000)

    @Test
    fun aTimeoutAfterHavingTheAudioLosesThePlace() {
        assertTrue(lost.lost)
    }

    @Test
    fun aTimeoutOfALinkThatNeverHadAudioIsNothing() {
        assertFalse(OwnSpot().disconnected(DISCONNECT_REASON_TIMEOUT, now = 2_000).lost)
    }

    @Test
    fun beingPushedOutGivesThePlaceUp() {
        assertFalse(connected.disconnected(UNKNOWN_REASON, now = 2_000).lost)
        assertFalse(lost.disconnected(UNKNOWN_REASON, now = 2_000).lost)
        assertFalse(lost.disconnected(DISCONNECT_REASON_REMOTE_REQUEST, now = 2_000).lost)
    }

    @Test
    fun aLinkThePhoneClosedIsNotLostLater() {
        val closed = connected.disconnected(DISCONNECT_REASON_LOCAL_REQUEST, now = 2_000)
        assertFalse(closed.lost)
        assertFalse(closed.disconnected(DISCONNECT_REASON_TIMEOUT, now = 2_000).lost)
    }

    @Test
    fun aShortAttachRightAfterTheTimeoutKeepsThePlaceLost() {
        // 18:24:43: LibrePods turned the profiles back on at the timeout, Android reconnected, the phone closed it 4 s later
        val after = lost.audioConnected().disconnected(DISCONNECT_REASON_LOCAL_REQUEST, now = 2_000)
        assertTrue(after.lost)
        assertTrue(after.mayResumeAfterRejoin(now = 6_000))
    }

    @Test
    fun audioThatHoldsWithABudInIsBack() {
        assertFalse(lost.audioConnected().audioHeld(budsOut = false).lost)
        assertTrue(lost.audioConnected().audioHeld(budsOut = true).lost)
    }

    @Test
    fun aBudGoingInWithTheAudioHereIsBack() {
        assertFalse(lost.audioConnected().putIn(now = 5_000, paused = true, audioHere = true).lost)
    }

    @Test
    fun theDropAsTheBudsGoInCountsAsLost() {
        // 2026-12-29 20:45 to 20:49: released, timeout, Android reconnected with the buds on the table and held,
        // then the AirPods ended the link (1101) and the ear state followed 0.9 s later
        val reconnected = lost.audioConnected().audioHeld(budsOut = true)
        assertTrue(reconnected.lost)
        val dropped = reconnected.disconnected(DISCONNECT_REASON_REMOTE_REQUEST, now = 205_000)
        assertFalse(dropped.lost)
        val putIn = dropped.putIn(now = 205_900, paused = true, audioHere = false)
        assertTrue(putIn.droppedAtPutIn())
        assertTrue(putIn.takeBack().lost)
        assertFalse(putIn.takeBack().droppedAtPutIn())
        assertFalse(putIn.takeBack().mayResumeAfterRejoin(now = 205_900))
    }

    @Test
    fun theDropRightAfterTheBudWentInCountsToo() {
        val back = out.putIn(now = 3_000, paused = true, audioHere = true)
        val dropped = back.disconnected(DISCONNECT_REASON_REMOTE_REQUEST, now = 4_000)
        assertTrue(dropped.droppedAtPutIn())
        assertTrue(dropped.pausedAtPutIn)
    }

    @Test
    fun theAirPodsEndingTheLinkAtAnotherTimeIsNothing() {
        val dropped = out.disconnected(DISCONNECT_REASON_REMOTE_REQUEST, now = 2_000)
        assertFalse(dropped.lost)
        assertFalse(dropped.droppedAtPutIn())
        assertFalse(dropped.putIn(now = 2_000 + DROP_AT_PUT_IN_MS, paused = false, audioHere = false).droppedAtPutIn())
    }

    @Test
    fun onlyAfterABreakWithTheAudioAndNotAfterAPush() {
        val noBreak = connected.disconnected(DISCONNECT_REASON_REMOTE_REQUEST, now = 2_000)
        assertFalse(noBreak.putIn(now = 2_500, paused = false, audioHere = false).droppedAtPutIn())
        val pushed = out.disconnected(UNKNOWN_REASON, now = 2_000)
        assertFalse(pushed.putIn(now = 2_500, paused = false, audioHere = false).droppedAtPutIn())
    }

    @Test
    fun resumesWithinTheLimitOnly() {
        assertTrue(out.withinResumeLimit(now = 1_000 + RESUME_WITHIN_MS - 1))
        assertFalse(out.withinResumeLimit(now = 1_000 + RESUME_WITHIN_MS))
        assertFalse(connected.withinResumeLimit(now = 1_000))
    }

    @Test
    fun aDroppedLinkKeepsWhenThePhonePaused() {
        for (reason in listOf(DISCONNECT_REASON_TIMEOUT, DISCONNECT_REASON_LOCAL_REQUEST, DISCONNECT_REASON_REMOTE_REQUEST, UNKNOWN_REASON)) {
            assertTrue(out.disconnected(reason, now = 2_000).withinResumeLimit(now = 6_000))
        }
    }

    @Test
    fun budsMovingWithoutTheAudioKeepTheBreaksStart() {
        val again = lost.budsOut(now = RESUME_WITHIN_MS, audioHere = false, handedOver = false)
        assertFalse(again.withinResumeLimit(now = 1_000 + RESUME_WITHIN_MS))
    }

    @Test
    fun noResumeOnARejoinOnceAnotherDeviceHadThem() {
        assertFalse(lost.usedByAnother().mayResumeAfterRejoin(now = 6_000))
        assertFalse(connected.budsOut(now = 1_000, audioHere = true, handedOver = true).mayResumeAfterRejoin(now = 6_000))
    }

    @Test
    fun aNewBreakForgetsEarlierUse() {
        val next = out.usedByAnother().budsOut(now = 5_000, audioHere = true, handedOver = false)
        assertTrue(next.mayResumeAfterRejoin(now = 6_000))
    }

    @Test
    fun thePhonesOwnLingeringMusicIsNoOneElse() {
        val after = out.advertChanged(AccessoryState.Music, AccessoryState.Idle, now = 19_000)
        assertFalse(after.usedElsewhere)
    }

    @Test
    fun laterMusicOrACallIsSomeoneElse() {
        val later = 1_000 + ADVERT_SETTLE_MS
        assertTrue(out.advertChanged(AccessoryState.Idle, AccessoryState.Music, later).usedElsewhere)
        assertTrue(out.advertChanged(AccessoryState.Music, AccessoryState.Idle, later).usedElsewhere)
        assertTrue(out.advertChanged(AccessoryState.Idle, AccessoryState.Call, later).usedElsewhere)
        assertTrue(out.advertChanged(AccessoryState.Unknown, AccessoryState.HangingUp, later).usedElsewhere)
    }

    @Test
    fun twoIdleDevicesAreNoUse() {
        val later = 1_000 + ADVERT_SETTLE_MS
        assertFalse(out.advertChanged(AccessoryState.Idle, AccessoryState.Unknown, later).usedElsewhere)
    }

    @Test
    fun claimsWithoutPlayingAfterALongBreakOnly() {
        assertTrue(claimsWithoutPlaying(PutInRejoin.NORMAL, paused = true, resumes = false, usedElsewhere = false))
        assertFalse(claimsWithoutPlaying(PutInRejoin.NORMAL, paused = true, resumes = true, usedElsewhere = false))
        assertFalse(claimsWithoutPlaying(PutInRejoin.NORMAL, paused = false, resumes = false, usedElsewhere = false))
        assertFalse(claimsWithoutPlaying(PutInRejoin.NORMAL, paused = true, resumes = false, usedElsewhere = true))
        assertFalse(claimsWithoutPlaying(PutInRejoin.HANDED_OVER, paused = true, resumes = false, usedElsewhere = false))
        assertFalse(claimsWithoutPlaying(PutInRejoin.NOT_OURS, paused = true, resumes = false, usedElsewhere = false))
    }

    @Test
    fun rejoinsOnlyWhereAPlaceIsFree() {
        assertEquals(PutInRejoin.NORMAL, putInRejoin(true, AccessoryState.Idle, connectWhenAlone = false))
        assertEquals(PutInRejoin.HANDED_OVER, putInRejoin(true, AccessoryState.Music, connectWhenAlone = true))
        for (advert in listOf(AccessoryState.Unknown, AccessoryState.HangingUp, AccessoryState.Call, AccessoryState.Ringing)) {
            assertEquals(PutInRejoin.BOTH_SPOTS_TAKEN, putInRejoin(true, advert, connectWhenAlone = true))
        }
    }

    @Test
    fun theSettingStillDecidesWithNoOtherDevice() {
        assertEquals(PutInRejoin.NORMAL, putInRejoin(true, AccessoryState.Disconnected, connectWhenAlone = true))
        assertEquals(PutInRejoin.NOT_OURS, putInRejoin(true, AccessoryState.Disconnected, connectWhenAlone = false))
    }

    @Test
    fun aPlaceNotLostIsLeftToTheUsualRules() {
        for (advert in AccessoryState.entries) {
            assertEquals(PutInRejoin.NOT_OURS, putInRejoin(false, advert, connectWhenAlone = true))
        }
    }
}
