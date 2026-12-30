package me.kavishdevar.librepods.core.bluetooth.ble

import me.kavishdevar.librepods.core.bluetooth.aacp.packet.BatteryInfoPacket
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatterySource
import me.kavishdevar.librepods.core.devices.BatteryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvertBatteryLevelTest {

    private fun level(raw: Int) = advertBattery(BatteryComponent.CASE, raw, BatterySource.CASE_ADVERT, 5)

    private fun casePlaintext(case: Int, left: Int, right: Int) = ByteArray(16).also {
        it[1] = 0x20
        it[3] = case.toByte()
        it[4] = left.toByte()
        it[5] = right.toByte()
    }

    @Test
    fun readsLevelAndCharging() {
        assertEquals(100, level(100)?.level)
        assertEquals(BatteryStatus.NOT_CHARGING, level(100)?.status)
        assertEquals(50, level(0x80 or 50)?.level)
        assertEquals(BatteryStatus.CHARGING, level(0x80 or 50)?.status)
        assertEquals(5L, level(50)?.timestamp)
    }

    @Test
    fun anUnknownLevelIsLeftOut() {
        assertNull(level(0x7F))
        assertNull(level(0xFF))
        assertNull(level(101))
    }

    @Test
    fun aCaseSignalWithAnUnknownLevelStillCounts() {
        assertTrue(isValidCasePlaintext(casePlaintext(0x7F, 80, 0xFF)))
        assertTrue(isValidCasePlaintext(casePlaintext(40, 0x80 or 100, 0x7F)))
        assertFalse(isValidCasePlaintext(casePlaintext(101, 80, 80)))
    }

    @Test
    fun levelsFromTheAirPodsAreUnsigned() {
        val header = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x04, 0x00)
        val case = byteArrayOf(0x08, 0x01, 0xFF.toByte(), 0x04, 0x01)
        val batteries = BatteryInfoPacket.parse(header + 1.toByte() + case).batteries
        assertEquals(255, batteries.single().level)
    }
}
