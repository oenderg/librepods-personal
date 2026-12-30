package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes

/** What some settings need from Android before they do anything. */
enum class AppPermission(@param:StringRes val hint: Int) {
    Phone(R.string.lpui_needs_phone),
    Notifications(R.string.lpui_needs_notifications),
    DisplayOverApps(R.string.lpui_needs_display_over_apps),

    /** Writing heart rate values. */
    HealthConnect(R.string.lpui_needs_health_connect),

    /** Notifications and, from Android 16, live updates. */
    LiveAlerts(R.string.lpui_needs_live_alerts),

    /** [DisplayOverApps], or the host's accessibility service instead. */
    DisplayCard(R.string.lpui_needs_display_over_apps),
}

/**
 * A switch that needs a permission. It only shows on if it's [on] and the permission [isGranted]. The setting itself
 * stays on without it, so the switch turns on by itself once the permission is there.
 */
internal class PermissionSwitch(private val on: Boolean, private val isGranted: Boolean) {
    val checked: Boolean get() = on && isGranted

    /** Turned on, but the permission was declined or removed. */
    val isMissing: Boolean get() = on && !isGranted

    fun tap(change: (Boolean) -> Unit, ask: () -> Unit) {
        when {
            isGranted -> change(!on)
            else -> {
                if (!on) change(true)
                ask()
            }
        }
    }
}
