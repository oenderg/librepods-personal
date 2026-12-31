package me.kavishdevar.librepods.services

/** After a takeover, how long the speaker stays muted while the media is still on it. */
internal const val AIRPODS_ROUTE_TIMEOUT_MS = 5_000L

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
