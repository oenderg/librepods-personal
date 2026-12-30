package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.DeviceComponent

/** Whether the Proximity Card opens (true) or closes (false) after a change, or null if the lid didn't move. */
internal fun proximityCardAfter(
    previous: AppleState,
    state: AppleState,
    turnedOn: Boolean,
    requireBothBudsInCase: Boolean
): Boolean? = when {
    state.caseLidOpen == previous.caseLidOpen -> null
    !state.caseLidOpen || !turnedOn -> false
    !requireBothBudsInCase -> true
    else -> state.componentState.all { it.status == ComponentStatus.IN_CASE } ||
        (state.isInCase(DeviceComponent.LEFT, BatteryComponent.LEFT) &&
            state.isInCase(DeviceComponent.RIGHT, BatteryComponent.RIGHT))
}

internal fun AppleState.isInCase(bud: DeviceComponent, budBattery: BatteryComponent): Boolean =
    componentState.find { it.component == bud }?.status == ComponentStatus.IN_CASE ||
        battery.find { it.component == budBattery }?.status.let {
            it == BatteryStatus.CHARGING || it == BatteryStatus.OPTIMIZED_CHARGING
        }
