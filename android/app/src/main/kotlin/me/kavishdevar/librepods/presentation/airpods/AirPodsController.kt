package me.kavishdevar.librepods.presentation.airpods

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AppleMetadata
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.EqualizerBand
import me.kavishdevar.librepods.ui.EqualizerState
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.LiveHeartRate
import me.kavishdevar.librepods.ui.SettingChange
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * One pair of AirPods on the shared pages. Nothing is sent to it unless the user changes something.
 * Everything here runs on the thread of [scope]; only the commands themselves run on [io].
 */
internal class AirPodsController(
    val link: AirPodsLink,
    private val isPremium: StateFlow<Boolean>,
    private val remembered: RememberedControls,
    private val canDisconnectAudio: () -> Boolean,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) {
    private val pending = MutableStateFlow(PendingChanges())
    private val reports = AirPodsReports()
    private val controls = KeptControls()
    private val hearing = HearingSettings(link, scope)
    private var lastPage: DeviceUiState? = null

    // One at a time and in order. Not tied to a page, so leaving it right after a change doesn't lose the change.
    private val commands = io.limitedParallelism(1)
    private var modeTimeout: Job? = null
    private var adaptiveCommand: Job? = null
    private var equalizerCommand: Job? = null
    private var toneCommand: Job? = null

    init {
        // From LibrePods's database, before a disconnect loses it
        remembered.remember(link.state.value.controlStates.filterKeys { it !in remembered.values })
    }

    /** Only up to date while someone collects it. */
    val page: Flow<DeviceUiState> =
        combine(link.state.combine(link.settings, ::Pair), link.metadata, link.connectionState, isPremium, pending, ::pageState)
            .combine(hearing.values) { page, hearing ->
                page.copy(
                    settings = page.settings.copy(
                        loudSoundReduction = hearing.loudSoundReduction,
                        customTransparency = hearing.transparency?.toCustomTransparency(),
                    ),
                )
            }
            .onStart { controls.catchUp() }

    private fun pageState(
        stateAndSettings: Pair<AppleState, AppleSettings>,
        metadata: AppleMetadata,
        connection: ConnectionState,
        isPremium: Boolean,
        changes: PendingChanges,
    ): DeviceUiState {
        val (state, saved) = stateAndSettings
        reports.update(state)
        remembered.remember(reports.unreported)
        controls.update(connection == ConnectionState.CONNECTED, state.controlStates)
        val known = remembered.values + controls.values
        val open = changes.settle(reports, known, state.customEq)
        if (open != changes) pending.compareAndSet(changes, open)
        return airPodsPageState(
            macAddress = link.macAddress,
            connection = connection,
            metadata = metadata,
            battery = state.battery,
            controls = known,
            customEq = state.customEq.takeIf { reports.hasEqualizer },
            reportedMode = reports.mode,
            pending = open,
            isPremium = isPremium,
            saved = saved,
            canDisconnectAudio = canDisconnectAudio(),
        ).also { lastPage = it }
    }

    /** [canClaim]: LibrePods gets the AirPods from the other device by itself. */
    fun heartRate(canClaim: Flow<Boolean>): Flow<LiveHeartRate> =
        link.state.combine(canClaim) { state, claims -> state.toLiveHeartRate(claims) }.distinctUntilChanged()

    fun hearing(): Flow<Unit> = hearing.watch()

    // Not one of the commands: connecting takes seconds and must not hold them up
    fun connect() {
        scope.launch(io) { link.connect() }
    }

    fun disconnect() {
        scope.launch(io) { link.disconnect() }
    }

    fun rename(name: String) {
        scope.launch(commands) { link.rename(name) }
    }

    fun setListeningMode(mode: ListeningMode) {
        if (mode == lastPage?.listeningMode?.mode) return
        val picked = PickedMode(mode, reports.modeReports)
        pending.update { it.copy(mode = picked) }
        modeTimeout?.cancel()
        modeTimeout = scope.launch {
            // No answer: go back to the mode the AirPods are really in
            delay(ModeAnswerTimeout)
            pending.update { if (it.mode == picked) it.copy(mode = null) else it }
        }
        scope.launch(commands) { link.send(ControlChange(ControlCommandIdentifier.LISTENING_MODE, mode.controlValue)) }
    }

    fun setAdaptiveLevel(level: Float) {
        pending.update { it.copy(adaptiveLevel = level) }
        adaptiveCommand?.cancel()
        adaptiveCommand = scope.launch(commands) {
            delay(DragPause)
            val sent = link.send(ControlChange(ControlCommandIdentifier.AUTO_ANC_STRENGTH, level.toPercent()))
            if (!sent) pending.update { if (it.adaptiveLevel == level) it.copy(adaptiveLevel = null) else it }
        }
    }

    fun setOffModeAllowed(allowed: Boolean) {
        scope.launch(commands) { link.send(ControlChange(ControlCommandIdentifier.ALLOW_OFF_OPTION, on = allowed)) }
    }

    fun setConversationAwareness(enabled: Boolean) {
        scope.launch(commands) { link.send(ControlChange(ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG, on = enabled)) }
    }

    fun setCustomEqualizer(custom: Boolean) {
        val unsentBands = equalizerCommand?.isActive == true
        val next = changeEqualizer { it.copy(custom = custom) } ?: return
        equalizerCommand?.cancel()
        equalizerCommand = scope.launch(commands) {
            if (unsentBands) link.sendEqualizer(next.low.toPercent(), next.mid.toPercent(), next.high.toPercent())
            link.turnOnEqualizer(custom)
        }
    }

    fun setEqualizerBand(band: EqualizerBand, level: Float) {
        val next = changeEqualizer { it.with(band, level) } ?: return
        equalizerCommand?.cancel()
        equalizerCommand = scope.launch(commands) {
            delay(DragPause)
            link.sendEqualizer(next.low.toPercent(), next.mid.toPercent(), next.high.toPercent())
        }
    }

    private fun changeEqualizer(change: (EqualizerState) -> EqualizerState): EqualizerState? {
        val current = pending.value.equalizer ?: lastPage?.equalizer ?: return null
        return change(current).also { next -> pending.update { it.copy(equalizer = next) } }
    }

    fun change(change: SettingChange) {
        // Not one of the commands: it can take a second to open the other channel
        if (change.isHearing) return hearing.change(change)
        when (change) {
            is SettingChange.ToneVolume -> {
                pending.update { it.copy(toneVolume = change.percent) }
                toneCommand?.cancel()
                toneCommand = scope.launch(commands) {
                    delay(DragPause)
                    if (send(change)) return@launch
                    pending.update { if (it.toneVolume == change.percent) it.copy(toneVolume = null) else it }
                }
            }
            is SettingChange.HoldModes -> {
                pending.update { it.copy(holdModes = change.modes) }
                if (change.modes.size < MinHoldModes) return
                scope.launch(commands) {
                    if (send(change)) return@launch
                    pending.update { if (it.holdModes == change.modes) it.copy(holdModes = null) else it }
                }
            }
            else -> scope.launch(commands) { send(change) }
        }
    }

    /** What LibrePods keeps itself only changes along with the AirPods. */
    private fun send(change: SettingChange): Boolean {
        val control = change.toControlChange()
        if (control != null && !link.send(control)) return false
        link.updateSettings { change.savedIn(it) ?: it }
        return true
    }

    private companion object {
        /** The AirPods usually answer within a second, after quick changes within 2.5 s. */
        val ModeAnswerTimeout = 4.seconds

        /** A drag is sent once it pauses this long, like on the old page. */
        val DragPause = 100.milliseconds
    }
}
