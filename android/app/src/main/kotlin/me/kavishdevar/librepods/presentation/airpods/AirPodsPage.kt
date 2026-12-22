package me.kavishdevar.librepods.presentation.airpods

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavBackStack
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.billing.BillingManager
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.core.devices.Device
import me.kavishdevar.librepods.data.app.NightTheme
import me.kavishdevar.librepods.data.xposed.XposedRemotePrefProvider
import me.kavishdevar.librepods.presentation.navigation.DeviceScreen
import me.kavishdevar.librepods.presentation.navigation.Screen
import me.kavishdevar.librepods.services.LibrePodsNotificationListener
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.HostRow
import me.kavishdevar.librepods.ui.HostRowGroup
import me.kavishdevar.librepods.ui.LibrePodsDevicePage
import me.kavishdevar.librepods.ui.LibrePodsSubPage
import me.kavishdevar.librepods.ui.LibrePodsUiHost
import me.kavishdevar.librepods.ui.LibrePodsUiState
import me.kavishdevar.librepods.ui.SubRoute
import me.kavishdevar.librepods.ui.ThemeColorMode
import me.kavishdevar.librepods.ui.encode

private const val PREF_NEW_AIRPODS_PAGE = "new_airpods_page"

/** The shared UI's own settings, separate from LibrePods's and from the demo app's. */
private const val UI_PREFS = "shared_ui"

/** What [RememberedControls] keeps for each pair of AirPods. */
private const val CONTROL_PREFS = "airpods_controls"

/**
 * The "New AirPods page" switch, off by default. Kept out of the Room database, whose version would stop an
 * older APK from opening it.
 */
