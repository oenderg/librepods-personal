package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState

/** What ear detection paused resumes on a rejoin only if the buds were out for less than this. */
internal const val RESUME_WITHIN_MS = 15 * 60_000L

/** Audio still connected this long after it connected is a return, not an attach that drops again. */
internal const val SPOT_HELD_AFTER_MS = 10_000L

/** The phone's own playback stays in the advert for a while after the buds come out (~18 s seen). */
internal const val ADVERT_SETTLE_MS = 30_000L

/** Android's ACL disconnect reasons (hidden `BluetoothStatusCodes`). */
internal const val DISCONNECT_REASON_LOCAL_REQUEST = 1100
internal const val DISCONNECT_REASON_TIMEOUT = 1104

/**
 * This phone's own place on one pair of AirPods. They hold two devices, and they drop a phone whose buds stay out
 * for a few minutes; the phone may take that place back, but not one it gave up or was pushed out of. Kept in
 * memory, past the disconnect that clears everything else about the AirPods.
 */
internal data class OwnSpot(
    /** A2DP or HFP to the AirPods connected on this link. */
    val hadAudio: Boolean = false,
    /** A link with audio ended in a timeout, and the phone hasn't been back on them since. */
    val lost: Boolean = false,
    /** When the buds came out of AirPods whose audio was here. */
    val outSince: Long? = null,
    /** Another device played or called on them since. */
    val usedElsewhere: Boolean = false
) {
    fun audioConnected() = copy(hadAudio = true)

    /** The audio stayed connected for [SPOT_HELD_AFTER_MS]. */
    fun audioHeld() = copy(lost = false)

    /**
     * Anything but a timeout or the phone's own request means the AirPods or someone's choice ended the link, a
     * push by a third device included (HCI 0x14 reports as "unknown" here). The phone closing a link it just made
     * after a timeout (18:24:43 on 2026-12-29) keeps the place lost.
     */
    fun disconnected(reason: Int) = when (reason) {
        DISCONNECT_REASON_TIMEOUT -> copy(lost = lost || hadAudio)
        DISCONNECT_REASON_LOCAL_REQUEST -> if (lost) this else copy(hadAudio = false)
        else -> OwnSpot()
    }

    /**
     * Both buds came out. Without the audio here the phone paused nothing just now, so the time it did stands.
     * [handedOver]: another device has them already.
     */
    fun budsOut(now: Long, audioHere: Boolean, handedOver: Boolean) =
        if (audioHere) copy(outSince = now, usedElsewhere = handedOver) else this

    fun usedByAnother() = copy(usedElsewhere = true)

    /**
     * An advert changing from [old] to [new] while this phone has no audio on them. [old] counts too: a device that
     * started playing right after the buds came out only shows as a change when it stops.
     */
    fun advertChanged(old: AccessoryState, new: AccessoryState, now: Long): OwnSpot {
        val since = outSince ?: return this
        if (now - since < ADVERT_SETTLE_MS) return this
        return if (old.showsUse() || new.showsUse()) usedByAnother() else this
    }

    fun mayResume(now: Long): Boolean {
        val since = outSince ?: return false
        return !usedElsewhere && now - since < RESUME_WITHIN_MS
    }
}

/*
 * The advert's state byte, as AirPods Pro 3 send it:
 * - one device connected: Idle (0x04), Music (0x05) while it plays, presumably Call (0x06) and Ringing (0x07)
 * - two devices connected: Unknown (0x08) while neither plays, "HangingUp" (0x09) while one does
 * - none: Disconnected (0x00)
 * So Unknown and HangingUp mean no place is free. Seen on 2026-12-29; other models may differ.
 */
private fun AccessoryState.showsUse() =
    this == AccessoryState.Music || this == AccessoryState.Call || this == AccessoryState.Ringing ||
        this == AccessoryState.HangingUp

internal enum class PutInRejoin {
    /** No place of the phone's to take back: the usual put-in rules decide. */
    NOT_OURS,

    /** Connect as any put-in does. */
    NORMAL,

    /** Connect, leaving the phone's sound on the speaker: another device is playing. */
    HANDED_OVER,

    /** Connecting would push another device off. */
    BOTH_SPOTS_TAKEN
}

/**
 * A bud went in while this phone has no audio on the AirPods. [lost]: [OwnSpot.lost]. [connectWhenAlone]: the
 * "Connect when no other device is connected" setting.
 */
internal fun putInRejoin(lost: Boolean, advert: AccessoryState, connectWhenAlone: Boolean): PutInRejoin = when {
    !lost -> PutInRejoin.NOT_OURS
    advert == AccessoryState.Disconnected -> if (connectWhenAlone) PutInRejoin.NORMAL else PutInRejoin.NOT_OURS
    advert == AccessoryState.Idle -> PutInRejoin.NORMAL
    advert == AccessoryState.Music -> PutInRejoin.HANDED_OVER
    else -> PutInRejoin.BOTH_SPOTS_TAKEN
}
