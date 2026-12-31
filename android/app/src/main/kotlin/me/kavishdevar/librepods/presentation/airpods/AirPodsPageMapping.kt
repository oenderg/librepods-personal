package me.kavishdevar.librepods.presentation.airpods

import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacketLog
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.ControlCommandPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.CustomEqPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommand
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.bluetooth.aacp.types.CustomEq
import me.kavishdevar.librepods.core.data.apple.BuddyState
import me.kavishdevar.librepods.core.devices.AirPodsModel
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleMetadata
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.PacketDestination
import me.kavishdevar.librepods.core.devices.SensorAccess
import me.kavishdevar.librepods.core.devices.isCurrent
import me.kavishdevar.librepods.core.devices.sensorAccess
import me.kavishdevar.librepods.ui.BatteryCharge
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.DeviceBattery
import me.kavishdevar.librepods.ui.DeviceConnectionState
import me.kavishdevar.librepods.ui.DeviceImages
import me.kavishdevar.librepods.ui.DeviceInfo
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.EqualizerState
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.ListeningModeState
import kotlin.math.roundToInt
import me.kavishdevar.librepods.core.R as coreR
import me.kavishdevar.librepods.ui.LiveHeartRate

/*
 * Turns what LibrePods knows about a pair of AirPods into the state of the shared AirPods page.
 */

internal typealias ControlValues = Map<ControlCommandIdentifier, ByteArray>

/** A listening mode the user picked when the AirPods had sent [reportsBefore] reports. */
internal data class PickedMode(val mode: ListeningMode, val reportsBefore: Int)

/** What the user picked on the page, shown until the device state catches up. */
internal data class PendingChanges(
    val mode: PickedMode? = null,
    val adaptiveLevel: Float? = null,
    val equalizer: EqualizerState? = null,
    val toneVolume: Float? = null,
    /** With fewer than [MinHoldModes], the user is still choosing and nothing is sent. */
    val holdModes: Set<ListeningMode>? = null,
) {
    /**
     * Drops the changes that have arrived. The AirPods answer a new listening mode, so that one waits for a
     * report that came after it. They don't answer the others, which are done once they were sent.
     */
    fun settle(reports: AirPodsReports, controls: ControlValues, customEq: CustomEq) = PendingChanges(
        mode = mode?.takeIf { it.mode != reports.mode || reports.modeReports <= it.reportsBefore },
        adaptiveLevel = adaptiveLevel?.takeIf { it.toPercent() != controls.adaptiveStrength },
        equalizer = equalizer?.takeIf { !it.matches(customEq) },
        toneVolume = toneVolume?.takeIf { it.roundToInt() != controls.toneVolume },
        holdModes = holdModes?.takeIf { picked ->
            val known = controls.holdModes.orEmpty()
            if (picked.size < MinHoldModes) known.size < MinHoldModes else picked != known
        },
    )
}

/** The last known control values. LibrePods clears its own copy on a disconnect, but the page still shows them. */
internal class KeptControls {
    var values: ControlValues = emptyMap()
        private set
    private var earlier: ControlValues = emptyMap()
    private var wasConnected = false

    /** After a while without updates, which may have hidden a reconnect. */
    fun catchUp() {
        wasConnected = false
    }

    fun update(isConnected: Boolean, controls: ControlValues) {
        if (isConnected && !wasConnected) {
            // The AirPods report their values one by one. LibrePodsService starts over with ear detection.
            earlier = values - ControlCommandIdentifier.EAR_DETECTION_CONFIG
        }
        wasConnected = isConnected
        if (controls.isEmpty()) return
        if (isConnected) {
            values = earlier + controls
        } else if (values.isEmpty()) {
            // From LibrePods's database. Later ones are changes that can't be sent and are taken back.
            values = controls
        }
    }
}

/**
 * What the AirPods themselves reported last. LibrePods writes a change into its own state before the AirPods have
 * answered, so that can't tell whether the change went through.
 */
internal class AirPodsReports {
    var mode: ListeningMode? = null
        private set

    /** How many listening mode reports there were. */
    var modeReports = 0
        private set

    /** False while LibrePods only has its flat default, which isn't what the AirPods use. */
    var hasEqualizer = false
        private set

    /** The last [NeverReported] values that went out, from any page. */
    var unreported: ControlValues = emptyMap()
        private set
    private var firstModeOfConnection = true
    private var read = AACPPacketLog()

    fun update(state: AppleState) {
        val log = state.aacpPackets
        // It starts over with every connection
        val continues = log.continues(read)
        if (!continues) firstModeOfConnection = true
        for (packet in log.since(if (continues) read.end else 0)) {
            if (packet is ControlCommandPacket && packet.controlCommand.identifier in NeverReported) {
                unreported = unreported + (packet.controlCommand.identifier to packet.controlCommand.value)
            }
            if (packet.destination != PacketDestination.HOST) continue
            if (packet is CustomEqPacket) hasEqualizer = true
            if (packet is ControlCommandPacket) read(packet.controlCommand)
        }
        read = log
        // Nothing reported yet: the saved value from the last connection
        if (mode == null) mode = listeningModeOf(state.controlStates.byte(ControlCommandIdentifier.LISTENING_MODE))
    }

