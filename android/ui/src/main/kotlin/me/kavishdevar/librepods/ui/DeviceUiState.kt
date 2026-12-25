package me.kavishdevar.librepods.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/*
 * Everything the shared screens know about AirPods. The host app builds these from its own source
 * (fake devices in :demo) and reacts to DeviceActions by publishing a new DevicesUiState.
 */

enum class ListeningMode(
    @param:StringRes val label: Int,
    @param:StringRes val description: Int,
    /** For the narrow space below its icon. */
    @param:StringRes val multilineLabel: Int = label,
) {
    Off(R.string.lpui_mode_off, R.string.lpui_mode_off_description),
    Transparency(R.string.lpui_mode_transparency, R.string.lpui_mode_transparency_description),
    Adaptive(R.string.lpui_mode_adaptive, R.string.lpui_mode_adaptive_description),
    NoiseCancellation(
        R.string.lpui_mode_noise_cancellation,
        R.string.lpui_mode_noise_cancellation_description,
        R.string.lpui_mode_noise_cancellation_two_lines,
    ),
}

enum class DeviceConnectionState { Connected, Nearby, Offline }

enum class BatteryPart { Left, Right, Case, Headset }

enum class BatteryCharge {
    None,
    Charging,

    /** Optimized Battery Charging: the AirPods stop at a limit below 100%. */
    Optimized,
}

/** One battery level. [stale] means it is the last known level, not a current one. */
@Immutable
data class BatteryReading(
    val percent: Int,
    val charge: BatteryCharge = BatteryCharge.None,
    val stale: Boolean = false,
) {
    val charging: Boolean get() = charge != BatteryCharge.None
}

/** Null parts have no known level. Over-ear models only use [headset]. */
@Immutable
data class DeviceBattery(
    val left: BatteryReading? = null,
    val right: BatteryReading? = null,
    val case: BatteryReading? = null,
    val headset: BatteryReading? = null,
)

/** [adaptiveLevel] runs from 0 to 1 along the Adaptive slider, left to right. */
@Immutable
data class ListeningModeState(
    val mode: ListeningMode,
    val offAllowed: Boolean = false,
    val adaptiveLevel: Float = 0.5f,
    /** False when the model has listening modes, but not Adaptive. */
    val adaptiveSupported: Boolean = true,
    /** False when the model can't show or hide the Off mode. */
    val offSettingSupported: Boolean = true,
) {
    /** The modes to choose from. Off is listed while it's active, even if it's hidden otherwise. */
    val modes: List<ListeningMode>
        get() = ListeningMode.entries.filter {
            when (it) {
                ListeningMode.Off -> offAllowed || mode == ListeningMode.Off
                ListeningMode.Adaptive -> adaptiveSupported
                else -> true
            }
        }
}

enum class EqualizerBand { Low, Mid, High }

/** The modes that press and hold can cycle through. Off only counts once it's allowed. */
val ListeningModeState.holdModes: List<ListeningMode>
    get() = modes.filter { it != ListeningMode.Off || offAllowed }

/** Bands run from 0 to 1; 0.5 is flat. They are kept while [custom] is off. */
@Immutable
data class EqualizerState(
    val custom: Boolean = false,
    val low: Float = 0.5f,
    val mid: Float = 0.5f,
    val high: Float = 0.5f,
) {
    fun with(band: EqualizerBand, level: Float): EqualizerState = when (band) {
        EqualizerBand.Low -> copy(low = level)
        EqualizerBand.Mid -> copy(mid = level)
        EqualizerBand.High -> copy(high = level)
    }
}

/** The sliders of customized Transparency. [middle] is where a slider with two directions snaps to. */
enum class TransparencyLevel(val range: ClosedFloatingPointRange<Float>, val middle: Float? = null) {
    /** What both ears have in common. */
    Amplification(-1f..1f),

    /** More on the left, or more on the right. */
    Balance(-1f..1f, middle = 0f),

    /** Darker, or brighter. */
    Tone(-1f..1f, middle = 0f),
    AmbientNoiseReduction(0f..1f),
    OwnVoice(0f..1f, middle = 0.5f),
}

/** From 0 to 1 along the slider. */
internal fun TransparencyLevel.positionOf(value: Float): Float =
    ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

/**
 * Close to the middle counts as the middle. iPads miss it by up to 0.01 too. Rounded, because some levels are calculated
 * from what the AirPods store and come back a tiny bit different.
 */
internal fun TransparencyLevel.snapped(value: Float): Float {
    val within = 0.025f * (range.endInclusive - range.start)
    return if (middle != null && abs(value - middle) <= within) middle else (value.coerceIn(range) * 1000f).roundToInt() / 1000f
}

