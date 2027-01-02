package me.kavishdevar.librepods.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionSwitchTest {
    private class Setting(var on: Boolean, var isGranted: Boolean) {
        var asked = 0
        val switch get() = PermissionSwitch(on, isGranted)
        fun tap() = switch.tap(change = { on = it }, ask = { asked++ })
    }

    @Test
    fun showsOnOnlyWithBoth() {
        assertEquals(true, PermissionSwitch(on = true, isGranted = true).checked)
        assertEquals(false, PermissionSwitch(on = true, isGranted = false).checked)
        assertEquals(false, PermissionSwitch(on = false, isGranted = true).checked)
        assertEquals(false, PermissionSwitch(on = false, isGranted = false).checked)
    }

    @Test
    fun theHintIsForSwitchesThatWouldBeOn() {
        assertEquals(true, PermissionSwitch(on = true, isGranted = false).isMissing)
        assertEquals(false, PermissionSwitch(on = false, isGranted = false).isMissing)
        assertEquals(false, PermissionSwitch(on = true, isGranted = true).isMissing)
    }

    @Test
    fun withThePermissionItIsAPlainSwitch() {
        val setting = Setting(on = true, isGranted = true)
        setting.tap()
        assertEquals(false, setting.on)
        setting.tap()
        assertEquals(true, setting.on)
        assertEquals(0, setting.asked)
    }

    @Test
    fun aDeclinedPermissionIsAskedForAgainAndKeepsTheSettingOn() {
        val setting = Setting(on = true, isGranted = false)
        setting.tap()
        setting.tap()
        assertEquals(2, setting.asked)
        assertEquals(true, setting.on)
        // Granted, also later in Android's settings
        setting.isGranted = true
        assertEquals(true, setting.switch.checked)
    }

    @Test
    fun turningItOnAsks() {
        val setting = Setting(on = false, isGranted = false)
        setting.tap()
        assertEquals(1, setting.asked)
        assertEquals(true, setting.switch.isMissing)
        setting.isGranted = true
        assertEquals(true, setting.switch.checked)
    }

    @Test
    fun everySwitchThatNeedsAPermissionSaysSo() {
        assertEquals(
            mapOf(
                "head_gestures" to AppPermission.Phone,
                "charging_notifications" to AppPermission.LiveAlerts,
                "high_heart_rate_alert" to AppPermission.Notifications,
                "save_to_health_connect" to AppPermission.HealthConnect,
                "device_notification" to AppPermission.Notifications,
                "notification_mode_buttons" to AppPermission.Notifications,
                "connected_alert" to AppPermission.LiveAlerts,
                "moved_alert" to AppPermission.LiveAlerts,
                "mode_change_alerts" to AppPermission.LiveAlerts,
                "case_alert" to AppPermission.LiveAlerts,
            ),
            SettingSpecs.all.filter { it.permission != null }.associate { it.key to it.permission },
        )
    }
}
