package me.kavishdevar.librepods.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import me.kavishdevar.librepods.services.LibrePodsService

/** The buttons of the alerts around the camera. */
class LiveAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        LibrePodsService.instance?.alerts?.onAction(intent)
    }
}
