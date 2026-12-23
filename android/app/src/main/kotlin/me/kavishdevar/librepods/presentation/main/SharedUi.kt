package me.kavishdevar.librepods.presentation.main

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.billing.BillingManager
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.data.app.NightTheme
import me.kavishdevar.librepods.data.xposed.XposedRemotePrefProvider
import me.kavishdevar.librepods.presentation.airpods.AllAirPods
import me.kavishdevar.librepods.presentation.airpods.AppleDeviceLink
import me.kavishdevar.librepods.presentation.airpods.ConnectedPages
import me.kavishdevar.librepods.presentation.airpods.RememberedControls
import me.kavishdevar.librepods.presentation.airpods.ShownAirPods
import me.kavishdevar.librepods.presentation.airpods.oldPagesFor
import me.kavishdevar.librepods.presentation.navigation.Screen
import me.kavishdevar.librepods.services.LibrePodsNotificationListener
import me.kavishdevar.librepods.services.LibrePodsService
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.HostRow
import me.kavishdevar.librepods.ui.HostRowGroup
import me.kavishdevar.librepods.ui.LibrePodsUiHost
import me.kavishdevar.librepods.ui.LibrePodsUiState
import me.kavishdevar.librepods.ui.MainTab
import me.kavishdevar.librepods.ui.OpenPage
import me.kavishdevar.librepods.ui.Page
import me.kavishdevar.librepods.ui.ThemeColorMode
import java.lang.ref.WeakReference
import kotlin.time.Duration.Companion.milliseconds

/** The shared UI's own settings, separate from LibrePods's and from the demo app's. */
private const val UI_PREFS = "shared_ui"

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
        shown = ShownAirPods(last = uiPrefs.getString(PREF_LAST_AIRPODS, null)),
        saveLast = { uiPrefs.edit { putString(PREF_LAST_AIRPODS, it) } },
        openBluetoothSettings = { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
    )

    val state = LibrePodsUiState(prefs = uiPrefs, host = Host()).also {
        it.follow(app.appDataRepository.settings.value.nightMode)
    }

    init {
        scope.launch { app.appDataRepository.settings.collect { state.follow(it.nightMode) } }
        app.registerActivityLifecycleCallbacks(FrontActivity())
    }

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
            hearingAidAvailable = XposedRemotePrefProvider.create().getBoolean("vendor_id_hook", false),
        )

        private fun capabilities(macAddress: MacAddress): Set<BaseCapability> {
            val device = LibrePodsService.instance?.devices?.value?.get(macAddress) as? AppleDevice ?: return emptySet()
            return AirPodsSpecs.getSpec(device.metadata.value.model).baseCapabilities
        }

        // The manifest already turns on predictive back
        override fun applyPredictiveBack(context: Context, enabled: Boolean) = Unit

        override val mediaListener = ComponentName(app, LibrePodsNotificationListener::class.java)
    }

    private inner class FrontActivity : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            front = WeakReference(activity)
        }

        override fun onActivityResumed(activity: Activity) {
            front = WeakReference(activity)
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}

/** Light or dark is set in one place, LibrePods's own appearance settings. */
private fun LibrePodsUiState.follow(nightMode: NightTheme) {
    val mode = when (nightMode) {
        NightTheme.System -> ThemeColorMode.System
        NightTheme.Light -> ThemeColorMode.Light
        NightTheme.Dark -> ThemeColorMode.Dark
    }
    if (themeColorMode != mode) selectThemeColorMode(mode)
}
