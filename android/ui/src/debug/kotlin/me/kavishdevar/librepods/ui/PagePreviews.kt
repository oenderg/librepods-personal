package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.theme.CouiTheme

/*
 * Pages with made-up values, to look at without a phone: `android preview render :ui -o <dir> --fqn <name>`.
 * COUI-Kit's glass is left out of them, see supportsGlass.
 */

private val previewDevice = DeviceUiState(
    id = "preview",
    info = DeviceInfo(
        name = "AirPods",
        modelName = "AirPods",
        modelNumber = "",
        firmwareVersion = "",
        serialNumber = "",
        images = DeviceImages(R.drawable.lpui_ic_adaptive),
    ),
    connection = DeviceConnectionState.Connected,
    settings = DeviceSettings(
        microphone = MicrophoneMode.Automatic,
        connectionRule = ConnectionRule.Automatically,
        connectWhenFree = true,
        incomingCalls = TakeoverChoice.WhenPlaying.rule,
        media = TakeoverChoice.WhenIdle.rule,
    ),
)

private class PreviewHost(private val hasPermissions: Boolean) : LibrePodsUiHost {
    override val isSubPageInFront = true
    override fun openSubPage(page: OpenPage) = Unit
    override fun closeSubPage() = true
    override fun applyPredictiveBack(context: Context, enabled: Boolean) = Unit
    override fun isGranted(permission: AppPermission) = hasPermissions
    override val mediaListener = ComponentName("none", "none")
    override val appVersion = ""
}

/** The renderer's preferences can't be changed, so this keeps the theme. */
private class PreviewTheme(dark: Boolean) : AppSettingsStore {
    override val values = AppSettings(themeMode = if (dark) ThemeColorMode.Dark else ThemeColorMode.Light)
    override fun update(change: (AppSettings) -> AppSettings) = Unit
    override fun reset() = Unit
}

private object NoActions : DeviceActions {
    override fun select(deviceId: String) = Unit
    override fun connect(deviceId: String) = Unit
    override fun disconnect(deviceId: String) = Unit
    override fun forget(deviceId: String) = Unit
    override fun rename(deviceId: String, name: String) = Unit
    override fun setListeningMode(deviceId: String, mode: ListeningMode) = Unit
    override fun setAdaptiveLevel(deviceId: String, level: Float) = Unit
    override fun setOffModeAllowed(deviceId: String, allowed: Boolean) = Unit
    override fun setConversationAwareness(deviceId: String, enabled: Boolean) = Unit
    override fun setCustomEqualizer(deviceId: String, custom: Boolean) = Unit
    override fun setEqualizerBand(deviceId: String, band: EqualizerBand, level: Float) = Unit
    override fun change(deviceId: String, change: SettingChange) = Unit
}

@Composable
private fun PagePreview(
    route: SubRoute,
    dark: Boolean,
    connected: Boolean = true,
    hasPermissions: Boolean = true,
    common: CommonSettings = CommonSettings(),
    settings: DeviceSettings = previewDevice.settings,
) {
    val context = LocalContext.current
    val state = remember {
        LibrePodsUiState(
            prefs = context.getSharedPreferences("preview", Context.MODE_PRIVATE),
            host = PreviewHost(hasPermissions),
            app = PreviewTheme(dark),
            common = SimulatedCommonSettings(common),
        )
    }
    val connection = if (connected) DeviceConnectionState.Connected else DeviceConnectionState.Offline
    val devices = DevicesUiState(listOf(previewDevice.copy(connection = connection, settings = settings)))
    LibrePodsSubPage(OpenPage(route, previewDevice.id), state, { devices }, NoActions)
}

private const val Tall = "spec:width=412dp,height=1180dp,dpi=420"

private val Custom = previewDevice.settings.copy(
    incomingCalls = TakeoverRule(whenFree = true, whenIdle = false, whenPlaying = true),
    media = TakeoverRule(whenFree = false, whenIdle = true, whenPlaying = false),
)

private val HiResOn = HiResMicSettings(enabled = true, appCalls = true, noiseReduction = true)

@Preview(device = Tall)
@Composable
private fun ConnectionLight() = PagePreview(SubRoute.AutomaticConnections, dark = false, common = CommonSettings(true))

@Preview(device = Tall)
@Composable
private fun ConnectionDark() = PagePreview(SubRoute.AutomaticConnections, dark = true, common = CommonSettings(true))

/** Everything that can be missing: away, an unknown value, Custom, no phone permission and no LSPosed. */
@Preview(device = Tall)
@Composable
private fun ConnectionAwayLight() = PagePreview(
    route = SubRoute.AutomaticConnections,
    dark = false,
    connected = false,
    hasPermissions = false,
    common = CommonSettings(access = PhoneAccess(bluetoothHook = false)),
    settings = Custom.copy(connectionRule = null),
)

@Preview(device = Tall)
@Composable
private fun ConnectionAwayDark() = PagePreview(
    route = SubRoute.AutomaticConnections,
    dark = true,
    connected = false,
    hasPermissions = false,
    common = CommonSettings(access = PhoneAccess(bluetoothHook = false)),
    settings = Custom.copy(connectionRule = null),
)

/** What is in a sheet: the sheet itself is a window with glass, which the renderer can't draw. */
@Composable
private fun SheetPreview(dark: Boolean, content: @Composable () -> Unit) = CouiTheme(darkTheme = dark) {
    Box(Modifier.background(CouiPageDefaults.themeColors(dark).background).padding(top = 16.dp)) { content() }
}

