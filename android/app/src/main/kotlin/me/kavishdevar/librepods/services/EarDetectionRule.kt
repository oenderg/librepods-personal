package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState

/** What ear detection may do with the phone's media when a bud goes in or out. */
internal enum class EarDetectionMedia {
    /** The AirPods' audio is here: pause and play. */
    FOLLOW,

    /** LibrePods is still connecting the audio for a put-in: nothing now, the play follows once it's connected. */
    WAIT,

    /** The audio isn't here, and no other device is known to have them: neither pause nor play. */
    LEAVE,

    /** Another device has them: neither pause nor play, and don't resume what ear detection paused earlier. */
    FORGET
}

/**
 * [audioConnected]: A2DP or HFP to this phone, null while unknown, which counts as connected. [yielded]: still
 * connected, but handed over to another device, so the ears are listening to that one. [reconnecting]: this put-in,
 * or an earlier one still under way, is making LibrePods connect the audio. [accessoryState]: what the AirPods advertise over BLE.
 */
internal fun earDetectionMedia(
    audioConnected: Boolean?,
    yielded: Boolean,
    reconnecting: Boolean,
    accessoryState: AccessoryState
): EarDetectionMedia = when {
    yielded -> EarDetectionMedia.FORGET
    audioConnected != false -> EarDetectionMedia.FOLLOW
    // Also the second bud going in before the first one's connect is up: the AirPods may already look in use.
    reconnecting -> EarDetectionMedia.WAIT
    // Losing the link alone doesn't count: the AirPods drop it ~40 s after both come out, and putting them back in
    // must still resume when this phone reconnects.
    accessoryState == AccessoryState.Disconnected || accessoryState == AccessoryState.Unknown -> EarDetectionMedia.LEAVE
    else -> EarDetectionMedia.FORGET
}
