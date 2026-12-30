package me.kavishdevar.librepods.presentation.main

import me.kavishdevar.librepods.ui.AppPermission
import me.kavishdevar.librepods.ui.DeviceNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class PermissionsTest {
    @Test
    fun eachSwitchHasItsOwnPermission() {
        assertTrue(Granted(phone = true).has(AppPermission.Phone))
        assertTrue(Granted(notifications = true).has(AppPermission.Notifications))
        assertFalse(Granted(notifications = true).has(AppPermission.LiveAlerts))
        assertFalse(Granted(liveAlerts = true).has(AppPermission.LiveAlerts))
        assertTrue(Granted(notifications = true, liveAlerts = true).has(AppPermission.LiveAlerts))
        assertTrue(Granted(displayOverApps = true).has(AppPermission.DisplayOverApps))
        for (permission in AppPermission.entries) assertFalse(Granted(bluetooth = true).has(permission))
    }

    @Test
    fun theCardAlsoWorksWithTheAccessibilityService() {
        assertTrue(Granted(displayOverApps = true).has(AppPermission.DisplayCard))
        assertTrue(Granted(accessibilityService = true).has(AppPermission.DisplayCard))
        // The Island doesn't
        assertFalse(Granted(accessibilityService = true).has(AppPermission.DisplayOverApps))
    }

    @Test
    fun theFirstMissingThingIsShown() {
        fun notice(isSupported: Boolean = true, hasPermission: Boolean = true, isBluetoothOn: Boolean = true) =
            deviceNotice(isSupported, hasPermission, isBluetoothOn)
        assertNull(notice())
        assertEquals(DeviceNotice.BluetoothOff, notice(isBluetoothOn = false))
        assertEquals(DeviceNotice.BluetoothPermission, notice(hasPermission = false))
        assertEquals(DeviceNotice.BluetoothPermission, notice(hasPermission = false, isBluetoothOn = false))
        assertEquals(DeviceNotice.UnsupportedPhone, notice(isSupported = false))
        assertEquals(DeviceNotice.UnsupportedPhone, notice(isSupported = false, hasPermission = false, isBluetoothOn = false))
    }

    @Test
    fun aRefusalIsFinalOnceAndroidStopsExplaining() {
        // First refusal: Android wants an explanation from now on
        assertFalse(isRefusedForGood(explainBefore = false, explainAfter = true, took = 2.seconds))
        // Second refusal
        assertTrue(isRefusedForGood(explainBefore = true, explainAfter = false, took = 2.seconds))
        // Refused for good in Android's settings: answered without a dialog
        assertTrue(isRefusedForGood(explainBefore = false, explainAfter = false, took = 50.milliseconds))
        // The first dialog was only closed
        assertFalse(isRefusedForGood(explainBefore = false, explainAfter = false, took = 2.seconds))
    }
}
