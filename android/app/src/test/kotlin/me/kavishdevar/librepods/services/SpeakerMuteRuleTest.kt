package me.kavishdevar.librepods.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerMuteRuleTest {
    private fun restore(
        saved: Int = 50,
        current: Int? = 0,
        handedOver: Boolean = false,
        onSpeaker: Boolean = true,
        airPodsComing: Boolean = false,
    ) = speakerRestore(saved, current, handedOver, onSpeaker, airPodsComing)

    @Test
    fun nothingToDoWithoutASavedVolume() {
        assertEquals(SpeakerRestore.NOTHING_SAVED, restore(saved = -1))
    }

    @Test
    fun mutedWhileAnotherDeviceHasThem() {
        assertEquals(SpeakerRestore.LATER, restore(handedOver = true))
        assertEquals(SpeakerRestore.LATER, restore(handedOver = true, onSpeaker = false))
    }

    @Test
    fun givenBackOnceNothingTakesTheMedia() {
        assertEquals(SpeakerRestore.NOW, restore())
    }

    @Test
    fun aTakeoverKeepsItMutedUntilTheMediaHasLeftTheSpeaker() {
        assertEquals(SpeakerRestore.LATER, restore(airPodsComing = true))
        assertEquals(SpeakerRestore.NOW, restore(onSpeaker = false, airPodsComing = true))
    }

    @Test
    fun aVolumeTurnedUpMeanwhileStays() {
        assertEquals(SpeakerRestore.FORGET, restore(current = 12))
        assertEquals(SpeakerRestore.FORGET, restore(current = 12, airPodsComing = true))
    }

    @Test
    fun keptWhileTheSpeakerCantBeRead() {
        assertEquals(SpeakerRestore.LATER, restore(current = null, onSpeaker = false))
    }

    @Test
    fun onlySoundThatDoesntTakeThemOverOpensTheSpeaker() {
        assertTrue(opensSpeakerForSound(handedOver = true, takeoverPending = false, playing = true))
        // Taken over: the handover is gone
        assertFalse(opensSpeakerForSound(handedOver = false, takeoverPending = false, playing = true))
        assertFalse(opensSpeakerForSound(handedOver = true, takeoverPending = true, playing = true))
        assertFalse(opensSpeakerForSound(handedOver = true, takeoverPending = false, playing = false))
    }
}
