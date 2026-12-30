package me.kavishdevar.librepods.core.bluetooth.ble

import me.kavishdevar.librepods.core.bluetooth.MacAddress

// Batch results at least this long while the screen is off, so a pair advertising
// nearby (e.g. connected to another device) doesn't wake the phone several times a second.
private const val SCREEN_OFF_REPORT_DELAY_MS = 5_000L

// A sender not heard for this long is forgotten: what it says next is its first value
private const val LID_FORGET_MS = 30_000L

// For this long after an AirPod in the case said open, one without that knowledge doesn't close the lid
private const val LID_STILL_OPEN_MS = 3_000L

// The old default and the steps below it
private const val AT_ONCE_UP_TO_MS = 250L

/**
 * The report delay the user's setting stands for. Android delivers up to about 3 s late whatever small delay is asked
 * for, so up to 250 ms means each result at once.
 */
fun chosenReportDelay(saved: Long): Long = if (saved <= AT_ONCE_UP_TO_MS) 0 else saved

internal fun scanReportDelay(saved: Long, screenOff: Boolean): Long =
    if (screenOff) maxOf(saved, SCREEN_OFF_REPORT_DELAY_MS) else chosenReportDelay(saved)

/** Whether an advert is at least as new as every one applied before for its pair. */
internal class NewestAdvert {
    private val heard = mutableMapOf<MacAddress, Long>()

    @Synchronized
    fun take(pair: MacAddress, heardAt: Long): Boolean {
        if (heardAt < (heard[pair] ?: heardAt)) return false
        heard[pair] = heardAt
        return true
    }
}

/**
 * What adverts say about the lid of each pair. The lid byte has bit 3 set while closed and counts the openings in bits 0
 * to 2. Each AirPod counts for itself and takes new addresses when it likes, so there is one order per sender address:
 * the lid changes only as a sender steps forward, up to 7 steps around a circle of 16, or says its first. A repeat or an
 * old value changes nothing, so an AirPod still saying closed can't undo the other one's open.
 */
internal class LidOrder {
    private class Heard(var value: Int, var at: Long)

    private val senders = mutableMapOf<MacAddress, Heard>()

    /** When an AirPod that knows of the case last said open, by pair. */
    private val saidOpen = mutableMapOf<MacAddress, Long>()

    /**
     * Whether this advert opens (true) or closes (false) the lid, or null if it changes nothing. [fromCase] with an
     * AirPod charging: without one the advert doesn't know the count, and says closed.
     */
    @Synchronized
    fun read(pair: MacAddress, sender: MacAddress, byte: Int, fromCase: Boolean, heardAt: Long): Boolean? {
        if (!fromCase) {
            // Taking one AirPod out: the one still in the case knows better
            val open = saidOpen[pair]
            return if (open != null && heardAt - open < LID_STILL_OPEN_MS) null else false
        }
        senders.values.removeAll { heardAt - it.at >= LID_FORGET_MS }
        val value = (byte and 0x07) * 2 + ((byte shr 3) and 0x01)
        val isOpen = byte and 0x08 == 0
        val before = senders[sender]
        val step = before == null || (value - before.value) and 0x0F in 1..7
        if (before != null) {
            before.at = heardAt
            if (step) before.value = value
            if (!step && value != before.value) return null
        } else {
            if (senders.size >= MAX_SENDERS) senders.remove(senders.minBy { it.value.at }.key)
            senders[sender] = Heard(value, heardAt)
        }
        if (isOpen) saidOpen[pair] = heardAt else if (step) saidOpen.remove(pair)
        return isOpen.takeIf { step }
    }

    private companion object {
        const val MAX_SENDERS = 8
    }
}
