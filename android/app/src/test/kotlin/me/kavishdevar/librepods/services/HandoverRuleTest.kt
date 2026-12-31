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

    /** 2026-12-29: LibrePods asked at 27.8 s; Android made them active at 30.0 s and again at 32.5 s. */
    @Test
    fun activationsFinishingOurOwnReconnectAreAutomatic() {
        assertTrue(isAutomaticActivation(30_000, requestedAt = 27_800, connectedAt = 30_000))
        assertTrue(isAutomaticActivation(32_500, requestedAt = 27_800, connectedAt = 32_100))
    }

    @Test
    fun aProfileThatTookItsTimeStillCounts() {
        assertTrue(isAutomaticActivation(12_000, requestedAt = 0, connectedAt = 9_000))
    }

    @Test
    fun pickingTheAirPodsLaterIsTheUser() {
        assertFalse(isAutomaticActivation(55_000, requestedAt = 27_800, connectedAt = 32_100))
    }

    @Test
    fun aConnectLibrePodsDidNotAskForIsTheUser() {
        assertFalse(isAutomaticActivation(1_000, requestedAt = null, connectedAt = 500))
        // A connect long after the request is somebody else's, such as the Bluetooth menu's
        assertFalse(isAutomaticActivation(31_000, requestedAt = 0, connectedAt = 30_000))
    }

    @Test
    fun aProfileConnectedBeforeTheRequestDoesNotCount() {
        assertTrue(isAutomaticActivation(5_000, requestedAt = 1_000, connectedAt = 0))
        assertFalse(isAutomaticActivation(11_000, requestedAt = 1_000, connectedAt = 0))
    }

    @Test
    fun anotherDeviceSharesTheAirPods() {
        val local = "AA:BB:CC:00:00:01"
        val other = "AA:BB:CC:00:00:02"
        assertTrue(sharesThem(listOf(local.lowercase(), other), local))
        assertFalse(sharesThem(listOf(local.lowercase()), local))
        assertFalse(sharesThem(emptyList(), local))
        assertFalse(sharesThem(listOf(local, other), null))
    }
}
