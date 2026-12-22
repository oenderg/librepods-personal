package me.kavishdevar.librepods.ui

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import kotlin.math.abs

/*
 * Everything the shared screens know about AirPods. The host app builds these from its own source
 * (fake devices in :demo) and reacts to DeviceActions by publishing a new DevicesUiState.
 */

enum class ListeningMode(val label: String, val multilineLabel: String, val description: String) {
    Off("Off", "Off", "Turns off noise cancellation and transparency"),
    Transparency("Transparency", "Transparency", "Lets in external sounds"),
    Adaptive("Adaptive", "Adaptive", "Dynamically adjusts external noise"),
    NoiseCancellation("Noise Cancellation", "Noise\nCancellation", "Blocks out external sounds"),
}

enum class DeviceConnectionState(val label: String) {
    Connected("Connected"),
    Nearby("Nearby"),
    Offline("Offline"),
}

enum class BatteryPart { Left, Right, Case, Headset }

/** One battery level. [stale] means it is the last known level, not a current one. */
@Immutable
data class BatteryReading(
    val percent: Int,
    val charging: Boolean = false,
    val stale: Boolean = false,
)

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
)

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
}

private val MissingBattery = BatteryReading(percent = 0, stale = true)

internal fun BatteryReading?.orMissing(): BatteryReading = this ?: MissingBattery

internal val BatteryReading.number: String
    get() = if (this === MissingBattery) "–" else "$percent"

internal val BatteryReading.label: String
    get() = if (this === MissingBattery) "–" else "$percent%"

/** True when both pods can share one battery ring. */
internal val DeviceBattery.podsCombined: Boolean
    get() {
        val left = left.orMissing()
        val right = right.orMissing()
        return left.charging == right.charging && left.stale == right.stale &&
            abs(left.percent - right.percent) <= 5
    }

internal val DeviceBattery.combinedPods: BatteryReading
    get() = listOf(left.orMissing(), right.orMissing()).minBy { it.percent }

internal fun DeviceBattery.asStale(): DeviceBattery = DeviceBattery(
    left = left?.copy(charging = false, stale = true),
    right = right?.copy(charging = false, stale = true),
    case = case?.copy(charging = false, stale = true),
    headset = headset?.copy(charging = false, stale = true),
)
