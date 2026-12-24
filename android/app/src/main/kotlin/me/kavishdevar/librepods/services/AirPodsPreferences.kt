package me.kavishdevar.librepods.services

import android.content.SharedPreferences
import androidx.core.content.edit

/** What LibrePods keeps for all AirPods. Not in the Room database, whose version would have to change. */
internal data class AirPodsPreferences(
    val chargingNotifications: Boolean = false,
) {
    /** Only writes what differs from [old]. */
    fun save(prefs: SharedPreferences, old: AirPodsPreferences) {
        if (this == old) return
        prefs.edit {
            if (chargingNotifications != old.chargingNotifications) putBoolean(CHARGING_NOTIFICATIONS, chargingNotifications)
        }
    }

    companion object {
        const val FILE = "airpods_common"
        private const val CHARGING_NOTIFICATIONS = "charging_notifications"

        fun read(prefs: SharedPreferences) = AirPodsPreferences(
            chargingNotifications = prefs.getBoolean(CHARGING_NOTIFICATIONS, false),
        )
    }
}
