package me.kavishdevar.librepods.presentation.airpods

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.AppleMetadata
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.ui.DeviceActions
import me.kavishdevar.librepods.ui.DevicesUiState
import me.kavishdevar.librepods.ui.EqualizerBand
import me.kavishdevar.librepods.ui.EqualizerState
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.SettingChange
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Runs the shared AirPods page with [device]. Nothing is sent to the AirPods unless the user changes something. */
internal class AirPodsPageViewModel(
    private val device: AppleDevice,
    private val isPremium: StateFlow<Boolean>,
    private val remembered: RememberedControls,
    private val canDisconnectAudio: Boolean,
) : ViewModel(), DeviceActions {
    private val pending = MutableStateFlow(PendingChanges())
    private val reports = AirPodsReports()

    /** Kept while disconnected: LibrePods clears its own copy, but the page still shows the last values. */
    private var controls: ControlValues = emptyMap()

    private val _uiState = MutableStateFlow(
        pageState(device.state.value to device.settings.value, device.metadata.value, device.connectionState.value, isPremium.value, pending.value),
    )
    val uiState = _uiState.asStateFlow()

    // One at a time and in order. Not tied to the page, so leaving it right after a change doesn't lose the change.
    private val commands = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var modeTimeout: Job? = null
    private var adaptiveCommand: Job? = null
    private var equalizerCommand: Job? = null
    private var toneCommand: Job? = null

    init {
        // From LibrePods's database, before a disconnect loses it
        remembered.remember(device.state.value.controlStates.filterKeys { it !in remembered.values })
        viewModelScope.launch {
            combine(device.state.combine(device.settings, ::Pair), device.metadata, device.connectionState, isPremium, pending, ::pageState)
                .collect { _uiState.value = it }
        }
    }

    private fun pageState(
        stateAndSettings: Pair<AppleState, AppleSettings>,
        metadata: AppleMetadata,
        connection: ConnectionState,
        isPremium: Boolean,
        changes: PendingChanges,
    ): DevicesUiState {
        val (state, saved) = stateAndSettings
        reports.update(state)
        remembered.remember(reports.unreported)
        if (state.controlStates.isNotEmpty()) controls = state.controlStates
        val known = remembered.values + controls
        val open = changes.settle(reports, known, state.customEq)
        if (open != changes) pending.compareAndSet(changes, open)
        val page = airPodsPageState(
            macAddress = device.macAddress,
            connection = connection,
            metadata = metadata,
            battery = state.battery,
            controls = known,
            customEq = state.customEq.takeIf { reports.hasEqualizer },
            reportedMode = reports.mode,
            pending = open,
            isPremium = isPremium,
            saved = saved,
            canDisconnectAudio = canDisconnectAudio,
        )
        return DevicesUiState(
            devices = listOf(page),
            selectedDeviceId = page.id,
            connectingDeviceId = page.id.takeIf { connection == ConnectionState.CONNECTING },
        )
    }

    override fun connect(deviceId: String) {
        CoroutineScope(Dispatchers.IO).launch { device.connect() }
    }

    override fun disconnect(deviceId: String) {
        CoroutineScope(Dispatchers.IO).launch { device.disconnect() }
    }

    override fun rename(deviceId: String, name: String) {
        commands.launch { device.renameDevice(name) }
    }

    override fun setListeningMode(deviceId: String, mode: ListeningMode) {
        if (mode == uiState.value.activeDevice?.listeningMode?.mode) return
        val picked = PickedMode(mode, reports.modeReports)
        pending.update { it.copy(mode = picked) }
        modeTimeout?.cancel()
        modeTimeout = viewModelScope.launch {
            // No answer: go back to the mode the AirPods are really in
            delay(ModeAnswerTimeout)
            pending.update { if (it.mode == picked) it.copy(mode = null) else it }
        }
        commands.launch { device.setControlCommand(ControlCommandIdentifier.LISTENING_MODE, mode.controlValue) }
    }

    override fun setAdaptiveLevel(deviceId: String, level: Float) {
        pending.update { it.copy(adaptiveLevel = level) }
        adaptiveCommand?.cancel()
        adaptiveCommand = commands.launch {
            delay(DragPause)
            val sent = device.setControlCommand(ControlCommandIdentifier.AUTO_ANC_STRENGTH, level.toPercent())
            if (!sent) pending.update { if (it.adaptiveLevel == level) it.copy(adaptiveLevel = null) else it }
        }
    }

    override fun setOffModeAllowed(deviceId: String, allowed: Boolean) {
        commands.launch { device.setControlCommand(ControlCommandIdentifier.ALLOW_OFF_OPTION, allowed) }
    }

    override fun setConversationAwareness(deviceId: String, enabled: Boolean) {
        commands.launch { device.setControlCommand(ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG, enabled) }
    }

    override fun setCustomEqualizer(deviceId: String, custom: Boolean) {
        val unsentBands = equalizerCommand?.isActive == true
        val next = changeEqualizer { it.copy(custom = custom) } ?: return
        equalizerCommand?.cancel()
        equalizerCommand = commands.launch {
            if (unsentBands) device.setCustomEq(next.low.toPercent(), next.mid.toPercent(), next.high.toPercent())
            device.setCustomEqEnabled(custom)
        }
    }

    override fun setEqualizerBand(deviceId: String, band: EqualizerBand, level: Float) {
        val next = changeEqualizer { it.with(band, level) } ?: return
        equalizerCommand?.cancel()
        equalizerCommand = commands.launch {
            delay(DragPause)
            device.setCustomEq(next.low.toPercent(), next.mid.toPercent(), next.high.toPercent())
        }
    }

    private fun changeEqualizer(change: (EqualizerState) -> EqualizerState): EqualizerState? {
        val current = pending.value.equalizer ?: uiState.value.activeDevice?.equalizer ?: return null
        return change(current).also { next -> pending.update { it.copy(equalizer = next) } }
    }

    override fun change(deviceId: String, change: SettingChange) {
        when (change) {
            is SettingChange.ToneVolume -> {
                pending.update { it.copy(toneVolume = change.percent) }
                toneCommand?.cancel()
                toneCommand = commands.launch {
                    delay(DragPause)
                    if (send(change)) return@launch
                    pending.update { if (it.toneVolume == change.percent) it.copy(toneVolume = null) else it }
                }
            }
            is SettingChange.HoldModes -> {
                pending.update { it.copy(holdModes = change.modes) }
                if (change.modes.size < MinHoldModes) return
                commands.launch {
                    if (send(change)) return@launch
                    pending.update { if (it.holdModes == change.modes) it.copy(holdModes = null) else it }
                }
            }
            else -> commands.launch { send(change) }
        }
    }

    /** What LibrePods keeps itself only changes along with the AirPods. */
    private fun send(change: SettingChange): Boolean {
        val control = change.toControlChange()
        if (control != null && !device.setControlCommand(control.identifier, control.value)) return false
        device.updateSettings { change.savedIn(it) ?: it }
        return true
    }

    // The page shows a single device and leaves out what LibrePods can't do yet
    override fun select(deviceId: String) = Unit
    override fun forget(deviceId: String) = Unit

    private companion object {
        /** The AirPods usually answer within a second, after quick changes within 2.5 s. */
        val ModeAnswerTimeout = 4.seconds

        /** A drag is sent once it pauses this long, like on the old page. */
        val DragPause = 100.milliseconds
    }
}
