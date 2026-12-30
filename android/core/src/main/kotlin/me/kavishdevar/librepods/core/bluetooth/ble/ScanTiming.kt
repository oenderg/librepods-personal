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

/**
 * Which adverts say something current about the lid of each pair. Its lid byte has bit 3 set while closed and counts the
 * openings in bits 0 to 2, so count and lid together only go forward, around a circle of 16. Old signals arrive late,
 * also with a new time, and only this tells them apart.
 */
internal class LidOrder {
    private class Heard(val value: Int, val at: Long)

    private val heard = mutableMapOf<MacAddress, Heard>()

    /** False if [lid] is older than what was taken before: up to 7 steps ahead is newer, the rest of the circle isn't. */
    @Synchronized
    fun take(pair: MacAddress, lid: Int, heardAt: Long): Boolean {
        val value = (lid and 0x07) * 2 + ((lid shr 3) and 0x01)
        val before = heard[pair]
        if (before != null && heardAt - before.at < LID_FORGET_MS && (value - before.value) and 0x0F > 7) return false
        heard[pair] = Heard(value, heardAt)
        return true
    }
}
