package me.kavishdevar.librepods.core.devices

import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacketLog
import me.kavishdevar.librepods.core.bluetooth.aacp.types.AudioSource
import me.kavishdevar.librepods.core.bluetooth.aacp.types.AudioSourceType
import me.kavishdevar.librepods.core.bluetooth.aacp.types.CapabilityEntry
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ConnectedDevice
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.bluetooth.aacp.types.CustomEq
import me.kavishdevar.librepods.core.bluetooth.aacp.types.MagicKeyType
import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.data.apple.BuddyState
import me.kavishdevar.librepods.core.data.audio.MicrophoneState
import me.kavishdevar.librepods.core.data.heartrate.HeartRateSample
import me.kavishdevar.librepods.core.data.recording.RecordingState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class AppleState(
    val isLocallyConnected: Boolean = false,

    val owns: Boolean = true,

    /** What the AirPods themselves said about [owns] on this connection. Null until they do. */
    val reportedOwner: Boolean? = null,

    val state: AccessoryState = AccessoryState.Unknown, // from BLE
    /** The advert byte [state] came from, which tells the values Unknown covers apart in logs. */
    val advertByte: Int? = null,
    val caseLidOpen: Boolean = false,
    /**
     * The lid as an AirPod in the case last saw it. Unlike [caseLidOpen] it doesn't count as closed once no AirPod is in
     * there to say, and it doesn't wait for another opening to be open again.
     */
    val caseLidSeen: Boolean = false,
    val lastDisconnected: Long = -1L,

    val componentState: Set<DeviceComponentState> = emptySet(),
    /** Where the last advert put the buds, also while [componentState] comes from the AirPods over AACP. */
    val advertComponents: Set<DeviceComponentState> = emptySet(),

    val conversationAwarenessState: Int = 0,

    val capabilities: Set<CapabilityEntry> = emptySet(),

    val battery: Set<Battery> = emptySet(),
    val controlStates: Map<ControlCommandIdentifier, ByteArray> = emptyMap(),

    val magicKeys: Map<MagicKeyType, ByteArray> = emptyMap(),

    val headTrackingState: BuddyState = BuddyState.INACTIVE,

    val loudSoundReductionEnabled: Boolean = false,
    val transparencyData: ByteArray = byteArrayOf(),
    val hearingAidData: ByteArray = byteArrayOf(),

    val customEq: CustomEq = CustomEq(1, 50, 50, 50),

    val microphoneState: MicrophoneState = MicrophoneState(),
    val recordingState: RecordingState = RecordingState(),

    val audioSource: AudioSource = AudioSource(MacAddress("00:00:00:00:00:00"), AudioSourceType.NONE),
    var connectedDevices: List<ConnectedDevice> = emptyList(),

    val primaryComponent: DeviceComponent = DeviceComponent.LEFT,

    val headphoneAccommodation: FloatArray = FloatArray(8),
    val headphoneAccommodationEnabledForMedia: Boolean = false,
    val headphoneAccommodationEnabledForPhone: Boolean = false,

    val currentHeartRate: HeartRateSample? = null,
    val hrmState: BuddyState = BuddyState.INACTIVE,
    val heartRateInterval: Duration = 1.seconds,

    val aacpPackets: AACPPacketLog = AACPPacketLog(),
): DeviceState

/** Whether LibrePods gets sensor values from the AirPods, as far as it knows how to ask for them. */
enum class SensorAccess {
    /** Just connected: the AirPods haven't listed their devices yet, which takes them half a second. */
    NotYet,
    Yes,

    /** Another device is connected too, and nobody said who owns the AirPods. LibrePods rarely gets an answer then. */
    Unlikely,

    /** Another device owns them. */
    No,
}

/**
 * iPhones get them next to another Apple device, nobody knows how. Once LibrePods can: always [SensorAccess.Yes] here.
 * Two weeks of logs with AirPods Pro 3, answered sensor messages: 87 of 98 with this phone alone, 18 of 18 as reported
 * owner next to another device, 0 of 6 as not the owner, 8 of 128 without a report, 6 of 56 before the list of devices.
 */
val AppleState.sensorAccess: SensorAccess
    get() = when {
        connectedDevices.isEmpty() -> SensorAccess.NotYet
        // Whatever was reported before the other device left
        connectedDevices.size == 1 -> SensorAccess.Yes
        reportedOwner == true -> SensorAccess.Yes
        reportedOwner == false -> SensorAccess.No
        else -> SensorAccess.Unlikely
    }

/**
 * The AirPods name the device they play from, calls included. If one was already playing when this phone connected, they
 * named it within 2.3 s of the list of devices in two weeks of logs. Until they name one, this is false.
 * Without [phone], this phone's own address, everything counts as another device.
 */
fun AppleState.isAnotherDevicePlaying(phone: MacAddress?): Boolean =
    audioSource.type != AudioSourceType.NONE && !audioSource.mac.value.equals(phone?.value, ignoreCase = true)
