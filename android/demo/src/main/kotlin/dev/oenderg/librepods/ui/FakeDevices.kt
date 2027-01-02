package dev.oenderg.librepods.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.ui.BatteryCharge
import me.kavishdevar.librepods.ui.BatteryPart
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ConnectionRule
import me.kavishdevar.librepods.ui.CustomTransparency
import me.kavishdevar.librepods.ui.DeviceActions
import me.kavishdevar.librepods.ui.DeviceBattery
import me.kavishdevar.librepods.ui.DeviceConnectionState
import me.kavishdevar.librepods.ui.DeviceImages
import me.kavishdevar.librepods.ui.DeviceInfo
import me.kavishdevar.librepods.ui.DeviceSettings
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.DevicesUiState
import me.kavishdevar.librepods.ui.EqualizerBand
import me.kavishdevar.librepods.ui.EqualizerState
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.ListeningModeState
import me.kavishdevar.librepods.ui.LiveHeartRate
import me.kavishdevar.librepods.ui.MicrophoneMode
import me.kavishdevar.librepods.ui.PressDuration
import me.kavishdevar.librepods.ui.PressGesture
import me.kavishdevar.librepods.ui.PressSpeed
import me.kavishdevar.librepods.ui.SettingChange
import me.kavishdevar.librepods.ui.SwipeWait
import me.kavishdevar.librepods.ui.TakeoverChoice
import me.kavishdevar.librepods.ui.TransparencyLevel

/** Simulated AirPods. Nothing is saved: every start begins with the same three devices. */
internal class FakeDevices(
    private val scope: CoroutineScope,
    private val connectTime: Duration = 420.milliseconds,
) : DeviceActions {
    var state by mutableStateOf(DevicesUiState(devices = InitialDevices, selectedDeviceId = InitialDevices.first().id))
        private set

    /** Back to how the demo starts. */
    fun reset() {
        state = DevicesUiState(devices = InitialDevices, selectedDeviceId = InitialDevices.first().id)
    }

    override fun select(deviceId: String) {
        state = state.copy(selectedDeviceId = deviceId)
    }

    override fun connect(deviceId: String) {
        if (state.connectingDeviceId != null) return
        state = state.copy(connectingDeviceId = deviceId)
        scope.launch {
            delay(connectTime)
            finishConnecting(deviceId)
        }
    }

    // Only one device is connected at a time, like a phone switching between AirPods
    private fun finishConnecting(deviceId: String) {
        val target = state.device(deviceId)
        state = if (target == null) {
            state.copy(connectingDeviceId = null)
        } else {
            DevicesUiState(
                devices = listOf(target.withConnection(DeviceConnectionState.Connected)) +
                    state.devices.filter { it.id != deviceId }
                        .map { if (it.connected) it.withConnection(DeviceConnectionState.Nearby) else it },
                selectedDeviceId = deviceId,
            )
        }
    }

    override fun disconnect(deviceId: String) = update(deviceId) { it.withConnection(DeviceConnectionState.Nearby) }

    override fun forget(deviceId: String) {
        if (state.devices.size == 1) {
            // Keep one device to play with
            update(deviceId) {
                it.withConnection(DeviceConnectionState.Offline).copy(lastConnectedLabel = "Last connected just now")
            }
            return
        }
        val left = state.copy(devices = state.devices.filter { it.id != deviceId })
        state = if (state.selectedDeviceId == deviceId) left.copy(selectedDeviceId = left.activeDevice?.id) else left
    }

    override fun rename(deviceId: String, name: String) = update(deviceId) {
        it.copy(info = it.info.copy(name = name))
    }

    override fun setListeningMode(deviceId: String, mode: ListeningMode) = updateListening(deviceId) { it.copy(mode = mode) }

    override fun setAdaptiveLevel(deviceId: String, level: Float) = updateListening(deviceId) { it.copy(adaptiveLevel = level) }

    override fun setOffModeAllowed(deviceId: String, allowed: Boolean) = updateListening(deviceId) {
        val leaveOff = !allowed && it.mode == ListeningMode.Off
        it.copy(offAllowed = allowed, mode = if (leaveOff) ListeningMode.Adaptive else it.mode)
    }

    override fun setConversationAwareness(deviceId: String, enabled: Boolean) = update(deviceId) {
        it.copy(conversationAwareness = enabled)
    }

    override fun setCustomEqualizer(deviceId: String, custom: Boolean) = update(deviceId) {
        it.copy(equalizer = it.equalizer?.copy(custom = custom))
    }

    override fun setEqualizerBand(deviceId: String, band: EqualizerBand, level: Float) = update(deviceId) {
        it.copy(equalizer = it.equalizer?.with(band, level))
    }

    override fun change(deviceId: String, change: SettingChange) = update(deviceId) {
        it.copy(settings = it.settings.with(change))
    }

    /** Resting, a bit different every second. After a while another device takes the AirPods, until they're used here again. */
    override fun heartRate(deviceId: String): Flow<LiveHeartRate?> = flow {
        while (true) {
            emit(LiveHeartRate.Waiting)
            delay(2.seconds)
            repeat(20) { step ->
                emit(LiveHeartRate.Value(72 + (4 * sin(step / 3.0)).roundToInt()))
                delay(1.seconds)
            }
            emit(LiveHeartRate.OtherDevice)
            measuredHere.first()
        }
    }

    private val measuredHere = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun measureHere(deviceId: String) {
        measuredHere.tryEmit(Unit)
    }

    private val previewSteps = mutableMapOf<BatteryPart, Int>()

    /** Steps one battery through its possible looks. */
    fun cycleBatteryPreview(deviceId: String, part: BatteryPart) {
        val looks = when (part) {
            BatteryPart.Left, BatteryPart.Headset -> LeftLooks
            BatteryPart.Right -> RightLooks
            BatteryPart.Case -> CaseLooks
        }
        val step = ((previewSteps[part] ?: 0) + 1) % looks.size
        previewSteps[part] = step
        val look = looks[step]
        update(deviceId) {
            it.copy(
                battery = when (part) {
                    BatteryPart.Left -> it.battery.copy(left = look)
                    BatteryPart.Right -> it.battery.copy(right = look)
                    BatteryPart.Case -> it.battery.copy(case = look)
                    BatteryPart.Headset -> it.battery.copy(headset = look)
                },
            )
        }
    }

    fun update(deviceId: String, change: (DeviceUiState) -> DeviceUiState) {
        state = state.copy(devices = state.devices.map { if (it.id == deviceId) change(it) else it })
    }

    private fun updateListening(deviceId: String, change: (ListeningModeState) -> ListeningModeState) =
        update(deviceId) { it.copy(listeningMode = it.listeningMode?.let(change)) }
}

