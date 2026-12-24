package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.FakePreferences
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatterySource
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.isCurrent
import me.kavishdevar.librepods.core.devices.withAdvertBatteries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedBatteryLevelsTest {
    private val pair = MacAddress("00:00:00:00:00:01")
    private val prefs = FakePreferences()

    /** A new one each time, like after a restart. */
    private val saved get() = SavedBatteryLevels(prefs)

    private fun battery(
        component: BatteryComponent,
        level: Int,
        status: BatteryStatus = BatteryStatus.NOT_CHARGING,
        source: BatterySource = BatterySource.AACP,
    ) = Battery(component, level, status, source, timestamp = 1)

    private fun away(component: BatteryComponent) = battery(component, 0, BatteryStatus.DISCONNECTED)

    private fun Set<Battery>.of(component: BatteryComponent) = single { it.component == component }

    @Test
    fun levelsComeBackAsOldOnesAfterARestart() {
        saved.save(pair, setOf(battery(BatteryComponent.LEFT, 91), battery(BatteryComponent.CASE, 60, BatteryStatus.CHARGING)))
        val loaded = saved.fillIn(pair, emptySet())
        assertEquals(setOf(BatteryComponent.LEFT, BatteryComponent.CASE), loaded.map { it.component }.toSet())
        assertEquals(91, loaded.of(BatteryComponent.LEFT).level)
        assertTrue(loaded.none { it.isCurrent })
        assertEquals("", loaded.currentLevels())
        assertNull(loaded.lowestAirPod())
        assertTrue(saved.fillIn(MacAddress("00:00:00:00:00:02"), emptySet()).isEmpty())
    }

    @Test
    fun whatIsKnownAlreadyStays() {
        saved.save(pair, setOf(battery(BatteryComponent.LEFT, 91), battery(BatteryComponent.CASE, 60)))
        val loaded = saved.fillIn(pair, setOf(battery(BatteryComponent.LEFT, 88), away(BatteryComponent.CASE)))
        assertEquals(88, loaded.of(BatteryComponent.LEFT).level)
        assertTrue(loaded.of(BatteryComponent.LEFT).isCurrent)
        assertEquals(60, loaded.of(BatteryComponent.CASE).level)
    }

    @Test
    fun oldAndUnknownLevelsAreNotSaved() {
        saved.save(pair, setOf(battery(BatteryComponent.CASE, 60)))
        val writes = prefs.writes.size
        saved.save(pair, setOf(away(BatteryComponent.CASE), battery(BatteryComponent.LEFT, 50, BatteryStatus.DISCONNECTED)))
        saved.save(pair, setOf(battery(BatteryComponent.CASE, 60, BatteryStatus.CHARGING)))
        assertEquals("Nothing new", writes, prefs.writes.size)
        assertEquals(listOf(60), saved.fillIn(pair, emptySet()).map { it.level })
    }

    @Test
    fun theCaseReplacesASavedLevel() {
        saved.save(pair, setOf(battery(BatteryComponent.CASE, 60)))
        val signal = listOf(battery(BatteryComponent.CASE, 74, source = BatterySource.CASE_ADVERT))
        val merged = saved.fillIn(pair, emptySet()).withAdvertBatteries(signal, aacpConnected = true)
        assertEquals(74, merged.of(BatteryComponent.CASE).level)
        assertTrue(merged.of(BatteryComponent.CASE).isCurrent)
    }

    @Test
    fun oneNumberStandsForTheAirPodsThatAreThere() {
        val left = battery(BatteryComponent.LEFT, 91)
        val right = battery(BatteryComponent.RIGHT, 30, BatteryStatus.DISCONNECTED)
        assertEquals(91, setOf(left, right, battery(BatteryComponent.CASE, 10)).lowestAirPod())
        assertEquals("L: 91%", setOf(left, right).currentLevels())
        assertFalse(right.isCurrent)
    }
}
