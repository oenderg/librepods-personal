package me.kavishdevar.librepods.services

import android.media.AudioAttributes

/** After a takeover, how long the speaker stays muted while the media is still on it. */
internal const val AIRPODS_ROUTE_TIMEOUT_MS = 5_000L

// How long after the last playback change what plays on the muted speaker is judged
private const val SOUND_SETTLE_MS = 500L
// The takeover for media comes late: an app can start a silent player, the audible one a second later, and its media
// session half a second after that (2026-12-31 01:27)
private const val MEDIA_SETTLE_MS = 1_500L
// Constant playback changes don't put it off longer than this
private const val SETTLE_LIMIT_MS = 4_000L
// Right after a mute, the pause LibrePods sent can still be on its way
private const val JUST_MUTED_MS = 1_500L

/** Whether LibrePods may still take the AirPods over for a player of [usage]; [games]: the games & social apps switch. */
private fun mayBeTakenOver(usage: Int, games: Boolean) =
    usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_UNKNOWN ||
        (usage == AudioAttributes.USAGE_GAME && games)

/**
 * From when what plays on the muted speaker may be judged: the takeover rule needs its time first.
 * [firstChangeAt] and [lastChangeAt]: the playback changes waited for so far. [startedUsages]: of the players that are
 * started now, muted or not, null if that can't be told. Sound that is never taken over by its usage, such as spoken
 * directions, is judged sooner.
 */
internal fun speakerDecisionAt(
    firstChangeAt: Long,
    lastChangeAt: Long,
    mutedAt: Long,
    startedUsages: Collection<Int>?,
    gamesTakeOver: Boolean,
): Long {
    val takeoverPossible = startedUsages?.any { mayBeTakenOver(it, gamesTakeOver) } ?: true
    val settled = lastChangeAt + if (takeoverPossible) MEDIA_SETTLE_MS else SOUND_SETTLE_MS
    return maxOf(minOf(settled, firstChangeAt + SETTLE_LIMIT_MS), mutedAt + JUST_MUTED_MS)
}

/** What becomes of the volume the speaker had before LibrePods muted it for a handover. */
internal enum class SpeakerRestore { NOTHING_SAVED, LATER, FORGET, NOW }

/**
 * [saved]: the volume from before the mute, negative if there is none. [current]: the speaker's volume now, null if it
 * can't be read. [handedOver] while another device has the AirPods. [airPodsComing] while they are about to take the
 * media over, which is then still [onSpeaker] for a moment.
 */
internal fun speakerRestore(
    saved: Int,
    current: Int?,
    handedOver: Boolean,
    onSpeaker: Boolean,
    airPodsComing: Boolean,
): SpeakerRestore = when {
    saved < 0 -> SpeakerRestore.NOTHING_SAVED
    handedOver -> SpeakerRestore.LATER
    current == null -> SpeakerRestore.LATER
    // Turned up meanwhile: that is what the owner wants now
    current > 0 -> SpeakerRestore.FORGET
    onSpeaker && airPodsComing -> SpeakerRestore.LATER
    else -> SpeakerRestore.NOW
}

/**
 * Whether the muted speaker opens for what plays: only for sound LibrePods doesn't take the AirPods over for, such as
 * spoken directions. Asked once the takeover rule had its time, so a handover still held means it didn't, unless a
 * takeover is still on its way ([takeoverPending]).
 */
internal fun opensSpeakerForSound(handedOver: Boolean, takeoverPending: Boolean, playing: Boolean) =
    handedOver && !takeoverPending && playing