/** Where the slider is. It has to be somewhere while the value isn't known, but is greyed out then. */
internal fun TransparencyLevel.shown(value: Float?): Float = if (value == null) middle ?: range.start else snapped(value)

/** The levels are kept while it isn't [on]. [levels] has no entry for what the AirPods don't have. */
@Immutable
data class CustomTransparency(
    val on: Boolean,
    val levels: Map<TransparencyLevel, Float>,
    val conversationBoost: Boolean,
)

/** The tone volume the AirPods can be set to, in percent. */
val ToneVolumeRange = 15f..100f

/** Settings that a [SettingChange] changes. Null means that the model doesn't have it, or that its value isn't known. */
@Immutable
data class DeviceSettings(
    val earDetection: Boolean? = null,
    /** Only does something while [earDetection] is on. */
    val disconnectWhenNotWearing: Boolean? = null,
    /** False when the host app isn't allowed to disconnect audio. */
    val canDisconnectAudio: Boolean = true,
    val personalizedVolume: Boolean? = null,
    val pauseWhenAsleep: Boolean? = null,
    val microphone: MicrophoneMode? = null,
    /**
     * What press and hold cycles through, on both sides. Fewer than two while nobody knows what the AirPods use, or
     * until the user has picked enough.
     */
    val holdModes: Set<ListeningMode>? = null,
    /** The other gesture ends the call. */
    val muteGesture: PressGesture? = null,
    val headGestures: Boolean? = null,
    val pressSpeed: PressSpeed? = null,
    val pressDuration: PressDuration? = null,
    val oneAirPodAnc: Boolean? = null,
    /** In percent, see [ToneVolumeRange]. */
    val toneVolume: Float? = null,
    val volumeSwipe: Boolean? = null,
    val swipeWait: SwipeWait? = null,
    val optimizedChargeLimit: Boolean? = null,
    val en352: Boolean? = null,
    /** Null while it isn't known, see [DeviceActions.hearing]. Its row is greyed out then instead of missing. */
    val loudSoundReduction: Boolean? = null,
    /** Null while it isn't known, like [loudSoundReduction]. */
    val customTransparency: CustomTransparency? = null,
    /** The AirPods keep it. Null while nobody knows it. */
    val connectionRule: ConnectionRule? = null,
    /** Connect as soon as they are nearby and no other device has them. */
    val connectWhenFree: Boolean? = null,
    /** What happens when this phone rings. */
    val incomingCalls: TakeoverRule? = null,
    /** What happens when media starts on this phone. */
    val media: TakeoverRule? = null,
    /** Notify about a high heart rate. */
    val heartRateAlert: Boolean? = null,
    /** When [heartRateAlert] notifies, see [HeartRateLimitRange]. */
    val heartRateLimit: Int? = null,
) {
    fun with(change: SettingChange): DeviceSettings = when (change) {
        is SettingChange.EarDetection -> copy(earDetection = change.on)
        is SettingChange.DisconnectWhenNotWearing -> copy(disconnectWhenNotWearing = change.on)
        is SettingChange.PersonalizedVolume -> copy(personalizedVolume = change.on)
        is SettingChange.PauseWhenAsleep -> copy(pauseWhenAsleep = change.on)
        is SettingChange.Microphone -> copy(microphone = change.mode)
        is SettingChange.HoldModes -> copy(holdModes = change.modes)
        is SettingChange.MuteGesture -> copy(muteGesture = change.gesture)
        is SettingChange.HeadGestures -> copy(headGestures = change.on)
        is SettingChange.Speed -> copy(pressSpeed = change.speed)
        is SettingChange.Duration -> copy(pressDuration = change.duration)
        is SettingChange.OneAirPodAnc -> copy(oneAirPodAnc = change.on)
        is SettingChange.ToneVolume -> copy(toneVolume = change.percent)
        is SettingChange.VolumeSwipe -> copy(volumeSwipe = change.on)
        is SettingChange.Wait -> copy(swipeWait = change.wait)
        is SettingChange.OptimizedChargeLimit -> copy(optimizedChargeLimit = change.on)
        is SettingChange.En352 -> copy(en352 = change.on)
        is SettingChange.LoudSoundReduction -> copy(loudSoundReduction = change.on)
        is SettingChange.CustomizeTransparency -> copy(customTransparency = customTransparency?.copy(on = change.on))
        is SettingChange.Transparency -> copy(
            customTransparency = customTransparency?.let { it.copy(levels = it.levels + (change.level to change.value)) },
        )
        is SettingChange.ConversationBoost -> copy(customTransparency = customTransparency?.copy(conversationBoost = change.on))
        is SettingChange.Connection -> copy(connectionRule = change.rule)
        is SettingChange.ConnectWhenFree -> copy(connectWhenFree = change.on)
        is SettingChange.IncomingCalls -> copy(incomingCalls = change.choice.rule)
        is SettingChange.Media -> copy(media = change.choice.rule)
        is SettingChange.HeartRateAlert -> copy(heartRateAlert = change.on)
        is SettingChange.HeartRateLimit -> copy(heartRateLimit = change.beatsPerMinute)
    }
}

