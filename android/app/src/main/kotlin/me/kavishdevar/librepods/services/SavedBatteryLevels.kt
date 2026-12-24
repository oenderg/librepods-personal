package me.kavishdevar.librepods.services

import android.content.SharedPreferences
import androidx.core.content.edit
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatterySource
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.isCurrent

internal const val BATTERY_PREFS = "airpods_battery"

/**
 * The last level of each part, for after a restart: the AirPods report the case, and an AirPod in the closed case, as
 * disconnected at 0% until the case itself sends a signal. Not in the Room database, whose version would have to change.
 */
internal class SavedBatteryLevels(private val prefs: SharedPreferences) {
    fun save(macAddress: MacAddress, batteries: Set<Battery>) {
        val changed = batteries.filter {
            it.isCurrent && it.level in 1..100 && it.level != prefs.getInt(key(macAddress, it.component), 0)
        }
        if (changed.isEmpty()) return
        prefs.edit { changed.forEach { putInt(key(macAddress, it.component), it.level) } }
    }

    /** [batteries] with the saved level of every part they don't have, as one that isn't current. */
    fun fillIn(macAddress: MacAddress, batteries: Set<Battery>): Set<Battery> {
        val known = batteries.filter { it.isCurrent || it.level > 0 }.toSet()
        val missing = BatteryComponent.entries - known.map { it.component }.toSet()
        val saved = missing.mapNotNull { component ->
            val level = prefs.getInt(key(macAddress, component), 0)
            if (level !in 1..100) return@mapNotNull null
            Battery(component, level, BatteryStatus.DISCONNECTED, BatterySource.AACP, timestamp = 0)
        }
        return batteries.filterNot { battery -> saved.any { it.component == battery.component } }.toSet() + saved
    }

    private fun key(macAddress: MacAddress, component: BatteryComponent) = "${macAddress.value}/${component.name}"
}

/** The level for one number that stands for the pair, such as on the Island. Null if neither AirPod's is current. */
internal fun Set<Battery>.lowestAirPod(): Int? = filter {
    (it.component == BatteryComponent.LEFT || it.component == BatteryComponent.RIGHT) && it.isCurrent && it.level > 0
}.minOfOrNull { it.level }

/** For LibrePods's notification, where an old level couldn't be told from a current one. */
internal fun Set<Battery>.currentLevels(): String =
    filter { it.isCurrent }.joinToString(" ") { "${it.component.name[0]}: ${it.level}%" }