    private fun read(command: ControlCommand) {
        if (command.identifier != ControlCommandIdentifier.LISTENING_MODE) return
        val reported = listeningModeOf(command.value.firstOrNull()) ?: return
        // Every connection starts with Off, whatever the mode is. The real one follows within a few seconds, Off too.
        val placeholder = firstModeOfConnection && reported == ListeningMode.Off
        firstModeOfConnection = false
        if (placeholder) return
        mode = reported
        modeReports++
    }
}

internal fun hasListeningModes(metadata: AppleMetadata) =
    BaseCapability.LISTENING_MODE in AirPodsSpecs.getSpec(metadata.model).baseCapabilities

/** The listening modes to offer with [mode] active, or null for AirPods without them or before the mode is known. */
internal fun listeningModeState(
    metadata: AppleMetadata,
    controls: ControlValues,
    mode: ListeningMode?,
    adaptiveLevel: Float? = null,
): ListeningModeState? {
    val capabilities = AirPodsSpecs.getSpec(metadata.model).baseCapabilities
    if (!hasListeningModes(metadata) || mode == null) return null
    return ListeningModeState(
        mode = mode,
        offAllowed = controls.isOn(ControlCommandIdentifier.ALLOW_OFF_OPTION) == true,
        adaptiveLevel = adaptiveLevel ?: ((controls.adaptiveStrength ?: 50) / 100f),
        adaptiveSupported = BaseCapability.ADAPTIVE_AUDIO in capabilities,
        offSettingSupported = BaseCapability.LOUD_SOUND_REDUCTION in capabilities && metadata.firmwareMajor >= 8,
    )
}

internal fun airPodsPageState(
    macAddress: MacAddress,
    connection: ConnectionState,
    metadata: AppleMetadata,
    battery: Set<Battery>,
    controls: ControlValues,
    customEq: CustomEq?,
    reportedMode: ListeningMode?,
    pending: PendingChanges = PendingChanges(),
    isPremium: Boolean = true,
    saved: AppleSettings = AppleSettings(),
    canDisconnectAudio: Boolean = true,
): DeviceUiState {
    val capabilities = AirPodsSpecs.getSpec(metadata.model).baseCapabilities
    val mode = pending.mode?.mode ?: reportedMode
    return DeviceUiState(
        id = macAddress.value,
        info = metadata.toDeviceInfo(),
        connection = when (connection) {
            ConnectionState.CONNECTED -> DeviceConnectionState.Connected
            ConnectionState.AVAILABLE, ConnectionState.CONNECTING -> DeviceConnectionState.Nearby
            ConnectionState.DISCONNECTING, ConnectionState.DISCONNECTED -> DeviceConnectionState.Offline
        },
        battery = battery.toDeviceBattery(),
        listeningMode = listeningModeState(metadata, controls, mode, pending.adaptiveLevel),
        conversationAwareness = if (isPremium && BaseCapability.CONVERSATION_AWARENESS in capabilities) {
            controls.isOn(ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG)
        } else {
            null
        },
        equalizer = if (metadata.firmwareMajor >= 9) pending.equalizer ?: customEq?.toEqualizerState() else null,
        settings = deviceSettings(capabilities, controls, saved, isPremium, canDisconnectAudio).let {
            it.copy(
                toneVolume = pending.toneVolume ?: it.toneVolume,
                holdModes = pending.holdModes ?: it.holdModes,
            )
        },
    )
}

internal fun Set<Battery>.toDeviceBattery(): DeviceBattery {
    fun reading(component: BatteryComponent) = firstOrNull { it.component == component }?.toReading()
    return DeviceBattery(
        left = reading(BatteryComponent.LEFT),
        right = reading(BatteryComponent.RIGHT),
        case = reading(BatteryComponent.CASE),
        headset = reading(BatteryComponent.HEADSET),
    )
}

/** Null when there is no usable level. Parts that are away are reported with their last level, or 0 without one. */
private fun Battery.toReading(): BatteryReading? {
    val stale = !isCurrent
    if (level !in (if (stale) 1 else 0)..100) return null
    return BatteryReading(
        percent = level,
        charge = when (status) {
            BatteryStatus.CHARGING -> BatteryCharge.Charging
            BatteryStatus.OPTIMIZED_CHARGING -> BatteryCharge.Optimized
            BatteryStatus.NOT_CHARGING, BatteryStatus.DISCONNECTED, BatteryStatus.UNKNOWN -> BatteryCharge.None
        },
        stale = stale,
    )
}

/** [canClaim]: LibrePods gets the AirPods from the other device by itself. */
internal fun AppleState.toLiveHeartRate(canClaim: Boolean): LiveHeartRate {
    if (componentState.none { it.status == ComponentStatus.IN_EAR }) return LiveHeartRate.NotInEar
    val isAway = when (sensorAccess) {
        SensorAccess.No -> true
        // Something that is still running may bring values
        SensorAccess.Unlikely -> hrmState == BuddyState.INACTIVE
        SensorAccess.NotYet, SensorAccess.Yes -> false
    }
    if (isAway) return if (canClaim) LiveHeartRate.Waiting else LiveHeartRate.OtherDevice
    val sample = currentHeartRate?.takeIf { hrmState == BuddyState.ACTIVE } ?: return LiveHeartRate.Waiting
    return LiveHeartRate.Value(sample.bpm)
}

