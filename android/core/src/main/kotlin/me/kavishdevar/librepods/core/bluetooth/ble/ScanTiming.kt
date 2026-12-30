package me.kavishdevar.librepods.core.bluetooth.ble

import me.kavishdevar.librepods.core.bluetooth.MacAddress

// Batch results at least this long while the screen is off, so a pair advertising
// nearby (e.g. connected to another device) doesn't wake the phone several times a second.
private const val SCREEN_OFF_REPORT_DELAY_MS = 5_000L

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
