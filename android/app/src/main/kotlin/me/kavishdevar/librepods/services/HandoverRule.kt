package me.kavishdevar.librepods.services

/**
 * Whether another device still has the AirPods this phone handed over, so that buds going out or in are none of the
 * phone's business. [peers]: the addresses the AirPods last listed; the handed-over mark alone outlives a device that
 * left. Nothing listed yet counts as still there.
 */
internal fun isHandedOver(yielded: Boolean, peers: List<String>, localMac: String?): Boolean =
    yielded && (localMac == null || peers.isEmpty() || peers.any { !it.equals(localMac, ignoreCase = true) })
