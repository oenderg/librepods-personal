package me.kavishdevar.librepods.ui.alerts

import android.app.PendingIntent
import androidx.annotation.DrawableRes
import me.kavishdevar.librepods.ui.ListeningMode

/** What the host app does when an alert is used. */
interface LiveAlertIntents {
    /** For the status bar, in one color. */
    @get:DrawableRes
    val smallIcon: Int

    /** Opens the app on this pair's page. */
    fun open(device: AlertDevice): PendingIntent

    fun setMode(device: AlertDevice, mode: ListeningMode): PendingIntent

    /** Takes the AirPods back after they moved away. */
    fun undo(device: AlertDevice): PendingIntent

    /** The Connect button of the open case. */
    fun connect(device: AlertDevice): PendingIntent

    /**
     * The open case's banner was swiped away, or went with the screen. [notification] names it, for
     * [LiveAlerts.dismissed]: this also comes late, after a newer alert took its place.
     */
    fun dismissed(device: AlertDevice, notification: Int): PendingIntent
}
