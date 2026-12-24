package me.kavishdevar.librepods.services

import android.content.SharedPreferences
import androidx.core.content.edit
import me.kavishdevar.librepods.ui.HeartRateBackground

/** What LibrePods keeps for all AirPods. Not in the Room database, whose version would have to change. */
internal data class AirPodsPreferences(
    val chargingNotifications: Boolean = false,
    /** The general switch: while it's off, nothing measures. */
    val measureHeartRate: Boolean = false,
    val heartRateBackground: HeartRateBackground = HeartRateBackground.Off,
    /** Only does something with the permission for Health Connect. */
    val saveToHealthConnect: Boolean = true,
    val allowAppsToMeasure: Boolean = false,
) {
    /** Only writes what differs from [old]. */
    fun save(prefs: SharedPreferences, old: AirPodsPreferences) {
        if (this == old) return
        prefs.edit {
            if (chargingNotifications != old.chargingNotifications) putBoolean(CHARGING_NOTIFICATIONS, chargingNotifications)
            if (measureHeartRate != old.measureHeartRate) putBoolean(MEASURE_HEART_RATE, measureHeartRate)
            if (heartRateBackground != old.heartRateBackground) putString(HEART_RATE_BACKGROUND, heartRateBackground.key)
            if (saveToHealthConnect != old.saveToHealthConnect) putBoolean(SAVE_TO_HEALTH_CONNECT, saveToHealthConnect)
            if (allowAppsToMeasure != old.allowAppsToMeasure) putBoolean(ALLOW_APPS_TO_MEASURE, allowAppsToMeasure)
        }
    }

    companion object {
        const val FILE = "airpods_common"
        private const val CHARGING_NOTIFICATIONS = "charging_notifications"
        private const val MEASURE_HEART_RATE = "measure_heart_rate"
        private const val HEART_RATE_BACKGROUND = "heart_rate_background"
        private const val SAVE_TO_HEALTH_CONNECT = "save_to_health_connect"
        private const val ALLOW_APPS_TO_MEASURE = "allow_apps_to_measure"

        /** [saveToHealthConnect] counts until the user has decided. */
        fun read(prefs: SharedPreferences, saveToHealthConnect: Boolean = true) = AirPodsPreferences(
            chargingNotifications = prefs.getBoolean(CHARGING_NOTIFICATIONS, false),
            measureHeartRate = prefs.getBoolean(MEASURE_HEART_RATE, false),
            heartRateBackground = HeartRateBackground.fromKey(prefs.getString(HEART_RATE_BACKGROUND, null)),
            saveToHealthConnect = prefs.getBoolean(SAVE_TO_HEALTH_CONNECT, saveToHealthConnect),
            allowAppsToMeasure = prefs.getBoolean(ALLOW_APPS_TO_MEASURE, false),
        )

        /**
         * The alert used to measure by itself. Call this for a pair that has it on: it keeps working, until the user
         * decides about measuring themself.
         */
        fun keepAlertWorking(prefs: SharedPreferences) {
            if (prefs.contains(MEASURE_HEART_RATE)) return
            prefs.edit {
                putBoolean(MEASURE_HEART_RATE, true)
                putString(HEART_RATE_BACKGROUND, HeartRateBackground.Always.key)
            }
        }
    }
}