@Preview(widthDp = 412)
@Composable
private fun CallsLight() = SheetPreview(dark = false) {
    IncomingCallsChoices(previewDevice.settings.incomingCalls!!, needsPermission = false, dark = false, onAllow = {}, onPick = {})
}

@Preview(widthDp = 412)
@Composable
private fun CallsDark() = SheetPreview(dark = true) {
    IncomingCallsChoices(previewDevice.settings.incomingCalls!!, needsPermission = false, dark = true, onAllow = {}, onPick = {})
}

@Preview(widthDp = 412)
@Composable
private fun CallsCustomLight() = SheetPreview(dark = false) {
    IncomingCallsChoices(Custom.incomingCalls!!, needsPermission = true, dark = false, onAllow = {}, onPick = {})
}

@Preview(widthDp = 412)
@Composable
private fun CallsCustomDark() = SheetPreview(dark = true) {
    IncomingCallsChoices(Custom.incomingCalls!!, needsPermission = true, dark = true, onAllow = {}, onPick = {})
}

@Preview(widthDp = 412)
@Composable
private fun MediaLight() = SheetPreview(dark = false) {
    MediaChoices(previewDevice.settings.media!!, dark = false, onPick = {})
}

@Preview(widthDp = 412)
@Composable
private fun MediaDark() = SheetPreview(dark = true) {
    MediaChoices(previewDevice.settings.media!!, dark = true, onPick = {})
}

@Preview(widthDp = 412)
@Composable
private fun MediaCustomLight() = SheetPreview(dark = false) {
    MediaChoices(Custom.media!!, dark = false, onPick = {})
}

@Preview(widthDp = 412)
@Composable
private fun MediaCustomDark() = SheetPreview(dark = true) {
    MediaChoices(Custom.media!!, dark = true, onPick = {})
}

@Preview
@Composable
private fun MicrophoneLight() = PagePreview(SubRoute.Microphone, dark = false, common = CommonSettings(hiResMic = HiResOn))

@Preview
@Composable
private fun MicrophoneAwayDark() = PagePreview(SubRoute.Microphone, dark = true, connected = false)

/** With the longest wait. */
@Preview(device = Tall)
@Composable
private fun HiResOnLight() = PagePreview(SubRoute.HiResMicrophone, dark = false, common = CommonSettings(hiResMic = HiResOn))

@Preview(device = Tall)
@Composable
private fun HiResOnDark() = PagePreview(SubRoute.HiResMicrophone, dark = true, common = CommonSettings(hiResMic = HiResOn))

@Preview(device = Tall)
@Composable
private fun HiResOffLight() = PagePreview(SubRoute.HiResMicrophone, dark = false)

@Preview(device = Tall)
@Composable
private fun HiResOffDark() = PagePreview(SubRoute.HiResMicrophone, dark = true)

private val KeepOn = HiResOn.copy(onlyBluetoothApps = false, waitForQuiet = false, keepOnSeconds = 7)

/** With the time after a recording, at a value between two steps. */
@Preview(device = Tall)
@Composable
private fun HiResKeepOnLight() = PagePreview(SubRoute.HiResMicrophone, dark = false, common = CommonSettings(hiResMic = KeepOn))

@Preview(device = Tall)
@Composable
private fun HiResKeepOnDark() = PagePreview(SubRoute.HiResMicrophone, dark = true, common = CommonSettings(hiResMic = KeepOn))

private val NothingAllowed = PhoneAccess(audioRouting = false, bluetoothHook = false, systemHook = false)

@Preview(device = Tall)
@Composable
private fun HiResNeedsHooksLight() = PagePreview(
    route = SubRoute.HiResMicrophone,
    dark = false,
    common = CommonSettings(hiResMic = HiResOn.copy(appCalls = false), access = NothingAllowed.copy(audioRouting = true)),
)

@Preview(device = Tall)
@Composable
private fun HiResNeedsRootModuleDark() =
    PagePreview(SubRoute.HiResMicrophone, dark = true, common = CommonSettings(hiResMic = HiResOn, access = NothingAllowed))

@Composable
private fun ConnectButtonPreview(nearby: Boolean, dark: Boolean, connecting: Boolean = false) = CouiTheme(darkTheme = dark) {
    Box(Modifier.background(CouiPageDefaults.themeColors(dark).background).padding(16.dp)) {
        ConnectButton(nearby, connecting, dark, onClick = {})
    }
}

@Preview(widthDp = 412)
@Composable
private fun ConnectNearbyLight() = ConnectButtonPreview(nearby = true, dark = false)

@Preview(widthDp = 412)
@Composable
private fun ConnectNearbyDark() = ConnectButtonPreview(nearby = true, dark = true)

@Preview(widthDp = 412)
@Composable
private fun ConnectNotDetectedLight() = ConnectButtonPreview(nearby = false, dark = false)

@Preview(widthDp = 412)
@Composable
private fun ConnectNotDetectedDark() = ConnectButtonPreview(nearby = false, dark = true)

@Preview(widthDp = 412)
@Composable
private fun ConnectingLight() = ConnectButtonPreview(nearby = false, dark = false, connecting = true)

@Preview(widthDp = 320, fontScale = 2f)
@Composable
private fun ConnectNotDetectedNarrow() = ConnectButtonPreview(nearby = false, dark = false)

@Preview
@Composable
private fun UnsupportedPhoneDark() = CouiTheme(darkTheme = true) {
    Box(Modifier.background(CouiPageDefaults.themeColors(true).background)) {
        NoticeCard(DeviceNotice.UnsupportedPhone, dark = true, onAction = {})
    }
}
