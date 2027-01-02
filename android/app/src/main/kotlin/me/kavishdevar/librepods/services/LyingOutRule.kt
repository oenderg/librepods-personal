package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.devices.DeviceComponentState

/*
 * "Disconnect When Not Wearing" turns A2DP and HFP off, and once the link ends they go back on without Android
 * connecting. That doesn't stop the AirPods: 1.5 s after they ended a link, they connected again by themselves and
 * played the phone's sound from the table (2027-01-02). So with a bud lying out the profiles stay off for a while.
 * Only for a while, as a tap in Android's Bluetooth menu connects nothing meanwhile.
 */

/** How long after the last link, and after the last advert, the profiles stay off. */
internal const val LYING_OUT_QUIET_MS = 60_000L

/** How often a block looks at the link and the profiles. Where the buds are counts as soon as it is heard. */
internal const val LYING_OUT_CHECK_MS = 1_000L

/** Whether a link that ends with the audio off leaves it off: a bud out of the case, and none in an ear. */
internal fun staysOffAfterLinkEnd(
    buds: Set<DeviceComponentState>,
    earDetection: Boolean,
    disconnectWhenNotWearing: Boolean
) = earDetection && disconnectWhenNotWearing && buds.isNotEmpty() && !buds.anyInEar() && !bothInCase(buds)

/**
 * Whether a bud going in connects the audio because of the block it ends. Meanwhile the AirPods may have linked up
 * again and been refused the audio, which they just got before there were blocks. Idle while this phone has a link to
 * them means it is the one device on them (with two they say Unknown or HangingUp), yet the put-in rules leave Idle
 * alone, as they can't tell whose device that is.
 */
internal fun connectsAfterBlock(blocked: Boolean, linked: Boolean, advert: AccessoryState) =
    blocked && linked && advert == AccessoryState.Idle

/** What ends a block, besides LibrePods asking for the audio itself, a restart and unpairing. */
internal enum class BlockEnd(val why: String) {
    PUT_IN("a bud is in an ear"),
    IN_CASE("both buds are in the case"),
    SETTING_OFF("ear detection or Disconnect When Not Wearing is off"),
    TURNED_ON("something else turned it on"),
    QUIET("no link for ${LYING_OUT_QUIET_MS / 1000} s"),
    UNHEARD("nothing heard from the AirPods for ${LYING_OUT_QUIET_MS / 1000} s")
}

/** One pair's block since [startedAt]. All times are on the elapsedRealtime clock. */
internal class LyingOutBlock(private val startedAt: Long) {
    @Volatile private var linkSeenAt = startedAt

    /** A link to the AirPods is up, or has just ended: the quiet time starts again. */
    fun linked(now: Long) {
        linkSeenAt = now
    }

    /**
     * Why the block is over, or null while it goes on. [linked]: there is a link to the AirPods now, whoever made it.
     * [advertAt]: when their last advert came. [turnedOn]: A2DP or HFP is allowed again.
     */
    fun ends(
        now: Long,
        linked: Boolean,
        advertAt: Long,
        buds: Set<DeviceComponentState>,
        earDetection: Boolean,
        disconnectWhenNotWearing: Boolean,
        turnedOn: Boolean
    ): BlockEnd? {
        if (linked) linked(now)
        return when {
            buds.anyInEar() -> BlockEnd.PUT_IN
            bothInCase(buds) -> BlockEnd.IN_CASE
            !(earDetection && disconnectWhenNotWearing) -> BlockEnd.SETTING_OFF
            turnedOn -> BlockEnd.TURNED_ON
            now - linkSeenAt >= LYING_OUT_QUIET_MS -> BlockEnd.QUIET
            // A link without adverts: a bud going in would go unnoticed
            now - maxOf(advertAt, startedAt) >= LYING_OUT_QUIET_MS -> BlockEnd.UNHEARD
            else -> null
        }
    }
}
