package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseBudsTest {
    private fun buds(left: ComponentStatus, right: ComponentStatus) = setOf(
        DeviceComponentState(DeviceComponent.LEFT, left),
        DeviceComponentState(DeviceComponent.RIGHT, right)
    )

    private val closed = AppleState(
        state = AccessoryState.Idle,
        componentState = buds(ComponentStatus.IN_CASE, ComponentStatus.IN_CASE)
    )
    private val open = closed.copy(caseLidOpen = true)

    @Test
    fun opensWhenTheConnectionStateChangesAtTheSameTime() {
        assertTrue(caseJustOpened(closed, open.copy(state = AccessoryState.Disconnected)))
    }

    @Test
    fun onlyOpeningTheLidCounts() {
        assertTrue(caseJustOpened(closed, open))
        assertFalse(caseJustOpened(open, closed))
        assertFalse(caseJustOpened(open, open.copy(state = AccessoryState.Disconnected)))
        assertFalse(caseJustOpened(closed, closed.copy(state = AccessoryState.Disconnected)))
    }

    @Test
    fun needsBothBudsInTheCase() {
        val oneOut = open.copy(componentState = buds(ComponentStatus.IN_CASE, ComponentStatus.OUT_OF_EAR))
        assertFalse(caseJustOpened(closed, oneOut))
    }
}
