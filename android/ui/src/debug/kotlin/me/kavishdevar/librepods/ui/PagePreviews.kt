package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.flow.flowOf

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
        supportsHeartRate = true,
        supportsLoudSoundReduction = true,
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
private class PreviewTheme(dark: Boolean, actAsAppleDevice: Boolean) : AppSettingsStore {
    override val values = AppSettings(
        themeMode = if (dark) ThemeColorMode.Dark else ThemeColorMode.Light,
        actAsAppleDevice = actAsAppleDevice,
    )
    override fun update(change: (AppSettings) -> AppSettings) = Unit
    override fun reset() = Unit
}

private open class NoActions(private val live: LiveHeartRate? = null) : DeviceActions {
    override fun heartRate(deviceId: String) = flowOf(live)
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
    live: LiveHeartRate? = null,
    actAsAppleDevice: Boolean = true,
) {
    val context = LocalContext.current
    val state = remember {
        LibrePodsUiState(
            prefs = context.getSharedPreferences("preview", Context.MODE_PRIVATE),
            host = PreviewHost(hasPermissions),
            app = PreviewTheme(dark, actAsAppleDevice),
            common = SimulatedCommonSettings(common),
        )
    }
    val connection = if (connected) DeviceConnectionState.Connected else DeviceConnectionState.Offline
    val devices = DevicesUiState(listOf(previewDevice.copy(connection = connection, settings = settings)))
    LibrePodsSubPage(OpenPage(route, previewDevice.id), state, { devices }, remember { NoActions(live) })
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

@Composable
private fun HeartRatePreview(
    dark: Boolean,
    heartRate: HeartRateSettings,
    live: LiveHeartRate? = null,
    alert: Boolean = false,
    connected: Boolean = true,
    hasPermissions: Boolean = true,
) = PagePreview(
    route = SubRoute.PrivacyAndSensors,
    dark = dark,
    connected = connected,
    hasPermissions = hasPermissions,
    common = CommonSettings(heartRate = heartRate),
    settings = previewDevice.settings.copy(heartRateAlert = alert, heartRateLimit = 150),
    live = live,
)

private val MeasureOn = HeartRateSettings(measure = true, background = HeartRateBackground.Every5Minutes, allowApps = true)

@Preview
@Composable
private fun HeartRateOffLight() = HeartRatePreview(dark = false, HeartRateSettings())

@Preview
@Composable
private fun HeartRateOffDark() = HeartRatePreview(dark = true, HeartRateSettings())

@Preview
@Composable
private fun HeartRateValueLight() = HeartRatePreview(dark = false, MeasureOn, LiveHeartRate.Value(72), alert = true)

@Preview
@Composable
private fun HeartRateValueDark() = HeartRatePreview(dark = true, MeasureOn, LiveHeartRate.Value(72), alert = true)

/** The alert is on, but nothing measures in the background. */
@Preview
@Composable
private fun HeartRateWaitingLight() =
    HeartRatePreview(dark = false, HeartRateSettings(measure = true), LiveHeartRate.Waiting, alert = true)

/** Health Connect was turned on, but not allowed. */
@Preview
@Composable
private fun HeartRateNotInEarDark() =
    HeartRatePreview(dark = true, HeartRateSettings(measure = true), LiveHeartRate.NotInEar, hasPermissions = false)

@Preview
@Composable
private fun HeartRateOtherDeviceLight() = HeartRatePreview(dark = false, MeasureOn, LiveHeartRate.OtherDevice)

@Preview
@Composable
private fun HeartRateOtherDeviceDark() = HeartRatePreview(dark = true, MeasureOn, LiveHeartRate.OtherDevice)

@Preview
@Composable
private fun HeartRateAwayLight() = HeartRatePreview(dark = false, MeasureOn, connected = false)

@Preview
@Composable
private fun ChargingNotificationsDark() = PagePreview(
    route = SubRoute.Battery,
    dark = true,
    connected = false,
    hasPermissions = false,
    common = CommonSettings(chargingNotifications = true),
    settings = previewDevice.settings.copy(optimizedChargeLimit = true),
)

/** One AirPod is known, then nothing is. */
@Composable
private fun UnknownBatteryPreview(dark: Boolean) = CouiTheme(darkTheme = dark) {
    Column(Modifier.background(CouiPageDefaults.themeColors(dark).background).padding(16.dp), Arrangement.spacedBy(24.dp)) {
        val known = DeviceBattery(left = BatteryReading(94), right = BatteryReading(38, BatteryCharge.Charging), case = BatteryReading(74, stale = true))
        for (battery in listOf(known, known.copy(right = null, case = null), DeviceBattery())) {
            Ios26HeroHeader(previewDevice.info, battery, dark)
            DeviceCompactBatteryRow(previewDevice.info, battery, usePodIcons = true, dark = dark)
        }
    }
}

@Preview(widthDp = 412)
@Composable
private fun UnknownBatteryLight() = UnknownBatteryPreview(dark = false)

@Preview(widthDp = 412)
@Composable
private fun UnknownBatteryDark() = UnknownBatteryPreview(dark = true)

private val Hearing = previewDevice.settings.copy(
    en352 = false,
    loudSoundReduction = true,
    customTransparency = CustomTransparency(
        on = true,
        levels = TransparencyLevel.entries.associateWith { it.middle ?: 0f } + (TransparencyLevel.Balance to -0.4f),
        conversationBoost = true,
    ),
)
private val HearingUnknown = Hearing.copy(loudSoundReduction = null, customTransparency = null)

@Preview(device = Tall)
@Composable
private fun HearingHealthLight() = PagePreview(SubRoute.HearingHealth, dark = false, settings = Hearing)

@Preview(device = Tall)
@Composable
private fun HearingHealthUnknownDark() = PagePreview(SubRoute.HearingHealth, dark = true, settings = HearingUnknown)

@Preview(device = Tall)
@Composable
private fun HearingHealthNoAppleDeviceDark() = PagePreview(SubRoute.HearingHealth, dark = true, settings = HearingUnknown, actAsAppleDevice = false)

@Preview(device = Tall)
@Composable
private fun HearingProtectionLight() = PagePreview(SubRoute.HearingProtection, dark = false, settings = Hearing)

@Preview(device = Tall)
@Composable
private fun HearingProtectionOffDark() = PagePreview(SubRoute.HearingProtection, dark = true, settings = Hearing.copy(loudSoundReduction = false))

@Preview(device = Tall)
@Composable
private fun HearingProtectionUnknownLight() = PagePreview(SubRoute.HearingProtection, dark = false, settings = HearingUnknown)

@Preview(device = Tall)
@Composable
private fun HearingProtectionNoAppleDeviceDark() = PagePreview(SubRoute.HearingProtection, dark = true, settings = HearingUnknown, actAsAppleDevice = false)

@Preview(device = Tall)
@Composable
private fun HearingProtectionEn352Light() = PagePreview(SubRoute.HearingProtection, dark = false, settings = Hearing.copy(en352 = true))

@Preview(device = Tall)
@Composable
private fun HearingProtectionEn352Dark() = PagePreview(SubRoute.HearingProtection, dark = true, settings = Hearing.copy(en352 = true))

@Preview(device = Tall)
@Composable
private fun TransparencyLight() = PagePreview(SubRoute.TransparencyCustomization, dark = false, settings = Hearing)

@Preview(device = Tall)
@Composable
private fun TransparencyDark() = PagePreview(SubRoute.TransparencyCustomization, dark = true, settings = Hearing)

@Preview(device = Tall)
@Composable
private fun TransparencyOffDark() = PagePreview(SubRoute.TransparencyCustomization, dark = true, settings = Hearing.with(SettingChange.CustomizeTransparency(false)))

@Preview(device = Tall)
@Composable
private fun TransparencyUnknownLight() = PagePreview(SubRoute.TransparencyCustomization, dark = false, settings = HearingUnknown)

@Preview(device = Tall)
@Composable
private fun TransparencyNoAppleDeviceDark() = PagePreview(SubRoute.TransparencyCustomization, dark = true, settings = HearingUnknown, actAsAppleDevice = false)
