package me.kavishdevar.librepods.core.bluetooth.ble

/** Which AirPods a proximity advert says are in an ear. */
internal data class WornBuds(val left: Boolean, val right: Boolean)

/**
 * Reads the ear bits of the [status] byte. Which of the two is the left one depends on the primary AirPod (bit 5) and
 * on whether the sender is in the case (bit 6). An AirPod that charges is in the case, so never in an ear.
 */
internal fun wornBuds(status: Int, leftCharging: Boolean, rightCharging: Boolean): WornBuds {
    val primaryLeft = status and 0x20 != 0
    val senderInCase = status and 0x40 != 0
    val flipped = !primaryLeft xor senderInCase
    return WornBuds(
        left = status and (if (flipped) 0x08 else 0x02) != 0 && !leftCharging,
        right = status and (if (flipped) 0x02 else 0x08) != 0 && !rightCharging,
    )
}
