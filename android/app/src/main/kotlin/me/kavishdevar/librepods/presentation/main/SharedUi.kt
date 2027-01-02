package me.kavishdevar.librepods.presentation.main

import android.app.Activity
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.BuildConfig
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.billing.BillingManager
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.AirPodsModel
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatterySource
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.data.xposed.XposedRemotePrefProvider
import me.kavishdevar.librepods.external.ExternalHrm
import me.kavishdevar.librepods.presentation.activities.MainActivity
import me.kavishdevar.librepods.presentation.airpods.AllAirPods
import me.kavishdevar.librepods.presentation.airpods.AppleDeviceLink
import me.kavishdevar.librepods.presentation.airpods.ConnectedPages
import me.kavishdevar.librepods.presentation.airpods.RememberedControls
import me.kavishdevar.librepods.presentation.airpods.ShownAirPods
import me.kavishdevar.librepods.presentation.airpods.oldPagesFor
import me.kavishdevar.librepods.presentation.navigation.Screen
import me.kavishdevar.librepods.presentation.overlays.IslandState
import me.kavishdevar.librepods.services.AirPodsPreferences
import me.kavishdevar.librepods.services.HiResMicManager
import me.kavishdevar.librepods.services.LibrePodsAccessibilityService
import me.kavishdevar.librepods.services.LibrePodsNotificationListener
import me.kavishdevar.librepods.services.LibrePodsService
import me.kavishdevar.librepods.ui.AppPermission
import me.kavishdevar.librepods.ui.alerts.CaseConnect
import me.kavishdevar.librepods.ui.DeviceNotice
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.HostRow
import me.kavishdevar.librepods.ui.HostRowGroup
import me.kavishdevar.librepods.ui.LibrePodsUiHost
import me.kavishdevar.librepods.ui.LibrePodsUiState
import me.kavishdevar.librepods.ui.MainTab
import me.kavishdevar.librepods.ui.OpenPage
import me.kavishdevar.librepods.ui.Page
import java.lang.ref.WeakReference
import kotlin.time.Duration.Companion.milliseconds
import me.kavishdevar.librepods.ui.PhoneAccess
import me.kavishdevar.librepods.ui.SubRoute
import me.kavishdevar.librepods.ui.aboutLinks
import me.kavishdevar.librepods.utils.XposedServiceHolder
import me.kavishdevar.librepods.utils.XposedState
import me.kavishdevar.librepods.utils.bypassDeviceCheck
import me.kavishdevar.librepods.utils.isSupported

/** The shared UI's own settings, separate from LibrePods's and from the demo app's. */
internal const val UI_PREFS = "shared_ui"

/** What [RememberedControls] keeps for each pair of AirPods. */
private const val CONTROL_PREFS = "airpods_controls"

private const val PREF_LAST_AIRPODS = "last_airpods"

private const val TAG = "SharedUi"

/**
 * The new design's state and its connection to LibrePods. One for the whole app, so that the main screen and the pages
 * in their own activities show the same.
 */
internal class SharedUi(private val app: LibrePodsApplication) {
    private val scope = MainScope()
    private val uiPrefs = app.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
    private var front: WeakReference<Activity>? = null

    /** The activity on top, unless it's closing. */
    private val activity: Activity? get() = front?.get()?.takeUnless { it.isFinishing || it.isDestroyed }

    private val permissions = Permissions(
        context = app,
        prefs = uiPrefs,
        frontActivity = { activity },
        open = ::open,
        onChanged = ::onPermissionsChanged,
    )

    private val bluetooth: BluetoothAdapter? get() = app.getSystemService(BluetoothManager::class.java)?.adapter
    private val notice = MutableStateFlow(findNotice())
    private var accessibilityOverlayEnabled by mutableStateOf(LibrePodsAccessibilityService.instance.value != null)
    private var previewingIsland = false
    private var previousIslandState: IslandState? = null

