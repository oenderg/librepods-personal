package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import org.junit.Assert.assertEquals
import org.junit.Test

class EarDetectionRuleTest {
    private fun media(
        audioConnected: Boolean?,
        state: AccessoryState = AccessoryState.Idle,
        yielded: Boolean = false,
        reconnecting: Boolean = false
    ) = earDetectionMedia(audioConnected, yielded, reconnecting, state)

    @Test
    fun oneOutAndInWhileConnectedPausesAndResumes() {
        assertEquals(EarDetectionMedia.FOLLOW, media(true, AccessoryState.Music))
        assertEquals(EarDetectionMedia.FOLLOW, media(true, AccessoryState.Idle))
    }

    @Test
    fun oneOutAndInWhileAnotherDeviceHasThemStaysQuiet() {
        for (state in listOf(
            AccessoryState.Idle,
            AccessoryState.Music,
            AccessoryState.Call,
            AccessoryState.Ringing,
            AccessoryState.HangingUp
        )) {
            assertEquals(state.name, EarDetectionMedia.FORGET, media(false, state))
        }
    }

    /** 2026-12-29: paused at 17:21, the Mac used them from 17:22, and a put-in at 17:51 pressed play on the phone. */
    @Test
    fun aPutInHalfAnHourAfterTheAirPodsWentToTheMacForgetsThePause() {
        assertEquals(EarDetectionMedia.FOLLOW, media(true)) // both out, the phone pauses
        assertEquals(EarDetectionMedia.FORGET, media(false, AccessoryState.Idle)) // in again, the Mac has them
    }

    @Test
    fun bothOutAndBackInResumesWhenThisPhoneReconnects() {
        assertEquals(EarDetectionMedia.FOLLOW, media(true))
        // Still linked after LibrePods let go of the audio
        assertEquals(EarDetectionMedia.WAIT, media(false, AccessoryState.Idle, reconnecting = true))
        // After the AirPods dropped the link
        assertEquals(EarDetectionMedia.WAIT, media(false, AccessoryState.Disconnected, reconnecting = true))
    }

    @Test
    fun theSecondBudGoingInBeforeTheAudioIsUpKeepsThePause() {
        assertEquals(EarDetectionMedia.WAIT, media(false, AccessoryState.Idle, reconnecting = true))
        assertEquals(EarDetectionMedia.FOLLOW, media(true, AccessoryState.Idle, reconnecting = true))
    }

    @Test
    fun aPutInNobodyHasTheAirPodsForKeepsThePauseButDoesNotPlay() {
        assertEquals(EarDetectionMedia.LEAVE, media(false, AccessoryState.Disconnected))
        assertEquals(EarDetectionMedia.LEAVE, media(false, AccessoryState.Unknown))
    }

    @Test
    fun anUnknownConnectionStateCountsAsConnected() {
        assertEquals(EarDetectionMedia.FOLLOW, media(null, AccessoryState.Music))
        assertEquals(EarDetectionMedia.FOLLOW, media(null, AccessoryState.Disconnected))
    }

    @Test
    fun handedOverToAnotherDeviceStaysQuietEvenWhileConnected() {
        assertEquals(EarDetectionMedia.FORGET, media(true, yielded = true))
        assertEquals(EarDetectionMedia.FORGET, media(null, yielded = true))
        assertEquals(EarDetectionMedia.FORGET, media(true, yielded = true, reconnecting = true))
    }
}
