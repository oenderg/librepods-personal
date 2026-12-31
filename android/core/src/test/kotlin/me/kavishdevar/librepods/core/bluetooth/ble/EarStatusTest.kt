package me.kavishdevar.librepods.core.bluetooth.ble

import org.junit.Assert.assertEquals
import org.junit.Test

class EarStatusTest {
    private val left = WornBuds(left = true, right = false)
    private val right = WornBuds(left = false, right = true)

    private fun read(status: Int, leftCharging: Boolean = false, rightCharging: Boolean = false) =
        wornBuds(status, leftCharging, rightCharging)

    @Test
    fun leftPrimaryAndTheSenderOutOfTheCase() {
        assertEquals(left, read(0x22))
        assertEquals(right, read(0x28))
    }

    @Test
    fun leftPrimaryAndTheSenderInTheCase() {
        assertEquals(left, read(0x68))
        assertEquals(right, read(0x62))
    }

    @Test
    fun rightPrimaryAndTheSenderOutOfTheCase() {
        assertEquals(left, read(0x08))
        assertEquals(right, read(0x02))
    }

    @Test
    fun rightPrimaryAndTheSenderInTheCase() {
        assertEquals(left, read(0x42))
        assertEquals(right, read(0x48))
    }

    @Test
    fun bothAndNeither() {
        assertEquals(WornBuds(left = true, right = true), read(0x2a))
        assertEquals(WornBuds(left = false, right = false), read(0x20))
    }

    @Test
    fun anAirPodThatChargesIsNotInAnEar() {
        assertEquals(right, read(0x2a, leftCharging = true))
        assertEquals(left, read(0x2a, rightCharging = true))
        assertEquals(WornBuds(left = false, right = false), read(0x22, leftCharging = true))
    }
}
