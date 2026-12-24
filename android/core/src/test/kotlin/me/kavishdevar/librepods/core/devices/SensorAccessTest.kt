package me.kavishdevar.librepods.core.devices

import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ConnectedDevice
import org.junit.Assert.assertEquals
import org.junit.Test

class SensorAccessTest {
    private val phone = ConnectedDevice(MacAddress("00:00:00:00:00:01"), info1 = 0, info2 = 0, type = null)
    private val mac = ConnectedDevice(MacAddress("00:00:00:00:00:02"), info1 = 0, info2 = 0, type = "Mac")

    private fun access(vararg devices: ConnectedDevice, owner: Boolean?) =
        AppleState(connectedDevices = devices.toList(), reportedOwner = owner).sensorAccess

    @Test
    fun thePhoneAloneAlwaysGetsThem() {
        for (owner in listOf(null, true, false)) {
            assertEquals(SensorAccess.Yes, access(phone, owner = owner))
            assertEquals(SensorAccess.NotYet, access(owner = owner))
        }
    }

    @Test
    fun nextToAnotherDeviceTheOwnerGetsThem() {
        assertEquals(SensorAccess.Yes, access(phone, mac, owner = true))
        assertEquals(SensorAccess.No, access(phone, mac, owner = false))
        assertEquals("The default of owns doesn't count", SensorAccess.Unlikely, access(phone, mac, owner = null))
    }
}
