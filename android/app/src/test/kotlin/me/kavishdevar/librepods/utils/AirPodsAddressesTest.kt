package me.kavishdevar.librepods.utils

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AirPodsAddressesTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun knowsAirPodsByAppleAccessoryProtocol() {
        val handsFree = "0000111e-0000-1000-8000-00805f9b34fb"
        assertTrue(hasAacpService(listOf(handsFree, AACP_UUID)))
        assertTrue(hasAacpService(listOf(AACP_UUID.uppercase())))
        assertFalse(hasAacpService(listOf(handsFree)))
        assertFalse(hasAacpService(emptyList()))
    }

    @Test
    fun picksTheAirPodsAmongThePairedDevices() {
        val services = mapOf(
            "00:11:22:33:44:55" to listOf(AACP_UUID),
            "AA:BB:CC:DD:EE:FF" to listOf("0000111e-0000-1000-8000-00805f9b34fb"),
            "01:02:03:04:05:06" to null
        )
        val found = pairedAirPods(services.keys, { it }, services::get)
        assertEquals(listOf("00:11:22:33:44:55"), found.addresses)
        assertEquals("3 paired, 2 with a service list, 1 AirPods", found.toString())
    }

    @Test
    fun saysWhenNothingIsPaired() {
        assertEquals("0 paired, 0 with a service list, 0 AirPods", pairedAirPods(emptyList<String>(), { it }, { null }).toString())
    }

    @Test
    fun packsAddressesInTheOrderTheyAreWritten() {
        assertArrayEquals(
            bytes(0x00, 0x11, 0x22, 0x33, 0x44, 0x55, 0xAA, 0xBB, 0xCC, 0xDD, 0xEE, 0xFF),
            packBluetoothAddresses(listOf("00:11:22:33:44:55", "AA:BB:CC:DD:EE:FF"))
        )
    }

    @Test
    fun nothingPairedPacksToNothing() {
        assertArrayEquals(ByteArray(0), packBluetoothAddresses(emptyList()))
    }

    @Test
    fun leavesOutWhatIsNotAnAddress() {
        val broken = listOf(
            "", "00:11:22:33:44", "00:11:22:33:44:55:66", "00:11:22:33:44:5", "00:11:22:33:44:GG", "001122334455"
        )
        assertArrayEquals(bytes(1, 2, 3, 4, 5, 6), packBluetoothAddresses(broken + "01:02:03:04:05:06"))
    }
}