    private val appleDeviceHook = object : AppleDeviceHook {
        private val prefs = XposedRemotePrefProvider.create()
        override val isAvailable get() = XposedState.isAvailable && XposedState.bluetoothScopeEnabled
        override var isOn: Boolean
            get() = prefs.getBoolean("vendor_id_hook", false)
            set(on) = prefs.putBoolean("vendor_id_hook", on)
    }

    private val appSettings = LibrePodsAppSettings(
        prefs = app.lpPreferences,
        appData = app.appDataRepository,
        hook = appleDeviceHook,
        scope = scope,
        onNotificationsChanged = { LibrePodsService.instance?.refreshDeviceNotifications() },
        onHookChanged = { Toast.makeText(app, R.string.found_offset_restart_bluetooth, Toast.LENGTH_SHORT).show() },
    )

    private val commonSettings = LibrePodsCommonSettings(
        micPrefs = app.getSharedPreferences(HiResMicManager.PREFS, Context.MODE_PRIVATE),
        airPodsPrefs = app.getSharedPreferences(AirPodsPreferences.FILE, Context.MODE_PRIVATE),
        modulePrefs = XposedRemotePrefProvider.create(),
        access = ::phoneAccess,
        canSaveToHealthConnect = { permissions.granted.healthConnect },
    )

