package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import kotlin.math.abs

/**
 * With both buds out, what ear detection paused resumes only if one goes back in within this; the one place to change
 * it. Apple's value on the Mac, chosen by the owner on 2026-12-29 (first planned as 15 minutes), may change. A break
 * with one bud still in has no limit.
 */
internal const val RESUME_WITHIN_MS = 15_000L

/** Audio still connected this long after it connected is a return, not an attach that drops again. */
internal const val SPOT_HELD_AFTER_MS = 10_000L

/** The phone's own playback stays in the advert for a while after the buds come out (~18 s seen). */
internal const val ADVERT_SETTLE_MS = 30_000L

/** A link the AirPods ended this close to a bud going in, before or after, ended because it did (HCI 0x15). */
internal const val DROP_AT_PUT_IN_MS = 5_000L

/** Android's ACL disconnect reasons (hidden `BluetoothStatusCodes`). */
internal const val DISCONNECT_REASON_LOCAL_REQUEST = 1100
internal const val DISCONNECT_REASON_REMOTE_REQUEST = 1101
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
    /** When the buds last came out of AirPods whose audio was here, so when ear detection paused. */
    val outSince: Long? = null,
    /** Another device played or called on them since. */
    val usedElsewhere: Boolean = false,
    /** When the AirPods ended a link that had the audio, after a break. */
    val droppedAt: Long? = null,
    /** When a bud last went in, and whether ear detection had media paused then. */
    val putInAt: Long? = null,
    val pausedAtPutIn: Boolean = false
) {
    fun audioConnected() = copy(hadAudio = true)

    /**
     * The audio stayed connected for [SPOT_HELD_AFTER_MS]. With both buds still out that says nothing: the AirPods
     * dropped such a link as the buds went in (2026-12-29 20:49).
     */
    fun audioHeld(budsOut: Boolean) = if (budsOut) this else copy(lost = false)

    /** A bud went in. With the audio here the phone is back on the AirPods. */
    fun putIn(now: Long, paused: Boolean, audioHere: Boolean) =
        copy(putInAt = now, pausedAtPutIn = paused, lost = lost && !audioHere)

    /** Whether the AirPods dropped the phone as a bud went in, which [takeBack] treats like a timeout. */
    fun droppedAtPutIn(): Boolean {
        val dropped = droppedAt ?: return false
        val putIn = putInAt ?: return false
        return abs(dropped - putIn) < DROP_AT_PUT_IN_MS
    }

    fun takeBack() = copy(lost = true, droppedAt = null)

    /**
     * Anything but a timeout or the phone's own request means the AirPods or someone's choice ended the link, a
     * push by a third device included (HCI 0x14 reports as "unknown" here). The phone closing a link it just made
     * after a timeout (18:24:43 on 2026-12-29) keeps the place lost. The AirPods ending a link themselves only
     * counts if a bud is going in (see [droppedAtPutIn]).
     */
    fun disconnected(reason: Int, now: Long) = when (reason) {
        DISCONNECT_REASON_TIMEOUT -> copy(lost = lost || hadAudio)
        DISCONNECT_REASON_LOCAL_REQUEST -> if (lost) this else copy(hadAudio = false)
        DISCONNECT_REASON_REMOTE_REQUEST -> gone().copy(
            droppedAt = now.takeIf { (hadAudio || lost) && outSince != null },
            putInAt = putInAt,
            pausedAtPutIn = pausedAtPutIn
        )
        else -> gone()
    }

    /** The place is gone, but when the phone paused still counts. */
    private fun gone() = OwnSpot(outSince = outSince, usedElsewhere = usedElsewhere)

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

    fun withinResumeLimit(now: Long): Boolean {
        val since = outSince ?: return false
        return now - since < RESUME_WITHIN_MS
    }

    /** On a rejoin, another device having used the AirPods ends the pause too. */
    fun mayResumeAfterRejoin(now: Long) = withinResumeLimit(now) && !usedElsewhere
}

/*
 * The advert's state byte is a bit field: bits 2 and 3 count the connected devices, bits 0 and 1 say what plays
 * (silent, media, call, other call audio). As AirPods Pro 3 send it, in AccessoryState's upstream names:
 * - one device connected: Idle (0x04), Music (0x05), Call (0x06), Ringing (0x07)
 * - two devices connected: Unknown (0x08) while neither plays, "HangingUp" (0x09) for media
 * - none: Disconnected (0x00)
 * So Unknown and HangingUp mean no place is free. Proven from Apple's programs and seen on 2026-12-29.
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

/**
 * Whether a rejoin takes the AirPods over without playing: after a break too long to resume by itself, one squeeze
 * should still continue on the phone what ear detection [paused], unless another device used the AirPods since.
 */
internal fun claimsWithoutPlaying(rejoin: PutInRejoin, paused: Boolean, resumes: Boolean, usedElsewhere: Boolean) =
    rejoin == PutInRejoin.NORMAL && paused && !resumes && !usedElsewhere
