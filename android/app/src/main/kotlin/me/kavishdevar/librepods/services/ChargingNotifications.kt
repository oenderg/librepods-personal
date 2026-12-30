package me.kavishdevar.librepods.services

import android.content.SharedPreferences
import androidx.core.content.edit
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatterySource
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import me.kavishdevar.librepods.core.devices.isCurrent

internal enum class ChargingNotice { AirPodsLow, CaseLow, FullyCharged }

/**
 * Decides when to notify about the batteries: AirPods in an ear at 20% and 10%, the case at 20%, and both AirPods full.
 * Each once, until that part was charged or used in between. What was said is saved, so a restart doesn't repeat it.
 * Levels that aren't current never count.
 *
 * A low battery warning counts as said only once it was shown: until then every change offers it again, with the level
 * of that moment.
 */
internal class ChargingNotifications(
    private val prefs: SharedPreferences,
    private val isOn: () -> Boolean,
    /** Replaces an earlier one of the same kind. Calls [said] once it's shown, which may be later or never. */
    private val show: (MacAddress, ChargingNotice, level: Int, said: () -> Unit) -> Unit,
    private val hide: (MacAddress, ChargingNotice) -> Unit,
) {
    /** Call this when a level, an ear or the setting changed. */
    @Synchronized
    fun update(macAddress: MacAddress, batteries: Set<Battery>, places: Set<DeviceComponentState>) {
        val memory = Memory(macAddress)
        if (!isOn()) {
            if (memory.isEmpty) return
            memory.forget()
            ChargingNotice.entries.forEach { hide(macAddress, it) }
            return
        }
        val current = batteries.filter { it.isCurrent }
        val (case, airPods) = current.partition { it.component == BatteryComponent.CASE }
        fun placeOf(battery: Battery) = places.firstOrNull { it.component.name == battery.component.name }?.status

        updateAirPodsLow(macAddress, memory, airPods, worn = airPods.filter { placeOf(it) == ComponentStatus.IN_EAR && !it.isCharging })
        case.forEach { updateCaseLow(macAddress, memory, it) }
        updateFull(
            macAddress = macAddress,
            memory = memory,
            airPods = airPods,
            isUsed = airPods.any { placeOf(it) == ComponentStatus.IN_EAR || it.level < OPTIMIZED_LIMIT - TICKS },
            isFull = isWholePair(airPods) && airPods.all { it.isFull && it.isInCase(placeOf(it)) },
        )
    }

    /** Whether a warning that had to wait is still worth showing. */
    fun isStillLow(notice: ChargingNotice, batteries: Set<Battery>, places: Set<DeviceComponentState>): Boolean {
        val current = batteries.filter { it.isCurrent && !it.isCharging }
        return when (notice) {
            ChargingNotice.AirPodsLow -> current.any { battery ->
                battery.component != BatteryComponent.CASE && battery.level <= LOW &&
                    places.any { it.component.name == battery.component.name && it.status == ComponentStatus.IN_EAR }
            }

            ChargingNotice.CaseLow -> current.any { it.component == BatteryComponent.CASE && it.level <= LOW }
            ChargingNotice.FullyCharged -> false
        }
    }

    private fun updateAirPodsLow(macAddress: MacAddress, memory: Memory, airPods: List<Battery>, worn: List<Battery>) {
        val saidBefore = airPods.filter { memory.low(it.component) != 0 }
        airPods.forEach { it.noticeCharged(memory) }

        val due = worn.filter { battery ->
            val said = memory.low(battery.component)
            battery.step != 0 && (said == 0 || battery.step < said)
        }
        if (due.isNotEmpty()) {
            val step = due.minOf { it.step }
            // One for the pair: the other AirPod may have been first
            val isSaid = (worn - due.toSet()).any { memory.low(it.component) in 1..step }
            val said = { due.forEach { memory.setLow(it.component, it.step) } }
            if (isSaid) said() else show(macAddress, ChargingNotice.AirPodsLow, worn.minOf { it.level }, said)
        } else if (saidBefore.isNotEmpty() && saidBefore.all { it.isCharging || memory.low(it.component) == 0 }) {
            hide(macAddress, ChargingNotice.AirPodsLow)
        }
    }

    private fun updateCaseLow(macAddress: MacAddress, memory: Memory, case: Battery) {
        val saidBefore = memory.low(case.component) != 0
        case.noticeCharged(memory)
        if (case.level <= LOW && !case.isCharging && !saidBefore) {
            show(macAddress, ChargingNotice.CaseLow, case.level) { memory.setLow(case.component, LOW) }
        } else if (saidBefore && (case.isCharging || memory.low(case.component) == 0)) {
            hide(macAddress, ChargingNotice.CaseLow)
        }
    }

    private fun updateFull(macAddress: MacAddress, memory: Memory, airPods: List<Battery>, isUsed: Boolean, isFull: Boolean) {
        if (isFull && !memory.isFullSaid) {
            show(macAddress, ChargingNotice.FullyCharged, airPods.minOf { it.level }) { memory.isFullSaid = true }
        } else if (isUsed && memory.isFullSaid) {
            memory.isFullSaid = false
            hide(macAddress, ChargingNotice.FullyCharged)
        }
    }

    private fun isWholePair(airPods: List<Battery>): Boolean {
        val parts = airPods.map { it.component }.toSet()
        return parts == setOf(BatteryComponent.LEFT, BatteryComponent.RIGHT) || parts == setOf(BatteryComponent.HEADSET)
    }

    /** Levels can tick back by a percent, which isn't charging. */
    private fun Battery.noticeCharged(memory: Memory) {
        val said = memory.low(component)
        if (said == 0) return
        if (level > LOW + TICKS) memory.setLow(component, 0) else if (said < LOW && level > VERY_LOW + TICKS) memory.setLow(component, LOW)
    }

    private val Battery.isCharging get() = status == BatteryStatus.CHARGING || status == BatteryStatus.OPTIMIZED_CHARGING

    private val Battery.step get() = if (level <= VERY_LOW) VERY_LOW else if (level <= LOW) LOW else 0

    private val Battery.isFull
        get() = level >= 100 || status == BatteryStatus.OPTIMIZED_CHARGING && level >= OPTIMIZED_LIMIT

    private fun Battery.isInCase(place: ComponentStatus?) =
        isCharging || source == BatterySource.CASE_ADVERT || place == ComponentStatus.IN_CASE

    private inner class Memory(private val macAddress: MacAddress) {
        private fun key(what: String) = "${macAddress.value}/said/$what"

        /** The last step that was said, 20 or 10. 0 for none. */
        fun low(component: BatteryComponent) = prefs.getInt(key(component.name), 0)
        fun setLow(component: BatteryComponent, step: Int) = prefs.edit { putInt(key(component.name), step) }

        var isFullSaid: Boolean
            get() = prefs.getBoolean(key(FULL), false)
            set(value) = prefs.edit { putBoolean(key(FULL), value) }

        private val keys = BatteryComponent.entries.map { key(it.name) } + key(FULL)
        val isEmpty get() = keys.none { prefs.contains(it) }
        fun forget() = prefs.edit { keys.forEach { remove(it) } }
    }

    private companion object {
        const val LOW = 20
        const val VERY_LOW = 10
        const val TICKS = 3

        /** Where optimized charging stops, see the battery ring. */
        const val OPTIMIZED_LIMIT = 84
        const val FULL = "FULL"
    }
}
