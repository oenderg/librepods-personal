package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.DeviceComponentState

/*
 * "Connect when no other device is connected" brings LibrePods' own link up when the case opens, but leaves A2DP and
 * HFP off until the AirPods are used, or the phone's sound moves to buds still lying in the case (2026-12-27). Apple
 * does the same. What the AirPods say over that link decides: the advert calls a bud "in the case" only while it
 * charges.
 */

/** How long after a hold starts the AirPods may take to say where the buds are (11 s once, on 2026-12-30). */
internal const val HOLD_REPORT_TIMEOUT_MS = 15_000L

/** The AirPods can end the link as the case opens (HCI 0x14 on 2026-12-30): a failed connect is tried once more. */
internal const val HOLD_RETRY_DELAY_MS = 2_000L

/** Android's ACL disconnect reason for one it has no name for; HCI 0x14 (the AirPods making room) arrives as it. */
internal const val DISCONNECT_REASON_UNKNOWN = Int.MAX_VALUE

private fun Set<DeviceComponentState>.anyInEar() = any { it.status == ComponentStatus.IN_EAR }

/** Whether AirPods connected to as the case opens have their audio held back: not with a bud already in an ear. */
internal fun holdsAtCaseOpen(buds: Set<DeviceComponentState>) = !buds.anyInEar()

/** A bud asleep in the case reports as disconnected. */
internal fun bothInCase(buds: Set<DeviceComponentState>) = buds.isNotEmpty() &&
    buds.all { it.status == ComponentStatus.IN_CASE || it.status == ComponentStatus.DISCONNECTED }

internal enum class HeldAudio {
    /** Keep holding it back. */
    HOLD,

    /** End the hold and connect it. */
    UP,

    /** End the hold without connecting: the next lid opening, put-in or tap brings it. */
    LEAVE
}

/** Nothing better is known: up, so the user isn't left without audio, unless the buds are known to lie in the case. */
private fun withoutWord(advert: Set<DeviceComponentState>) = if (bothInCase(advert)) HeldAudio.LEAVE else HeldAudio.UP

/**
 * What becomes of held audio, beyond what the put-in rules do themselves.
 *
 * [buds]: where the buds are, from the AirPods once [reported], from the advert before that. [advert]: where the last
 * advert put them. [putInExpected]: they were seen with no bud in an ear, so one going in is a put-in, which the
 * ear detection rules handle (and leave alone while another device has the AirPods). [late]:
 * [HOLD_REPORT_TIMEOUT_MS] is over.
 */
internal fun caseOpenAudio(
    buds: Set<DeviceComponentState>,
    reported: Boolean,
    advert: Set<DeviceComponentState>,
    earDetection: Boolean,
    disconnectWhenNotWearing: Boolean,
    putInExpected: Boolean,
    late: Boolean
): HeldAudio = when {
    buds.anyInEar() -> if (earDetection && putInExpected) HeldAudio.HOLD else HeldAudio.UP
    // With ear detection or Disconnect When Not Wearing off nothing waits for the ear, so out of the case is enough
    reported -> if (!(earDetection && disconnectWhenNotWearing) && buds.any { it.status == ComponentStatus.OUT_OF_EAR }) {
        HeldAudio.UP
    } else {
        HeldAudio.HOLD
    }
    late -> withoutWord(advert)
    else -> HeldAudio.HOLD
}

/**
 * Whether a control link that failed is tried once more: only while the AirPods still say nothing is connected to
 * them, and not after they ended a link to make room for another device.
 */
internal fun retriesHeldConnect(state: AccessoryState, dropReason: Int?) =
    state == AccessoryState.Disconnected && dropReason != DISCONNECT_REASON_UNKNOWN

/** What becomes of held audio once the control link has failed for good. Without a retry the phone stays away. */
internal fun afterFailedConnect(retried: Boolean, advert: Set<DeviceComponentState>) =
    if (retried) withoutWord(advert) else HeldAudio.LEAVE

/** Whether media starting on the phone may take these AirPods over: not held ones with no bud in an ear. */
internal fun mayClaimFor(held: Boolean, buds: Set<DeviceComponentState>) = !held || buds.anyInEar()
