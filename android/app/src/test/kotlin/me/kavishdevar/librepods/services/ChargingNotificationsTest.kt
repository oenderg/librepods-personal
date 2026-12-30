package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.FakePreferences
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.BATTERY_CURRENT_MS
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatterySource
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import me.kavishdevar.librepods.core.devices.ageFromLinkEnd
import me.kavishdevar.librepods.core.devices.expired
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargingNotificationsTest {
    private val pair = MacAddress("00:00:00:00:00:01")
    private val prefs = FakePreferences()
    private var isOn = true
    private val shown = mutableListOf<Pair<ChargingNotice, Int>>()
    private val hidden = mutableListOf<ChargingNotice>()
    /** Whether a warning gets on the screen right away. */
    private var isSeen = true
    private var notifications = create()

    private fun create() = ChargingNotifications(
        prefs = prefs,
        isOn = { isOn },
        show = { _, notice, level, said ->
            shown += notice to level
            if (isSeen) said()
        },
        hide = { _, notice -> hidden += notice },
    )

    private fun battery(
        component: BatteryComponent,
        level: Int,
        status: BatteryStatus = BatteryStatus.NOT_CHARGING,
        source: BatterySource = BatterySource.AACP,
    ) = Battery(component, level, status, source, timestamp = 0)

    private fun left(level: Int, status: BatteryStatus = BatteryStatus.NOT_CHARGING) = battery(BatteryComponent.LEFT, level, status)
    private fun right(level: Int, status: BatteryStatus = BatteryStatus.NOT_CHARGING) = battery(BatteryComponent.RIGHT, level, status)
    private fun case(level: Int, status: BatteryStatus = BatteryStatus.NOT_CHARGING) =
        battery(BatteryComponent.CASE, level, status, BatterySource.CASE_ADVERT)

    private fun places(left: ComponentStatus, right: ComponentStatus = left) =
        setOf(DeviceComponentState(DeviceComponent.LEFT, left), DeviceComponentState(DeviceComponent.RIGHT, right))

    private val worn = places(ComponentStatus.IN_EAR)
    private val stored = places(ComponentStatus.IN_CASE)

    private fun update(vararg batteries: Battery, places: Set<DeviceComponentState> = worn) =
        notifications.update(pair, batteries.toSet(), places)

    /** What was shown since the last call. */
    private fun news() = shown.toList().also { shown.clear() }

    @Test
    fun eachStepOnceWhileGoingDown() {
        for (level in 24 downTo 5) update(left(level), right(level + 1))
        assertEquals(listOf(ChargingNotice.AirPodsLow to 20, ChargingNotice.AirPodsLow to 10), news())
    }

    @Test
    fun bothAirPodsShareOne() {
        update(left(20), right(22))
        update(left(19), right(20))
        update(left(10), right(11))
        update(left(9), right(10))
        assertEquals(listOf(20, 10), news().map { it.second })
        // Straight to the lower step
        create().update(MacAddress("00:00:00:00:00:02"), setOf(left(8), right(15)), worn)
        assertEquals(listOf(8), news().map { it.second })
    }

    @Test
    fun onlyAirPodsInAnEarCount() {
        update(left(15), right(80), places = places(ComponentStatus.OUT_OF_EAR, ComponentStatus.IN_EAR))
        update(left(15, BatteryStatus.CHARGING), right(80), places = places(ComponentStatus.IN_CASE, ComponentStatus.IN_EAR))
        update(left(15), right(15), places = stored)
        update(left(15), right(15), places = emptySet())
        assertTrue(news().isEmpty())
        update(left(15), right(80))
        assertEquals(listOf(ChargingNotice.AirPodsLow to 15), news())
    }

    @Test
    fun levelsThatAreNotCurrentNeverCount() {
        val old = BatteryStatus.DISCONNECTED
        update(left(5, old), right(5, old), case(5, old))
        update(left(100, old), right(100, old), places = stored)
        update(left(100, BatteryStatus.CHARGING), right(100, old), places = stored)
        assertTrue(news().isEmpty())
    }

    @Test
    fun theEndOfTheLinkNeitherShowsNorHidesANotice() {
        val low = setOf(left(20), right(60), case(18))
        val full = setOf(left(100, BatteryStatus.CHARGING), right(100, BatteryStatus.CHARGING), case(60))
        val other = MacAddress("00:00:00:00:00:02")
        notifications.update(pair, low, worn)
        notifications.update(other, full, stored)
        assertEquals(3, news().size)

        for ((address, levels, places) in listOf(Triple(pair, low, worn), Triple(other, full, stored))) {
            val ended = levels.ageFromLinkEnd(1_000)
            notifications.update(address, ended, places)
            notifications.update(address, ended.expired(1_000 + BATTERY_CURRENT_MS + 1, aacpLinkUp = false), places)
        }
        assertTrue(news().isEmpty())
        assertTrue(hidden.isEmpty())
    }

    @Test
    fun againOnlyAfterCharging() {
        update(left(20), right(60))
        // The level ticks, and taking it out and in again isn't charging
        update(left(21), right(60))
        update(left(20), right(60), places = places(ComponentStatus.OUT_OF_EAR, ComponentStatus.IN_EAR))
        update(left(20), right(60))
        assertEquals(1, news().size)
        update(left(45, BatteryStatus.CHARGING), right(60), places = places(ComponentStatus.IN_CASE, ComponentStatus.IN_EAR))
        assertTrue(ChargingNotice.AirPodsLow in hidden)
        update(left(21), right(60))
        update(left(20), right(60))
        assertEquals(listOf(ChargingNotice.AirPodsLow to 20), news())
    }

    @Test
    fun aRestartRepeatsNothing() {
        update(left(20), right(60), case(18))
        update(left(100, BatteryStatus.CHARGING), right(100, BatteryStatus.CHARGING), places = stored)
        assertEquals(3, news().size)
        notifications = create()
        update(left(100, BatteryStatus.CHARGING), right(100, BatteryStatus.CHARGING), case(17), places = stored)
        assertTrue(news().isEmpty())
    }

    @Test
    fun theLowNoticeGoesAwayOnceTheyCharge() {
        update(left(20), right(20))
        update(left(20, BatteryStatus.CHARGING), right(20), places = places(ComponentStatus.IN_CASE, ComponentStatus.IN_EAR))
        assertTrue("The other one is still low", hidden.isEmpty())
        update(left(20, BatteryStatus.CHARGING), right(20, BatteryStatus.CHARGING), places = stored)
        assertEquals(listOf(ChargingNotice.AirPodsLow), hidden)
    }

    @Test
    fun theCaseAtTwentyOnly() {
        for (level in 25 downTo 3) update(case(level), places = stored)
        assertEquals(listOf(ChargingNotice.CaseLow to 20), news())
        update(case(10, BatteryStatus.CHARGING))
        assertEquals(listOf(ChargingNotice.CaseLow), hidden)
        update(case(60, BatteryStatus.CHARGING))
        update(case(20, BatteryStatus.CHARGING))
        assertTrue("Not while it charges", news().isEmpty())
        update(case(20))
        assertEquals(listOf(ChargingNotice.CaseLow to 20), news())
    }

    @Test
    fun fullyChargedNeedsBothInTheCase() {
        val charging = BatteryStatus.CHARGING
        update(left(100, charging), right(99, charging), places = stored)
        update(left(100, charging), places = stored)
        update(left(100), right(100))
        update(left(100, charging), right(100), places = places(ComponentStatus.IN_CASE, ComponentStatus.IN_EAR))
        assertTrue(news().isEmpty())
        update(left(100, charging), right(100, charging), places = stored)
        // Resting in the case costs a percent, then it charges again
        update(left(99), right(100), places = stored)
        update(left(100, charging), right(100, charging), places = stored)
        assertEquals(listOf(ChargingNotice.FullyCharged to 100), news())
        assertTrue(hidden.isEmpty())
        update(left(100), right(100))
        assertEquals(listOf(ChargingNotice.FullyCharged), hidden)
        update(left(100, charging), right(100, charging), places = stored)
        assertEquals(1, news().size)
    }

    @Test
    fun theOptimizedLimitCountsAsFull() {
        val optimized = BatteryStatus.OPTIMIZED_CHARGING
        update(left(83, optimized), right(90, optimized), places = stored)
        update(left(84, BatteryStatus.CHARGING), right(90, optimized), places = stored)
        assertTrue(news().isEmpty())
        update(left(84, optimized), right(90, optimized), places = stored)
        update(left(100, optimized), right(100, optimized), places = stored)
        assertEquals(listOf(ChargingNotice.FullyCharged to 84), news())
    }

    @Test
    fun tickingAtTheOptimizedLimitIsNotUse() {
        val optimized = BatteryStatus.OPTIMIZED_CHARGING
        for (level in listOf(84, 83, 84, 81, 84)) update(left(level, optimized), right(84, optimized), places = stored)
        assertEquals(1, news().size)
        assertTrue(hidden.isEmpty())
        update(left(80, optimized), right(84, optimized), places = stored)
        assertEquals(listOf(ChargingNotice.FullyCharged), hidden)
        update(left(84, optimized), right(84, optimized), places = stored)
        assertEquals(1, news().size)
    }

    @Test
    fun aSignalFromTheCaseIsEnough() {
        fun fromCase(component: BatteryComponent) = battery(component, 100, source = BatterySource.CASE_ADVERT)
        update(fromCase(BatteryComponent.LEFT), fromCase(BatteryComponent.RIGHT), case(50), places = emptySet())
        assertEquals(listOf(ChargingNotice.FullyCharged to 100), news())
    }

    @Test
    fun turnedOffItSaysNothingAndForgets() {
        update(left(20), right(20))
        news()
        isOn = false
        update(left(10), right(10), case(10))
        assertTrue(news().isEmpty())
        assertEquals(ChargingNotice.entries, hidden)
        hidden.clear()
        update(left(9), right(9))
        assertTrue(hidden.isEmpty())
        isOn = true
        update(left(9), right(9))
        assertEquals(listOf(ChargingNotice.AirPodsLow to 9), news())
    }

    @Test
    fun aWarningIsSaidOnlyOnceItWasSeen() {
        isSeen = false
        update(left(20), right(30), case(15))
        update(left(18), right(30), case(15))
        assertEquals(
            listOf(ChargingNotice.AirPodsLow to 20, ChargingNotice.CaseLow to 15, ChargingNotice.AirPodsLow to 18, ChargingNotice.CaseLow to 15),
            news(),
        )
        isSeen = true
        update(left(17), right(30), case(15))
        update(left(16), right(30), case(15))
        assertEquals(listOf(ChargingNotice.AirPodsLow to 17, ChargingNotice.CaseLow to 15), news())
    }

    @Test
    fun aWarningThatWaitedIsOnlyShownWhileStillLow() {
        fun still(notice: ChargingNotice, vararg batteries: Battery, places: Set<DeviceComponentState> = worn) =
            notifications.isStillLow(notice, batteries.toSet(), places)

        assertTrue(still(ChargingNotice.AirPodsLow, left(20), right(50)))
        assertFalse(still(ChargingNotice.AirPodsLow, left(21), right(50)))
        assertFalse(still(ChargingNotice.AirPodsLow, left(15, BatteryStatus.CHARGING), right(50)))
        assertFalse(still(ChargingNotice.AirPodsLow, left(15), right(50), places = stored))
        assertTrue(still(ChargingNotice.CaseLow, case(20), places = stored))
        assertFalse(still(ChargingNotice.CaseLow, case(20, BatteryStatus.CHARGING)))
    }
}