private fun DeviceUiState.withConnection(connection: DeviceConnectionState) = copy(
    connection = connection,
    // As in LibrePods: levels nothing was heard of for a while stay, in gray
    battery = when {
        connection == DeviceConnectionState.Offline -> battery.withStale(true)
        this.connection == DeviceConnectionState.Offline -> battery.withStale(false)
        else -> battery
    },
    lastConnectedLabel = when (connection) {
        DeviceConnectionState.Connected -> "Connected now"
        DeviceConnectionState.Nearby -> "Nearby"
        DeviceConnectionState.Offline -> "Offline"
    },
)

private fun DeviceBattery.withStale(stale: Boolean) = DeviceBattery(
    left = left?.withStale(stale),
    right = right?.withStale(stale),
    case = case?.withStale(stale),
    headset = headset?.withStale(stale),
)

private fun BatteryReading.withStale(stale: Boolean) = copy(charge = if (stale) BatteryCharge.None else charge, stale = stale)

private fun charging(percent: Int) = BatteryReading(percent, BatteryCharge.Charging)
private fun optimized(percent: Int) = BatteryReading(percent, BatteryCharge.Optimized)

private val LeftLooks = listOf(
    BatteryReading(94), // shares one ring with the right pod at 96%
    charging(76),
    optimized(76), // below the limit: the tick is still gray
    optimized(84), // limit reached: filled up to the tick
    optimized(11),
    charging(96),
    BatteryReading(16), // low battery red
    BatteryReading(82, stale = true),
    null, // not known yet
)

private val RightLooks = listOf(
    BatteryReading(96),
    charging(78), // shares one ring with the left pod at 76% charging
    optimized(78), // shares one ring with the left pod at 76% on optimized charging
    charging(97), // shares one ring with the left pod at 96% charging
    BatteryReading(84, stale = true), // shares one ring with the left pod at 82% stale
    null, // not known yet
)

private val CaseLooks = listOf(
    charging(80),
    optimized(80),
    charging(5),
    BatteryReading(62),
    BatteryReading(15),
    BatteryReading(74, stale = true), // lid closed
    null, // not known yet
)

