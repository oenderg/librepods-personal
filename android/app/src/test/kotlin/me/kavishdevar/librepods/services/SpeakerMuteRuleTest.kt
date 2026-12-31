package me.kavishdevar.librepods.services

import android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE as DIRECTIONS
import android.media.AudioAttributes.USAGE_GAME as GAME
import android.media.AudioAttributes.USAGE_MEDIA as MEDIA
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

    /** When the speaker would be judged, asked every 10 ms with the playback [changes] seen by then. */
    private fun judgedAt(changes: List<Long>, usages: List<Int>?, games: Boolean = false, mutedAt: Long = 0L): Long {
        var now = changes.first()
        while (true) {
            val due = speakerDecisionAt(changes.first(), changes.last { it <= now }, mutedAt, usages, games)
            if (now >= due) return now
            now += 10
        }
    }

    /**
     * The leak of 2026-12-31 01:27, as milliseconds of that minute: a silent player, the audible one 1.1 s later, and
     * the takeover half a second after that.
     */
    @Test
    fun staysMutedUntilTheLateTakeover() {
        val changes = listOf(36_478L, 36_953L, 37_231L, 37_263L, 37_590L, 37_606L)
        val takeover = 38_061L
        assertTrue(judgedAt(changes, listOf(MEDIA)) > takeover)
    }

    @Test
    fun spokenDirectionsAreJudgedSoon() {
        assertEquals(10_500L, judgedAt(listOf(10_000L), listOf(DIRECTIONS)))
        // With a media player started too, the takeover may still come
        assertEquals(11_500L, judgedAt(listOf(10_000L), listOf(DIRECTIONS, MEDIA)))
    }

    @Test
    fun mediaWithoutASessionIsHeardAfterTheWait() {
        assertEquals(11_500L, judgedAt(listOf(10_000L), listOf(MEDIA)))
        // Can't tell what plays: wait as for media
        assertEquals(11_500L, judgedAt(listOf(10_000L), null))
    }

    @Test
    fun gamesWaitOnlyWhileTheyCanTakeOver() {
        assertEquals(10_500L, judgedAt(listOf(10_000L), listOf(GAME), games = false))
        assertEquals(11_500L, judgedAt(listOf(10_000L), listOf(GAME), games = true))
    }

    @Test
    fun constantPlaybackChangesOpenAfterFourSeconds() {
        val changes = (0..50).map { 10_000L + it * 200 }
        assertEquals(14_000L, judgedAt(changes, listOf(MEDIA)))
    }

    @Test
    fun aFreshMuteLeavesThePauseItsTime() {
        assertEquals(11_500L, judgedAt(listOf(10_000L), listOf(DIRECTIONS), mutedAt = 10_000L))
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
