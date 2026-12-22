package me.kavishdevar.librepods.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import kotlin.math.abs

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
    val lastConnectedLabel: String,
    val battery: DeviceBattery = DeviceBattery(),
    /** Null when the model has no listening modes. */
    val listeningMode: ListeningModeState? = null,
    /** Null when the model doesn't have it. */
    val conversationAwareness: Boolean? = null,
    /** Null when the model or its firmware has no equalizer. */
    val equalizer: EqualizerState? = null,
) {
    val connected: Boolean get() = connection == DeviceConnectionState.Connected
    val nearby: Boolean get() = connection == DeviceConnectionState.Nearby
}

/** [devices] are ordered by last connection, most recent first. */
@Immutable
data class DevicesUiState(
    val devices: List<DeviceUiState> = emptyList(),
    val selectedDeviceId: String? = null,
    val connectingDeviceId: String? = null,
) {
    /** The device on the AirPods tab: a connected one if there is any, else the last one used. */
    val activeDevice: DeviceUiState?
        get() = devices.firstOrNull { it.connected && it.id == selectedDeviceId }
            ?: devices.firstOrNull { it.connected }
            ?: device(selectedDeviceId)
            ?: devices.firstOrNull { it.nearby }
            ?: devices.firstOrNull()

    fun device(id: String?): DeviceUiState? = devices.firstOrNull { it.id == id }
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
}

private val MissingBattery = BatteryReading(percent = 0, stale = true)

internal fun BatteryReading?.orMissing(): BatteryReading = this ?: MissingBattery

internal val BatteryReading.number: String
    get() = if (this === MissingBattery) "–" else "$percent"

internal val BatteryReading.label: String
    @Composable get() = if (this === MissingBattery) "–" else percentText(percent)

@Composable
internal fun percentText(percent: Int): String = stringResource(R.string.lpui_percent, percent)

/** True when both pods can share one battery ring. */
internal val DeviceBattery.podsCombined: Boolean
    get() {
        val left = left.orMissing()
        val right = right.orMissing()
        return left.charge == right.charge && left.stale == right.stale &&
            abs(left.percent - right.percent) <= 5
    }

internal val DeviceBattery.combinedPods: BatteryReading
    get() = listOf(left.orMissing(), right.orMissing()).minBy { it.percent }

internal fun DeviceBattery.asStale(): DeviceBattery = DeviceBattery(
    left = left?.asStale(),
    right = right?.asStale(),
    case = case?.asStale(),
    headset = headset?.asStale(),
)

private fun BatteryReading.asStale() = copy(charge = BatteryCharge.None, stale = true)
