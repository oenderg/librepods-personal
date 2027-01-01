package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.DeviceComponent

/** Whether the lid just opened with both AirPods in the case, which is when the case's banner comes. */
internal fun caseJustOpened(previous: AppleState, state: AppleState): Boolean =
    state.caseLidOpen && !previous.caseLidOpen &&
        (state.componentState.all { it.status == ComponentStatus.IN_CASE } ||
            (state.isInCase(DeviceComponent.LEFT, BatteryComponent.LEFT) &&
                state.isInCase(DeviceComponent.RIGHT, BatteryComponent.RIGHT)))

internal fun AppleState.isInCase(bud: DeviceComponent, budBattery: BatteryComponent): Boolean =
    componentState.find { it.component == bud }?.status == ComponentStatus.IN_CASE ||
        battery.find { it.component == budBattery }?.status.let {
            it == BatteryStatus.CHARGING || it == BatteryStatus.OPTIMIZED_CHARGING
        }

/** How many AirPods are in the case, asleep there included. Null before anything said where they are. */
internal fun AppleState.budsInCase(): Int? {
    if (componentState.isEmpty()) return null
    return listOf(DeviceComponent.LEFT to BatteryComponent.LEFT, DeviceComponent.RIGHT to BatteryComponent.RIGHT)
        .count { (bud, battery) ->
            when (componentState.find { it.component == bud }?.status) {
                // The battery can still say "charging" for a moment
                ComponentStatus.IN_EAR -> false
                ComponentStatus.DISCONNECTED -> true
                else -> isInCase(bud, battery)
            }
        }
}