/** One of the [DeviceSettings] with its new value. */
sealed interface SettingChange {
    data class EarDetection(val on: Boolean) : SettingChange
    data class DisconnectWhenNotWearing(val on: Boolean) : SettingChange
    data class PersonalizedVolume(val on: Boolean) : SettingChange
    data class PauseWhenAsleep(val on: Boolean) : SettingChange
    data class Microphone(val mode: MicrophoneMode) : SettingChange

    /** With fewer than two modes the user is still choosing. */
    data class HoldModes(val modes: Set<ListeningMode>) : SettingChange
    data class MuteGesture(val gesture: PressGesture) : SettingChange
    data class HeadGestures(val on: Boolean) : SettingChange
    data class Speed(val speed: PressSpeed) : SettingChange
    data class Duration(val duration: PressDuration) : SettingChange
    data class OneAirPodAnc(val on: Boolean) : SettingChange

    /** Sent for every step while the slider is dragged. */
    data class ToneVolume(val percent: Float) : SettingChange
    data class VolumeSwipe(val on: Boolean) : SettingChange
    data class Wait(val wait: SwipeWait) : SettingChange
    data class OptimizedChargeLimit(val on: Boolean) : SettingChange
    data class En352(val on: Boolean) : SettingChange
    data class LoudSoundReduction(val on: Boolean) : SettingChange
    data class CustomizeTransparency(val on: Boolean) : SettingChange

    /** Sent for every step while the slider is dragged. */
    data class Transparency(val level: TransparencyLevel, val value: Float) : SettingChange
    data class ConversationBoost(val on: Boolean) : SettingChange
    data class Connection(val rule: ConnectionRule) : SettingChange
    data class ConnectWhenFree(val on: Boolean) : SettingChange
    data class IncomingCalls(val choice: TakeoverChoice) : SettingChange
    data class Media(val choice: TakeoverChoice) : SettingChange
    data class HeartRateAlert(val on: Boolean) : SettingChange
    data class HeartRateLimit(val beatsPerMinute: Int) : SettingChange
}

/** The selection after a tap on [mode], or null if that would leave only one. */
internal fun Set<ListeningMode>.toggled(mode: ListeningMode): Set<ListeningMode>? = when {
    mode !in this -> this + mode
    size == 2 -> null
    else -> this - mode
}

@Immutable
data class DeviceImages(
    @param:DrawableRes val main: Int,
    @param:DrawableRes val left: Int = main,
    @param:DrawableRes val right: Int = main,
    @param:DrawableRes val case: Int = main,
)

@Immutable
data class DeviceInfo(
    val name: String,
    val modelName: String,
    val modelNumber: String,
    val firmwareVersion: String,
    val serialNumber: String,
    val images: DeviceImages,
    val overEar: Boolean = false,
    val supportsHeartRate: Boolean = false,
    val supportsLoudSoundReduction: Boolean = false,
    /** Null when the host app can't read it. */
    val caseFirmwareVersion: String? = null,
) {
    val serialMasked: String get() = "••••••••" + serialNumber.takeLast(4)
}

@Immutable
data class DeviceUiState(
    val id: String,
    val info: DeviceInfo,
    val connection: DeviceConnectionState,
    /** Null when the host app doesn't know it. */
    val lastConnectedLabel: String? = null,
    val battery: DeviceBattery = DeviceBattery(),
    /** Null when the model has no listening modes. */
    val listeningMode: ListeningModeState? = null,
    /** Null when the model doesn't have it. */
    val conversationAwareness: Boolean? = null,
    /** Null when the model or its firmware has no equalizer. */
    val equalizer: EqualizerState? = null,
    val settings: DeviceSettings = DeviceSettings(),
) {
    val connected: Boolean get() = connection == DeviceConnectionState.Connected
    val nearby: Boolean get() = connection == DeviceConnectionState.Nearby
}

