package me.kavishdevar.librepods.presentation.airpods

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.ui.DeviceActions
import me.kavishdevar.librepods.ui.DeviceNotice
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.DevicesUiState
import me.kavishdevar.librepods.ui.EqualizerBand
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.LiveHeartRate
import me.kavishdevar.librepods.ui.SettingChange
import kotlin.time.Duration

/**
 * All paired AirPods for the shared pages, one [AirPodsController] each. A change goes to the pair it names and to no
 * other. [state] is only kept up to date while a page is visible.
 *
 * [scope] has to run on a single thread, the main one.
 */
internal class AllAirPods(
    links: Flow<List<AirPodsLink>>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val now: () -> Duration,
    private val isPremium: StateFlow<Boolean>,
    private val remembered: (MacAddress) -> RememberedControls,
    private val canDisconnectAudio: () -> Boolean,
    private val notice: StateFlow<DeviceNotice?>,
    private val resolveNotice: (DeviceNotice) -> Unit,
    private val shown: ShownAirPods,
    /** Called when the pair to come back to after a restart changes. */
    private val saveLast: (String) -> Unit,
    /** Opens Android's Bluetooth settings: LibrePods doesn't unpair anything itself. */
    private val openBluetoothSettings: () -> Unit,
    /** The AirPods measure while this is collected. */
    private val measuring: Flow<Unit>,
    /** Another device has the AirPods, but the heart rate page gets them by itself. */
    private val canClaim: StateFlow<Boolean>,
    /** Takes the AirPods from the other device for the heart rate page. */
    private val takeOver: () -> Unit,
) : DeviceActions {
    private val allControllers = MutableStateFlow<Map<String, AirPodsController>>(emptyMap())
    private val controllers: Map<String, AirPodsController> get() = allControllers.value
    private val picks = MutableStateFlow(0)

    val state: StateFlow<DevicesUiState> = links
        .flatMapLatest { list ->
            allControllers.value = list.associate { link ->
                val id = link.macAddress.value
                id to (controllers[id]?.takeIf { it.link == link } ?: controllerFor(link))
            }
            val pages = controllers.values.map { it.page }
            if (pages.isEmpty()) flowOf(emptyList()) else combine(pages) { it.toList() }
        }
        .combine(picks) { pages, _ -> pages }
        .onStart { shown.resume() }
        .transformLatest { pages ->
            while (true) {
                val lookAgainIn = show(pages)
                emit(DevicesUiState(devices = pages, selectedDeviceId = shown.id, connectingDeviceId = connecting(pages)))
                delay(lookAgainIn ?: break)
            }
        }
        .combine(notice) { devices, notice -> devices.copy(notice = notice) }
        // A bit longer than it takes to change from one activity to the next
        .stateIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 2_000), DevicesUiState(notice = notice.value))

    private fun controllerFor(link: AirPodsLink) = AirPodsController(
        link = link,
        isPremium = isPremium,
        remembered = remembered(link.macAddress),
        canDisconnectAudio = canDisconnectAudio,
        scope = scope,
        io = io,
    )

    private fun isConnecting(id: String) = controllers[id]?.link?.connectionState?.value == ConnectionState.CONNECTING

    private fun connecting(pages: List<DeviceUiState>) = pages.firstOrNull { isConnecting(it.id) }?.id

    private fun show(pages: List<DeviceUiState>): Duration? {
        val before = shown.last
        val lookAgainIn = shown.update(
            pages.map { ShownAirPods.Pair(it.id, connected = it.connected, connecting = isConnecting(it.id), nearby = it.nearby) },
            now(),
        )
        shown.last?.let { if (it != before) saveLast(it) }
        return lookAgainIn
    }

    override fun select(deviceId: String) {
        shown.pick(deviceId)
        saveLast(deviceId)
        picks.update { it + 1 }
    }

    override fun connect(deviceId: String) {
        shown.expect(deviceId, now())
        saveLast(deviceId)
        picks.update { it + 1 }
        controllers[deviceId]?.connect()
    }

    override fun disconnect(deviceId: String) = on(deviceId) { disconnect() }
    override fun resolve(notice: DeviceNotice) = resolveNotice(notice)
    override fun forget(deviceId: String) = openBluetoothSettings()
    override fun rename(deviceId: String, name: String) = on(deviceId) { rename(name) }
    override fun setListeningMode(deviceId: String, mode: ListeningMode) = on(deviceId) { setListeningMode(mode) }
    override fun setAdaptiveLevel(deviceId: String, level: Float) = on(deviceId) { setAdaptiveLevel(level) }
    override fun setOffModeAllowed(deviceId: String, allowed: Boolean) = on(deviceId) { setOffModeAllowed(allowed) }
    override fun setConversationAwareness(deviceId: String, enabled: Boolean) =
        on(deviceId) { setConversationAwareness(enabled) }
    override fun setCustomEqualizer(deviceId: String, custom: Boolean) = on(deviceId) { setCustomEqualizer(custom) }
    override fun setEqualizerBand(deviceId: String, band: EqualizerBand, level: Float) =
        on(deviceId) { setEqualizerBand(band, level) }
    override fun change(deviceId: String, change: SettingChange) = on(deviceId) { change(change) }

    override fun heartRate(deviceId: String): Flow<LiveHeartRate?> {
        val values = controllers[deviceId]?.heartRate(canClaim) ?: return emptyFlow()
        return channelFlow {
            launch { measuring.collect {} }
            values.collect { send(it) }
        }
    }

    override fun measureHere(deviceId: String) {
        scope.launch(io) { takeOver() }
    }

    // Moves on to the new controller when LibrePodsService restarts
    override fun hearing(deviceId: String): Flow<Unit> =
        allControllers.map { it[deviceId] }.distinctUntilChanged().flatMapLatest { it?.hearing() ?: emptyFlow() }

    private inline fun on(deviceId: String, action: AirPodsController.() -> Unit) {
        controllers[deviceId]?.action()
    }
}
