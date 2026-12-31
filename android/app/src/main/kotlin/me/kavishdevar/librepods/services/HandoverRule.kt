package me.kavishdevar.librepods.services

/**
 * Whether another device still has the AirPods this phone handed over, so that buds going out or in are none of the
 * phone's business. [peers]: the addresses the AirPods last listed; the handed-over mark alone outlives a device that
 * left. Nothing listed yet counts as still there.
 */
internal fun isHandedOver(yielded: Boolean, peers: List<String>, localMac: String?): Boolean =
    yielded && (localMac == null || peers.isEmpty() || peers.any { !it.equals(localMac, ignoreCase = true) })

/** Whether a device other than this phone is among the [peers] the AirPods listed. */
internal fun sharesThem(peers: List<String>, localMac: String?): Boolean =
    localMac != null && peers.any { !it.equals(localMac, ignoreCase = true) }

/** How long after LibrePods asks for audio, or a profile then connects, Android may still make the AirPods active. */
internal const val AUTOMATIC_ACTIVATION_MS = 10_000L

/**
 * Whether Android made the AirPods the active device by itself, finishing audio LibrePods asked for, rather than the
 * user picking them. [requestedAt]: when LibrePods last asked for their audio, null if it didn't. [connectedAt]: when
 * A2DP or HFP to them last connected. Android activates them as each profile comes up, so a connect that followed the
 * request restarts the wait.
 */
internal fun isAutomaticActivation(now: Long, requestedAt: Long?, connectedAt: Long?): Boolean {
    if (requestedAt == null) return false
    val since = connectedAt?.takeIf { it - requestedAt in 0 until AUTOMATIC_ACTIVATION_MS } ?: requestedAt
    return now - since < AUTOMATIC_ACTIVATION_MS
}
