package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import org.junit.Assert.assertEquals
import org.junit.Test

class ProximityCardRuleTest {
    private fun buds(left: ComponentStatus, right: ComponentStatus) = setOf(
        DeviceComponentState(DeviceComponent.LEFT, left),
        DeviceComponentState(DeviceComponent.RIGHT, right)
    )

    private val closed = AppleState(
        state = AccessoryState.Idle,
        componentState = buds(ComponentStatus.IN_CASE, ComponentStatus.IN_CASE)
    )
    private val open = closed.copy(caseLidOpen = true)

    private fun card(
        previous: AppleState,
        state: AppleState,
        turnedOn: Boolean = true,
        requireBoth: Boolean = true
    ) = proximityCardAfter(previous, state, turnedOn, requireBoth)

    @Test
    fun opensWhenTheConnectionStateChangesAtTheSameTime() {
        assertEquals(true, card(closed, open.copy(state = AccessoryState.Disconnected)))
    }

    @Test
    fun followsTheLid() {
        assertEquals(true, card(closed, open))
        assertEquals(false, card(open, closed))
    }

    @Test
    fun otherChangesLeaveTheCardAlone() {
        assertEquals(null, card(open, open.copy(state = AccessoryState.Disconnected)))
        assertEquals(null, card(closed, closed.copy(state = AccessoryState.Disconnected)))
    }

    @Test
    fun staysAwayWhenTurnedOff() {
        assertEquals(false, card(closed, open.copy(state = AccessoryState.Disconnected), turnedOn = false))
    }

    @Test
    fun needsBothBudsInTheCaseOnlyIfAsked() {
        val oneOut = open.copy(componentState = buds(ComponentStatus.IN_CASE, ComponentStatus.OUT_OF_EAR))
        assertEquals(false, card(closed, oneOut))
        assertEquals(true, card(closed, oneOut, requireBoth = false))
    }
}