@Composable
internal fun rememberNewAirPodsPage(): MutableState<Boolean> {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    val value = remember(prefs) { mutableStateOf(prefs.getBoolean(PREF_NEW_AIRPODS_PAGE, false)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PREF_NEW_AIRPODS_PAGE) value.value = prefs.getBoolean(PREF_NEW_AIRPODS_PAGE, false)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(prefs, value) {
        object : MutableState<Boolean> by value {
            override var value: Boolean
                get() = value.value
                set(enabled) = prefs.edit { putBoolean(PREF_NEW_AIRPODS_PAGE, enabled) }
        }
    }
}

@Composable
internal fun rememberAirPodsUiState(
    backStack: NavBackStack<Screen>,
    backRequests: Channel<CompletableDeferred<Unit>>,
    devices: State<Map<MacAddress, Device<*, *, *>>>,
): LibrePodsUiState {
    val context = LocalContext.current
    val appData = (context.applicationContext as LibrePodsApplication).appDataRepository
    val appSettings by appData.settings.collectAsState()
    val state = remember(context, backStack) {
        LibrePodsUiState(
            prefs = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE),
            host = AirPodsPageHost(context, backStack, backRequests, devices),
        ).also { it.follow(appData.settings.value.nightMode) }
    }
    LaunchedEffect(state, appSettings.nightMode) { state.follow(appSettings.nightMode) }
    return state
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

/** The shared AirPods page, or with [route] one of the pages behind it. */
@Composable
internal fun AirPodsPage(state: LibrePodsUiState, device: AppleDevice, route: SubRoute?) {
    val context = LocalContext.current
    val viewModel: AirPodsPageViewModel = viewModel(
        key = "page:${device.macAddress.value}",
        factory = viewModelFactory {
            initializer {
                AirPodsPageViewModel(
                    device = device,
                    isPremium = BillingManager.provider.isPremium,
                    remembered = RememberedControls(
                        context.getSharedPreferences(CONTROL_PREFS, Context.MODE_PRIVATE),
                        device.macAddress,
                    ),
                    // The same check as in Device.disableA2dp
                    canDisconnectAudio = context.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") ==
                        PackageManager.PERMISSION_GRANTED,
                )
            }
        }
    )
    val devices = viewModel.uiState.collectAsState()
    if (route == null) {
        LibrePodsDevicePage(state = state, devices = devices::value, actions = viewModel)
    } else {
        LibrePodsSubPage(
            route = route,
            state = state,
            devices = devices::value,
            actions = viewModel
        )
    }
}

/** LibrePods's old pages, for what the shared pages can't do with real AirPods yet. */
internal enum class OldPage(@param:StringRes val title: Int, @param:StringRes val subtitle: Int? = null) {
    Connections(R.string.prox_connect_settings),
    AutomaticConnection(R.string.automatically_connect, R.string.on_the_previous_airpods_page),
    HiResMicrophone(R.string.hi_res_microphone_options),
    HearingProtection(R.string.hearing_protection),
    HearingAid(R.string.hearing_aid),
    PressAndHoldLeft(R.string.left),
    PressAndHoldRight(R.string.right),
    MuteCall(R.string.mute_unmute),
    HangUp(R.string.hang_up),
    HeadGestures(R.string.head_gestures),
    Accessibility(R.string.accessibility),
    HeartRate(R.string.heart_rate),
    Everything(R.string.previous_airpods_page, R.string.previous_airpods_page_description);

    fun screen(macAddress: MacAddress, context: Context): Screen = when (this) {
        Connections -> Screen.ProxConnectSettings(macAddress)
        HiResMicrophone -> Screen.MicrophoneSettings(macAddress)
        HearingProtection -> Screen.HearingProtection(macAddress)
        HearingAid -> Screen.HearingAid(macAddress)
        PressAndHoldLeft, PressAndHoldRight -> Screen.LongPress(macAddress, context.getString(title))
        MuteCall, HangUp -> Screen.CallControl(macAddress, context.getString(title))
        HeadGestures -> Screen.HeadTracking(macAddress)
        Accessibility -> Screen.Accessibility(macAddress)
        HeartRate -> Screen.HeartRate(macAddress)
        AutomaticConnection, Everything -> Screen.PreviousAppleScreen(macAddress)
    }
}

internal data class OldPageGroup(@param:StringRes val title: Int?, val pages: List<OldPage>)

/** What a row of the shared page leads to: groups of old pages, or none if this model has nothing there. */
internal fun oldPagesFor(
    route: SubRoute?,
    capabilities: Set<BaseCapability>,
    hearingAidAvailable: Boolean,
): List<OldPageGroup> = when (route) {
    null -> listOf(OldPageGroup(null, listOf(OldPage.Everything)))
    SubRoute.AudioAndRouting ->
        listOf(OldPageGroup(null, listOf(OldPage.Connections, OldPage.AutomaticConnection)))
    SubRoute.Microphone -> listOf(OldPageGroup(null, listOf(OldPage.HiResMicrophone)))
    SubRoute.HearingHealth -> listOf(
        OldPageGroup(
            title = null,
            pages = buildList {
                if (BaseCapability.PPE in capabilities) add(OldPage.HearingProtection)
                if (BaseCapability.HEARING_AID in capabilities && hearingAidAvailable) add(OldPage.HearingAid)
            },
        ),
    )
    SubRoute.ControlsAndGestures -> listOf(
        OldPageGroup(
            title = R.string.press_and_hold_airpods,
            pages = if (BaseCapability.STEM_CONFIG in capabilities) {
                listOf(OldPage.PressAndHoldLeft, OldPage.PressAndHoldRight)
            } else {
                emptyList()
            },
        ),
        OldPageGroup(R.string.call_controls, listOf(OldPage.MuteCall, OldPage.HangUp)),
        OldPageGroup(
            title = null,
            pages = if (BaseCapability.HEAD_GESTURES in capabilities) listOf(OldPage.HeadGestures) else emptyList(),
        ),
    )
    SubRoute.Accessibility -> listOf(OldPageGroup(null, listOf(OldPage.Accessibility)))
    SubRoute.PrivacyAndSensors -> listOf(OldPageGroup(null, listOf(OldPage.HeartRate)))
    // Optimized Charge Limit is on the old AirPods page itself
    SubRoute.Battery -> listOf(OldPageGroup(null, listOf(OldPage.Everything)))
    else -> emptyList()
}.filter { it.pages.isNotEmpty() }

/** The shared pages that work with real AirPods. The rest only leads to old pages. */
private val ConnectedPages = setOf(SubRoute.AudioAndRouting, SubRoute.Equalizer, SubRoute.Microphone)

private class AirPodsPageHost(
    private val context: Context,
    private val backStack: NavBackStack<Screen>,
    private val backRequests: Channel<CompletableDeferred<Unit>>,
    private val devices: State<Map<MacAddress, Device<*, *, *>>>,
) : LibrePodsUiHost {
    private val hearingAidAvailable by lazy { XposedRemotePrefProvider.create().getBoolean("vendor_id_hook", false) }

    // Every page is an entry in LibrePods's own back stack
    override val isSubPageInFront = true

    override fun openSubPage(route: SubRoute) {
        val macAddress = (backStack.lastOrNull() as? DeviceScreen)?.macAddress ?: return
        val onlyPage = oldPagesFor(route, capabilities(macAddress), hearingAidAvailable)
            .flatMap { it.pages }
            .singleOrNull()
        when {
            route !in ConnectedPages && onlyPage != null -> open(onlyPage.screen(macAddress, context))
            route in ConnectedPages || route == SubRoute.HearingHealth || route == SubRoute.ControlsAndGestures -> {
                val (key, flag) = route.encode()
                open(Screen.AirPodsSubPage(macAddress, key, flag))
            }
        }
    }

    override fun closeSubPage(): Boolean = backRequests.trySend(CompletableDeferred()).isSuccess

    // Only the AirPods page is shown so far
    override val hasSettingsTab = false

    override fun hostRows(route: SubRoute?, device: DeviceUiState): List<HostRowGroup>? {
        val macAddress = MacAddress(device.id)
        return oldPagesFor(route, capabilities(macAddress), hearingAidAvailable).map { group ->
            HostRowGroup(
                title = group.title,
                rows = group.pages.map { page ->
                    HostRow(
                        title = page.title,
                        subtitle = page.subtitle,
                        onClick = { open(page.screen(macAddress, context)) },
                    )
                },
            )
        }
    }

    private fun capabilities(macAddress: MacAddress): Set<BaseCapability> {
        val device = devices.value[macAddress] as? AppleDevice ?: return emptySet()
        return AirPodsSpecs.getSpec(device.metadata.value.model).baseCapabilities
    }

    private fun open(screen: Screen) {
        if (screen !in backStack) backStack.add(screen)
    }

    // The manifest already turns on predictive back
    override fun applyPredictiveBack(context: Context, enabled: Boolean) = Unit

    override val mediaListener = ComponentName(context, LibrePodsNotificationListener::class.java)
}