internal fun AppleMetadata.toDeviceInfo(): DeviceInfo {
    val spec = AirPodsSpecs.getSpec(model)
    return DeviceInfo(
        name = name,
        modelName = modelName,
        modelNumber = modelNumber,
        firmwareVersion = version3,
        serialNumber = serialNumber,
        images = model.images(),
        overEar = spec.components.any { it.type == DeviceComponent.HEADSET },
        supportsHeartRate = BaseCapability.HRM in spec.baseCapabilities,
        supportsLoudSoundReduction = BaseCapability.LOUD_SOUND_REDUCTION in spec.baseCapabilities,
    )
}

private fun AirPodsModel.images(): DeviceImages {
    val spec = AirPodsSpecs.getSpec(this)
    val pods = when (this) {
        AirPodsModel.AIRPODS_1 -> coreR.drawable.img_airpods_1_left to coreR.drawable.img_airpods_1_right
        AirPodsModel.AIRPODS_2 -> coreR.drawable.img_airpods_2_left to coreR.drawable.img_airpods_2_right
        AirPodsModel.AIRPODS_3 -> coreR.drawable.img_airpods_3_left to coreR.drawable.img_airpods_3_right
        AirPodsModel.AIRPODS_4 -> coreR.drawable.img_airpods_4_left to coreR.drawable.img_airpods_4_right
        AirPodsModel.AIRPODS_4_ANC -> coreR.drawable.img_airpods_4_anc_left to coreR.drawable.img_airpods_4_anc_right
        AirPodsModel.AIRPODS_5 -> coreR.drawable.img_airpods_5_left to coreR.drawable.img_airpods_5_right
        AirPodsModel.AIRPODS_5_WCC ->
            coreR.drawable.img_airpods_5_wireless_left to coreR.drawable.img_airpods_5_wireless_right
        AirPodsModel.AIRPODS_PRO_1 -> coreR.drawable.img_airpods_pro_1_left to coreR.drawable.img_airpods_pro_1_right
        AirPodsModel.AIRPODS_PRO_3 -> coreR.drawable.img_airpods_pro_3_left to coreR.drawable.img_airpods_pro_3_right
        AirPodsModel.AIRPODS_MAX_LIGHTNING, AirPodsModel.AIRPODS_MAX_USBC, AirPodsModel.AIRPODS_MAX_2 ->
            spec.primaryImageRes to spec.primaryImageRes
        AirPodsModel.AIRPODS_PRO_2_LIGHTNING, AirPodsModel.AIRPODS_PRO_2_USBC, AirPodsModel.UNKNOWN ->
            coreR.drawable.img_airpods_pro_2_left to coreR.drawable.img_airpods_pro_2_right
    }
    return DeviceImages(
        main = spec.primaryImageRes,
        left = pods.first,
        right = pods.second,
        case = spec.caseImageRes ?: spec.primaryImageRes,
    )
}

/** First digit of the firmware version, like 9 in "9B47". 0 until the AirPods have reported it. */
private val AppleMetadata.firmwareMajor: Int
    get() = version3.firstOrNull()?.digitToIntOrNull() ?: 0

internal fun listeningModeOf(value: Byte?): ListeningMode? = when (value?.toInt()) {
    1 -> ListeningMode.Off
    2 -> ListeningMode.NoiseCancellation
    3 -> ListeningMode.Transparency
    4 -> ListeningMode.Adaptive
    else -> null
}

internal val ListeningMode.controlValue: Int
    get() = when (this) {
        ListeningMode.Off -> 1
        ListeningMode.NoiseCancellation -> 2
        ListeningMode.Transparency -> 3
        ListeningMode.Adaptive -> 4
    }

internal fun Float.toPercent(): Int = (this * 100f).roundToInt().coerceIn(0, 100)

private fun CustomEq.toEqualizerState() =
    EqualizerState(custom = isEnabled(), low = low / 100f, mid = mid / 100f, high = high / 100f)

private fun EqualizerState.matches(other: CustomEq) = custom == other.isEnabled() &&
    low.toPercent() == other.low && mid.toPercent() == other.mid && high.toPercent() == other.high

internal fun ControlValues.byte(identifier: ControlCommandIdentifier): Byte? = this[identifier]?.firstOrNull()

/** Null when neither the AirPods nor the saved values have it. */
internal fun ControlValues.isOn(identifier: ControlCommandIdentifier): Boolean? =
    byte(identifier)?.let { it == 1.toByte() }

private val ControlValues.adaptiveStrength: Int?
    get() = byte(ControlCommandIdentifier.AUTO_ANC_STRENGTH)?.toInt()?.coerceIn(0, 100)
