package me.kavishdevar.librepods.presentation.main

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import me.kavishdevar.librepods.ui.AppPermission
import me.kavishdevar.librepods.ui.DeviceNotice
import me.kavishdevar.librepods.utils.BluetoothPermissions
import me.kavishdevar.librepods.utils.canUseBluetooth
import me.kavishdevar.librepods.utils.isGranted
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** What Android asks for in one dialog. */
internal enum class PermissionDialog(val permissions: List<String>) {
    Bluetooth(BluetoothPermissions + Manifest.permission.BLUETOOTH_ADVERTISE),
    Notifications(listOf(Manifest.permission.POST_NOTIFICATIONS)),
    Phone(listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)),
    HealthConnect(listOf(HealthPermission.getWritePermission(HeartRateRecord::class))),
}

/** Which permissions LibrePods has right now. */
internal data class Granted(
    val bluetooth: Boolean = false,
    val notifications: Boolean = false,
    /** Android's own switch for live updates, which also needs notifications. */
    val liveAlerts: Boolean = false,
    val phone: Boolean = false,
    val displayOverApps: Boolean = false,
    val accessibilityService: Boolean = false,
    val healthConnect: Boolean = false,
) {
    fun has(permission: AppPermission): Boolean = when (permission) {
        AppPermission.Phone -> phone
        AppPermission.Notifications -> notifications
        AppPermission.LiveAlerts -> notifications && liveAlerts
        AppPermission.DisplayOverApps -> displayOverApps
        AppPermission.HealthConnect -> healthConnect
        AppPermission.DisplayCard -> displayOverApps || accessibilityService
    }
}

/** The one thing that has to be done first, or null if AirPods can be used. */
internal fun deviceNotice(isSupported: Boolean, hasPermission: Boolean, isBluetoothOn: Boolean): DeviceNotice? = when {
    !isSupported -> DeviceNotice.UnsupportedPhone
    !hasPermission -> DeviceNotice.BluetoothPermission
    !isBluetoothOn -> DeviceNotice.BluetoothOff
    else -> null
}

/**
 * True if Android won't ask again after a refusal. It says so by not wanting an explanation shown anymore, but that's
 * also the case before the first refusal. So either it still wanted one before, or it answered without a dialog.
 */
internal fun isRefusedForGood(explainBefore: Boolean, explainAfter: Boolean, took: Duration): Boolean =
    !explainAfter && (explainBefore || took < NoDialog)

/** Nobody reads and answers a dialog this quickly. */
internal val NoDialog = 400.milliseconds

/** Asks for permissions, and opens Android's settings once it doesn't ask anymore. */
internal class Permissions(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val frontActivity: () -> Activity?,
    private val open: (Intent) -> Unit,
    private val hasAccessibilityService: () -> Boolean,
    private val onChanged: (before: Granted, now: Granted) -> Unit,
) {
    var granted by mutableStateOf(read())
        private set

    private fun read() = Granted(
        bluetooth = context.canUseBluetooth(),
        notifications = has(PermissionDialog.Notifications),
        liveAlerts = Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA ||
            context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications(),
        phone = has(PermissionDialog.Phone),
        displayOverApps = Settings.canDrawOverlays(context),
        accessibilityService = hasAccessibilityService(),
        healthConnect = has(PermissionDialog.HealthConnect),
    )

    private fun has(dialog: PermissionDialog) = dialog.permissions.all(context::isGranted)

    fun refresh() {
        val before = granted
        granted = read()
        if (granted != before) onChanged(before, granted)
    }

    fun request(permission: AppPermission) = when (permission) {
        AppPermission.Phone -> request(PermissionDialog.Phone)
        AppPermission.Notifications -> request(PermissionDialog.Notifications)
        AppPermission.LiveAlerts -> if (!granted.notifications || Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            request(PermissionDialog.Notifications)
        } else {
            open(
                Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
        AppPermission.HealthConnect -> request(PermissionDialog.HealthConnect)
        AppPermission.DisplayOverApps, AppPermission.DisplayCard ->
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri))
    }

    /** Asks for notifications, but never a second time by itself. */
    fun askForNotificationsOnce() {
        if (granted.notifications || prefs.getBoolean(PREF_ASKED_FOR_NOTIFICATIONS, false)) return
        prefs.edit { putBoolean(PREF_ASKED_FOR_NOTIFICATIONS, true) }
        request(PermissionDialog.Notifications, opensSettings = false)
    }

    fun request(dialog: PermissionDialog, opensSettings: Boolean = true) {
        val activity = frontActivity() as? ComponentActivity ?: return
        val refused = "refused_${dialog.name}"
        fun explains() = dialog.permissions.any(activity::shouldShowRequestPermissionRationale)

        val explainBefore = explains()
        if (prefs.getBoolean(refused, false) && !explainBefore) {
            if (opensSettings) openSettings(dialog)
            return
        }
        val start = SystemClock.elapsedRealtime()
        lateinit var launcher: ActivityResultLauncher<Array<String>>
        launcher = activity.activityResultRegistry.register(
            "permission_${dialog.name}",
            ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            launcher.unregister()
            val took = (SystemClock.elapsedRealtime() - start).milliseconds
            val forGood = !has(dialog) && isRefusedForGood(explainBefore, explains(), took)
            prefs.edit { putBoolean(refused, forGood) }
            refresh()
            // There was no dialog, so the tap would have done nothing
            if (forGood && took < NoDialog && opensSettings) openSettings(dialog)
        }
        launcher.launch(dialog.permissions.toTypedArray())
    }

    private fun openSettings(dialog: PermissionDialog) = open(
        when (dialog) {
            PermissionDialog.Notifications ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            PermissionDialog.HealthConnect ->
                Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
            PermissionDialog.Bluetooth, PermissionDialog.Phone ->
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        },
    )

    private val packageUri: Uri get() = Uri.fromParts("package", context.packageName, null)

    private companion object {
        const val PREF_ASKED_FOR_NOTIFICATIONS = "asked_for_notifications"
    }
}
