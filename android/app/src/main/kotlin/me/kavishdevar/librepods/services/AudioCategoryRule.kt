package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.bluetooth.aacp.packet.SmartRoutingPayloads

/**
 * What this phone tells the other devices on the AirPods it plays. [gaveUp]: they're handed to another device, or
 * released because the buds came out. [inCall]: a phone or internet call is on, which pauses media without making the
 * AirPods free.
 */
internal fun audioCategory(gaveUp: Boolean, inCall: Boolean, playing: Boolean): Int = when {
    gaveUp -> SmartRoutingPayloads.CATEGORY_NONE
    inCall -> SmartRoutingPayloads.CATEGORY_CALL
    playing -> SmartRoutingPayloads.CATEGORY_MEDIA
    else -> SmartRoutingPayloads.CATEGORY_NONE
}