private val InitialListening = ListeningModeState(mode = ListeningMode.Adaptive, adaptiveLevel = 0.55f)

/** What every model has. */
private val BasicSettings = DeviceSettings(
    earDetection = true,
    disconnectWhenNotWearing = true,
    personalizedVolume = false,
    microphone = MicrophoneMode.Automatic,
    muteGesture = PressGesture.PressOnce,
    pressSpeed = PressSpeed.Default,
    pressDuration = PressDuration.Default,
    oneAirPodAnc = true,
    toneVolume = 38f,
    optimizedChargeLimit = true,
    connectionRule = ConnectionRule.Automatically,
    connectWhenFree = true,
    incomingCalls = TakeoverChoice.WhenPlaying.rule,
    media = TakeoverChoice.WhenIdle.rule,
    loudSoundReduction = true,
    customTransparency = CustomTransparency(
        on = false,
        levels = TransparencyLevel.entries.filter { it != TransparencyLevel.OwnVoice }.associateWith { it.middle ?: 0f },
        conversationBoost = false,
    ),
)

private val ProSettings = BasicSettings.copy(
    pauseWhenAsleep = true,
    holdModes = setOf(ListeningMode.Transparency, ListeningMode.Adaptive, ListeningMode.NoiseCancellation),
    headGestures = false,
    volumeSwipe = true,
    swipeWait = SwipeWait.Longer,
).with(SettingChange.Transparency(TransparencyLevel.OwnVoice, 0.5f))

private val InitialDevices = listOf(
    DeviceUiState(
        id = "app3",
        info = DeviceInfo(
            name = "AirPods Pro 3",
            modelName = "AirPods Pro (3rd gen)",
            modelNumber = "A3063",
            firmwareVersion = "9B47",
            serialNumber = "DEMO00000001",
            images = DeviceImages(
                main = R.drawable.img_airpods_pro_3_buds,
                left = R.drawable.img_airpods_pro_3_left,
                right = R.drawable.img_airpods_pro_3_right,
                case = R.drawable.img_airpods_pro_3_case,
            ),
            supportsHeartRate = true,
            supportsLoudSoundReduction = true,
            caseFirmwareVersion = "75.10.2",
        ),
        connection = DeviceConnectionState.Connected,
        lastConnectedLabel = "Connected now",
        battery = DeviceBattery(
            left = BatteryReading(94),
            right = BatteryReading(96),
            case = charging(80),
        ),
        listeningMode = InitialListening,
        conversationAwareness = true,
        equalizer = EqualizerState(),
        settings = ProSettings.copy(en352 = false, heartRateAlert = false, heartRateLimit = 150),
    ),
    DeviceUiState(
        id = "app2",
        info = DeviceInfo(
            name = "AirPods Pro 2",
            modelName = "AirPods Pro (2nd gen)",
            modelNumber = "A2931",
            firmwareVersion = "7E93",
            serialNumber = "DEMO00000002",
            supportsLoudSoundReduction = true,
            caseFirmwareVersion = "75.10.2",
            images = DeviceImages(
                main = R.drawable.img_airpods_pro_2_buds,
                left = R.drawable.img_airpods_pro_2_left,
                right = R.drawable.img_airpods_pro_2_right,
                case = R.drawable.img_airpods_pro_3_case,
            ),
        ),
        connection = DeviceConnectionState.Nearby,
        lastConnectedLabel = "Nearby",
        battery = DeviceBattery(
            left = BatteryReading(88),
            right = BatteryReading(79),
            case = BatteryReading(64),
        ),
        listeningMode = InitialListening,
        conversationAwareness = true,
        equalizer = EqualizerState(),
        settings = ProSettings,
    ),
    DeviceUiState(
        id = "apmax",
        info = DeviceInfo(
            name = "AirPods Max",
            modelName = "AirPods Max (USB-C)",
            modelNumber = "A3184",
            firmwareVersion = "7E99",
            serialNumber = "DEMO00000003",
            images = DeviceImages(main = R.drawable.img_airpods_max_2_blue),
            overEar = true,
            supportsLoudSoundReduction = true,
        ),
        connection = DeviceConnectionState.Offline,
        lastConnectedLabel = "4 days ago",
        battery = DeviceBattery(headset = BatteryReading(52, stale = true)),
        listeningMode = InitialListening,
        conversationAwareness = true,
        equalizer = EqualizerState(),
        settings = BasicSettings,
    ),
)