/** Why no AirPods can be used. Shown with a button for [DeviceActions.resolve]. */
enum class DeviceNotice(@param:StringRes val title: Int, @param:StringRes val text: Int, @param:StringRes val action: Int) {
    UnsupportedPhone(R.string.lpui_unsupported_phone, R.string.lpui_unsupported_phone_text, R.string.lpui_unsupported_phone_action),
    BluetoothPermission(R.string.lpui_allow_bluetooth, R.string.lpui_allow_bluetooth_text, R.string.lpui_allow_bluetooth_action),
    BluetoothOff(R.string.lpui_bluetooth_off, R.string.lpui_bluetooth_off_text, R.string.lpui_bluetooth_off_action),
}

/** [selectedDeviceId] is the pair on the AirPods tab. The host app decides when that changes. */
@Immutable
data class DevicesUiState(
    val devices: List<DeviceUiState> = emptyList(),
    val selectedDeviceId: String? = null,
    val connectingDeviceId: String? = null,
    val notice: DeviceNotice? = null,
) {
    /** The device on the AirPods tab. */
    val activeDevice: DeviceUiState?
        get() = device(selectedDeviceId)
            ?: devices.firstOrNull { it.connected }
            ?: devices.firstOrNull { it.nearby }
            ?: devices.firstOrNull()

    fun device(id: String?): DeviceUiState? = devices.firstOrNull { it.id == id }

    /** For a page that belongs to one pair and must never show another one. */
    internal fun only(id: String): DevicesUiState = copy(devices = devices.filter { it.id == id }, selectedDeviceId = id)
}

/** What the shared screens can ask of the host app. Results arrive as a new [DevicesUiState]. */
interface DeviceActions {
    fun select(deviceId: String)
    fun connect(deviceId: String)
    fun disconnect(deviceId: String)
    fun forget(deviceId: String)
    fun rename(deviceId: String, name: String)
    fun setListeningMode(deviceId: String, mode: ListeningMode)

    /** Called for every step while the slider is dragged. */
    fun setAdaptiveLevel(deviceId: String, level: Float)
    fun setOffModeAllowed(deviceId: String, allowed: Boolean)
    fun setConversationAwareness(deviceId: String, enabled: Boolean)
    fun setCustomEqualizer(deviceId: String, custom: Boolean)

    /** Called for every step while a band is dragged. */
    fun setEqualizerBand(deviceId: String, band: EqualizerBand, level: Float)
    fun change(deviceId: String, change: SettingChange)

    /** The AirPods measure while this is collected, if [HeartRateSettings.measure] is on. Null while nothing is known. */
    fun heartRate(deviceId: String): Flow<LiveHeartRate?> = emptyFlow()

    /** Takes the AirPods from the other device, also while it plays, so that they measure: [LiveHeartRate.OtherDevice]. */
    fun measureHere(deviceId: String) = Unit

    /**
     * The AirPods don't report [DeviceSettings.loudSoundReduction] and [DeviceSettings.customTransparency], they have to
     * be asked. Collected while a page with them is visible.
     */
    fun hearing(deviceId: String): Flow<Unit> = emptyFlow()

    /** The button of [notice]. */
    fun resolve(notice: DeviceNotice) = Unit
}

private val MissingBattery = BatteryReading(percent = 0, stale = true)

/** Drawn as an empty ring without a number. */
internal val BatteryReading.isUnknown: Boolean get() = this === MissingBattery

internal fun BatteryReading?.orMissing(): BatteryReading = this ?: MissingBattery

internal val BatteryReading.number: String
    get() = if (isUnknown) "" else "$percent"

internal val BatteryReading.label: String
    @Composable get() = if (isUnknown) "" else percentText(percent)

@Composable
internal fun percentText(percent: Int): String = stringResource(R.string.lpui_percent, percent)

/** True when both pods can share one battery ring. */
internal val DeviceBattery.podsCombined: Boolean
    get() {
        val left = left.orMissing()
        val right = right.orMissing()
        return left.isUnknown == right.isUnknown && left.charge == right.charge && left.stale == right.stale &&
            abs(left.percent - right.percent) <= 5
    }

internal val DeviceBattery.combinedPods: BatteryReading
    get() = listOf(left.orMissing(), right.orMissing()).minBy { it.percent }

/** Whether there is anything to show where unknown parts are left out. */
internal val DeviceBattery.isKnown: Boolean get() = listOfNotNull(left, right, case, headset).isNotEmpty()

internal fun DeviceBattery.asStale(): DeviceBattery = DeviceBattery(
    left = left?.asStale(),
    right = right?.asStale(),
    case = case?.asStale(),
    headset = headset?.asStale(),
)

private fun BatteryReading.asStale() = copy(charge = BatteryCharge.None, stale = true)
