package me.kavishdevar.librepods.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryTileTest {
    private val left = BatteryReading(35)
    private val right = BatteryReading(70)
    private val case = BatteryReading(75)

    private fun parts(battery: DeviceBattery) = battery.onTile()!!.ringParts().map { it.reading }

    @Test
    fun `a part for everything that is reported`() {
        assertEquals(listOf(left, right, case), parts(DeviceBattery(left, right, case)))
        assertEquals(listOf(left, right), parts(DeviceBattery(left, right)))
        assertEquals(listOf(right), parts(DeviceBattery(right = right)))
        assertEquals(listOf(left, case), parts(DeviceBattery(left = left, case = case)))
        assertEquals(listOf(case), parts(DeviceBattery(case = case)))
    }

    @Test
    fun `an old level only counts if there is nothing newer`() {
        val old = case.copy(stale = true)
        assertEquals(listOf(left, right), parts(DeviceBattery(left, right, old)))
        assertEquals(listOf(old), parts(DeviceBattery(case = old)))
        assertNull(DeviceBattery().onTile())
    }

    @Test
    fun `the parts never overlap`() {
        listOf(
            DeviceBattery(left, right, case),
            DeviceBattery(left, right),
            DeviceBattery(left = left, case = case),
            DeviceBattery(right = right, case = case),
        ).forEach { battery ->
            val arcs = battery.onTile()!!.ringParts().map { minOf(it.from, it.to) to maxOf(it.from, it.to) }
            val sorted = arcs.map { (a, b) -> if (a < -90f) a + 360 to b + 360 else a to b }.sortedBy { it.first }
            sorted.zipWithNext { a, b -> assertEquals(true, b.first - a.second >= 29.9f) }
            assertEquals(true, sorted.first().first + 360 - sorted.last().second >= 29.9f)
        }
    }

    @Test
    fun `battery text is plain and uncolored`() {
        val battery = DeviceBattery(left, right, case).onTile()!!
        assertEquals("35% 70% 75%", batteryTileName(battery))
        assertEquals("35% 70% 75%", batteryTileLabel(TileText.BatteryLevels, battery, "Name", "Model", "ANC", "AirPods"))
        assertEquals("AirPods", batteryTileLabel(TileText.BatteryLevels, null, "Name", "Model", "ANC", "AirPods"))
    }

    @Test
    fun `tile text falls back to AirPods when value is missing or blank`() {
        val battery = DeviceBattery(left, right).onTile()
        assertEquals("My Pods", batteryTileLabel(TileText.AirPodsName, battery, "My Pods", "AirPods Pro 3", "ANC", "AirPods"))
        assertEquals("AirPods", batteryTileLabel(TileText.AirPodsName, battery, "  ", "AirPods Pro 3", "ANC", "AirPods"))
        assertEquals("AirPods Pro 3", batteryTileLabel(TileText.ModelName, battery, "My Pods", "AirPods Pro 3", "ANC", "AirPods"))
        assertEquals("AirPods", batteryTileLabel(TileText.ModelName, battery, "My Pods", null, "ANC", "AirPods"))
        assertEquals("ANC", batteryTileLabel(TileText.ListeningMode, battery, "My Pods", "AirPods Pro 3", "ANC", "AirPods"))
        assertEquals("AirPods", batteryTileLabel(TileText.ListeningMode, battery, "My Pods", "AirPods Pro 3", "", "AirPods"))
    }

    @Test
    fun `tile text migrates from legacy boolean and clears it on write and reset`() {
        assertEquals(TileText.BatteryLevels, BatteryTileLook.read(fakePreferences()).text)

        val legacyFalse = mutableMapOf<String, Any?>("tile_levels_name" to false)
        assertEquals(TileText.ListeningMode, BatteryTileLook.read(fakePreferences(legacyFalse)).text)

        val legacyTrue = mutableMapOf<String, Any?>("tile_levels_name" to true)
        assertEquals(TileText.BatteryLevels, BatteryTileLook.read(fakePreferences(legacyTrue)).text)

        val both = mutableMapOf<String, Any?>("tile_levels_name" to false, "tile_levels" to "All", "tile_text" to "ModelName")
        val prefs = fakePreferences(both)
        assertEquals(TileText.ModelName, BatteryTileLook.read(prefs).text)

        BatteryTileLook.write(prefs.edit(), BatteryTileLook(text = TileText.AirPodsName))
        assertEquals("AirPodsName", both["tile_text"])
        assertNull(both["tile_levels_name"])
        assertNull(both["tile_levels"])
        assertTrue("tile_levels_name" in BatteryTileLook.keys)
        assertTrue("tile_levels" in BatteryTileLook.keys)
    }

    @Test
    fun `charging indicator migrates from legacy test keys and clears them on write and reset`() {
        assertEquals(true, BatteryTileLook.read(fakePreferences()).chargingIndicator)

        val legacyOff = mutableMapOf<String, Any?>("tile_charging_style" to "Off")
        assertEquals(false, BatteryTileLook.read(fakePreferences(legacyOff)).chargingIndicator)

        val legacyOn = mutableMapOf<String, Any?>("tile_charging_style" to "HollowTipCrisp")
        assertEquals(true, BatteryTileLook.read(fakePreferences(legacyOn)).chargingIndicator)

        val store = mutableMapOf<String, Any?>(
            "tile_charging_style" to "Off",
            "tile_force_charging" to true,
            "tile_charging_indicator" to true,
        )
        val prefs = fakePreferences(store)
        assertEquals(true, BatteryTileLook.read(prefs).chargingIndicator)

        BatteryTileLook.write(prefs.edit(), BatteryTileLook(chargingIndicator = false))
        assertEquals(false, store["tile_charging_indicator"])
        assertNull(store["tile_charging_style"])
        assertNull(store["tile_force_charging"])
        assertTrue("tile_charging_indicator" in BatteryTileLook.keys)
        assertTrue("tile_charging_style" in BatteryTileLook.keys)
        assertTrue("tile_force_charging" in BatteryTileLook.keys)
    }

    @Test
    fun `one pod and case keep their 3-part positions and single items use a full ring`() {
        val leftCase = DeviceBattery(left = left, case = case).onTile()!!.ringParts()
        assertEquals(2, leftCase.size)
        assertEquals(-15f, leftCase[0].from, 0.01f)
        assertEquals(-82f, leftCase[0].to, 0.01f)
        assertEquals(left, leftCase[0].reading)
        assertEquals(112f, leftCase[1].from, 0.01f)
        assertEquals(248f, leftCase[1].to, 0.01f)
        assertEquals(case, leftCase[1].reading)

        val rightCase = DeviceBattery(right = right, case = case).onTile()!!.ringParts()
        assertEquals(2, rightCase.size)
        assertEquals(15f, rightCase[0].from, 0.01f)
        assertEquals(82f, rightCase[0].to, 0.01f)
        assertEquals(right, rightCase[0].reading)
        assertEquals(112f, rightCase[1].from, 0.01f)
        assertEquals(248f, rightCase[1].to, 0.01f)
        assertEquals(case, rightCase[1].reading)

        for (single in listOf(DeviceBattery(left = left), DeviceBattery(right = right), DeviceBattery(case = case))) {
            val part = single.onTile()!!.ringParts().single()
            assertEquals(0f, part.from, 0.01f)
            assertEquals(360f, part.to, 0.01f)
        }
    }

    @Test
    fun `disconnected symbols persist and default to AirPods`() {
        assertEquals(TileDisconnectedSymbols.AirPods, BatteryTileLook.read(fakePreferences()).disconnectedSymbols)

        val store = mutableMapOf<String, Any?>()
        val prefs = fakePreferences(store)
        BatteryTileLook.write(prefs.edit(), BatteryTileLook(disconnectedSymbols = TileDisconnectedSymbols.Letters))
        assertEquals("Letters", store["tile_disconnected_symbols"])
        assertEquals(TileDisconnectedSymbols.Letters, BatteryTileLook.read(prefs).disconnectedSymbols)

        BatteryTileLook.write(prefs.edit(), BatteryTileLook(disconnectedSymbols = TileDisconnectedSymbols.None))
        assertEquals("None", store["tile_disconnected_symbols"])
        assertEquals(TileDisconnectedSymbols.None, BatteryTileLook.read(prefs).disconnectedSymbols)

        store["tile_disconnected_symbols"] = "UnknownFutureValue"
        assertEquals(TileDisconnectedSymbols.AirPods, BatteryTileLook.read(prefs).disconnectedSymbols)
        assertTrue("tile_disconnected_symbols" in BatteryTileLook.keys)
    }

    @Test
    fun `tipAngle handles clockwise and counter-clockwise arcs`() {
        val parts = DeviceBattery(left, right, case).onTile()!!.ringParts()
        val leftPart = parts[0]
        val rightPart = parts[1]
        val casePart = parts[2]

        // Left arc runs counter-clockwise (-15 to -82)
        assertEquals(-15f, leftPart.tipAngle(0), 0.01f)
        assertEquals(-48.5f, leftPart.tipAngle(50), 0.01f)
        assertEquals(-82f, leftPart.tipAngle(100), 0.01f)

        // Right arc runs clockwise (15 to 82)
        assertEquals(15f, rightPart.tipAngle(0), 0.01f)
        assertEquals(48.5f, rightPart.tipAngle(50), 0.01f)
        assertEquals(82f, rightPart.tipAngle(100), 0.01f)

        // Case arc runs clockwise (112 to 248)
        assertEquals(112f, casePart.tipAngle(0), 0.01f)
        assertEquals(180f, casePart.tipAngle(50), 0.01f)
        assertEquals(248f, casePart.tipAngle(100), 0.01f)

        // Full ring runs clockwise (0 to 360)
        val fullPart = DeviceBattery(right = right).onTile()!!.ringParts().single()
        assertEquals(0f, fullPart.tipAngle(0), 0.01f)
        assertEquals(198f, fullPart.tipAngle(55), 0.01f)
        assertEquals(360f, fullPart.tipAngle(100), 0.01f)
    }
}