    /** Collected by the heart rate page. It goes on for a moment, so that turning the phone doesn't stop it. */
    private val heartRatePage = callbackFlow<Unit> {
        ExternalHrm.coordinator.setPageVisible(true)
        awaitClose { ExternalHrm.coordinator.setPageVisible(false) }
    }
        // It sends to the AirPods
        .flowOn(Dispatchers.IO)
        .shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 2_000))

    val airPods = AllAirPods(
        links = LibrePodsService.running
            .flatMapLatest { it?.devices ?: flowOf(emptyMap()) }
            .map { devices -> devices.values.filterIsInstance<AppleDevice>().map(::AppleDeviceLink) },
        scope = scope,
        io = Dispatchers.IO,
        now = { SystemClock.elapsedRealtime().milliseconds },
        isPremium = BillingManager.provider.isPremium,
        remembered = { RememberedControls(app.getSharedPreferences(CONTROL_PREFS, Context.MODE_PRIVATE), it) },
        // The same check as in Device.disableA2dp
        canDisconnectAudio = {
            app.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED
        },
        notice = notice,
        resolveNotice = ::resolve,
        shown = ShownAirPods(last = uiPrefs.getString(PREF_LAST_AIRPODS, null)),
        saveLast = { uiPrefs.edit { putString(PREF_LAST_AIRPODS, it) } },
        openBluetoothSettings = { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        measuring = heartRatePage,
        canClaim = ExternalHrm.coordinator.canClaim,
        takeOver = ExternalHrm.coordinator::takeOver,
    )

    val state = LibrePodsUiState(prefs = uiPrefs, host = Host(), app = appSettings, common = commonSettings)

    init {
        app.registerActivityLifecycleCallbacks(FrontActivity())
        app.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = lookAgain()
            },
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            Context.RECEIVER_EXPORTED,
        )
        scope.launch {
            LibrePodsAccessibilityService.instance.collect {
                accessibilityOverlayEnabled = it != null
            }
        }
    }

    /** Once LSPosed answers. It decides about "Act as an Apple Device" and about supported phones. */
    fun onXposedChanged() {
        scope.launch { lookAgain() }
    }

    private fun phoneAccess() = PhoneAccess(
        // What HiResMicManager needs to hand its audio to other apps
        audioRouting = app.checkSelfPermission("android.permission.MODIFY_AUDIO_ROUTING") == PackageManager.PERMISSION_GRANTED,
        bluetoothHook = XposedState.isAvailable && XposedState.bluetoothScopeEnabled,
        // "system" is System Framework
        systemHook = runCatching { XposedServiceHolder.service?.scope?.contains("system") }.getOrNull() == true,
    )

    /** Whether something is missing before AirPods can be used. Starts the service if nothing is. */
    private fun lookAgain() {
        appSettings.refresh()
        commonSettings.refresh()
        permissions.refresh()
        accessibilityOverlayEnabled = LibrePodsAccessibilityService.instance.value != null
        notice.value = findNotice()
        LibrePodsService.instance?.listenForCalls()
        if (app.lpPreferences.newDesign && permissions.granted.bluetooth && LibrePodsService.instance == null && activity != null) {
            LibrePodsService.start(app)
        }
    }

    private fun findNotice() = deviceNotice(
        isSupported = isSupported(app.lpPreferences) || XposedState.bluetoothScopeEnabled,
        hasPermission = permissions.granted.bluetooth,
        isBluetoothOn = bluetooth?.isEnabled == true,
    )

    private fun resolve(notice: DeviceNotice) {
        when (notice) {
            DeviceNotice.UnsupportedPhone -> bypassDeviceCheck(app.lpPreferences)
            DeviceNotice.BluetoothPermission -> permissions.request(PermissionDialog.Bluetooth)
            DeviceNotice.BluetoothOff -> open(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
        lookAgain()
    }

    private fun onPermissionsChanged(before: Granted, now: Granted) {
        if (now.notifications && !before.notifications) LibrePodsService.instance?.refreshDeviceNotifications()
        if (now.healthConnect != before.healthConnect) commonSettings.refresh()
        if (now.bluetooth && !before.bluetooth) {
            lookAgain()
            permissions.askForNotificationsOnce()
        } else if (now.phone && !before.phone) {
            lookAgain()
        }
    }

    /** Privacy & Sensors of the shown pair, where the heart rate settings are, else the app's start. */
    fun heartRateSettings(): Intent {
        val pair = airPods.state.value.activeDevice?.id
            ?: uiPrefs.getString(PREF_LAST_AIRPODS, null)?.takeIf(::isPaired)
        return if (app.lpPreferences.newDesign && pair != null) {
            SubPageActivity.intent(app, OpenPage(SubRoute.PrivacyAndSensors, pair))
        } else {
            Intent(app, MainActivity::class.java)
        }
    }

    private fun isPaired(address: String) =
        permissions.granted.bluetooth && bluetooth?.bondedDevices?.any { it.address == address } == true

    /** From the notification, the Island or a widget. */
    fun openAirPods(macAddress: MacAddress?) {
        state.start(MainTab.AirPods)
        // Another pair that is connected would take over right away, so only a connected one is worth picking
        val connected = LibrePodsService.instance?.devices?.value?.values.orEmpty().filter {
            it.connectionState.value == ConnectionState.CONNECTED
        }
        if (macAddress != null && (connected.isEmpty() || connected.any { it.macAddress == macAddress })) {
            airPods.select(macAddress.value)
        }
    }

    private fun open(intent: Intent) {
        try {
            val from = activity
            if (from != null) from.startActivity(intent) else app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't open ${intent.action ?: intent.component?.className}", e)
        }
    }

    private fun open(screen: Screen) = open(OldPageActivity.intent(app, screen))

    private inner class Host : LibrePodsUiHost {
        override val isSubPageInFront get() = activity is SubPageActivity

        override fun openSubPage(page: OpenPage) = open(SubPageActivity.intent(app, page))

        override fun openInstead(page: OpenPage): Boolean {
            val address = page.deviceId ?: return false
            if (page.route in ConnectedPages) return false
            // Where there's only one old page, that one opens right away
            val old = oldPages(page.route, MacAddress(address)).flatMap { it.pages }.singleOrNull() ?: return false
            open(old.screen(MacAddress(address)))
            return true
        }

        override fun closeSubPage(): Boolean {
            val page = activity as? SubPageActivity ?: return false
            page.finish()
            return true
        }

        override fun hostRows(page: Page, device: DeviceUiState?): List<HostRowGroup>? {
            when (page) {
                SubRoute.AppAbout -> return aboutPages
                SubRoute.AppLicenses -> return licensePages
                else -> Unit
            }
            val macAddress = MacAddress(device?.id ?: return null)
            return oldPages(page, macAddress).map { group ->
                HostRowGroup(
                    title = group.title,
                    rows = group.pages.map { old ->
                        HostRow(title = old.title, subtitle = old.subtitle, onClick = { open(old.screen(macAddress)) })
                    },
                )
            }
        }

        private fun oldPages(page: Page, macAddress: MacAddress) = oldPagesFor(
            page = page,
            capabilities = capabilities(macAddress),
            hearingAidAvailable = appSettings.values.actAsAppleDevice,
        )

        private fun capabilities(macAddress: MacAddress): Set<BaseCapability> {
            val device = LibrePodsService.instance?.devices?.value?.get(macAddress) as? AppleDevice ?: return emptySet()
            return AirPodsSpecs.getSpec(device.metadata.value.model).baseCapabilities
        }

        override fun applyPredictiveBack(context: Context, enabled: Boolean) = PredictiveBack.change(app, enabled, activity)

        override val supportsOverlayPreview = true

        override fun showIslandPreview(expanded: Boolean) {
            if (!previewingIsland) {
                previousIslandState = app.islandWindow.islandState
                previewingIsland = true
            }
            app.islandWindow.show(
                forcedState = if (expanded) IslandState.EXPANDED else IslandState.COMPACT,
                keepOpen = true,
            )
        }

        override fun hideIslandPreview() {
            if (!previewingIsland) return
            val previous = previousIslandState ?: IslandState.CLOSE
            previewingIsland = false
            previousIslandState = null
            app.islandWindow.endPreview()
            if (previous == IslandState.CLOSE) app.islandWindow.close() else app.islandWindow.changeState(previous)
        }

        override fun showCardPreview() {
            val now = System.currentTimeMillis()
            app.proximityCardWindow.show(
                name = "[Test] AirPods Pro",
                batteries = setOf(
                    Battery(BatteryComponent.LEFT, 70, BatteryStatus.CHARGING, BatterySource.AACP, now),
                    Battery(BatteryComponent.RIGHT, 68, BatteryStatus.NOT_CHARGING, BatterySource.AACP, now),
                    Battery(BatteryComponent.CASE, 20, BatteryStatus.CHARGING, BatterySource.AACP, now),
                ),
                spec = AirPodsSpecs.getSpec(AirPodsModel.AIRPODS_PRO_3),
                connect = CaseConnect.Offer,
            )
        }

        override fun hideCardPreview() = app.proximityCardWindow.close()

        override val isAccessibilityOverlayEnabled get() = accessibilityOverlayEnabled

        override fun openAccessibilitySettings() = open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

        override fun isGranted(permission: AppPermission) = permissions.granted.has(permission)
        override fun request(permission: AppPermission) = permissions.request(permission)

        override val appVersion = BuildConfig.VERSION_NAME
        override val forgetsInBluetoothSettings = true
        override val hasOldDesign = true

        override val mediaListener = ComponentName(app, LibrePodsNotificationListener::class.java)
    }

    private fun row(@StringRes title: Int, screen: Screen) = HostRow(title) { open(screen) }

    private val aboutPages = aboutLinks { url -> open(Intent(Intent.ACTION_VIEW, url.toUri())) }

    private val licensePages = listOf(HostRowGroup(null, listOf(row(R.string.all_open_source_licenses, Screen.OpenSourceLicenses))))

    private inner class FrontActivity : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            front = WeakReference(activity)
            PredictiveBack.onCreated(activity)
        }

        override fun onActivityResumed(activity: Activity) {
            front = WeakReference(activity)
            if (activity is MainActivity || activity is SubPageActivity || activity is OldPageActivity) {
                lookAgain()
                PredictiveBack.onResumed(activity)
            }
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
