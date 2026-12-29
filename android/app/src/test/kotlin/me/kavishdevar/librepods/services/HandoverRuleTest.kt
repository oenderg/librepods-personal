package me.kavishdevar.librepods.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandoverRuleTest {
    private val phone = "00:11:22:33:44:55"
    private val mac = "AA:BB:CC:DD:EE:FF"

    @Test
    fun handedOverWhileTheOtherDeviceIsThere() {
        assertTrue(isHandedOver(true, listOf(phone, mac), phone))
    }

    @Test
    fun notAnymoreOnceItLeft() {
        assertFalse(isHandedOver(true, listOf(phone), phone))
        assertFalse(isHandedOver(true, listOf(phone.lowercase()), phone.uppercase()))
    }

    @Test
    fun aListNotReportedYetKeepsTheHandover() {
        assertTrue(isHandedOver(true, emptyList(), phone))
        assertTrue(isHandedOver(true, listOf(phone), null))
    }

    @Test
    fun aPhoneThatHandedNothingOverIsNot() {
        assertFalse(isHandedOver(false, listOf(phone, mac), phone))
    }
}
