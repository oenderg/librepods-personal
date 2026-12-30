package me.kavishdevar.librepods.core.bluetooth.ble

import me.kavishdevar.librepods.core.bluetooth.MacAddress

// Batch results at least this long while the screen is off, so a pair advertising
// nearby (e.g. connected to another device) doesn't wake the phone several times a second.
private const val SCREEN_OFF_REPORT_DELAY_MS = 5_000L

// After this long without a current lid value, the next one is taken, whatever it says
private const val LID_FORGET_MS = 30_000L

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

/** Whether Apple's manufacturer data is a proximity message of an AirPod or of the case, the only ones read. */
internal fun isAirPodsOrCaseAdvert(data: ByteArray): Boolean =
    data.size > 2 && data[0] == 0x07.toByte() && (data[2] == 0x01.toByte() || data[2] == 0x06.toByte())

/**
 * Which adverts say something current about the lid of each pair. The lid byte has bit 3 set while closed and counts the
 * openings in bits 0 to 2, so count and lid together only go forward, around a circle of 16. Old signals arrive late,
 * also with a new time, and only this tells them apart. The count starts over with new sender addresses, which the two
 * AirPods take at about the same time.
 */
internal class LidOrder {
    private class Lid(var value: Int, var at: Long) {
        /** The address of each AirPod that the current count comes from, by whether it's the left one. */
        val senders = mutableMapOf<Boolean, MacAddress>()

        /** Addresses from before the count started over. */
        val replaced = LinkedHashSet<MacAddress>()
    }

    private val lids = mutableMapOf<MacAddress, Lid>()

    /** Whether [sender] is an address from before the count started over, so what it says is old. */
    @Synchronized
    fun isReplaced(pair: MacAddress, sender: MacAddress, heardAt: Long): Boolean {
        val lid = lids[pair] ?: return false
        return heardAt - lid.at < LID_FORGET_MS && sender in lid.replaced
    }

    /**
     * False if [byte] is old. Up to 7 steps ahead is newer, the rest of the circle isn't. A new address for an AirPod
     * that already has one starts the count over, the first address of the other AirPod has to fit it.
     */
    @Synchronized
    fun take(pair: MacAddress, sender: MacAddress, isLeft: Boolean, byte: Int, heardAt: Long): Boolean {
        val value = (byte and 0x07) * 2 + ((byte shr 3) and 0x01)
        val lid = lids[pair]
        if (lid == null || heardAt - lid.at >= LID_FORGET_MS) {
            lids[pair] = Lid(value, heardAt).also { it.senders[isLeft] = sender }
            return true
        }
        if (sender in lid.replaced) return false
        val isKnown = sender in lid.senders.values
        if (!isKnown && isLeft in lid.senders) {
            lid.replaced += lid.senders.values
            while (lid.replaced.size > MAX_REPLACED) lid.replaced.remove(lid.replaced.first())
            lid.senders.clear()
        } else if ((value - lid.value) and 0x0F > 7) {
            return false
        }
        lid.senders[isLeft] = sender
        lid.value = value
        lid.at = heardAt
        return true
    }

    private companion object {
        const val MAX_REPLACED = 8
    }
}
