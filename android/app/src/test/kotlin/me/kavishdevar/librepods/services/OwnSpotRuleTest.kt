package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val REMOTE_REQUEST = 1101
private const val UNKNOWN_REASON = Int.MAX_VALUE

class OwnSpotRuleTest {
    private val connected = OwnSpot().audioConnected().audioHeld()
    private val out = connected.budsOut(now = 1_000, audioHere = true, handedOver = false)
    private val lost = out.disconnected(DISCONNECT_REASON_TIMEOUT)

    @Test
    fun aTimeoutAfterHavingTheAudioLosesThePlace() {
        assertTrue(lost.lost)
    }

    @Test
    fun aTimeoutOfALinkThatNeverHadAudioIsNothing() {
        assertFalse(OwnSpot().disconnected(DISCONNECT_REASON_TIMEOUT).lost)
    }

    @Test
    fun beingPushedOutGivesThePlaceUp() {
        assertFalse(connected.disconnected(UNKNOWN_REASON).lost)
        assertFalse(lost.disconnected(UNKNOWN_REASON).lost)
        assertFalse(lost.disconnected(REMOTE_REQUEST).lost)
    }

    @Test
    fun aLinkThePhoneClosedIsNotLostLater() {
        val closed = connected.disconnected(DISCONNECT_REASON_LOCAL_REQUEST)
        assertFalse(closed.lost)
        assertFalse(closed.disconnected(DISCONNECT_REASON_TIMEOUT).lost)
    }

    @Test
    fun aShortAttachRightAfterTheTimeoutKeepsThePlaceLost() {
        // 18:24:43: timeout, attached again at once, closed by the phone 4 s later
        val after = lost.audioConnected().disconnected(DISCONNECT_REASON_LOCAL_REQUEST)
        assertTrue(after.lost)
        assertTrue(after.mayResumeAfterRejoin(now = 6_000))
    }

    @Test
    fun audioThatHoldsIsBack() {
        assertFalse(lost.audioConnected().audioHeld().lost)
    }

    @Test
    fun resumesWithinTheLimitOnly() {
        assertTrue(out.withinResumeLimit(now = 1_000 + RESUME_WITHIN_MS - 1))
        assertFalse(out.withinResumeLimit(now = 1_000 + RESUME_WITHIN_MS))
        assertFalse(connected.withinResumeLimit(now = 1_000))
    }

    @Test
    fun aDroppedLinkKeepsWhenThePhonePaused() {
        for (reason in listOf(DISCONNECT_REASON_TIMEOUT, DISCONNECT_REASON_LOCAL_REQUEST, REMOTE_REQUEST, UNKNOWN_REASON)) {
            assertTrue(out.disconnected(reason).withinResumeLimit(now = 6_000))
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
