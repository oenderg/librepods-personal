package me.kavishdevar.librepods.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.graphics.Color
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.BatteryManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.ParcelUuid
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.audio.EldDecoder
import me.kavishdevar.librepods.audio.WavWriter
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.EarDetectionResponsePacket
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.bluetooth.aacp.types.MagicKeyType
import me.kavishdevar.librepods.core.bluetooth.aacp.types.SleepState
import me.kavishdevar.librepods.core.bluetooth.ble.BLEManager
import me.kavishdevar.librepods.core.data.apple.AccessoryState
import me.kavishdevar.librepods.core.data.recording.Recording
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.Device
import me.kavishdevar.librepods.core.devices.DeviceComponentState
import me.kavishdevar.librepods.core.devices.format
import me.kavishdevar.librepods.core.devices.hasSameState
import me.kavishdevar.librepods.core.devices.isCurrent
import me.kavishdevar.librepods.core.utils.redactMac
import me.kavishdevar.librepods.data.app.LibrePodsIntents
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.external.ExternalHrm
import me.kavishdevar.librepods.presentation.activities.MainActivity
import me.kavishdevar.librepods.presentation.overlays.IslandType
import me.kavishdevar.librepods.presentation.overlays.IslandWindow
import me.kavishdevar.librepods.presentation.overlays.LibrePodsAlertWindows
import me.kavishdevar.librepods.presentation.overlays.ProximityCardWindow
import me.kavishdevar.librepods.presentation.widgets.BatteryWidget
import me.kavishdevar.librepods.presentation.widgets.NoiseControlWidget
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.alerts.AlertPreferences
import me.kavishdevar.librepods.ui.alerts.CaseAlert
import me.kavishdevar.librepods.ui.alerts.LowPart
import me.kavishdevar.librepods.utils.ACTION_INJECT_COLOROS_BATTERY
import me.kavishdevar.librepods.utils.ATTRIBUTION_NO_RECONNECT
import me.kavishdevar.librepods.utils.AppShortcutsManager
import me.kavishdevar.librepods.utils.EXTRA_COLOROS_BATTERY_ARRAY
import me.kavishdevar.librepods.utils.EXTRA_COLOROS_BATTERY_MAC
import me.kavishdevar.librepods.utils.MediaController
import me.kavishdevar.librepods.utils.MediaOutput
import me.kavishdevar.librepods.utils.MediaVolume
import me.kavishdevar.librepods.utils.calculateLevel
import me.kavishdevar.librepods.utils.canUseBluetooth
import me.kavishdevar.librepods.utils.isGranted
import me.kavishdevar.librepods.utils.notIn
import me.kavishdevar.librepods.utils.startedPlayerUsages
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.collections.getOrNull

private const val TAG = "LibrePodsService"

// A2DP and HFP disconnect within a few hundred ms of each other; wait this long
// before deciding the user disconnected the device's audio.
private const val AUDIO_RELEASE_GRACE_MS = 3_000L
private const val COLOROS_BATTERY_RESEND_DELAY_MS = 1_000L

private const val CHANNEL_LOW_BATTERY = "low_battery"
private const val CHANNEL_FULLY_CHARGED = "fully_charged"
private const val PREF_SAVED_SPEAKER_VOLUME = "yielded_saved_speaker_volume"
private const val PREF_HANDOVER = "handed_over_airpods"
private const val PREF_HANDOVER_BOOT = "handed_over_boot"
// Pairs whose audio is kept off with a bud lying out, and how long a start waits to turn it on without connecting
private const val PREF_LYING_OUT_BLOCKS = "audio_off_lying_out"
private const val QUIET_PROXY_TIMEOUT_MS = 3_000L
// A block's watcher and the put-in rules hear of the same bud within milliseconds
private const val PUT_IN_AFTER_BLOCK_MS = 5_000L
// Longer than AIRPODS_ROUTE_TIMEOUT_MS in steps of 100 ms, so a restore waiting for the AirPods still happens
private const val SPEAKER_RESTORE_TRIES = 60
// Quiet this long ends a sound, so a short gap in spoken directions doesn't
private const val SOUND_OVER_MS = 500L

// How long after the phone starts media, or after the AirPods' A2DP connects to it, a report that another device is
// their audio source counts as stale while the phone is playing (see shouldClaimInsteadOfYield).
private const val CLAIM_AFTER_MEDIA_START_MS = 5_000L
private const val CLAIM_AFTER_A2DP_CONNECT_MS = 10_000L
// A rejoin that brought no audio by then failed, and its handover mustn't keep the phone on a muted speaker
private const val REJOIN_AUDIO_TIMEOUT_MS = 15_000L
// The AirPods say who plays right after AACP connects; a claim without playing waits for that
private const val CLAIM_SETTLE_MS = 1_000L
// Far longer than a profile proxy takes to come and run its callback
private const val LATE_POLICY_MS = 2_000L
// Playback changes come in bursts (a track change, a pause right before a play); report once they settle
private const val CATEGORY_SETTLE_MS = 1_000L
// Media that just asked for the AirPods counts as playing before Android says it does
private const val MEDIA_JUST_STARTED_MS = 500L
// After a link drops, let the profiles finish disconnecting and their broadcasts arrive before reconnecting
private const val DROP_SETTLE_MS = 500L
private const val DROP_TEARDOWN_TIMEOUT_MS = 5_000L

/** Just before a connect to AirPods that don't answer times out, after 5.1 s. */
private const val HEADSET_STOP_MS = 4_500L

/** How long a profile disconnecting after [LibrePodsService] stopped its connect counts as that. */
private const val CONNECT_STOP_WINDOW_MS = 2_000L

@SuppressLint("MissingPermission")
class LibrePodsService: Service() {
    companion object {
        const val PREF_DEVICE_NOTIFICATION = "device_notification"
        const val PREF_NOTIFICATION_MODE_BUTTONS = "notification_mode_buttons"

        // For all AirPods, on by default. The switches saved for each pair, showIslandPopup and showBottomSheetPopup,
        // never worked.
        const val PREF_ISLAND = "island_enabled"
        const val PREF_PROXIMITY_CARD = "proximity_card_enabled"

        // Wait this long after the screen turns off before slowing the BLE scan, so glancing
        // at the phone doesn't restart the scan twice (Android limits scan starts).
        private const val BLE_LOW_POWER_DELAY_MS = 30_000L

        // Sleep detection can repeat while the wearer stays asleep; pause at most this often.
        private const val SLEEP_PAUSE_COOLDOWN_MS = 5 * 60_000L
        private const val ACL_DROP_WINDOW_MS = 5_000L

        private val _running = MutableStateFlow<LibrePodsService?>(null)

        /** The running service, or null while it isn't started or isn't allowed to use Bluetooth. */
        val running = _running.asStateFlow()

        val instance: LibrePodsService? get() = running.value

        /** Does nothing without the Bluetooth permission: Android would then stop the app for not going foreground. */
        fun start(context: Context, intent: Intent = Intent(context, LibrePodsService::class.java)): Boolean {
            if (!context.canUseBluetooth()) {
                Log.i(TAG, "Not starting: no Bluetooth permission")
                return false
            }
            context.startForegroundService(intent)
            return true
        }
    }

    inner class LocalBinder : Binder() {
        fun getService(): LibrePodsService = this@LibrePodsService
    }

    private val binder = LocalBinder()

    private val _devices = MutableStateFlow<Map<MacAddress, Device<*, *, *>>>(emptyMap())
    val devices = _devices.asStateFlow()

    private val serviceCoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    val irkMap = mutableMapOf<MacAddress, ByteArray>()
    val encKeyMap = mutableMapOf<MacAddress, ByteArray>()

    private val eldDecoder = EldDecoder()

    private val wavWriters = mutableMapOf<Recording, WavWriter>()

    private val appleRepository by lazy {
        (application as LibrePodsApplication).appleRepository
    }

    private val appDataRepository by lazy {
        (application as LibrePodsApplication).appDataRepository
    }

    private val widgetConfigRepository by lazy {
        (application as LibrePodsApplication).widgetConfigRepository
    }

    private val savedBatteryLevels by lazy { SavedBatteryLevels(getSharedPreferences(BATTERY_PREFS, MODE_PRIVATE)) }

    private val airPodsPrefs by lazy { getSharedPreferences(AirPodsPreferences.FILE, MODE_PRIVATE) }
    private val airPodsPreferences by lazy { MutableStateFlow(AirPodsPreferences.read(airPodsPrefs)) }

    // Kept here: the preferences hold their listeners weakly
    private val airPodsPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
        airPodsPreferences.value = AirPodsPreferences.read(prefs)
    }

    private val chargingNotifications by lazy {
        ChargingNotifications(
            prefs = getSharedPreferences(BATTERY_PREFS, MODE_PRIVATE),
            isOn = { airPodsPreferences.value.chargingNotifications && isGranted(Manifest.permission.POST_NOTIFICATIONS) },
            show = ::showChargingNotice,
            hide = { macAddress, notice ->
                getSystemService(NotificationManager::class.java).cancel(notice.name, macAddress.toNotificationId())
            },
        )
    }

    private val alertPrefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }

    // Kept here: the preferences hold their listeners weakly
    private val alertPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == AlertPreferences.Style) alerts?.styleChanged()
    }

    /** Null while the service is off. */
    internal var alerts: LibrePodsAlerts? = null
        private set

    private val heartRate by lazy {
        HeartRateMeasuring(
            context = this,
            scope = serviceCoroutineScope,
            preferences = { airPodsPreferences.value },
            healthConnect = { healthConnectClient },
            showAlert = ::showHeartRateAlert,
        )
    }

    private val bleManager by lazy {
        BLEManager(
            context = this,
            scope = serviceCoroutineScope,

            scanMode = ScanSettings.SCAN_MODE_BALANCED,
            reportDelay = 0L,

            getDevices = { devices.value },

            irkMap = irkMap,
            encKeyMap = encKeyMap
        )
    }

    @Suppress("unused")
    private val recordingRepository by lazy {
        (application as LibrePodsApplication).recordingRepository
    }

    private val healthConnectClient by lazy {
        (application as LibrePodsApplication).healthConnectClient
    }

    private val islandWindow: IslandWindow by lazy {
        (application as LibrePodsApplication).islandWindow
    }

    private val proximityCardWindow: ProximityCardWindow by lazy {
        (application as LibrePodsApplication).proximityCardWindow
    }



    // Used to check whether this phone actually has a device's audio before
    // LibrePods attaches to it in the background. While the AACP socket is open
    // the Bluetooth link stays up, and the AirPods treat the phone as a connected
    // host and bring A2DP/HFP back on their own.
    @Volatile private var a2dpProxy: BluetoothA2dp? = null
    @Volatile private var headsetProxy: BluetoothHeadset? = null

    // The same profiles through an attribution context: a policy set through these reaches the Bluetooth app tagged,
    // and the module there leaves out the connect it would otherwise make (see restoreAfterRelease).
    @Volatile private var quietA2dpProxy: BluetoothA2dp? = null
    @Volatile private var quietHeadsetProxy: BluetoothHeadset? = null

    // Devices whose audio LibrePods itself dropped ("disconnect when not
    // wearing"). Their AACP link is kept so ear detection can restore audio.
    private val audioReleasedByLibrePods: MutableSet<MacAddress> =
        Collections.synchronizedSet(mutableSetOf())

    // Devices currently streaming to another host (e.g. Mac). We clear them as
    // Android's active A2DP device so phone notifications / app launches don't
    // steal audio, and restore them when the user starts media on this phone.
    private val audioYieldedToOtherDevice = HandoverMarks(::saveHandover)
    // Taken up after a restart, before Android could say whether their audio is still connected
    private val handoversAwaitingProxies: MutableSet<MacAddress> = Collections.synchronizedSet(mutableSetOf())

    // When this phone last started media, and when the AirPods' A2DP last connected to it. Right after either, the
    // AirPods can still list the device they were on before (e.g. an idle Mac) as their audio source; while the phone
    // is playing, Smart Routing then claims them instead of yielding (2026-12-02 23:51: connected from the Bluetooth
    // menu, Spotify started, and a stale "Mac" report 0.7 s later sent it to the speaker).
    @Volatile
    private var phoneMediaStartedAt = 0L
    @Volatile
    private var phoneA2dpConnectedAt = 0L

    // When LibrePods last asked for a device's audio by itself, and when A2DP or HFP to it last connected: Android
    // making it active shortly after isn't the user picking it (see isAutomaticActivation).
    private val audioRequestedAt = ConcurrentHashMap<MacAddress, Long>()
    private val audioConnectedAt = ConcurrentHashMap<MacAddress, Long>()

    private fun noteAudioRequest(mac: MacAddress) {
        audioRequestedAt[mac] = SystemClock.elapsedRealtime()
    }

    // Phone playback that started before the AirPods listed their other devices: the takeover message goes to those
    // devices, so it waits until they're known. Without it the Mac never learned the phone took the AirPods, answered
    // its own play with "Device already routed" and stayed silent (2026-12-10 16:10: play 2 s after connecting).
    // Also set when LibrePods connects the AirPods because this phone plays media.
    @Volatile
    private var claimPendingSince = 0L

    // What presses on Connect still ask for (see ConnectPressRule)
    private val connectPresses = ConcurrentHashMap<MacAddress, ConnectPressRule>()

    // When LibrePods ended audio connects itself, which isn't the user disconnecting them
    private val connectsStoppedAt = ConcurrentHashMap<MacAddress, Long>()
    private val pressLooks = ConcurrentHashMap<MacAddress, Job>()
    // The other devices each pair listed that were told about this phone, on this link
    private val registeredPeers = ConcurrentHashMap<MacAddress, Set<String>>()

    // Devices disconnected on this phone outside LibrePods, e.g. from Android's
    // Bluetooth menu (A2DP goes through DISCONNECTING only when this phone asks
    // for the disconnect; a drop by the AirPods goes straight to DISCONNECTED).
    // Auto-connect leaves them alone until their audio connects again, the case
    // lid closes, or Bluetooth restarts.
    private val manuallyDisconnected: MutableSet<MacAddress> =
        Collections.synchronizedSet(mutableSetOf())

    // When the AirPods drop the link themselves (crash, out of range), the ACL goes down first and
    // Android reports A2DP DISCONNECTING afterwards; that must not count as a manual disconnect.
    private val aclDroppedAt = ConcurrentHashMap<MacAddress, Long>()

    private val pendingAudioReleaseChecks = ConcurrentHashMap<MacAddress, Job>()
    private val releases = ReleaseOrder(audioReleasedByLibrePods)

    // AirPods connected to as their case opened, audio held back until they're used (see holdAudio). Always in
    // audioReleasedByLibrePods too.
    private val heldAtCaseOpen: MutableSet<MacAddress> = ConcurrentHashMap.newKeySet()
    private val holdJobs = ConcurrentHashMap<MacAddress, Job>()
    // Why each pair's last link ended, since the current hold began
    private val dropReasons = ConcurrentHashMap<MacAddress, Int>()

    // AirPods whose link ended with a bud lying out, their audio kept off (see blockAudio). The mark is in releases.
    private val lyingOutBlocks = ConcurrentHashMap<MacAddress, LyingOutBlock>()
    private val blockJobs = ConcurrentHashMap<MacAddress, Job>()
    // When a bud going in last ended each pair's block, for the put-in rules (see endBlockAtPutIn)
    private val blocksEndedAtPutIn = ConcurrentHashMap<MacAddress, Long>()
    // Set as the service ends: nothing may stay off after it
    @Volatile private var stopping = false

    // The phone's place on each pair of AirPods (see OwnSpot). onDeviceDisconnected keeps it on purpose.
    private val ownSpots = ConcurrentHashMap<MacAddress, OwnSpot>()
    private val spotHeldChecks = ConcurrentHashMap<MacAddress, Job>()
    private var stopWatchingDisconnects: Runnable? = null
    // Put-ins waiting for a dropped link to be torn down
    private val droppedRejoins: MutableSet<MacAddress> = Collections.synchronizedSet(mutableSetOf())

    private fun updateSpot(mac: MacAddress, change: (OwnSpot) -> OwnSpot) {
        ownSpots.computeIfPresent(mac) { _, spot -> change(spot) }
    }

    private fun noteSpotAudio(bluetoothDevice: BluetoothDevice) {
        val mac = MacAddress(bluetoothDevice.address)
        ownSpots.compute(mac) { _, spot -> (spot ?: OwnSpot()).audioConnected() }
        spotHeldChecks.put(
            mac,
            serviceCoroutineScope.launch {
                delay(SPOT_HELD_AFTER_MS)
                if (isAudioConnected(bluetoothDevice) != true) return@launch
                val components = (devices.value[mac] as? AppleDevice)?.state?.value?.componentState.orEmpty()
                updateSpot(mac) { it.audioHeld(budsOut = earPresenceOf(components) == EarPresence.NONE) }
            }
        )?.cancel()
    }

    private fun watchDisconnectReasons() {
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") != PackageManager.PERMISSION_GRANTED) return
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return
        try {
            stopWatchingDisconnects = DisconnectReasonWatcher.watch(adapter, mainExecutor) { device, reason ->
                onDisconnectReason(MacAddress(device.address), reason)
            }
            Log.i(TAG, if (stopWatchingDisconnects != null) "Listening for disconnect reasons" else "The system refused to report disconnect reasons")
        } catch (e: Throwable) {
            // A linkage error too: without reasons the phone just doesn't take its place on the AirPods back
            Log.w(TAG, "Can't listen for disconnect reasons", e)
        }
    }

    private fun onDisconnectReason(mac: MacAddress, reason: Int) {
        val device = devices.value[mac] as? AppleDevice ?: return
        dropReasons[mac] = reason
        updateSpot(mac) { it.disconnected(reason, SystemClock.elapsedRealtime()) }
        Log.i(TAG, "Link to ${mac.toRedactedString()} ended with reason $reason; the phone's place on them is lost: ${ownSpots[mac]?.lost == true}")
        if (ownSpots[mac]?.droppedAtPutIn() == true) rejoinAfterDrop(device)
    }

    private fun isDisconnecting(bluetoothDevice: BluetoothDevice) = listOfNotNull(a2dpProxy, headsetProxy).any {
        runCatching { it.getConnectionState(bluetoothDevice) == BluetoothProfile.STATE_DISCONNECTING }.getOrDefault(false)
    }

    /**
     * The AirPods ended the link as a bud went in. Once it's torn down, handles that put-in as after a timeout;
     * during the teardown the profiles still say "disconnecting", which skipped the reconnect.
     */
    private fun rejoinAfterDrop(device: AppleDevice) {
        val mac = device.macAddress
        if (!droppedRejoins.add(mac)) return
        Log.i(TAG, "${mac.toRedactedString()} ended the link as a bud went in; taking the phone's place back")
        serviceCoroutineScope.launch {
            try {
                delay(DROP_SETTLE_MS)
                withTimeoutOrNull(DROP_TEARDOWN_TIMEOUT_MS) {
                    while (isDisconnecting(device.bluetoothDevice)) delay(100)
                }
                delay(DROP_SETTLE_MS)
                val components = device.state.value.componentState
                val spot = ownSpots[mac] ?: return@launch
                if (earPresenceOf(components) == EarPresence.NONE) return@launch
                pendingAudioReleaseChecks.remove(mac)?.cancel()
                audioDisconnectingDevices.remove(mac)
                updateSpot(mac) { it.takeBack() }
                // The first look at this put-in can have forgotten the pause already
                if (spot.pausedAtPutIn) MediaController.iPausedTheMedia = true
                processComponentStateChange(
                    device = device,
                    previousComponentState = components.map { it.copy(status = ComponentStatus.OUT_OF_EAR) }.toSet(),
                    newComponentState = components,
                    disconnectWhenNotWearing = device.settings.value.disconnectWhenNotWearing
                )
            } finally {
                droppedRejoins.remove(mac)
            }
        }
    }

    /** Whether this put-in takes back the place the phone lost to a timeout, and how. */
    private fun rejoinAtPutIn(device: Device<*, *, *>): PutInRejoin {
        val apple = device as? AppleDevice ?: return PutInRejoin.NOT_OURS
        // Still connected, so a short break
        if (device.macAddress in audioReleasedByLibrePods || isAudioConnected(device.bluetoothDevice) != false) return PutInRejoin.NOT_OURS
        return putInRejoin(
            lost = ownSpots[device.macAddress]?.lost == true,
            advert = apple.state.value.state,
            connectWhenAlone = apple.settings.value.alwaysConnectWhenAccessoryDisconnected
        )
    }

    private fun noteAdvertForSpot(device: AppleDevice, old: AccessoryState, new: AccessoryState) {
        val spot = ownSpots[device.macAddress] ?: return
        if (spot.outSince == null || spot.usedElsewhere || isAudioConnected(device.bluetoothDevice) != false) return
        updateSpot(device.macAddress) { it.advertChanged(old, new, SystemClock.elapsedRealtime()) }
    }

    // What each pair of AirPods' other devices were last told this phone plays
    private val reportedCategory = ConcurrentHashMap<MacAddress, Int>()
    private val categoryReportPending = AtomicBoolean(false)

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            reportAudioCategorySoon()
            lastPlaybackChangeAt = SystemClock.elapsedRealtime()
            openSpeakerForUnclaimedSound()
        }
    }
    private val modeListener = AudioManager.OnModeChangedListener { reportAudioCategorySoon() }

    private fun currentAudioCategory(device: AppleDevice): Int {
        val audioManager = getSystemService(AudioManager::class.java)
        val mode = audioManager.mode
        return audioCategory(
            gaveUp = device.macAddress in audioYieldedToOtherDevice ||
                (device.macAddress in audioReleasedByLibrePods &&
                    earPresenceOf(device.state.value.componentState) == EarPresence.NONE),
            inCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION,
            // A session can say "playing" for a speaker elsewhere (Spotify Connect), so sound has to come from here
            playing = (MediaController.isPhoneMediaPlaying() && audioManager.isMusicActive) ||
                SystemClock.elapsedRealtime() - phoneMediaStartedAt < MEDIA_JUST_STARTED_MS
        )
    }

    /**
     * Tells the other devices what this phone plays, if that changed. A takeover sends it either way ([evenIfSame]).
     * Left saying "media", the Mac refused to play its own sounds.
     */
    private fun reportAudioCategory(device: AppleDevice, category: Int = currentAudioCategory(device), evenIfSame: Boolean = false) {
        if (device.connectionState.value != ConnectionState.CONNECTED) return
        val localMac = getLocalBluetoothMac() ?: return
        if (!evenIfSame && reportedCategory[device.macAddress] == category) return
        if (device.state.value.connectedDevices.all { it.macAddress.value.equals(localMac, ignoreCase = true) }) return
        if (device.aacp.sendMediaInformation(localMac, category)) {
            reportedCategory[device.macAddress] = category
            Log.i(TAG, "Smart Routing: told the other devices of ${device.macAddress.toRedactedString()} that this phone plays $category")
        }
    }

    private fun reportAudioCategorySoon() {
        if (!categoryReportPending.compareAndSet(false, true)) return
        serviceCoroutineScope.launch {
            delay(CATEGORY_SETTLE_MS)
            categoryReportPending.set(false)
            devices.value.values.filterIsInstance<AppleDevice>().forEach { reportAudioCategory(it) }
        }
    }

    private fun isAnotherDevicePlaying(device: AppleDevice): Boolean {
        val source = device.state.value.audioSource
        val localMac = getLocalBluetoothMac() ?: return false
        return source.type != me.kavishdevar.librepods.core.bluetooth.aacp.types.AudioSourceType.NONE &&
            source.mac.value != "00:00:00:00:00:00" && !source.mac.value.equals(localMac, ignoreCase = true)
    }

    /**
     * Makes this phone the AirPods' owner once AACP is up, so their stem controls it. Only the owner flag: nothing
     * plays, and no other device is told that this phone does.
     */
    private fun claimWithoutPlaying(device: AppleDevice) {
        serviceCoroutineScope.launch {
            withTimeoutOrNull(REJOIN_AUDIO_TIMEOUT_MS) {
                device.connectionState.first { it == ConnectionState.CONNECTED }
            } ?: return@launch
            delay(CLAIM_SETTLE_MS)
            if (device.connectionState.value != ConnectionState.CONNECTED || isAnotherDevicePlaying(device)) return@launch
            // A handover from the AirPods only naming their last owner, who plays nothing
            if (device.macAddress in audioYieldedToOtherDevice) endHandover(device, "taking them back after a break")
            Log.i(TAG, "Claiming ${device.macAddress.toRedactedString()} without playing, so the stem continues the phone's media")
            device.aacp.sendControlCommand(ControlCommandIdentifier.OWNS_CONNECTION.value, 1)
        }
    }

    /** A rejoin that resumed the phone's media also takes the AirPods over, or their stem stays with the Mac. */
    private fun claimAfterRejoin(device: Device<*, *, *>) {
        phoneMediaStartedAt = SystemClock.elapsedRealtime()
        if (device.connectionState.value == ConnectionState.CONNECTED) {
            restoreYieldedAudioDevice(forceHijack = true)
        } else {
            // AACP is still coming up; sent once it lists the other devices
            claimPendingSince = SystemClock.elapsedRealtime()
        }
    }

    @Volatile
    private var speakerVolumeJob: Job? = null

    private val mediaVolume by lazy { MediaVolume(applicationContext) }

    // Until when the AirPods are expected to take the media over: the speaker stays muted while it's still on it
    @Volatile
    private var airPodsExpectedUntil = 0L

    // Sound that LibrePods doesn't take over for, heard on the speaker while another device has the AirPods
    private var unclaimedSoundJob: Job? = null

    @Volatile
    private var speakerOpenForSound = false

    @Volatile
    private var speakerMutedAt = 0L

    @Volatile
    private var lastPlaybackChangeAt = 0L

    // Devices whose A2DP/HFP profile is disconnecting externally (outside
    // LibrePods's "disconnect when not wearing"). Prevents ear-detection from
    // re-enabling audio and fighting a manual disconnect during the grace window.
    private val audioDisconnectingDevices: MutableSet<MacAddress> =
        Collections.synchronizedSet(mutableSetOf())

    private val pendingA2dpReceivers = ConcurrentHashMap<MacAddress, BroadcastReceiver>()

    private fun cancelPendingA2dpReceiver(mac: MacAddress) {
        pendingA2dpReceivers.remove(mac)?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
    }

    @Suppress("unused")
    private fun observeCameraState() {
        CoroutineScope(Dispatchers.IO).launch {
            LibrePodsAccessibilityService.isCameraOpen.collect { isCamera ->
                if (isCamera) {
                    Log.d(TAG, "Camera is open")
                } else {
                    Log.d(TAG, "Camera is closed")
                }
            }
        }
    }

    private val headGestureCalls = HeadGestureCalls<AppleDevice>(
        isEnabled = { it.settings.value.headGesturesEnabled },
        startDetection = { device, onGesture -> device.detectHeadGestures(onGesture) },
        stopDetection = { it.stopHeadTracking() },
        answer = ::answerRingingCall
    )

    private val telephonyCallback = object: TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) {
            if (state == TelephonyManager.CALL_STATE_RINGING) {
                attemptConnect("phone")
                headGestureCalls.onRinging(
                    _devices.value.values.filterIsInstance<AppleDevice>().firstOrNull { device ->
                        device.connectionState.value == ConnectionState.CONNECTED &&
                        device.state.value.componentState.any { it.status == ComponentStatus.IN_EAR }
                    }
                )
            } else {
                headGestureCalls.onRingingEnded()
            }
        }
    }

    @SuppressLint("MissingPermission") // The callback is only registered with ANSWER_PHONE_CALLS
    private fun answerRingingCall(accept: Boolean) {
        try {
            val telecomManager = getSystemService(TelecomManager::class.java)

            @Suppress("DEPRECATION")
            if (accept) {
                telecomManager?.acceptRingingCall(VideoProfile.STATE_AUDIO_ONLY)
            } else {
                telecomManager?.endCall()
            }
            Toast.makeText(
                this,
                getString(if (accept) R.string.call_accepted else R.string.call_rejected),
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Log.e(TAG, "Error answering or declining call", e)
        }
    }

    /**
     * LibrePods turns Media audio / Phone calls off (connection policy FORBIDDEN) when the buds come out and back on
     * only on a "not worn -> worn" change. After a restart the cached ear state can already say "worn", so that change
     * never comes and the profiles stay off: Android's Bluetooth menu then can't connect the AirPods either. So, a few
     * seconds after AACP connects (once a fresh ear state has arrived), re-allow them if the buds are worn.
     */
    private fun ensureAudioProfilesAllowed(device: AppleDevice) {
        serviceCoroutineScope.launch {
            delay(3_000)
            if (device.connectionState.value != ConnectionState.CONNECTED) return@launch
            if (earPresenceOf(device.state.value.componentState) == EarPresence.NONE) return@launch
            // Held back on purpose: the put-in rules and the hold decide
            if (isHeld(device.macAddress)) return@launch
            if (isAutoConnectPaused(device.macAddress, "profile check")) return@launch
            val proxy = a2dpProxy ?: return@launch
            val policy = runCatching {
                proxy.javaClass.getMethod("getConnectionPolicy", BluetoothDevice::class.java)
                    .invoke(proxy, device.bluetoothDevice) as Int
            }.getOrNull() ?: return@launch
            if (policy != 0) return@launch // CONNECTION_POLICY_FORBIDDEN (hidden constant)
            Log.i(TAG, "Buds are worn but Media audio is off for ${device.macAddress.toRedactedString()} (left over from taking them out); turning it back on")
            noteAudioRequest(device.macAddress)
            allowAudio(device)
            device.connectA2dp()
        }
    }

    private fun isHeld(mac: MacAddress) = mac in heldAtCaseOpen

    private fun policyOf(proxy: BluetoothProfile, device: BluetoothDevice) =
        proxy.javaClass.getMethod("getConnectionPolicy", BluetoothDevice::class.java).invoke(proxy, device) as Int

    private fun setPolicy(proxy: BluetoothProfile, device: BluetoothDevice, policy: Int) {
        proxy.javaClass.getMethod("setConnectionPolicy", BluetoothDevice::class.java, Int::class.java).invoke(proxy, device, policy)
    }

    /**
     * Turns Media audio / Phone calls off for AirPods about to be connected to as their case opens, so only
     * LibrePods' own link comes up, and watches for the moment to turn them back on. The marks go on first: turning
     * the profiles off drops an audio connect already under way, which without them counts as the user
     * disconnecting. False, with nothing changed, if it couldn't.
     */
    private fun holdAudio(device: AppleDevice): Boolean {
        synchronized(releases.lock) {
            val proxies = listOf(a2dpProxy ?: return false, headsetProxy ?: return false)
            val mac = device.macAddress
            if (!holdsAtCaseOpen(device.state.value.componentState)) return false
            endBlock(device, "held as the case opens", restore = false)
            dropReasons.remove(mac)
            heldAtCaseOpen.add(mac)
            audioReleasedByLibrePods.add(mac)
            val off = proxies.all { proxy ->
                isHeld(mac) && runCatching {
                    setPolicy(proxy, device.bluetoothDevice, 0)
                    policyOf(proxy, device.bluetoothDevice) == 0
                }.getOrDefault(false)
            }
            if (!off) {
                endHold(device, "couldn't turn audio off")
                return false
            }
            Log.i(TAG, "Holding the audio of ${mac.toRedactedString()} back until a bud is used")
            val earReportBefore = lastEarReport(device.state.value)
            device.advertReportsEars = true
            holdJobs.put(mac, serviceCoroutineScope.launch { watchHold(device, earReportBefore) })?.cancel()
            return true
        }
    }

    /**
     * Ends a hold, if there is one: the marks off and the profiles back on, which makes Android connect them unless
     * [quietly]. With [linkEnded] they stay off instead if a bud lies out (see [blockAudio]).
     */
    private fun endHold(device: AppleDevice, why: String, quietly: Boolean = false, linkEnded: Boolean = false): Boolean {
        synchronized(releases.lock) {
            val mac = device.macAddress
            if (!heldAtCaseOpen.remove(mac)) return false
            audioReleasedByLibrePods.remove(mac)
            holdJobs.remove(mac)?.cancel()
            device.advertReportsEars = false
            Log.i(TAG, "No longer holding the audio of ${mac.toRedactedString()} back: $why")
            if (linkEnded && blockAudio(device)) return true
            if (!quietly) noteAudioRequest(mac)
            restoreAudioProfilePolicies(device.bluetoothDevice, why, quietly)
            return true
        }
    }

    private fun lastEarReport(state: AppleState) = state.aacpPackets.packets.lastOrNull { it is EarDetectionResponsePacket }

    /** LibrePods' own link to AirPods whose audio is held back, without A2DP or HFP. */
    private suspend fun connectHeld(device: AppleDevice) {
        if (!isHeld(device.macAddress)) return
        var linked = device.connectControlLink()
        var retried = false
        if (!linked) {
            delay(HOLD_RETRY_DELAY_MS)
            // A dropped link has ended the hold by now; the connection rules try again when they see the AirPods
            if (!isHeld(device.macAddress)) return
            retried = retriesHeldConnect(device.state.value.state, dropReasons[device.macAddress])
            if (retried) linked = device.connectControlLink()
        }
        if (linked) {
            // The connection observer can miss a link that came and went at once
            device.connectionState.first { it == ConnectionState.DISCONNECTED || it == ConnectionState.AVAILABLE }
            endHold(device, "the link ended", quietly = true, linkEnded = true)
        } else if (upAfterFailedConnect(retried, device.state.value.advertComponents)) {
            bringHeldAudioUp(device, "no control link")
        } else {
            endHold(device, "no control link, and nothing says the audio should come here", quietly = true)
        }
    }

    private fun bringHeldAudioUp(device: AppleDevice, why: String) {
        if (endHold(device, why) && device.connectionState.value != ConnectionState.CONNECTED) device.connect()
    }

    /** Applies [caseOpenAudioUp] to everything heard about the buds while their audio is held back. */
    private suspend fun watchHold(device: AppleDevice, earReportBefore: AACPPacket?) = coroutineScope {
        val late = MutableStateFlow(false)
        launch {
            delay(HOLD_REPORT_TIMEOUT_MS)
            late.value = true
        }
        var putInExpected = false
        var reported = false
        combine(device.state, late) { state, isLate -> state to isLate }.collect { (state, isLate) ->
            val buds = state.componentState
            if (buds.isNotEmpty() && holdsAtCaseOpen(buds)) putInExpected = true
            val settings = device.settings.value
            // Kept once seen: the packet log drops old messages
            val report = lastEarReport(state)
            if (report != null && report !== earReportBefore) reported = true
            // As observeAppleState reads it
            val earDetectionCommand = state.controlStates[ControlCommandIdentifier.EAR_DETECTION_CONFIG] ?: byteArrayOf(0x01)
            val up = caseOpenAudioUp(
                buds = buds,
                reported = reported,
                advert = state.advertComponents,
                earDetection = earDetectionCommand.getOrNull(0) == 0x01.toByte() || settings.earDetectionEnabled,
                disconnectWhenNotWearing = settings.disconnectWhenNotWearing,
                putInExpected = putInExpected,
                late = isLate
            )
            if (up) {
                bringHeldAudioUp(
                    device,
                    when {
                        !holdsAtCaseOpen(buds) -> "a bud is in an ear"
                        reported -> "a bud left the case"
                        else -> "the AirPods haven't said where the buds are"
                    }
                )
            }
        }
    }

    /** Whether a connect has nothing to do: the audio is held back and both buds are in the case. */
    fun staysInCase(device: AppleDevice) =
        isHeld(device.macAddress) && bothInCase(device.state.value.componentState)

    /**
     * Every Connect in LibrePods, and the one of a shortcut or another app: the user wants the AirPods and their sound
     * here, also while another device plays (see [ConnectPressRule]). While the audio is held back with both buds in
     * the case it does nothing: it could only move the sound to buds nobody wears.
     */
    fun userConnects(device: AppleDevice) {
        val mac = device.macAddress
        if (staysInCase(device)) {
            Log.i(TAG, "Not connecting the audio of ${mac.toRedactedString()}: both buds are in the case")
            return
        }
        Log.i(TAG, "Connect pressed for ${mac.toRedactedString()}")
        serviceCoroutineScope.launch {
            endBlock(device, "asked to connect")
            // Linked while another device has them: the takeover goes out with the press
            val takingBack = !isHeld(mac) && device.connectionState.value == ConnectionState.CONNECTED && mac in audioYieldedToOtherDevice
            val press = connectPresses.getOrPut(mac) { ConnectPressRule() }
            val pressedAt = SystemClock.elapsedRealtime()
            press.pressed(pressedAt, takingOver = takingBack)
            if (isAudioConnected(device.bluetoothDevice) == true) press.audioHere(SystemClock.elapsedRealtime())
            // Android making the AirPods active after this isn't the user picking them, which would end a later handover
            noteAudioRequest(mac)
            if (takingBack) {
                Log.i(TAG, "Connect: taking over ${mac.toRedactedString()}, which is handed over")
                reverseHandoff(device, tappedUndo = false)
                if (isAudioConnected(device.bluetoothDevice) == false) {
                    allowAudio(device)
                    device.connectA2dp()
                }
                // Nothing else says that the handover ended
                alerts?.checkConnected(device)
                return@launch
            }
            if (isHeld(mac)) {
                endHold(device, "asked to connect")
                // Connecting on purpose takes them back from a device that had them while they were held
                if (mac in audioYieldedToOtherDevice) endHandover(device, "connected on this phone on purpose")
                // The link is already there, and turning the profiles on connects them
                if (device.connectionState.value == ConnectionState.CONNECTED) {
                    takeOverForPress(device)
                    return@launch
                }
            }
            val headsetStop = serviceCoroutineScope.launch {
                delay(HEADSET_STOP_MS)
                if (press.isOutOfReach(pressedAt, bleManager.lastSeenAt(mac), isLinked(device.bluetoothDevice))) {
                    stopConnecting(device, headsetProxy)
                }
            }
            val connected = device.connect()
            headsetStop.cancel()
            if (!connected && press.failed(pressedAt, bleManager.lastSeenAt(mac), isLinked(device.bluetoothDevice))) {
                Log.i(TAG, "Connect: ${mac.toRedactedString()} is out of reach, done with it")
                audioRequestedAt.remove(mac)
                stopConnecting(device, a2dpProxy, headsetProxy)
                return@launch
            }
            // Connecting can take longer than an activation counts as LibrePods' own
            noteAudioRequest(mac)
            takeOverForPress(device)
        }
    }

    /**
     * Ends the audio connects still under way, or they would reach AirPods whose case opens later. Android tries HFP
     * first, and A2DP once that failed, when LibrePods' own connect has failed too. ColorOS tries HFP again 2.5 s after
     * it failed, unless it was asked to disconnect before that (see [HEADSET_STOP_MS]).
     */
    private fun stopConnecting(device: AppleDevice, vararg profiles: BluetoothProfile?) {
        connectsStoppedAt[device.macAddress] = SystemClock.elapsedRealtime()
        profiles.filterNotNull().forEach { proxy ->
            runCatching {
                if (proxy.getConnectionState(device.bluetoothDevice) == BluetoothProfile.STATE_CONNECTING) {
                    proxy.javaClass.getMethod("disconnect", BluetoothDevice::class.java).invoke(proxy, device.bluetoothDevice)
                }
            }.onFailure { Log.w(TAG, "couldn't stop an audio connect", it) }
        }
    }

    /**
     * The takeover a press on Connect asks for, once the link is up and the AirPods list another device that has been
     * told about this phone: a new device taking over before that, the Mac claimed the AirPods right back.
     */
    private fun takeOverForPress(device: AppleDevice) {
        val mac = device.macAddress
        val press = connectPresses[mac] ?: return
        val now = SystemClock.elapsedRealtime()
        press.ranOut(now)?.let {
            Log.i(TAG, "Connect: ${if (it == 0) "nothing to take over" else "no confirmation of $it takeovers"}, done with ${mac.toRedactedString()}")
        }
        if (device.connectionState.value != ConnectionState.CONNECTED) return
        val localMac = getLocalBluetoothMac() ?: return
        val registered = registeredPeers[mac].orEmpty()
        val another = device.state.value.connectedDevices.any {
            !it.macAddress.value.equals(localMac, ignoreCase = true) && it.macAddress.value.uppercase() in registered
        }
        if (press.takesOver(now, another)) sendPressTakeover(device, localMac)
    }

    /**
     * Whether a press on Connect answers a report that another device has the AirPods, so that the phone doesn't yield
     * to it.
     */
    private fun pressKeepsThem(device: AppleDevice): Boolean {
        val press = connectPresses[device.macAddress] ?: return false
        return when (press.otherDevice(SystemClock.elapsedRealtime())) {
            ConnectPressRule.Reply.YIELD -> false
            ConnectPressRule.Reply.GIVE_UP -> {
                Log.i(TAG, "Connect: gave up on ${device.macAddress.toRedactedString()}, another device took it back twice")
                false
            }
            ConnectPressRule.Reply.WAIT -> {
                lookAgainForPress(device, press)
                true
            }
            ConnectPressRule.Reply.TAKE_OVER -> {
                getLocalBluetoothMac()?.let { sendPressTakeover(device, it) }
                true
            }
        }
    }

    /** Comes back to a report the press dropped, as the AirPods don't repeat it (see [ConnectPressRule.lookAgain]). */
    private fun lookAgainForPress(device: AppleDevice, press: ConnectPressRule) {
        val mac = device.macAddress
        val at = press.lookAgainAt ?: return
        pressLooks.put(
            mac,
            serviceCoroutineScope.launch {
                delay(at - SystemClock.elapsedRealtime())
                if (device.connectionState.value != ConnectionState.CONNECTED) return@launch
                val elsewhere = device.state.value.reportedOwner == false || isAnotherDevicePlaying(device)
                when (press.lookAgain(SystemClock.elapsedRealtime(), elsewhere)) {
                    ConnectPressRule.Reply.WAIT -> Unit
                    ConnectPressRule.Reply.TAKE_OVER -> getLocalBluetoothMac()?.let { sendPressTakeover(device, it) }
                    ConnectPressRule.Reply.GIVE_UP -> {
                        Log.i(TAG, "Connect: gave up on ${mac.toRedactedString()}, another device took it back twice")
                        yieldOwnershipToOtherDevice(device, "another device still has them after a press on Connect")
                    }
                    ConnectPressRule.Reply.YIELD -> yieldOwnershipToOtherDevice(device, "another device has them")
                }
            }
        )?.cancel()
    }

    /** As the takeover held back for the list of other devices, and as Undo: the other device pauses. */
    private fun sendPressTakeover(device: AppleDevice, localMac: String) {
        val mac = device.macAddress
        Log.i(TAG, "Connect: taking over ${mac.toRedactedString()}")
        noteAudioRequest(mac)
        // This is that takeover
        claimPendingSince = 0L
        val wasYielded = audioYieldedToOtherDevice.remove(mac)
        if (wasYielded) speakerVolumeJob?.cancel()
        device.aacp.sendControlCommand(ControlCommandIdentifier.OWNS_CONNECTION.value, 1)
        reportAudioCategory(device, evenIfSame = true)
        device.aacp.sendSmartRoutingShowUI(localMac)
        device.aacp.sendHijackRequest(localMac)
        // It can block while the sound moves
        if (wasYielded) serviceCoroutineScope.launch { clearYieldedAudioStrategies() }
        if (isAudioConnected(device.bluetoothDevice) == true && !hasActiveA2dpDevice()) setActiveAudioDevice(device.bluetoothDevice)
        restoreSpeakerAfterTakeover(airPodsComing = true)
        if (wasYielded) alerts?.checkConnected(device)
    }

    /** The AirPods say this phone has them, which counts once it stays that way. */
    private fun notePhoneHasThem(device: AppleDevice) {
        val press = connectPresses[device.macAddress] ?: return
        if (!press.phoneHasThem(SystemClock.elapsedRealtime())) return
        val mac = device.macAddress.toRedactedString()
        Log.i(TAG, "Connect: the AirPods say this phone has $mac")
        val at = press.confirmsAt ?: return
        serviceCoroutineScope.launch {
            delay(at - SystemClock.elapsedRealtime())
            // Unless another takeover or press came in between
            if (press.confirmsAt == at && press.isConfirmed(SystemClock.elapsedRealtime())) {
                Log.i(TAG, "Connect: the takeover of $mac is confirmed")
            }
        }
    }

    /**
     * Whether a bud going into an ear brings these AirPods' audio here by itself, by the rules that handle the put-in
     * (see [processComponentStateChange]). With the audio held back it does.
     */
    private fun putInBringsAudio(device: AppleDevice): Boolean {
        val mac = device.macAddress
        if (isHeld(mac)) return true
        if (mac in manuallyDisconnected || !earDetectionOn(device.state.value, device.settings.value)) return false
        val handedOver = isHandedOver(
            mac in audioYieldedToOtherDevice,
            device.state.value.connectedDevices.map { it.macAddress.value },
            getLocalBluetoothMac()
        )
        if (handedOver) return false
        return when (rejoinAtPutIn(device)) {
            PutInRejoin.NORMAL -> true
            PutInRejoin.HANDED_OVER, PutInRejoin.BOTH_SPOTS_TAKEN -> false
            PutInRejoin.NOT_OURS -> mac in audioReleasedByLibrePods ||
                (mac !in audioDisconnectingDevices && !pendingAudioReleaseChecks.containsKey(mac) &&
                    (connectsAfterBlock(releases.isBlocked(mac), isLinked(device.bluetoothDevice), device.state.value.state) ||
                        reconnectsOnPutIn(device)))
        }
    }

    private fun earDetectionOn(state: AppleState, settings: AppleSettings): Boolean {
        val command = state.controlStates[ControlCommandIdentifier.EAR_DETECTION_CONFIG] ?: byteArrayOf(0x01)
        return command.getOrNull(0) == 0x01.toByte() || settings.earDetectionEnabled // temporary, cache broken (?)
    }

    /** A disconnect the user asked for in LibrePods. */
    fun userDisconnects(device: AppleDevice) {
        connectPresses[device.macAddress]?.cancel()
        if (isHeld(device.macAddress)) {
            // Their audio never connected, so nothing else marks this as the user's
            manuallyDisconnected.add(device.macAddress)
            ownSpots.remove(device.macAddress)
            endHold(device, "disconnected in LibrePods", quietly = true, linkEnded = true)
        }
        device.disconnect()
    }

    /**
     * Turns Media audio / Phone calls off and disconnects them for AirPods whose buds are both out (Disconnect When
     * Not Wearing), in one step with the mark: a dropped link or a bud going back in comes either before it or after.
     * Without the profile proxies it takes [Device.disableAudio]'s callbacks, checked on afterwards.
     */
    private fun releaseAudio(device: Device<*, *, *>) {
        val bluetoothDevice = device.bluetoothDevice
        synchronized(releases.lock) {
            // Looked at once: audio coming up in between would have release() drop a block that wasn't ended here.
            // Not wanted anymore once the audio is gone: a link that dropped has had its restore.
            val wanted = isAudioConnected(bluetoothDevice) != false
            // Audio while the profiles were kept off: something turned them on, and this release takes over
            if (wanted) (device as? AppleDevice)?.let { endBlock(it, "released again", restore = false) }
            releases.release(device.macAddress, wanted = { wanted }) {
                val a2dp = a2dpProxy
                val headset = headsetProxy
                if (a2dp == null || headset == null) {
                    device.disableAudio()
                    device.disconnectAudio()
                    undoLateRelease(device)
                    return@release
                }
                // As Device.disableAudio and disconnectAudio do it: A2DP is left alone if it's already disconnected
                val off = listOfNotNull(
                    a2dp.takeIf { runCatching { it.getConnectionState(bluetoothDevice) != BluetoothProfile.STATE_DISCONNECTED }.getOrDefault(true) },
                    headset
                )
                off.forEach { proxy ->
                    runCatching { setPolicy(proxy, bluetoothDevice, 0) }
                        .onFailure { Log.w(TAG, "couldn't turn a profile off", it) }
                }
                listOf(a2dp, headset).forEach { proxy ->
                    runCatching { proxy.javaClass.getMethod("disconnect", BluetoothDevice::class.java).invoke(proxy, bluetoothDevice) }
                        .onFailure { Log.w(TAG, "couldn't disconnect a profile", it) }
                }
                Log.i(TAG, "Turned Media audio / Phone calls off for ${device.macAddress.toRedactedString()}")
            }
        }
    }

    /** Turns the profiles on for AirPods the phone is to use, as [Device.enableAudio] does, but before returning. */
    private fun allowAudio(device: Device<*, *, *>) = synchronized(releases.lock) {
        (device as? AppleDevice)?.let { endBlock(it, "the phone is to use them", restore = false) }
        releases.allow(device.macAddress) {
            val proxies = listOfNotNull(a2dpProxy, headsetProxy)
            if (proxies.size < 2) {
                device.enableAudio()
            } else {
                // Also where the policy is on already: writing it is what makes Android connect
                proxies.forEach { proxy ->
                    runCatching { setPolicy(proxy, device.bluetoothDevice, 100) }
                        .onFailure { Log.w(TAG, "couldn't turn a profile on", it) }
                }
            }
        }
    }

    private fun undoLateRelease(device: Device<*, *, *>) {
        serviceCoroutineScope.launch {
            delay(LATE_POLICY_MS)
            releases.undoIfOver(device.macAddress) {
                (device as? AppleDevice)?.let {
                    restoreAfterRelease(it, linkEnded = it.connectionState.value != ConnectionState.CONNECTED)
                }
            }
        }
    }

    /**
     * LibrePods turned Media audio / Phone calls off with the buds out, and that release is over: left off, the next
     * connection can't bring audio up. Turning them on makes Android connect right away, so once the link has ended
     * they go back on without that connect, a bud in or not: the phone would come back to AirPods that lie on the
     * table or that another device took, or undo a manual disconnect.
     */
    private fun restoreAfterRelease(device: AppleDevice, linkEnded: Boolean) {
        val bothOut = earPresenceOf(device.state.value.componentState) == EarPresence.NONE
        restoreAudioProfilePolicies(
            device.bluetoothDevice,
            if (linkEnded) "disconnected" else "no longer released",
            quietly = restoresQuietly(linkEnded, bothOut)
        )
    }

    /**
     * The link ended with the audio off and a bud lying out (see [staysOffAfterLinkEnd]): turning the profiles on now
     * keeps Android from connecting, but not the AirPods. Both stay off until [watchBlock] or the user ends that. Call
     * under releases.lock, with the release or hold over. False if they are to go back on, as also if they can't be
     * turned off.
     */
    private fun blockAudio(device: AppleDevice): Boolean {
        val mac = device.macAddress
        // Not for AirPods just unpaired, or while Bluetooth or the service goes
        if (stopping || devices.value[mac] !== device ||
            getSystemService(BluetoothManager::class.java).adapter?.isEnabled != true
        ) return false
        val state = device.state.value
        val settings = device.settings.value
        val buds = state.componentState
        if (!staysOffAfterLinkEnd(buds, earDetectionOn(state, settings), settings.disconnectWhenNotWearing)) return false
        val proxies = listOf(a2dpProxy ?: return false, headsetProxy ?: return false)
        // Saved first: a restart from here on has to turn them back on
        saveBlock(mac, true)
        // Both: a release leaves A2DP allowed if it was disconnected already
        val off = proxies.all { proxy ->
            runCatching {
                setPolicy(proxy, device.bluetoothDevice, 0)
                policyOf(proxy, device.bluetoothDevice) == 0
            }.getOrDefault(false)
        }
        if (!off) {
            Log.w(TAG, "Couldn't keep the audio of ${mac.toRedactedString()} off")
            saveBlock(mac, false)
            return false
        }
        val block = LyingOutBlock(SystemClock.elapsedRealtime())
        releases.block(mac)
        lyingOutBlocks[mac] = block
        Log.i(TAG, "Keeping Media audio / Phone calls off for ${mac.toRedactedString()}: the link ended with a bud lying out (${buds.joinToString { "${it.component}=${it.status}" }})")
        blockJobs.put(mac, serviceCoroutineScope.launch { watchBlock(device, block) })?.cancel()
        return true
    }

    /** Applies [LyingOutBlock.ends] to everything heard about the AirPods while their audio is kept off. */
    private suspend fun watchBlock(device: AppleDevice, block: LyingOutBlock) {
        val mac = device.macAddress
        val ticks = flow {
            while (true) {
                emit(Unit)
                delay(LYING_OUT_CHECK_MS)
            }
        }
        combine(device.state, device.settings, ticks) { state, settings, _ -> state to settings }.collect { (state, settings) ->
            synchronized(releases.lock) {
                if (lyingOutBlocks[mac] !== block) return@synchronized
                val end = block.ends(
                    now = SystemClock.elapsedRealtime(),
                    linked = isLinked(device.bluetoothDevice),
                    advertAt = bleManager.lastSeenAt(mac),
                    buds = state.componentState,
                    earDetection = earDetectionOn(state, settings),
                    disconnectWhenNotWearing = settings.disconnectWhenNotWearing,
                    turnedOn = listOfNotNull(a2dpProxy, headsetProxy).any {
                        runCatching { policyOf(it, device.bluetoothDevice) > 0 }.getOrDefault(false)
                    }
                )
                if (end == BlockEnd.PUT_IN) endBlockAtPutIn(device) else if (end != null) endBlock(device, end.why)
            }
        }
    }

    /**
     * Ends a block, if there is one: the profiles back on without connecting, or left to the caller, which writes
     * them itself, without [restore].
     */
    private fun endBlock(device: AppleDevice, why: String, restore: Boolean = true): Boolean {
        val mac = device.macAddress
        return releases.endBlock(mac) {
            lyingOutBlocks.remove(mac)
            blockJobs.remove(mac)?.cancel()
            Log.i(TAG, "No longer keeping the audio of ${mac.toRedactedString()} off: $why")
            if (restore) restoreAudioProfilePolicies(device.bluetoothDevice, why, quietly = true)
            // One that couldn't be turned on, as with Bluetooth going off, is done when the proxies come back
            if (!restore || isAllowed(device.bluetoothDevice)) saveBlock(mac, false)
        }
    }

    /**
     * Ends a block for a bud going in, and notes it: its watcher and the put-in rules hear of the bud at once, and the
     * rules have to know also when the watcher was first.
     */
    private fun endBlockAtPutIn(device: AppleDevice) = synchronized(releases.lock) {
        if (endBlock(device, BlockEnd.PUT_IN.why)) blocksEndedAtPutIn[device.macAddress] = SystemClock.elapsedRealtime()
    }

    private fun isAllowed(bluetoothDevice: BluetoothDevice): Boolean {
        val proxies = listOf(a2dpProxy ?: return false, headsetProxy ?: return false)
        return proxies.all { runCatching { policyOf(it, bluetoothDevice) > 0 }.getOrDefault(false) }
    }

    /** Whether there is a link to the AirPods, with or without audio or LibrePods' own connection. */
    private fun isLinked(bluetoothDevice: BluetoothDevice) = runCatching {
        BluetoothDevice::class.java.getMethod("isConnected").invoke(bluetoothDevice) as Boolean
    }.getOrDefault(false)

    private fun savedBlocks(): Set<MacAddress> = getSharedPreferences("settings", MODE_PRIVATE)
        .getStringSet(PREF_LYING_OUT_BLOCKS, null).orEmpty().map { MacAddress(it) }.toSet()

    private fun saveBlock(mac: MacAddress, blocked: Boolean) = synchronized(releases.lock) {
        val saved = savedBlocks()
        val next = if (blocked) saved + mac else saved - mac
        if (next != saved) {
            getSharedPreferences("settings", MODE_PRIVATE).edit().apply {
                if (next.isEmpty()) remove(PREF_LYING_OUT_BLOCKS) else putStringSet(PREF_LYING_OUT_BLOCKS, next.map { it.value }.toSet())
                // Written at once, as the handover is
                commit()
            }
        }
    }

    /**
     * A block that a restart of LibrePods or Bluetooth cut short: its profiles go back on without connecting, which
     * takes the proxies that ask for that.
     */
    private fun restoreSavedBlock(bluetoothDevice: BluetoothDevice) {
        val mac = MacAddress(bluetoothDevice.address)
        serviceCoroutineScope.launch {
            withTimeoutOrNull(QUIET_PROXY_TIMEOUT_MS) {
                while (quietA2dpProxy == null || quietHeadsetProxy == null) delay(100)
            }
            synchronized(releases.lock) {
                if (releases.isBlocked(mac) || mac in audioReleasedByLibrePods) return@synchronized
                restoreAudioProfilePolicies(bluetoothDevice, "restarted while it was kept off", quietly = true)
                if (isAllowed(bluetoothDevice)) saveBlock(mac, false)
            }
        }
    }

    /**
     * Sets A2DP and HFP back to ALLOWED if they're FORBIDDEN (what [Device.disableAudio] leaves behind), which makes
     * Android connect them. [quietly]: asks the LibrePods module in the Bluetooth app to leave that connect out.
     */
    private fun restoreAudioProfilePolicies(bluetoothDevice: BluetoothDevice, why: String, quietly: Boolean = false) {
        val proxies = listOfNotNull(
            quietA2dpProxy.takeIf { quietly } ?: a2dpProxy,
            quietHeadsetProxy.takeIf { quietly } ?: headsetProxy
        )
        val restored = proxies.filter { proxy ->
            runCatching {
                if (policyOf(proxy, bluetoothDevice) == 0) {
                    setPolicy(proxy, bluetoothDevice, 100)
                    true
                } else false
            }.getOrDefault(false)
        }
        if (restored.isNotEmpty()) {
            val asked = when {
                !quietly -> ""
                quietA2dpProxy == null || quietHeadsetProxy == null -> ", too early to ask for no connect"
                else -> ", asking not to connect"
            }
            Log.i(TAG, "Turned Media audio / Phone calls back on for ${MacAddress(bluetoothDevice.address).toRedactedString()} ($why$asked)")
        }
    }

    /**
     * The link timed out and both buds still lie outside the case. Connecting now is what restoreAfterRelease avoids;
     * a bud going in, or both going into the case, ends this.
     */
    private fun isLeftLyingOut(device: AppleDevice): Boolean {
        val components = device.state.value.componentState
        val lyingOut = ownSpots[device.macAddress]?.lost == true && components.isNotEmpty() &&
            components.all { it.status == ComponentStatus.OUT_OF_EAR }
        if (lyingOut) Log.i(TAG, "Not connecting ${device.macAddress.toRedactedString()} (nearby): the link timed out with both buds lying out")
        return lyingOut
    }

    private fun isAutoConnectPaused(mac: MacAddress, what: String): Boolean {
        if (mac !in manuallyDisconnected) return false
        Log.i(TAG, "Not auto-connecting ${mac.toRedactedString()} ($what): it was disconnected manually")
        return true
    }

    private fun attemptConnect(trigger: String) {
        val candidates = bleManager.getCandidateDevicesForProxConnect()
        if (candidates.isEmpty()) {
            Log.d(TAG, "No valid BLE candidates found for $trigger takeover")
            return
        }

        for ((device, accessoryState) in candidates) {
            if (isAutoConnectPaused(device.macAddress, "$trigger takeover")) continue
            val settings = device.settings.value

            val shouldConnect = when (trigger) {
                "phone" -> when (accessoryState) {
                    AccessoryState.Disconnected -> settings.connectOnPhoneWhenAccessoryDisconnected
                    AccessoryState.Idle -> settings.connectOnPhoneWhenAccessoryIdle
                    AccessoryState.Music -> settings.connectOnPhoneWhenAccessoryMusic
                    else -> false
                }
                "media" -> when (accessoryState) {
                    AccessoryState.Disconnected -> settings.connectOnMediaWhenAccessoryDisconnected
                    AccessoryState.Idle -> settings.connectOnMediaWhenAccessoryIdle
                    AccessoryState.Music -> settings.connectOnMediaWhenAccessoryMusic
                    else -> false
                } else -> false
            }

            if (shouldConnect) {
                Log.i(
                    TAG,
                    "Connecting to ${device.macAddress.toRedactedString()} (state state: $accessoryState) for $trigger"
                )
                // Set before connecting, so the claim can't miss the first list of other devices. Without it the
                // phone connected for its own music but never claimed, and the stem controls stayed with the Mac.
                if (claimsAfterConnecting(trigger)) claimPendingSince = SystemClock.elapsedRealtime()
                endBlock(device, "connecting for $trigger")
                noteAudioRequest(device.macAddress)
                device.connect()
                break
            }
        }
    }

    /** False until the Bluetooth permission is there. The widget's setup page can bind this service before that. */
    private var hasBegun = false
    private var isListeningForCalls = false

    override fun onCreate() {
        super.onCreate()
        begin()
    }

    private fun begin() {
        if (hasBegun) return
        if (!canUseBluetooth()) {
            Log.i(TAG, "No Bluetooth permission, leaving everything off")
            // Tapping a mode there opens the app from now on
            NoiseControlWidget.updateAll(this)
            return
        }
        hasBegun = true
        alerts = LibrePodsAlerts(
            context = this,
            settings = { AppSettings().withSavedAlerts(alertPrefs) },
            audioHere = ::hasAudio,
            handedOver = { it in audioYieldedToOtherDevice },
            shared = { sharesThem(it.state.value.connectedDevices.map { peer -> peer.macAddress.value }, getLocalBluetoothMac()) },
            putInBringsAudio = ::putInBringsAudio,
            connect = ::userConnects,
            windows = { actions ->
                LibrePodsAlertWindows(this, islandWindow, proximityCardWindow, actions)
            },
        )
        alertPrefs.registerOnSharedPreferenceChangeListener(alertPrefsListener)
        _running.value = this

        ExternalHrm.attach(::getLocalBluetoothMac) { devices.value.values }
        heartRate.start()

        observeAppSettings()
        airPodsPrefs.registerOnSharedPreferenceChangeListener(airPodsPrefsListener)

        registerBluetoothReceivers()
        registerHiResDebugReceiver()
        observeHiResMic()
        watchDisconnectReasons()
        getSystemService(AudioManager::class.java).let {
            it.registerAudioPlaybackCallback(playbackCallback, null)
            it.addOnModeChangedListener(mainExecutor, modeListener)
        }

        registerAudioProfileProxies()

        loadDevices()

        // The speaker routing and the mute outlive LibrePods' process. Undone while another device has the AirPods, a
        // sound moved to them and they paused that device (2027-01-01), so a saved handover is taken up before that.
        takeUpSavedHandover()
        if (audioYieldedToOtherDevice.isEmpty()) clearYieldedAudioStrategies()
        restoreSpeakerVolume()

        observeDynamicShortcuts()

        bleManager.start()
        registerScreenReceiver()

        MediaController.initialize(
            audioManager = getSystemService(AudioManager::class.java),
            sharedPreferences = getSharedPreferences("settings", MODE_PRIVATE),
            localMac = getLocalBluetoothMac(),
            context = this,
            musicPlayed = {
                phoneMediaStartedAt = SystemClock.elapsedRealtime()
                restoreYieldedAudioDevice()
                attemptConnect("media")
            },
            musicStopped = {
                reportAudioCategorySoon()
            }
        )
        MediaController.restoreStoredTalkingVolume()

        listenForCalls()

        startForegroundNotification()
    }

    /** Also called once the phone permission is granted later. */
    fun listenForCalls() {
        if (!hasBegun || isListeningForCalls) return
        if (
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED
        ) return
        getSystemService(TelephonyManager::class.java).registerTelephonyCallback(mainExecutor, telephonyCallback)
        isListeningForCalls = true
        Log.i(TAG, "Listening for calls")
    }

    private fun observeDynamicShortcuts() {
        serviceCoroutineScope.launch {
            devices.collectLatest { devicesMap ->
                val list = devicesMap.values.toList()
                AppShortcutsManager.update(this@LibrePodsService, list)

                val appleDevices = list.filterIsInstance<AppleDevice>()
                if (appleDevices.isEmpty()) return@collectLatest

                val flows = appleDevices.map { dev ->
                    combine(dev.connectionState, dev.metadata, dev.state) { conn, meta, st ->
                        Triple(
                            conn,
                            meta,
                            st.controlStates[ControlCommandIdentifier.ALLOW_OFF_OPTION]?.getOrNull(0)?.toInt() == 1
                        )
                    }
                }
                combine(flows) { it }.collectLatest {
                    AppShortcutsManager.update(this@LibrePodsService, list)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        begin()
        if (!hasBegun) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent != null) {
            when (intent.action) {
                LibrePodsIntents.ACTION_CONNECT -> {
                    val macAddress = intent.getStringExtra(LibrePodsIntents.Extras.MAC_ADDRESS)?.let { MacAddress(it) }
                    (devices.value[macAddress] as? AppleDevice)?.let { userConnects(it) }
                }
                LibrePodsIntents.ACTION_SET_ANC_MODE -> {
                    val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                    val macAddress = intent.getStringExtra(LibrePodsIntents.Extras.MAC_ADDRESS)?.let { MacAddress(it) }

                    val ancMode = intent.getIntExtra(LibrePodsIntents.Extras.ANC_MODE, -1)
                    val device =
                        widgetConfigRepository.widgetConfigs.value.find { it.appWidgetId == appWidgetId }
                            ?.let { config ->
                                devices.value[config.macAddress]
                            } ?: devices.value[macAddress]
                        ?: devices.value.values.firstOrNull { it.connectionState.value == ConnectionState.CONNECTED }

                    if (device != null && ancMode != -1) {
                        Log.i(
                            TAG,
                            "Setting ANC mode to $ancMode for device ${device.macAddress.toRedactedString()}"
                        )
                        when (device) {
                            is AppleDevice -> device.setControlCommand(
                                ControlCommandIdentifier.LISTENING_MODE,
                                ancMode
                            )
                        }
                    } else {
                        Log.w(TAG, "No connected Apple device found or invalid ANC mode: $ancMode")
                    }
                }
            }
        }

        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        if (!hasBegun) {
            super.onDestroy()
            return
        }
        stopping = true
        heartRate.stop()
        ExternalHrm.detach()
        _running.compareAndSet(this, null)
        if (isListeningForCalls) {
            getSystemService(TelephonyManager::class.java).unregisterTelephonyCallback(telephonyCallback)
        }
        airPodsPrefs.unregisterOnSharedPreferenceChangeListener(airPodsPrefsListener)
        runCatching { unregisterReceiver(hiResDebugReceiver) }
        stopWatchingDisconnects?.run()
        getSystemService(AudioManager::class.java).let {
            it.unregisterAudioPlaybackCallback(playbackCallback)
            it.removeOnModeChangedListener(modeListener)
        }
        hiResMic.release()
        pendingAudioReleaseChecks.values.forEach { it.cancel() }
        pendingAudioReleaseChecks.clear()
        pendingA2dpReceivers.keys.toList().forEach { cancelPendingA2dpReceiver(it) }
        audioDisconnectingDevices.clear()
        audioYieldedToOtherDevice.clear()
        airPodsExpectedUntil = 0L
        unclaimedSoundJob?.cancel()
        clearYieldedAudioStrategies()
        restoreSpeakerVolume()
        MediaController.endSpeaking(null, "LibrePods stops")
        runCatching { unregisterBluetoothReceivers() }
        runCatching { unregisterReceiver(screenReceiver) }
        bleLowPowerJob?.cancel()
        runCatching {
            heldAtCaseOpen.toList().forEach { mac ->
                (devices.value[mac] as? AppleDevice)?.let { endHold(it, "LibrePods stopped", quietly = true) }
            }
        }.onFailure { Log.w(TAG, "Couldn't turn held audio back on", it) }
        runCatching {
            devices.value.values.filterIsInstance<AppleDevice>().forEach { endBlock(it, "LibrePods stopped") }
        }.onFailure { Log.w(TAG, "Couldn't turn the audio of AirPods lying out back on", it) }
        closeAudioProfileProxies()
        bleManager.stop()
        devices.value.values.filterIsInstance<AppleDevice>().forEach { it.closeAacp() }
        alertPrefs.unregisterOnSharedPreferenceChangeListener(alertPrefsListener)
        alerts?.clear()
        alerts = null
        serviceCoroutineScope.cancel("Service stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private fun onDeviceConnected(bluetoothDevice: BluetoothDevice) {
        if (devices.value[MacAddress(bluetoothDevice.address)]?.connectionState?.value == ConnectionState.CONNECTED) {
            Log.d(TAG, "Device already connected: ${bluetoothDevice.address}")
            return
        }

        val device = devices.value[MacAddress(bluetoothDevice.address)] ?: createDevice(bluetoothDevice)

        if (device == null) {
            Log.d(TAG, "Unsupported device connected: ${bluetoothDevice.address}")
            return
        }

        // A link can come up without this phone having the audio: an SDP query,
        // a brief page from the AirPods, or Android's own reconnect attempt.
        // Attaching AACP then holds the link open and the AirPods move their
        // audio here, taking it from whichever device was using them. Attach
        // once A2DP or HFP is connected instead (see onAudioProfileStateChanged).
        if (isAudioConnected(bluetoothDevice) != true) {
            Log.i(
                TAG,
                "Not attaching to ${device.macAddress.toRedactedString()}: its audio isn't connected to this phone"
            )
            _devices.update { it + (device.macAddress to device) }
            return
        }

        noteSpotAudio(bluetoothDevice)

        when (device) {
            is AppleDevice -> CoroutineScope(Dispatchers.IO).launch {
                Log.i(TAG, "Loading device ${device.macAddress.toRedactedString()} from db")

                appleRepository.load(device.macAddress)?.let { entity ->
                    val cache = entity.cache
                    Log.i(
                        TAG,
                        "Loaded cached state for device ${device.macAddress.toRedactedString()}: $cache"
                    )
                    val settings = entity.settings
                    Log.i(
                        TAG,
                        "Loaded settings for device ${device.macAddress.toRedactedString()}: $settings"
                    )
                    val metadata = entity.metadata
                    Log.i(
                        TAG,
                        "Loaded metadata for device ${device.macAddress.toRedactedString()}: $metadata"
                    )

                    val currentState = device.state.value
                    device.loadInitialState(
                        state = currentState.copy(
                            capabilities = cache.capabilities,
                            magicKeys = cache.magicKeys,
                            controlStates = cache.controlStates,
                        ),
                        settings = settings,
                        metadata = metadata
                    )

                }
            }
        }

        device.connect()

        Log.i(
            TAG,
            "Device connected: ${device.macAddress.toRedactedString()} (${device.javaClass.simpleName})"
        )

        _devices.update { it + (device.macAddress to device) }
    }

    private fun getLocalBluetoothMac(): String? = try {
        getSystemService(BluetoothManager::class.java)?.adapter?.address
            ?.takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" }
    } catch (e: Exception) {
        Log.w(TAG, "couldn't read local Bluetooth MAC", e)
        null
    }

    private fun hasActiveA2dpDevice(): Boolean {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter != null) {
            try {
                val method = adapter.javaClass.getMethod("getActiveDevices", Int::class.javaPrimitiveType)
                @Suppress("UNCHECKED_CAST")
                val active = method.invoke(adapter, BluetoothProfile.A2DP) as? List<BluetoothDevice?>
                if (active != null) return active.any { it != null }
            } catch (_: Exception) {
            }
        }
        val proxy = a2dpProxy ?: return false
        return try {
            val method = proxy.javaClass.getMethod("getActiveDevice")
            method.invoke(proxy) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun isMediaRoutedToSpeaker(): Boolean {
        val audioManager = getSystemService(AudioManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val devices = audioManager.getAudioDevicesForAttributes(attrs)
                devices.isNotEmpty() && devices.all { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            } catch (e: Exception) {
                Log.w(TAG, "getAudioDevicesForAttributes failed", e)
                false
            }
        }
        return !hasActiveA2dpDevice()
    }

    private fun hasModifyAudioRoutingPermission(): Boolean =
        checkSelfPermission("android.permission.MODIFY_AUDIO_ROUTING") == PackageManager.PERMISSION_GRANTED

    private fun getYieldAudioProductStrategies(): List<Any> {
        return try {
            val strategyClass = Class.forName("android.media.audiopolicy.AudioProductStrategy")
            val getAll = AudioManager::class.java.getMethod("getAudioProductStrategies")
            val getName = strategyClass.getMethod("getName")
            val getId = strategyClass.getMethod("getId")
            val targetNames = setOf(
                "STRATEGY_MEDIA",
                "STRATEGY_SONIFICATION",
                "STRATEGY_SONIFICATION_RESPECTFUL",
                "STRATEGY_DTMF",
                "STRATEGY_ACCESSIBILITY",
                "STRATEGY_ASSISTANT"
            )
            val targetIds = setOf(0, 2, 3, 4, 7, 11)
            @Suppress("UNCHECKED_CAST")
            val all = getAll.invoke(null) as? List<Any> ?: return emptyList()
            all.filter { strategy ->
                val name = runCatching { getName.invoke(strategy) as? String }.getOrNull()
                val id = runCatching { getId.invoke(strategy) as? Int }.getOrNull()
                (name != null && name in targetNames) || (id != null && id in targetIds)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query AudioProductStrategies", e)
            emptyList()
        }
    }

    /**
     * Routes media/notification strategies to TYPE_BUILTIN_SPEAKER while keeping
     * A2DP attached and open in AudioPolicyManager. Avoids the ~450 ms teardown
     * and re-open overhead of BluetoothAdapter.removeActiveDevice() / setActiveDevice().
     */
    private fun yieldStrategiesToSpeaker(): Boolean {
        if (!hasModifyAudioRoutingPermission()) return false
        val audioManager = getSystemService(AudioManager::class.java) ?: return false
        val strategies = getYieldAudioProductStrategies()
        if (strategies.isEmpty()) return false
        return try {
            val strategyClass = Class.forName("android.media.audiopolicy.AudioProductStrategy")
            val attrClass = Class.forName("android.media.AudioDeviceAttributes")
            val roleOutput = attrClass.getField("ROLE_OUTPUT").getInt(null)
            val speakerAttr = attrClass.getConstructor(
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            ).newInstance(roleOutput, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "")
            val setPreferred = audioManager.javaClass.getMethod(
                "setPreferredDeviceForStrategy",
                strategyClass,
                attrClass
            )
            var setCount = 0
            for (strategy in strategies) {
                val ok = setPreferred.invoke(audioManager, strategy, speakerAttr) as? Boolean ?: false
                if (ok) setCount++
            }
            Log.i(TAG, "Smart Routing: setPreferredDeviceForStrategy(SPEAKER) applied to $setCount/${strategies.size} strategies")
            setCount > 0
        } catch (e: Exception) {
            Log.w(TAG, "setPreferredDeviceForStrategy(SPEAKER) failed; falling back to removeActiveDevice", e)
            false
        }
    }

    private fun clearYieldedAudioStrategies() {
        if (!hasModifyAudioRoutingPermission()) return
        val audioManager = getSystemService(AudioManager::class.java) ?: return
        val strategies = getYieldAudioProductStrategies()
        if (strategies.isEmpty()) return
        try {
            val strategyClass = Class.forName("android.media.audiopolicy.AudioProductStrategy")
            val removePreferred = audioManager.javaClass.getMethod(
                "removePreferredDeviceForStrategy",
                strategyClass
            )
            var cleared = 0
            for (strategy in strategies) {
                val ok = removePreferred.invoke(audioManager, strategy) as? Boolean ?: false
                if (ok) cleared++
            }
            if (cleared > 0) {
                Log.i(TAG, "Smart Routing: removePreferredDeviceForStrategy cleared $cleared/${strategies.size} strategies")
            }
        } catch (e: Exception) {
            Log.w(TAG, "removePreferredDeviceForStrategy failed", e)
        }
    }

    private fun bootCount(): Int = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)

    private fun saveHandover(pairs: Set<MacAddress>) {
        getSharedPreferences("settings", MODE_PRIVATE).edit().apply {
            if (pairs.isEmpty()) remove(PREF_HANDOVER) else putStringSet(PREF_HANDOVER, pairs.map { it.value }.toSet())
            putInt(PREF_HANDOVER_BOOT, bootCount())
            // Written at once: a killed process would lose a delayed write
            commit()
        }
    }

    private fun takeUpSavedHandover() {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val saved = prefs.getStringSet(PREF_HANDOVER, null).orEmpty().map { MacAddress(it) }.toSet()
        if (saved.isEmpty()) return
        val sameBoot = prefs.getInt(PREF_HANDOVER_BOOT, -1) == bootCount()
        val bluetoothOn = getSystemService(BluetoothManager::class.java).adapter?.isEnabled == true
        val taken = handoversToTakeUp(saved, sameBoot, bluetoothOn, devices.value.keys)
        audioYieldedToOtherDevice.takeUp(taken)
        (saved - taken).forEach {
            Log.i(TAG, "Smart Routing: not taking up the saved handover of ${it.toRedactedString()} (same boot: $sameBoot, Bluetooth on: $bluetoothOn, paired: ${it in devices.value})")
        }
        taken.forEach {
            Log.i(TAG, "Smart Routing: taking up the handover of ${it.toRedactedString()} from before the restart")
            handoversAwaitingProxies.add(it)
            confirmRestoredHandover(it)
        }
    }

    /** Lets the AirPods' reports decide whether a handover taken up after a restart still holds. */
    private fun confirmRestoredHandover(mac: MacAddress) {
        val startedAt = SystemClock.elapsedRealtime()
        serviceCoroutineScope.launch {
            val device = devices.value[mac] as? AppleDevice ?: return@launch
            fun decide(state: AppleState, sinceStartMs: Long): RestoredHandover {
                val localMac = getLocalBluetoothMac()
                return restoredHandover(
                    audioConnected = isAudioConnected(device.bluetoothDevice),
                    reportedOwner = state.reportedOwner,
                    sourceHere = state.audioSource.let {
                        it.type != me.kavishdevar.librepods.core.bluetooth.aacp.types.AudioSourceType.NONE &&
                            it.mac.value.equals(localMac, ignoreCase = true)
                    },
                    peers = state.connectedDevices.map { it.macAddress.value },
                    localMac = localMac,
                    sinceStartMs = sinceStartMs,
                )
            }
            var listed = false
            // Also after another device is listed: the AirPods can name this phone as their owner after the list
            val ended = withTimeoutOrNull(HANDOVER_CONFIRM_MS) {
                device.state.map { decide(it, SystemClock.elapsedRealtime() - startedAt) }.first {
                    if (it == RestoredHandover.KEEP && !listed && mac in audioYieldedToOtherDevice) {
                        listed = true
                        Log.i(TAG, "Smart Routing: ${mac.toRedactedString()} lists another device; keeping the handover")
                    }
                    it.ends != null || mac !in audioYieldedToOtherDevice
                }
            }
            // Ended some other way meanwhile, which logged it
            if (mac !in audioYieldedToOtherDevice) return@launch
            val why = (ended ?: decide(device.state.value, HANDOVER_CONFIRM_MS)).ends ?: return@launch
            endHandover(device, why)
        }
    }

    /** Ends the handovers taken up at the start whose AirPods turn out not to be connected to this phone. */
    private fun endGoneHandovers() {
        val waiting = synchronized(handoversAwaitingProxies) {
            handoversAwaitingProxies.toList().also { handoversAwaitingProxies.clear() }
        }
        waiting.forEach { mac ->
            val device = devices.value[mac] ?: return@forEach
            if (mac in audioYieldedToOtherDevice && isAudioConnected(device.bluetoothDevice) == false) {
                endHandover(device, RestoredHandover.GONE.ends!!)
            }
        }
    }

    private fun getSavedSpeakerVolume(): Int =
        getSharedPreferences("settings", MODE_PRIVATE).getInt(PREF_SAVED_SPEAKER_VOLUME, -1)

    private fun setSavedSpeakerVolume(volume: Int) {
        getSharedPreferences("settings", MODE_PRIVATE).edit().apply {
            if (volume < 0) remove(PREF_SAVED_SPEAKER_VOLUME) else putInt(PREF_SAVED_SPEAKER_VOLUME, volume)
            // Written at once: the mute follows, and a killed process would lose a delayed write
            commit()
        }
    }

    /**
     * While AirPods are yielded to another host, Android routes STREAM_MUSIC to
     * the phone speaker. Silently zeroing speaker volume prevents the brief
     * speaker bleed when media starts before A2DP finishes switching.
     * Android tracks A2DP volume separately, so AirPods play at their own level.
     *
     * Only the speaker's volume is written, and only once the media is on it. False if it isn't muted.
     */
    @Synchronized
    private fun muteSpeakerWhileYielded(): Boolean {
        if (audioYieldedToOtherDevice.isEmpty()) return false
        if (speakerOpenForSound) return true
        if (!isMediaRoutedToSpeaker()) return false
        val current = mediaVolume.get(MediaOutput.Speaker) ?: return false
        if (current > 0) {
            // Stored before the mute, so a restart in between can't leave the speaker at 0 for good
            setSavedSpeakerVolume(current)
            val now = mediaVolume.set(MediaOutput.Speaker, 0)
            if (now != 0) {
                setSavedSpeakerVolume(-1)
                Log.w(TAG, "Smart Routing: couldn't mute the phone speaker, its volume is $now")
                return false
            }
            speakerMutedAt = SystemClock.elapsedRealtime()
            Log.i(TAG, "Smart Routing: muted phone speaker while yielded (saved volume=$current, now $now)")
            openSpeakerForUnclaimedSound()
        }
        return true
    }

    private fun scheduleMuteSpeakerWhileYielded() {
        speakerVolumeJob?.cancel()
        speakerVolumeJob = serviceCoroutineScope.launch {
            repeat(15) {
                if (audioYieldedToOtherDevice.isEmpty()) return@launch
                if (muteSpeakerWhileYielded()) return@launch
                delay(100L)
            }
        }
    }

    /**
     * Gives the speaker its volume back where that's due. False while it has to wait, or if it didn't work; the
     * volume then stays stored. [forSound]: for sound on the speaker while the handover stays.
     */
    @Synchronized
    private fun restoreSpeakerVolume(forSound: Boolean = false): Boolean {
        val saved = getSavedSpeakerVolume()
        val current = if (saved < 0) null else mediaVolume.get(MediaOutput.Speaker)
        val decision = speakerRestore(
            saved = saved,
            current = current,
            handedOver = !forSound && audioYieldedToOtherDevice.isNotEmpty(),
            onSpeaker = isMediaRoutedToSpeaker(),
            airPodsComing = !forSound && SystemClock.elapsedRealtime() < airPodsExpectedUntil
        )
        return when (decision) {
            SpeakerRestore.NOTHING_SAVED -> true
            SpeakerRestore.LATER -> false
            SpeakerRestore.FORGET -> {
                setSavedSpeakerVolume(-1)
                Log.d(TAG, "Smart Routing: speaker volume already changed by user ($current); not overwriting with $saved")
                true
            }
            SpeakerRestore.NOW -> {
                val now = mediaVolume.set(MediaOutput.Speaker, saved.coerceAtMost(mediaVolume.max(MediaOutput.Speaker)))
                if (now != null && now > 0) {
                    setSavedSpeakerVolume(-1)
                    Log.i(TAG, "Smart Routing: restored phone speaker volume to $now (saved $saved)")
                    true
                } else {
                    Log.w(TAG, "Smart Routing: couldn't restore the phone speaker volume $saved, it is $now")
                    false
                }
            }
        }
    }

    private fun scheduleRestoreSpeakerVolume() {
        if (getSavedSpeakerVolume() < 0 || audioYieldedToOtherDevice.isNotEmpty()) return
        speakerVolumeJob?.cancel()
        speakerVolumeJob = serviceCoroutineScope.launch {
            repeat(SPEAKER_RESTORE_TRIES) {
                if (audioYieldedToOtherDevice.isNotEmpty()) return@launch
                if (restoreSpeakerVolume()) return@launch
                delay(100L)
            }
        }
    }

    /**
     * After a handover ended on this phone. While the AirPods are [airPodsComing], the speaker stays muted until the
     * media has left it, so nothing comes out of it.
     */
    private fun restoreSpeakerAfterTakeover(airPodsComing: Boolean) {
        airPodsExpectedUntil =
            if (airPodsComing) SystemClock.elapsedRealtime() + AIRPODS_ROUTE_TIMEOUT_MS else 0L
        scheduleRestoreSpeakerVolume()
    }

    /** A takeover that has yet to happen: the AirPods' control link or audio is still coming up. */
    private fun isTakeoverPending(): Boolean {
        val since = claimPendingSince
        return pendingA2dpReceivers.isNotEmpty() ||
            since != 0L && SystemClock.elapsedRealtime() - since < PENDING_CLAIM_MAX_AGE_MS
    }

    /** Waits until the takeover rule had its time with what plays: see [speakerDecisionAt]. */
    private suspend fun awaitTakeoverRule(audioManager: AudioManager) {
        val since = SystemClock.elapsedRealtime()
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        while (true) {
            val due = speakerDecisionAt(
                firstChangeAt = since,
                lastChangeAt = maxOf(since, lastPlaybackChangeAt),
                mutedAt = speakerMutedAt,
                startedUsages = startedPlayerUsages(audioManager),
                gamesTakeOver = prefs.getBoolean(MediaController.PREF_TAKEOVER_NON_MEDIA_SESSION_AUDIO, false)
            )
            if (SystemClock.elapsedRealtime() >= due && !MediaController.mayStillTakeOver()) return
            delay(100L)
        }
    }

    /**
     * Sound LibrePods doesn't take the AirPods over for (spoken directions, a game) has to be heard, also on the
     * muted speaker. The takeover rule decides which that is: it gets its time, and if the handover still holds then,
     * the speaker opens until the sound stops.
     */
    @Synchronized
    private fun openSpeakerForUnclaimedSound() {
        if (audioYieldedToOtherDevice.isEmpty() || getSavedSpeakerVolume() < 0) return
        if (unclaimedSoundJob?.isActive == true) return
        unclaimedSoundJob = serviceCoroutineScope.launch {
            val audioManager = getSystemService(AudioManager::class.java) ?: return@launch
            try {
                while (true) {
                    awaitTakeoverRule(audioManager)
                    val handedOver = audioYieldedToOtherDevice.isNotEmpty()
                    val pending = isTakeoverPending()
                    val playing = audioManager.isMusicActive
                    // Looked at again, or a takeover that then fails would leave this sound muted
                    if (handedOver && pending && playing) continue
                    val opens = opensSpeakerForSound(handedOver, pending, playing)
                    // Above 0, the owner turned it up: theirs to keep
                    if (!opens || mediaVolume.get(MediaOutput.Speaker) != 0) return@launch
                    speakerOpenForSound = true
                    if (!restoreSpeakerVolume(forSound = true)) return@launch
                    Log.i(TAG, "Smart Routing: phone speaker open for sound that doesn't take the AirPods over")
                    var quietSince = 0L
                    while (audioYieldedToOtherDevice.isNotEmpty()) {
                        val now = SystemClock.elapsedRealtime()
                        if (audioManager.isMusicActive) quietSince = 0L
                        else if (quietSince == 0L) quietSince = now
                        else if (now - quietSince >= SOUND_OVER_MS) break
                        delay(100L)
                    }
                    speakerOpenForSound = false
                    if (!muteSpeakerWhileYielded()) return@launch
                }
            } finally {
                speakerOpenForSound = false
            }
        }
    }

    private fun removeActiveAudioDevice() {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return
        try {
            // BluetoothAdapter.ACTIVE_DEVICE_AUDIO = 0
            val method = adapter.javaClass.getMethod("removeActiveDevice", Int::class.javaPrimitiveType)
            val ok = method.invoke(adapter, 0) as? Boolean
            Log.i(TAG, "removeActiveDevice(ACTIVE_DEVICE_AUDIO) -> $ok")
        } catch (e: Exception) {
            Log.w(TAG, "removeActiveDevice(ACTIVE_DEVICE_AUDIO) failed", e)
        }
    }

    private fun setActiveAudioDevice(bluetoothDevice: BluetoothDevice) {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return
        try {
            // BluetoothAdapter.ACTIVE_DEVICE_AUDIO = 0
            val method = adapter.javaClass.getMethod(
                "setActiveDevice",
                BluetoothDevice::class.java,
                Int::class.javaPrimitiveType
            )
            val ok = method.invoke(adapter, bluetoothDevice, 0) as? Boolean
            Log.i(TAG, "setActiveDevice(${MacAddress(bluetoothDevice.address).toRedactedString()}, ACTIVE_DEVICE_AUDIO) -> $ok")
        } catch (e: Exception) {
            Log.w(TAG, "setActiveDevice(ACTIVE_DEVICE_AUDIO) failed", e)
        }
    }

    // --- Hi-res mic (AACP 0x58) -------------------------------------------------------
    private val hiResMic by lazy {
        HiResMicManager(this).also {
            it.onStreamStarting = { serviceCoroutineScope.launch(Dispatchers.Main) { claimForHiResMic() } }
        }
    }

    /**
     * The AirPods make this phone their audio source as soon as the mic stream starts, and the Mac pauses
     * (2026-12-14). Staying yielded then left the phone's sound (an assistant's spoken reply) on the muted speaker,
     * so take the AirPods over the same way starting playback does.
     */
    private fun claimForHiResMic() {
        val d = devices.value.values.filterIsInstance<AppleDevice>()
            .firstOrNull { it.connectionState.value == ConnectionState.CONNECTED } ?: return
        if (!audioYieldedToOtherDevice.contains(d.macAddress) && d.state.value.owns) return
        Log.i(TAG, "Hi-res mic starting while another device has ${d.macAddress.toRedactedString()}; taking the AirPods over")
        restoreYieldedAudioDevice(forceHijack = true)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeHiResMic() {
        serviceCoroutineScope.launch {
            devices.flatMapLatest { map ->
                val apples = map.values.filterIsInstance<AppleDevice>()
                if (apples.isEmpty()) {
                    flowOf<Pair<AppleDevice?, Boolean>>(null to false)
                } else {
                    combine(apples.map { d ->
                        combine(d.connectionState, d.state) { cs, st ->
                            Triple(d, cs == ConnectionState.CONNECTED,
                                st.componentState.any { it.status == me.kavishdevar.librepods.core.devices.ComponentStatus.IN_EAR })
                        }
                    }) { arr ->
                        val c = arr.firstOrNull { it.second }
                        (c?.first) to (c?.third == true)
                    }
                }
            }.distinctUntilChanged().collect { (d, worn) -> hiResMic.update(d, worn) }
        }
    }

    private val hiResDebugReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                "me.kavishdevar.librepods.debug.HIRES_ENABLE" ->
                    getSharedPreferences(HiResMicManager.PREFS, MODE_PRIVATE).edit()
                        .putBoolean(HiResMicManager.KEY_ENABLED, intent.getBooleanExtra("enabled", false)).apply()
                "me.kavishdevar.librepods.debug.HIRES_VOIP" ->
                    getSharedPreferences(HiResMicManager.PREFS, MODE_PRIVATE).edit()
                        .putBoolean(HiResMicManager.KEY_VOIP, intent.getBooleanExtra("enabled", false)).apply()
                "me.kavishdevar.librepods.debug.AACP_CONTROL",
                "me.kavishdevar.librepods.debug.DUMP_STATE" -> {
                    val device = devices.value.values.filterIsInstance<AppleDevice>()
                        .firstOrNull { it.connectionState.value == ConnectionState.CONNECTED }
                    if (device == null) {
                        Log.w("LibrePodsDebug", "no connected AirPods")
                        return
                    }
                    if (intent.action!!.endsWith("AACP_CONTROL")) {
                        val id = intent.getIntExtra("id", -1)
                        val value = intent.getIntExtra("value", -1)
                        if (id < 0 || value < 0) return
                        val sent = device.aacp.sendControlCommand(id.toByte(), value)
                        Log.i("LibrePodsDebug", "control 0x${"%02X".format(id)} = $value sent=$sent")
                    } else {
                        val st = device.state.value
                        val wanted = listOf(0x01, 0x0D, 0x28)
                        st.controlStates.forEach { (k, v) ->
                            if (k.value.toInt() in wanted) {
                                Log.i("LibrePodsDebug", "state ${k.name} (0x${"%02X".format(k.value)}) = ${v.joinToString(" ") { "%02X".format(it) }}")
                            }
                        }
                        Log.i("LibrePodsDebug", "state components = ${st.componentState}")
                    }
                }
                "me.kavishdevar.librepods.debug.A2DP_SUSPEND_CYCLE" -> {
                    // Research: AVDTP suspend/start without disconnecting (librepods PR #888, wpods).
                    val gapMs = intent.getIntExtra("gapMs", 400).toLong()
                    val am = getSystemService(AUDIO_SERVICE) as AudioManager
                    CoroutineScope(Dispatchers.Main).launch {
                        am.setParameters("A2dpSuspended=true")
                        Log.i("LibrePodsDebug", "A2dpSuspended=true")
                        delay(gapMs)
                        am.setParameters("A2dpSuspended=false")
                        Log.i("LibrePodsDebug", "A2dpSuspended=false after ${gapMs} ms")
                    }
                }
            }
        }
    }

    private fun registerHiResDebugReceiver() {
        val filter = IntentFilter().apply {
            addAction("me.kavishdevar.librepods.debug.AACP_CONTROL")
            addAction("me.kavishdevar.librepods.debug.DUMP_STATE")
            addAction("me.kavishdevar.librepods.debug.HIRES_ENABLE")
            addAction("me.kavishdevar.librepods.debug.HIRES_VOIP")
            addAction("me.kavishdevar.librepods.debug.A2DP_SUSPEND_CYCLE")
        }
        // Only senders holding DUMP (adb shell / root) can trigger these.
        registerReceiver(hiResDebugReceiver, filter, "android.permission.DUMP", null, RECEIVER_EXPORTED)
    }

    private fun shouldClaimInsteadOfYield(): Boolean {
        if (!MediaController.isPhoneMediaPlaying()) return false
        val now = SystemClock.elapsedRealtime()
        return now - phoneMediaStartedAt < CLAIM_AFTER_MEDIA_START_MS ||
            now - phoneA2dpConnectedAt < CLAIM_AFTER_A2DP_CONNECT_MS
    }

    /** [forceHijack]: send the hijack request even when the AirPods' state already says this phone owns them. */
    private fun restoreYieldedAudioDevice(forceHijack: Boolean = false) {
        val localMac = getLocalBluetoothMac()
        val connectedApple = devices.value.values
            .filterIsInstance<AppleDevice>()
            .firstOrNull {
                it.connectionState.value == ConnectionState.CONNECTED &&
                    mayClaimFor(isHeld(it.macAddress), it.state.value.componentState)
            } ?: return

        val wasYielded = audioYieldedToOtherDevice.remove(connectedApple.macAddress)
        if (wasYielded) {
            speakerVolumeJob?.cancel()
        }
        val hasOtherPeer = localMac != null &&
            connectedApple.state.value.connectedDevices.any { !it.macAddress.value.equals(localMac, ignoreCase = true) }

        // Read now: the audio may be released and re-enabled below while the claim is sent
        val category = currentAudioCategory(connectedApple)

        // Claim ownership & send hijack BEFORE clearing preferred strategies:
        // removePreferredDeviceForStrategy() blocks on AudioFlinger's A2DP start
        // handshake, so sending AACP ownership first lets the AirPods begin
        // tearing down the Mac stream in parallel with Android's PAL route switch.
        if (localMac != null && hasOtherPeer) {
            claimPendingSince = 0L
            Log.i(TAG, "Smart Routing: claiming ownership & sending hijack request for ${connectedApple.macAddress.toRedactedString()}")
            serviceCoroutineScope.launch {
                connectedApple.aacp.sendControlCommand(ControlCommandIdentifier.OWNS_CONNECTION.value, 1)
                reportAudioCategory(connectedApple, category, evenIfSame = true)
                if (forceHijack || wasYielded || !connectedApple.state.value.owns) {
                    connectedApple.aacp.sendSmartRoutingShowUI(localMac)
                    connectedApple.aacp.sendHijackRequest(localMac)
                }
            }
        } else if (localMac != null && connectedApple.state.value.connectedDevices.isEmpty()) {
            Log.i(TAG, "Smart Routing: ${connectedApple.macAddress.toRedactedString()} hasn't listed its other devices yet; claiming once it does")
            claimPendingSince = SystemClock.elapsedRealtime()
        }

        if (wasYielded) {
            serviceCoroutineScope.launch {
                clearYieldedAudioStrategies()
            }
        }

        // Always ensure the AirPods are active A2DP when intentional media starts
        // on this phone (prevents getting stuck on speaker if state ever desyncs).
        val audioConnected = isAudioConnected(connectedApple.bluetoothDevice)
        var airPodsComing = false
        if (audioConnected == false &&
            earPresenceOf(connectedApple.state.value.componentState) != EarPresence.NONE &&
            !isAutoConnectPaused(connectedApple.macAddress, "media start")
        ) {
            airPodsComing = true
            Log.i(TAG, "Phone started media playback while wearing ${connectedApple.macAddress.toRedactedString()} but A2DP is disconnected; re-enabling audio")
            endHold(connectedApple, "this phone plays media")
            noteAudioRequest(connectedApple.macAddress)
            allowAudio(connectedApple)
            connectedApple.connectA2dp()
            setActiveAudioDevice(connectedApple.bluetoothDevice)
        } else if (wasYielded || audioConnected == true) {
            airPodsComing = audioConnected != false
            if (!hasActiveA2dpDevice()) {
                Log.i(TAG, "Phone started media playback; ensuring ${connectedApple.macAddress.toRedactedString()} is active A2DP device (wasYielded=$wasYielded)")
                setActiveAudioDevice(connectedApple.bluetoothDevice)
            } else {
                Log.i(TAG, "Phone started media playback; A2DP already active for ${connectedApple.macAddress.toRedactedString()} (fast strategy resume, wasYielded=$wasYielded)")
            }
        }

        restoreSpeakerAfterTakeover(airPodsComing)

        if (wasYielded) {
            showIsland(
                device = connectedApple,
                type = IslandType.TAKING_OVER
            )
        }
    }

    private fun resolvePeerDeviceName(device: AppleDevice, peerMac: String? = null): String {
        val localMac = getLocalBluetoothMac()
        val connectedDevices = device.state.value.connectedDevices
        val targetMac = peerMac
            ?: device.state.value.audioSource.mac.value.takeIf {
                it != "00:00:00:00:00:00" && (localMac == null || !it.equals(localMac, ignoreCase = true))
            }
        val matched = targetMac?.let { mac ->
            connectedDevices.find { it.macAddress.value.equals(mac, ignoreCase = true) }
        } ?: connectedDevices.firstOrNull { peer ->
            localMac == null || !peer.macAddress.value.equals(localMac, ignoreCase = true)
        }
        return matched?.type?.takeIf { it.isNotBlank() } ?: "another device"
    }

    /**
     * Takes the AirPods back from the device they were handed to. [tappedUndo]: by Undo on the "Moved" alert, which that
     * device is told, and it then doesn't take them again for 90 s. Otherwise it's asked the normal way.
     */
    private fun reverseHandoff(device: AppleDevice, tappedUndo: Boolean = true) {
        val localMac = getLocalBluetoothMac()
        audioYieldedToOtherDevice.remove(device.macAddress)
        speakerVolumeJob?.cancel()
        clearYieldedAudioStrategies()
        Log.i(TAG, "Smart Routing: ${if (tappedUndo) "user tapped reverse banner; " else ""}reclaiming ${device.macAddress.toRedactedString()}")
        if (!hasActiveA2dpDevice()) {
            setActiveAudioDevice(device.bluetoothDevice)
        }
        restoreSpeakerAfterTakeover(airPodsComing = true)
        if (localMac != null) {
            serviceCoroutineScope.launch {
                device.aacp.sendControlCommand(ControlCommandIdentifier.OWNS_CONNECTION.value, 1)
                reportAudioCategory(device, evenIfSame = true)
                device.aacp.sendSmartRoutingShowUI(localMac)
                if (tappedUndo) device.aacp.sendHijackReversed(localMac) else device.aacp.sendHijackRequest(localMac)
            }
        }
    }

    private fun yieldOwnershipToOtherDevice(
        device: AppleDevice,
        reason: String,
        peerMac: String? = null,
        reversed: Boolean = false
    ) {
        if (!audioYieldedToOtherDevice.add(device.macAddress)) {
            Log.d(TAG, "Smart Routing: already yielded ${device.macAddress.toRedactedString()} ($reason)")
            return
        }
        Log.i(TAG, "Smart Routing: yielding ${device.macAddress.toRedactedString()} ($reason)")
        updateSpot(device.macAddress) { it.usedByAnother() }
        device.aacp.sendControlCommand(ControlCommandIdentifier.OWNS_CONNECTION.value, byteArrayOf(0x00))
        MediaController.endSpeaking(device.macAddress.value, "another device has them")
        MediaController.onOwnershipLost()
        if (!yieldStrategiesToSpeaker()) {
            removeActiveAudioDevice()
        }
        scheduleMuteSpeakerWhileYielded()
        reportAudioCategory(device)
        showIsland(
            device = device,
            type = IslandType.MOVED_TO_OTHER_DEVICE,
            reversed = reversed,
            otherDeviceName = resolvePeerDeviceName(device, peerMac),
            onReverseAction = { reverseHandoff(device) }
        )
    }

    private fun observeAppleEvents(device: AppleDevice) {
        serviceCoroutineScope.launch {
            device.events.collect { event ->
                when (event) {
                    is me.kavishdevar.librepods.core.bluetooth.aacp.types.AppleEvent.OwnershipToFalseRequest -> {
                        // Asked for on that device, which a press on Connect here doesn't fight
                        connectPresses[device.macAddress]?.cancel()
                        yieldOwnershipToOtherDevice(
                            device = device,
                            reason = "SetOwnershipToFalse from ${event.sender}, reverseTapped=${event.reverseTapped}",
                            peerMac = event.sender,
                            reversed = event.reverseTapped
                        )
                    }
                    is me.kavishdevar.librepods.core.bluetooth.aacp.types.AppleEvent.SleepDetected -> {
                        onSleepDetected(device, event.state)
                    }
                    else -> {}
                }
            }
        }
    }

    private val lastSleepPauseAt = mutableMapOf<MacAddress, Long>()

    // "Pause media when falling asleep": the AirPods only report it, the host pauses.
    // Pause only what plays on these AirPods, so a pair asleep elsewhere can't stop this phone.
    // The AirPods report every state change (awake, pod in/out) with the same opcode; only ASLEEP pauses.
    private fun onSleepDetected(device: AppleDevice, state: SleepState) {
        val mac = device.macAddress
        val name = mac.toRedactedString()
        if (state != SleepState.ASLEEP) {
            Log.i(TAG, "Sleep state on $name: $state; not pausing")
            return
        }
        val enabled = device.state.value.controlStates[ControlCommandIdentifier.SLEEP_DETECTION_CONFIG]
            ?.getOrNull(0)?.toInt()
        if (enabled == 0x02) {
            Log.i(TAG, "Sleep detected on $name, but the setting is off; not pausing")
            return
        }
        if (device.connectionState.value != ConnectionState.CONNECTED) {
            Log.i(TAG, "Sleep detected on $name while not connected; not pausing")
            return
        }
        val audioManager = getSystemService(AudioManager::class.java) ?: return
        if (!audioManager.isMusicActive) {
            Log.i(TAG, "Sleep detected on $name; nothing is playing")
            return
        }
        if (!isMediaRoutedTo(device)) {
            Log.i(TAG, "Sleep detected on $name, but media isn't playing on them; not pausing")
            return
        }
        val now = SystemClock.elapsedRealtime()
        val last = synchronized(lastSleepPauseAt) { lastSleepPauseAt[mac] }
        if (last != null && now - last < SLEEP_PAUSE_COOLDOWN_MS) {
            Log.i(TAG, "Sleep detected on $name again within ${SLEEP_PAUSE_COOLDOWN_MS / 60_000} min; not pausing")
            return
        }
        synchronized(lastSleepPauseAt) { lastSleepPauseAt[mac] = now }
        Log.i(TAG, "Sleep detected on $name; pausing media")
        MediaController.pauseForSleep()
    }

    private fun isMediaRoutedTo(device: AppleDevice): Boolean {
        val audioManager = getSystemService(AudioManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                audioManager.getAudioDevicesForAttributes(attrs).any {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP &&
                        it.address.equals(device.macAddress.value, ignoreCase = true)
                }
            } catch (e: Exception) {
                Log.w(TAG, "getAudioDevicesForAttributes failed", e)
                false
            }
        }
        return hasActiveA2dpDevice() && !isMediaRoutedToSpeaker()
    }

    private fun onDeviceDisconnected(mac: MacAddress) {
        aclDroppedAt[mac] = SystemClock.elapsedRealtime()
        if (devices.value[mac] is AppleDevice) {
            claimPendingSince = 0L
            airPodsExpectedUntil = 0L
            MediaController.endSpeaking(mac.value, "disconnected")
        }
        audioYieldedToOtherDevice.remove(mac)
        audioDisconnectingDevices.remove(mac)
        lyingOutBlocks[mac]?.linked(SystemClock.elapsedRealtime())
        (devices.value[mac] as? AppleDevice)?.let { endHold(it, "the link ended", quietly = true, linkEnded = true) }
        // This can run before the connection's own observer sees the drop, which then finds nothing to restore
        releases.end(mac) {
            (devices.value[mac] as? AppleDevice)?.let { if (!blockAudio(it)) restoreAfterRelease(it, linkEnded = true) }
        }
        audioRequestedAt.remove(mac)
        audioConnectedAt.remove(mac)
        pendingAudioReleaseChecks.remove(mac)?.cancel()
        spotHeldChecks.remove(mac)?.cancel()
        reportedCategory.remove(mac)
        cancelPendingA2dpReceiver(mac)
        // Every ACL disconnect lands here, also short LE links other apps open to trackers. Keep phone audio
        // on the speaker while AirPods are still handed to another device: undoing it sent the next
        // notification sound to the AirPods, which took them from the Mac mid-playback.
        if (audioYieldedToOtherDevice.isEmpty()) {
            clearYieldedAudioStrategies()
            scheduleRestoreSpeakerVolume()
        }
        Log.i(TAG, "Device disconnected: $mac")
        val device = devices.value[mac]?: return
        device.disconnect()
        if (device is AppleDevice) {
            broadcastColorOsBattery(device, disconnected = true)
        }
        updateDeviceNotification(device = device)
    }

    /** Only adds what is missing: replacing AirPods that are already loaded would open a second connection to them. */
    private fun loadDevices() {
        val bluetoothAdapter = getSystemService(BluetoothManager::class.java).adapter ?: return
        // Empty while Bluetooth is off
        val bondedDevices = bluetoothAdapter.bondedDevices.orEmpty()

        bondedDevices.notIn(devices.value.keys) { MacAddress(it.address) }.forEach { bluetoothDevice ->
            val device = createDevice(bluetoothDevice)
            if (device != null) {
                val notificationManager = getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    "device_${device.macAddress}",
                    "Device ${device.metadata.value.name}",
                    NotificationManager.IMPORTANCE_LOW
                )
                notificationManager.createNotificationChannel(channel)

                _devices.update { it + (device.macAddress to device) }
            }
        }
    }

    /** Unpaired in Android's settings. */
    private fun forgetDevice(mac: MacAddress) {
        val device = devices.value[mac] ?: return
        Log.i(TAG, "${mac.toRedactedString()} was unpaired")
        (device as? AppleDevice)?.let {
            endHold(it, "unpaired", quietly = true)
            endBlock(it, "unpaired")
        }
        saveBlock(mac, false)
        _devices.update { it - mac }
        manuallyDisconnected.remove(mac)
        ownSpots.remove(mac)
        (device as? AppleDevice)?.closeAacp()
        updateDeviceNotification(device)
        updateWidgets()
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent) {
            val action = intent.action
            if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_ON -> {
                        Log.i(TAG, "Bluetooth turned ON; re-registering audio proxies and restarting BLE scan")
                        loadDevices()
                        registerAudioProfileProxies()
                        bleManager.start()
                    }
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                        devices.value.values.filterIsInstance<AppleDevice>().forEach { endBlock(it, "Bluetooth is off") }
                        manuallyDisconnected.clear()
                        ownSpots.clear()
                        connectPresses.clear()
                        registeredPeers.clear()
                        bleManager.stop()
                        bleManager.onBluetoothOff()
                        // The disconnect broadcasts do this too; here for a link Android drops without one
                        audioYieldedToOtherDevice.clear()
                        airPodsExpectedUntil = 0L
                        clearYieldedAudioStrategies()
                        scheduleRestoreSpeakerVolume()
                        MediaController.endSpeaking(null, "Bluetooth off")
                    }
                }
                return
            }

            val bluetoothDevice = intent.getParcelableExtra(
                "android.bluetooth.device.extra.DEVICE",
                BluetoothDevice::class.java
            )

            if (action == "android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED") {
                if (bluetoothDevice != null) {
                    val mac = MacAddress(bluetoothDevice.address)
                    if (mac in audioYieldedToOtherDevice &&
                        isAutomaticActivation(SystemClock.elapsedRealtime(), audioRequestedAt[mac], audioConnectedAt[mac])
                    ) {
                        // Android finishing a connect LibrePods asked for, which can come after the handover
                        Log.i(TAG, "Android made ${mac.toRedactedString()} active while another device has it; clearing it again")
                        removeActiveAudioDevice()
                        scheduleMuteSpeakerWhileYielded()
                    } else {
                        // If the user manually selected the AirPods in Android's output switcher,
                        // respect that and stop treating them as yielded.
                        if (audioYieldedToOtherDevice.remove(mac)) {
                            Log.i(TAG, "Smart Routing: ${mac.toRedactedString()} was made the active device; no longer handed over")
                        }
                        speakerVolumeJob?.cancel()
                        restoreSpeakerAfterTakeover(airPodsComing = true)
                        reportAudioCategorySoon()
                        (devices.value[mac] as? AppleDevice)?.let { alerts?.checkConnected(it) }
                    }
                } else {
                    if (audioYieldedToOtherDevice.isNotEmpty()) {
                        scheduleMuteSpeakerWhileYielded()
                    } else {
                        scheduleRestoreSpeakerVolume()
                    }
                }
                return
            }

            if (bluetoothDevice != null) {
                when (action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        aclDroppedAt.remove(MacAddress(bluetoothDevice.address))
                        if (bluetoothDevice.uuids == null) {
                            bluetoothDevice.fetchUuidsWithSdp()
                        } else {
                            onDeviceConnected(bluetoothDevice)
                        }
                    }

                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> onDeviceDisconnected(
                        MacAddress(
                            bluetoothDevice.address
                        )
                    )

                    BluetoothDevice.ACTION_UUID -> onDeviceConnected(bluetoothDevice)

                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> if (
                        intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR) == BluetoothDevice.BOND_NONE
                    ) forgetDevice(MacAddress(bluetoothDevice.address))

                    BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                    BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> onAudioProfileStateChanged(
                        bluetoothDevice,
                        intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1),
                        isA2dp = action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED
                    )
                }
            }
        }
    }

    private val audioProfileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = proxy as BluetoothA2dp
                BluetoothProfile.HEADSET -> headsetProxy = proxy as BluetoothHeadset
                else -> return
            }
            // Devices loaded before both proxies were ready weren't attached.
            if (a2dpProxy != null && headsetProxy != null) {
                endGoneHandovers()
                attachToDevicesWithAudio()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = null
                BluetoothProfile.HEADSET -> headsetProxy = null
            }
        }
    }

    private val quietProfileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            when (profile) {
                BluetoothProfile.A2DP -> quietA2dpProxy = proxy as BluetoothA2dp
                BluetoothProfile.HEADSET -> quietHeadsetProxy = proxy as BluetoothHeadset
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> quietA2dpProxy = null
                BluetoothProfile.HEADSET -> quietHeadsetProxy = null
            }
        }
    }

    private fun registerAudioProfileProxies() {
        val adapter = getSystemService(BluetoothManager::class.java).adapter ?: return
        adapter.getProfileProxy(this, audioProfileListener, BluetoothProfile.A2DP)
        adapter.getProfileProxy(this, audioProfileListener, BluetoothProfile.HEADSET)
        val tagged = createAttributionContext(ATTRIBUTION_NO_RECONNECT)
        val taggedAdapter = tagged.getSystemService(BluetoothManager::class.java).adapter ?: return
        taggedAdapter.getProfileProxy(tagged, quietProfileListener, BluetoothProfile.A2DP)
        taggedAdapter.getProfileProxy(tagged, quietProfileListener, BluetoothProfile.HEADSET)
    }

    private fun closeAudioProfileProxies() {
        val adapter = getSystemService(BluetoothManager::class.java).adapter ?: return
        a2dpProxy?.let { adapter.closeProfileProxy(BluetoothProfile.A2DP, it) }
        headsetProxy?.let { adapter.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        a2dpProxy = null
        headsetProxy = null
        quietA2dpProxy?.let { adapter.closeProfileProxy(BluetoothProfile.A2DP, it) }
        quietHeadsetProxy?.let { adapter.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        quietA2dpProxy = null
        quietHeadsetProxy = null
    }

    /**
     * Whether A2DP or HFP to [bluetoothDevice] is connected (or connecting) on
     * this phone, or null while the profile proxies aren't ready yet.
     */
    private fun isAudioConnected(bluetoothDevice: BluetoothDevice): Boolean? {
        val a2dp = a2dpProxy ?: return null
        val headset = headsetProxy ?: return null
        fun BluetoothProfile.hasDevice(): Boolean = try {
            getConnectionState(bluetoothDevice).let {
                it == BluetoothProfile.STATE_CONNECTED || it == BluetoothProfile.STATE_CONNECTING
            }
        } catch (e: Exception) {
            Log.w(TAG, "couldn't read profile state", e)
            false
        }
        return a2dp.hasDevice() || headset.hasDevice()
    }

    /** Whether A2DP or HFP to the AirPods is connected, or null while the profile proxies aren't ready yet. */
    private fun hasAudio(device: AppleDevice): Boolean? {
        val profiles = listOf(a2dpProxy ?: return null, headsetProxy ?: return null)
        return runCatching {
            profiles.any { it.getConnectionState(device.bluetoothDevice) == BluetoothProfile.STATE_CONNECTED }
        }.getOrNull()
    }

    private fun attachToDevicesWithAudio() {
        val adapter = getSystemService(BluetoothManager::class.java).adapter ?: return
        val aacpUuid = ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a")
        // Media audio / Phone calls left off from a previous run (buds were out when the app or phone restarted):
        // with them off, Android can't connect the AirPods and LibrePods doesn't attach either.
        synchronized(releases.lock) {
            val saved = savedBlocks()
            adapter.bondedDevices
                .filter { it.uuids?.contains(aacpUuid) == true }
                .forEach {
                    val mac = MacAddress(it.address)
                    when {
                        isHeld(mac) || releases.isBlocked(mac) -> Unit
                        mac in saved -> restoreSavedBlock(it)
                        else -> restoreAudioProfilePolicies(it, "startup")
                    }
                }
        }
        adapter.bondedDevices
            .filter { it.uuids?.contains(aacpUuid) == true && isAudioConnected(it) == true }
            .forEach { onDeviceConnected(it) }
    }

    private fun onAudioProfileStateChanged(bluetoothDevice: BluetoothDevice, state: Int, isA2dp: Boolean) {
        val mac = MacAddress(bluetoothDevice.address)
        if (state == BluetoothProfile.STATE_CONNECTED || state == BluetoothProfile.STATE_DISCONNECTED) {
            scheduleColorOsBatteryResend(mac)
            // With a dead control link the AirPods reopen HFP and drop it every ~50 s (2026-12-03, 2026-12-14), and
            // no Smart Routing report arrives. A profile change is a cheap moment to make sure the link still answers.
            (devices.value[mac] as? AppleDevice)
                ?.takeIf { it.connectionState.value == ConnectionState.CONNECTED }
                ?.aacp?.checkLinkAsync("${if (isA2dp) "A2DP" else "HFP"} ${if (state == BluetoothProfile.STATE_CONNECTED) "connected" else "dropped"}")
        }
        (devices.value[mac] as? AppleDevice)?.let { alerts?.checkConnected(it) }
        when (state) {
            BluetoothProfile.STATE_CONNECTED -> {
                if (manuallyDisconnected.remove(mac)) {
                    Log.i(TAG, "Audio for ${mac.toRedactedString()} connected again; resuming auto-connect")
                }
                audioDisconnectingDevices.remove(mac)
                pendingAudioReleaseChecks.remove(mac)?.cancel()
                if (isA2dp) {
                    phoneA2dpConnectedAt = SystemClock.elapsedRealtime()
                    MediaController.restoreStoredTalkingVolume(mac.value)
                }
                val firstAudioOnLink = audioConnectedAt.put(mac, SystemClock.elapsedRealtime()) == null
                connectPresses[mac]?.audioHere(SystemClock.elapsedRealtime())
                noteSpotAudio(bluetoothDevice)
                (devices.value[mac] as? AppleDevice)?.let { apple ->
                    val profile = if (isA2dp) "A2DP" else "HFP"
                    // Something else can connect before LibrePods' rule does (2026-12-29 22:24); only noted for now
                    if (firstAudioOnLink && bothInCase(apple.state.value.advertComponents)) {
                        val asked = audioRequestedAt[mac]?.let { "LibrePods had asked for it ${SystemClock.elapsedRealtime() - it} ms before" }
                            ?: "LibrePods hadn't asked for it"
                        Log.w(TAG, "$profile connected to ${mac.toRedactedString()} with both buds in the case: $asked, its own link was ${apple.connectionState.value}")
                    }
                    // Turned on by something else, which ends a hold. A late broadcast from before it has the policy off.
                    val proxy = if (isA2dp) a2dpProxy else headsetProxy
                    if (isHeld(mac) && proxy != null && runCatching { policyOf(proxy, bluetoothDevice) != 0 }.getOrDefault(false)) {
                        endHold(apple, "$profile connected")
                    }
                }
                if (mac in audioYieldedToOtherDevice) {
                    Log.i(TAG, "Audio profile connected for ${mac.toRedactedString()} while yielded to another device; clearing active A2DP")
                    removeActiveAudioDevice()
                }
                if (devices.value[mac]?.connectionState?.value == ConnectionState.CONNECTED) return
                if (bluetoothDevice.uuids == null) {
                    bluetoothDevice.fetchUuidsWithSdp()
                } else {
                    onDeviceConnected(bluetoothDevice)
                }
            }

            BluetoothProfile.STATE_DISCONNECTING -> {
                val stoppedHere = connectsStoppedAt[mac]?.let { SystemClock.elapsedRealtime() - it < CONNECT_STOP_WINDOW_MS } == true
                if (mac !in audioReleasedByLibrePods && !releases.isBlocked(mac) && !stoppedHere) {
                    audioDisconnectingDevices.add(mac)
                    cancelPendingA2dpReceiver(mac)
                    val aclDropped = aclDroppedAt[mac]?.let { SystemClock.elapsedRealtime() - it < ACL_DROP_WINDOW_MS } == true
                    if (isA2dp && aclDropped) {
                        Log.i(TAG, "A2DP for ${mac.toRedactedString()} is disconnecting after the link already dropped; not a manual disconnect")
                    } else if (isA2dp && devices.value[mac] is AppleDevice && manuallyDisconnected.add(mac)) {
                        Log.i(TAG, "A2DP for ${mac.toRedactedString()} is being disconnected on this phone outside LibrePods; pausing auto-connect")
                        // Given up on this phone, so not a place to take back
                        ownSpots.remove(mac)
                        connectPresses[mac]?.cancel()
                    }
                }
            }

            BluetoothProfile.STATE_DISCONNECTED -> {
                val device = devices.value[mac] as? AppleDevice ?: return
                if (mac in audioReleasedByLibrePods || releases.isBlocked(mac)) {
                    Log.d(TAG, "Audio for ${mac.toRedactedString()} was released by LibrePods; keeping AACP for ear detection")
                    return
                }
                audioDisconnectingDevices.add(mac)
                cancelPendingA2dpReceiver(mac)
                pendingAudioReleaseChecks.remove(mac)?.cancel()
                pendingAudioReleaseChecks[mac] = serviceCoroutineScope.launch {
                    try {
                        delay(AUDIO_RELEASE_GRACE_MS)
                        pendingAudioReleaseChecks.remove(mac)
                        if (device.connectionState.value != ConnectionState.CONNECTED) return@launch
                        if (mac in audioReleasedByLibrePods) {
                            Log.d(TAG, "Audio for ${mac.toRedactedString()} was released by LibrePods; keeping AACP for ear detection")
                            return@launch
                        }
                        if (isAudioConnected(bluetoothDevice) != false) return@launch
                        // The user (or another app) disconnected the device on this
                        // phone. Close AACP too, or the link stays up and the AirPods
                        // reconnect their audio here, taking it from the device that
                        // is using them.
                        Log.i(TAG, "Audio for ${mac.toRedactedString()} was disconnected outside LibrePods; closing AACP to release the link")
                        device.disconnect()
                        updateDeviceNotification(device = device)
                    } finally {
                        audioDisconnectingDevices.remove(mac)
                    }
                }
            }
        }
    }

    private var bleLowPowerJob: Job? = null

    // Slow the always-on BLE scan while the screen is off: nothing on screen needs fast
    // updates then, and LOW_POWER still catches AirPods coming out of the case.
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent) {
            onScreenInteractiveChanged(intent.action == Intent.ACTION_SCREEN_ON)
        }
    }

    private fun onScreenInteractiveChanged(interactive: Boolean) {
        bleLowPowerJob?.cancel()
        bleLowPowerJob = null
        if (interactive) {
            bleManager.setScreenOff(false)
        } else {
            bleLowPowerJob = serviceCoroutineScope.launch {
                delay(BLE_LOW_POWER_DELAY_MS)
                bleManager.setScreenOff(true)
            }
        }
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
        val interactive = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        onScreenInteractiveChanged(interactive)
    }

    fun registerBluetoothReceivers() {
        val intentFilter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
            addAction("android.bluetooth.device.action.UUID")
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction("android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED")
        }

        registerReceiver(bluetoothReceiver, intentFilter, RECEIVER_EXPORTED)
    }

    fun unregisterBluetoothReceivers() {
        unregisterReceiver(bluetoothReceiver)
    }

    private fun createDevice(
        bluetoothDevice: BluetoothDevice
    ): Device<*, *, *>? {

        val aacpUuid = ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a")

        val bluetoothManager = getSystemService(BluetoothManager::class.java)
        val bluetoothAdapter = bluetoothManager.adapter

        val isConnectedMethod = BluetoothDevice::class.java.getMethod("isConnected")
        isConnectedMethod.isAccessible = true

        val device = when {
            bluetoothDevice.uuids?.contains(aacpUuid) == true -> {
                Log.i(TAG, "Apple device detected: ${bluetoothDevice.address.redactMac()}")
                AppleDevice(
                    context = this,
                    bluetoothAdapter = bluetoothAdapter,
                    bluetoothDevice = bluetoothDevice,
                    // AVAILABLE makes AppleDevice attach AACP right away, so
                    // also require this phone to have the device's audio (see
                    // onDeviceConnected).
                    currentState = if (
                        isConnectedMethod.invoke(bluetoothDevice) as Boolean &&
                        isAudioConnected(bluetoothDevice) == true
                    ) ConnectionState.AVAILABLE else ConnectionState.DISCONNECTED
                )
            }

            else -> null
        }

        when (device) {
            is AppleDevice -> CoroutineScope(Dispatchers.IO).launch {
                Log.i(TAG, "Loading device ${device.macAddress.toRedactedString()} from db")

                appleRepository.load(device.macAddress)?.let { entity ->
                    val cache = entity.cache

                    // load irk at the earliest so we can start parsing
                    val irk = entity.cache.magicKeys[MagicKeyType.IRK]
                    if (irk != null) {
                        irkMap[device.macAddress] = irk
                        bleManager.updateIrkMap(irkMap)
                        Log.d(TAG, "Loaded IRK for device ${device.macAddress.toRedactedString()}")
                    }

                    val encKey = entity.cache.magicKeys[MagicKeyType.ENC_KEY]
                    if (encKey != null) {
                        encKeyMap[device.macAddress] = encKey
                        bleManager.updateEncKeyMap(encKeyMap)
                        Log.d(TAG, "Loaded ENC_KEY for device ${device.macAddress.toRedactedString()}")
                    }

                    Log.i(
                        TAG,
                        "Loaded cached state for device ${device.macAddress.toRedactedString()}: $cache"
                    )
                    val settings = entity.settings
                    if (settings.hrmAlertEnabled) AirPodsPreferences.keepAlertWorking(airPodsPrefs)
                    Log.i(
                        TAG,
                        "Loaded settings for device ${device.macAddress.toRedactedString()}: $settings"
                    )
                    val metadata = entity.metadata
                    Log.i(
                        TAG,
                        "Loaded metadata for device ${device.macAddress.toRedactedString()}: $metadata"
                    )

                    val currentState = device.state.value
                    device.loadInitialState(
                        state = currentState.copy(
                            capabilities = cache.capabilities,
                            magicKeys = cache.magicKeys,
                            controlStates = cache.controlStates,
                            battery = if (settings.cacheDisconnectedComponentBattery) {
                                savedBatteryLevels.fillIn(device.macAddress, currentState.battery)
                            } else {
                                currentState.battery
                            },
                        ),
                        settings = settings,
                        metadata = metadata
                    )
                }

                // Shows what is old now
                updateWidgets()
                observeAppleState(device)
                observeCharging(device)
                heartRate.observe(device)
                observeAppleEvents(device)
                observeAppleSettings(device)
                observeAppleMetadata(device)
                observeAppleMicrophoneFrames(device)
            }
        }

        if (device != null) observeConnectionState(device)

        return device
    }

    fun observeConnectionState(device: Device<*, *, *>) {
        serviceCoroutineScope.launch {
            var previousConnectionState = ConnectionState.DISCONNECTED
            device.connectionState.collect { state ->
                if (previousConnectionState == ConnectionState.DISCONNECTED && state == ConnectionState.AVAILABLE) {
                    when (device) {
                        is AppleDevice -> {
                            val settings = device.settings.value
                            val appleState = device.state.value
                            if (
                                settings.alwaysConnectWhenAccessoryDisconnected &&
                                appleState.state == AccessoryState.Disconnected &&
                                System.currentTimeMillis() - appleState.lastDisconnected > 5_000 &&
                                !isAutoConnectPaused(device.macAddress, "nearby") &&
                                !isLeftLyingOut(device) &&
                                !isHeld(device.macAddress)
                            ) {
                                Log.i(TAG, "device ${device.macAddress.toRedactedString()} is nearby and disconnected, connecting")
                                if (holdAudio(device)) {
                                    // Its own job: this collector has to keep seeing the connection's changes
                                    serviceCoroutineScope.launch { connectHeld(device) }
                                } else {
                                    endBlock(device, "connecting to them as they are nearby")
                                    noteAudioRequest(device.macAddress)
                                    device.connect()
                                }
                            }
                        }
                    }
                }

                if (previousConnectionState != state) {
                    updateWidgets()
                    if (device is AppleDevice) {
                        if (state == ConnectionState.CONNECTED) {
                            broadcastColorOsBattery(device)
                            ensureAudioProfilesAllowed(device)
                            takeOverForPress(device)
                        } else if (previousConnectionState == ConnectionState.CONNECTED) {
                            broadcastColorOsBattery(device, disconnected = true)
                            MediaController.endSpeaking(device.macAddress.value, "the link ended")
                            // Turning the profiles off is only meant for this connection (buds out of the ears);
                            // left off, the next connection can't bring audio up on its own.
                            endHold(device, "the link ended", quietly = true, linkEnded = state != ConnectionState.CONNECTING)
                            // Usually first here: the control channel closes before Android reports the link gone.
                            // A connect asked while linked leaves CONNECTED too, and that one should bring audio up.
                            releases.end(device.macAddress) {
                                val linkEnded = state != ConnectionState.CONNECTING
                                if (!linkEnded || !blockAudio(device)) restoreAfterRelease(device, linkEnded)
                            }
                        }
                    }
                }

                previousConnectionState = state
            }
        }
    }

    fun observeAppSettings(): Job {
        var oldAppSettings: AppSettingsEntity = appDataRepository.settings.value

        return serviceCoroutineScope.launch {
            appDataRepository.settings.collect { settings ->
                // Applied on every emission, including the first: the scanner starts with
                // built-in defaults, so comparing against the old settings alone never applied
                // the saved values after a restart. It's a no-op when nothing changed.
                bleManager.updateSettings(settings.bleScanMode, settings.bleReportDelay)

                islandWindow.updateSettings(settings)
                oldAppSettings = settings
            }
        }
    }

    fun observeAppleState(device: AppleDevice) {
        serviceCoroutineScope.launch {
            var previousState = device.state.value
            savedBatteryLevels.save(device.macAddress, previousState.battery)

            device.state.collect { state ->
                val deviceSettings = device.settings.value

                if (state.aacpPackets != previousState.aacpPackets) {
                    if (!appDataRepository.state.value.hasConnectedToAACP) {
                        appDataRepository.updateState { it.copy(hasConnectedToAACP = true) }
                    }
                    if (appDataRepository.state.value.firstSuccessfulConnectionTime == null) {
                        appDataRepository.updateState { it.copy(firstSuccessfulConnectionTime = System.currentTimeMillis()) }
                    }
                }

                // The list is emptied as a link ends
                if (state.connectedDevices.isEmpty()) registeredPeers.remove(device.macAddress)

                if (state.connectedDevices != previousState.connectedDevices) {
                    val localMac = getLocalBluetoothMac()
                    if (localMac != null) {
                        val previousMacs = previousState.connectedDevices.map { it.macAddress.value.uppercase() }.toSet()
                        val newPeers = state.connectedDevices.filter {
                            !it.macAddress.value.equals(localMac, ignoreCase = true) &&
                                it.macAddress.value.uppercase() !in previousMacs
                        }
                        val category = currentAudioCategory(device)
                        for (peer in newPeers) {
                            Log.i(TAG, "Smart Routing: registering TiPi/MediaInfo with new peer ${peer.macAddress.toRedactedString()}")
                            if (device.aacp.sendMediaInformationNewDevice(localMac, peer.macAddress.value, category)) {
                                reportedCategory[device.macAddress] = category
                            }
                            device.aacp.sendAddTiPiDevice(localMac, peer.macAddress.value)
                            registeredPeers.merge(device.macAddress, setOf(peer.macAddress.value.uppercase())) { old, new -> old + new }
                        }
                        // Before the held back takeover, which this one then replaces
                        takeOverForPress(device)
                        val pendingSince = claimPendingSince
                        if (newPeers.isNotEmpty() && pendingSince != 0L) {
                            claimPendingSince = 0L
                            val age = SystemClock.elapsedRealtime() - pendingSince
                            if (shouldSendPendingClaim(age, MediaController.isPhoneMediaPlaying())) {
                                Log.i(TAG, "Smart Routing: other devices now known; sending the takeover held back ${age} ms ago")
                                if (device.macAddress in audioYieldedToOtherDevice) {
                                    // Still handed over from before the reconnect: claiming alone would leave the
                                    // phone's audio on the muted speaker.
                                    restoreYieldedAudioDevice(forceHijack = true)
                                } else {
                                    device.aacp.sendControlCommand(ControlCommandIdentifier.OWNS_CONNECTION.value, 1)
                                    reportAudioCategory(device, evenIfSame = true)
                                    device.aacp.sendSmartRoutingShowUI(localMac)
                                    device.aacp.sendHijackRequest(localMac)
                                }
                            }
                        }
                    }
                }

                takeOverForPress(device)

                if (state.reportedOwner == true && previousState.reportedOwner != true) notePhoneHasThem(device)

                if (state.owns != previousState.owns && !state.owns) {
                    if (pressKeepsThem(device)) {
                        Log.i(TAG, "Connect: not yielding ${device.macAddress.toRedactedString()} on OWNS_CONNECTION false")
                    } else if (shouldClaimInsteadOfYield()) {
                        // Right after the phone starts playing, the AirPods can report "not yours" while they settle
                        // the takeover; yielding then paused both the phone and the Mac (2026-12-10 16:13:03).
                        Log.i(TAG, "Smart Routing: ${device.macAddress.toRedactedString()} reports OWNS_CONNECTION false, but this phone just started playing or connected; claiming instead of yielding")
                        restoreYieldedAudioDevice(forceHijack = true)
                    } else {
                        yieldOwnershipToOtherDevice(device, "OWNS_CONNECTION -> false")
                    }
                }

                if (state.audioSource != previousState.audioSource) {
                    val src = state.audioSource
                    val localMac = getLocalBluetoothMac()
                    if (
                        src != null &&
                        src.type != me.kavishdevar.librepods.core.bluetooth.aacp.types.AudioSourceType.NONE &&
                        src.mac.value != "00:00:00:00:00:00" &&
                        localMac != null &&
                        !src.mac.value.equals(localMac, ignoreCase = true)
                    ) {
                        updateSpot(device.macAddress) { it.usedByAnother() }
                        if (pressKeepsThem(device)) {
                            Log.i(TAG, "Connect: not yielding ${device.macAddress.toRedactedString()} to the audio source")
                        } else if (shouldClaimInsteadOfYield()) {
                            Log.i(
                                TAG,
                                "Smart Routing: ${device.macAddress.toRedactedString()} lists another device (${src.mac.toRedactedString()}, ${src.type}) as its audio source, but this phone just started playing or connected; claiming instead of yielding"
                            )
                            restoreYieldedAudioDevice(forceHijack = true)
                        } else if (audioYieldedToOtherDevice.add(device.macAddress)) {
                            Log.i(
                                TAG,
                                "Another device (${src.mac.toRedactedString()}, ${src.type}) is using ${device.macAddress.toRedactedString()}; clearing active A2DP device on this phone"
                            )
                            MediaController.endSpeaking(device.macAddress.value, "another device has them")
                            // Like the OWNS_CONNECTION yield: pause the phone and reset its music state, so pressing
                            // play again claims the AirPods back. Without this, playback kept going on the speaker
                            // and, still counted as playing, never triggered a claim.
                            if (MediaController.isPhoneMediaPlaying()) MediaController.onOwnershipLost()
                            removeActiveAudioDevice()
                            // Silence the speaker until the AirPods are claimed back, so the next play on the
                            // phone doesn't leak ~1 s to it while A2DP reopens (2026-12-03 00:09).
                            scheduleMuteSpeakerWhileYielded()
                            reportAudioCategory(device)
                            showIsland(
                                device = device,
                                type = IslandType.MOVED_TO_OTHER_DEVICE,
                                otherDeviceName = resolvePeerDeviceName(device, src.mac.value),
                                onReverseAction = { reverseHandoff(device) }
                            )
                        }
                    } else if (
                        src != null &&
                        src.type != me.kavishdevar.librepods.core.bluetooth.aacp.types.AudioSourceType.NONE &&
                        localMac != null &&
                        src.mac.value.equals(localMac, ignoreCase = true)
                    ) {
                        notePhoneHasThem(device)
                        // The AirPods made this phone their audio source on their own while LibrePods was
                        // yielded (e.g. the hi-res mic starting). Dropping only the flag left phone audio on the
                        // muted speaker, and the next play saw nothing to undo (2026-12-14 23:17): undo it all.
                        if (audioYieldedToOtherDevice.remove(device.macAddress)) {
                            Log.i(
                                TAG,
                                "Smart Routing: ${device.macAddress.toRedactedString()} made this phone its audio source while yielded; undoing the yield"
                            )
                            speakerVolumeJob?.cancel()
                            reportAudioCategorySoon()
                            alerts?.checkConnected(device)
                            clearYieldedAudioStrategies()
                            if (!hasActiveA2dpDevice()) setActiveAudioDevice(device.bluetoothDevice)
                            restoreSpeakerAfterTakeover(airPodsComing = true)
                        }
                    }
                }

                if (!state.battery.hasSameState(previousState.battery)) savedBatteryLevels.save(device.macAddress, state.battery)

                if (!state.battery.hasSameState(previousState.battery) &&
                    device.connectionState.value == ConnectionState.CONNECTED
                ) {
                    broadcastColorOsBattery(device)
                }

                if (previousState.caseLidOpen && !state.caseLidOpen &&
                    manuallyDisconnected.remove(device.macAddress)
                ) {
                    Log.i(TAG, "Case lid closed for ${device.macAddress.toRedactedString()}; resuming auto-connect")
                }

                if (state.state != previousState.state) noteAdvertForSpot(device, previousState.state, state.state)

                // On its own, since the lid often opens together with a new connection state. From here on the banner goes
                // by its own rule, see CaseBannerRule.
                if (alerts?.caseAlert == CaseAlert.Banner && caseJustOpened(previousState, state)) alerts?.caseOpened(device)

                // On its own too: the AirPods often advertise a new connection state, a lid or a battery level together
                // with the buds going out or in, and an ear change dropped here is never seen again.
                val budsMoved = state.componentState != previousState.componentState
                if (budsMoved) {
                    Log.i(
                        TAG,
                        "component state changed for device ${device.macAddress.toRedactedString()}"
                    )
                    Log.d(TAG, "component state: ${state.componentState}")

                    val earDetectionCtrlCmdValue =
                        state.controlStates[ControlCommandIdentifier.EAR_DETECTION_CONFIG]
                            ?: byteArrayOf(0x01.toByte())
                    Log.d(
                        TAG,
                        "ear detection control command value: ${earDetectionCtrlCmdValue.toHexString()}"
                    )
                    val earDetectionEnabled = earDetectionCtrlCmdValue[0] == 0x01.toByte() || deviceSettings.earDetectionEnabled // temporary, cache broken (?)
                    Log.d(TAG, "ear detection enabled: $earDetectionEnabled")
                    if (earDetectionEnabled) {
                        processComponentStateChange(
                            device = device,
                            previousComponentState = previousState.componentState,
                            newComponentState = state.componentState,
                            disconnectWhenNotWearing = deviceSettings.disconnectWhenNotWearing
                        )
                    }
                }

                // After what the ear change did to the audio, and before the slower redraws
                alerts?.onState(device, previousState, state)

                if (budsMoved) {
                    Log.d(TAG, "updating notification")
                    updateDeviceNotification(device = device)
                    updateWidgets()
                }

                when {
                    state.state != previousState.state -> {
                        if (state.state == AccessoryState.Disconnected) {
                            if (deviceSettings.alwaysConnectWhenAccessoryDisconnected && System.currentTimeMillis() - state.lastDisconnected > 5_000) {
                                Log.d(TAG, "device ${device.macAddress.toRedactedString()} is now disconnected, connecting")
                            }
                        }

                        if (MediaController.getMusicActive()) {
                            attemptConnect("media")
                        }
                    }

                    // The card is handled above; a lid change on its own has nothing else to do.
                    state.caseLidOpen != previousState.caseLidOpen -> Unit

                    state.capabilities != previousState.capabilities -> {
                        Log.i(
                            TAG,
                            "capabilities changed for device ${device.macAddress.toRedactedString()}"
                        )
                        Log.d(TAG, "capabilities: ${state.capabilities}")

                        if (state.capabilities.isNotEmpty()) {
                            appleRepository.saveCacheFromState(device.macAddress, state)
                        }
                    }

                    !state.battery.hasSameState(previousState.battery) -> {
                        Log.i(
                            TAG,
                            "battery state changed for device ${device.macAddress.toRedactedString()}"
                        )
                        Log.d(TAG, "battery state: ${state.battery.format()}. prev: ${previousState.battery.format()}")

                        Log.d(TAG, "updating widgets")
                        updateWidgets()

                        if (islandWindow.isVisible) {
                            Log.d(TAG, "updating island window")
                            islandWindow.updateBattery(state.battery.lowestAirPod() ?: 0)
                        }

                        if (proximityCardWindow.isVisible) proximityCardWindow.updateBatteries(state.battery)

                        updateDeviceNotification(device = device)

                        // TODO:Shizuku
                        /* Log.d(TAG, "updating bluetooth metadata")
                        shizuku.setMetadata(
                            device.macAddress.value,
                            BluetoothMetadata.METADATA_UNTETHERED_CASE_BATTERY,
                            state.battery.find { it.component == BatteryComponent.CASE }?.level.toString()
                                .toByteArray()
                        )
                        shizuku.setMetadata(
                            device.macAddress.value,
                            BluetoothMetadata.METADATA_UNTETHERED_CASE_CHARGING,
                            (if (state.battery.find { it.component == BatteryComponent.CASE }?.status == BatteryStatus.CHARGING
                                || state.battery.find { it.component == BatteryComponent.CASE }?.status == BatteryStatus.OPTIMIZED_CHARGING
                            ) "1" else "0").toByteArray()
                        )
                        shizuku.setMetadata(
                            device.macAddress.value,
                            BluetoothMetadata.METADATA_UNTETHERED_LEFT_BATTERY,
                            state.battery.find { it.component == BatteryComponent.LEFT }?.level.toString()
                                .toByteArray()
                        )
                        shizuku.setMetadata(
                            device.macAddress.value,
                            BluetoothMetadata.METADATA_UNTETHERED_LEFT_CHARGING,
                            (if (state.battery.find { it.component == BatteryComponent.LEFT }?.status == BatteryStatus.CHARGING
                                || state.battery.find { it.component == BatteryComponent.LEFT }?.status == BatteryStatus.OPTIMIZED_CHARGING
                            ) "1" else "0").toByteArray()
                        )
                        shizuku.setMetadata(
                            device.macAddress.value,
                            BluetoothMetadata.METADATA_UNTETHERED_RIGHT_BATTERY,
                            state.battery.find { it.component == BatteryComponent.RIGHT }?.level.toString()
                                .toByteArray()
                        )
                        shizuku.setMetadata(
                            device.macAddress.value,
                            BluetoothMetadata.METADATA_UNTETHERED_RIGHT_CHARGING,
                            (if (state.battery.find { it.component == BatteryComponent.RIGHT }?.status == BatteryStatus.CHARGING
                                || state.battery.find { it.component == BatteryComponent.RIGHT }?.status == BatteryStatus.OPTIMIZED_CHARGING
                            ) "1" else "0").toByteArray()
                        ) */
                    }

                    state.controlStates != previousState.controlStates -> {
                        Log.i(
                            TAG,
                            "control states changed for device ${device.macAddress.toRedactedString()}"
                        )
                        Log.d(TAG, "control states: ${state.controlStates}")

                        if (state.controlStates.isNotEmpty()) {
                            appleRepository.saveCacheFromState(device.macAddress, state)
                        }

                        Log.d(TAG, "updating notification")
                        updateDeviceNotification(device = device)
                        updateWidgets()
                    }

                    state.conversationAwarenessState != previousState.conversationAwarenessState -> {
                        Log.i(
                            TAG,
                            "conversation awareness state changed for device ${device.macAddress.toRedactedString()}"
                        )
                        Log.d(
                            TAG,
                            "conversation awareness state: ${state.conversationAwarenessState}"
                        )

                        when (state.conversationAwarenessState) {
                            1 -> {
                                MediaController.startSpeaking(device.macAddress.value)
                                MediaController.duckVolume(
                                    deviceSettings.conversationAwarenessVolume.toInt()
                                )
                            }

                            2 -> {
                                // 1 and 2 both mean "started speaking"; only the first one records
                                // the volume to come back to, so a sequence starting at 2 still restores
                                MediaController.startSpeaking(device.macAddress.value)
                                MediaController.duckVolume(
                                    deviceSettings.conversationAwarenessReducedVolume.toInt()
                                )
                            }

                            3 -> {
                                MediaController.duckVolume(
                                    deviceSettings.conversationAwarenessVolume.toInt()
                                )
                            }

                            6, 7, 8, 9 -> {
                                MediaController.stopSpeaking()
                            }
                        }
                    }

                    state.recordingState != previousState.recordingState -> {
                        Log.i(
                            TAG,
                            "recording state changed for device ${device.macAddress.toRedactedString()}"
                        )
                        Log.d(TAG, "recording state: ${state.recordingState}")
                        if (previousState.recordingState.isRecording && !state.recordingState.isRecording) {
                            previousState.recordingState.recording?.let { recording ->
                                wavWriters[recording]?.close()
                            }
                        } else if (!previousState.recordingState.isRecording && state.recordingState.isRecording) {
                            state.recordingState.recording?.let { recording ->
                                try {
                                    val wavWriter = WavWriter(recording.file)
                                    wavWriters[recording] = wavWriter
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed to create WavWriter for recording: ${recording.file}", e)
                                }
                            }
                        } else {
                            Log.w(TAG, "Recording state changed but no action taken. previous: ${previousState.recordingState}, current: ${state.recordingState}")
                        }
                    }
                }
                previousState = state
            }
        }
    }

    private fun observeCharging(device: AppleDevice) {
        // On the main thread a warning that shows right away counts as said before the next change is read
        serviceCoroutineScope.launch(Dispatchers.Main) {
            combine(device.state.map { it.battery to it.componentState }.distinctUntilChanged(), airPodsPreferences, ::Pair)
                .collect { (state, _) -> chargingNotifications.update(device.macAddress, state.first, state.second) }
        }
    }

    private fun showChargingNotice(macAddress: MacAddress, notice: ChargingNotice, level: Int, said: () -> Unit) {
        val device = devices.value[macAddress] as? AppleDevice ?: return
        Log.i(TAG, "$notice at $level% for ${macAddress.toRedactedString()}")
        if (notice != ChargingNotice.FullyCharged) {
            // A pill around the camera, and only that
            alerts?.lowBattery(
                device = device,
                part = if (notice == ChargingNotice.CaseLow) LowPart.Case else LowPart.AirPods,
                level = level,
                stillTrue = {
                    device.connectionState.value == ConnectionState.CONNECTED &&
                        chargingNotifications.isStillLow(notice, device.state.value.battery, device.state.value.componentState)
                },
                said = said,
            )
            return
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_FULLY_CHARGED)
            .setSmallIcon(R.drawable.ic_airpods)
            .setContentTitle(device.metadata.value.name)
            .setContentText(getString(R.string.airpods_fully_charged))
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    macAddress.toNotificationId(),
                    MainActivity.airPodsIntent(this, macAddress),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setCategory(Notification.CATEGORY_STATUS)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(notice.name, macAddress.toNotificationId(), notification)
        said()
    }

    fun observeAppleSettings(device: AppleDevice) {
        serviceCoroutineScope.launch {
            var previousSettings = device.settings.value

            device.settings.collect { settings ->
                if (settings != previousSettings) {
                    Log.i(TAG, "settings changed for device ${device.macAddress.toRedactedString()}")
                    Log.d(TAG, "settings: $settings")

                    appleRepository.saveSettings(device.macAddress, settings)
                }
                previousSettings = settings
            }
        }
    }

    fun observeAppleMetadata(device: AppleDevice) {
        serviceCoroutineScope.launch {
            var previousMetadata = device.metadata.value

            device.metadata.collect { metadata ->
                if (metadata != previousMetadata) {
                    Log.i(TAG, "metadata changed for device ${device.macAddress.toRedactedString()}")
                    Log.d(TAG, "metadata: $metadata")

                    appleRepository.saveMetadata(device.macAddress, metadata)

                    setAppleBluetoothMetadata(device)

                    val notificationManager = getSystemService(NotificationManager::class.java)
                    val channel =
                        notificationManager.getNotificationChannel("device_${device.macAddress}")
                    channel?.name = "Device ${metadata.name}"
                    notificationManager.createNotificationChannel(channel)
                }
                previousMetadata = metadata
            }
        }
    }

    fun observeAppleMicrophoneFrames(device: AppleDevice) {
        serviceCoroutineScope.launch {
            device.microphoneFrames.collect { frame ->
                val state = device.state.value

                if (state.recordingState.isRecording) {
                    eldDecoder.decode(
                        accessUnit = frame.accessUnit
                    ) { pcm ->
                        wavWriters[state.recordingState.recording]?.write(pcm)

                        device.updateMicrophoneState {
                            it.copy(
                                isActive = true,
                                packetsReceived = it.packetsReceived + 1,
                                durationMs = it.durationMs + 30,
                                level = calculateLevel(pcm)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun isTurnedOn(overlay: String) = getSharedPreferences("settings", MODE_PRIVATE).getBoolean(overlay, true)

    /**
     * What the Island used to say. That the AirPods connected is up to [ConnectedAlertRule] now, which also knows
     * whether their sound arrived.
     */
    @Suppress("unused")
    fun showIsland(
        device: Device<*, *, *>,
        type: IslandType = IslandType.CONNECTED,
        reversed: Boolean = false,
        otherDeviceName: String? = null,
        onReverseAction: () -> Unit = {}
    ) {
        if (device !is AppleDevice) return
        when (type) {
            IslandType.CONNECTED, IslandType.MOVED_TO_REMOTE -> Unit
            IslandType.TAKING_OVER -> alerts?.takenOver(device)
            IslandType.MOVED_TO_OTHER_DEVICE -> alerts?.moved(device, otherDeviceName ?: "another device", onReverseAction)
        }
    }

    fun refreshDeviceNotifications() {
        devices.value.values.forEach { updateDeviceNotification(it) }
    }

    fun updateDeviceNotification(
        device: Device<*, *, *>
    ) {
        val notificationManager = getSystemService(NotificationManager::class.java)

        val notificationId = device.macAddress.toNotificationId()
        if (!getSharedPreferences("settings", MODE_PRIVATE).getBoolean(PREF_DEVICE_NOTIFICATION, true)) {
            notificationManager.cancel(notificationId)
            return
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId, // each pair its own, or they would share the last one's address
            MainActivity.airPodsIntent(this, device.macAddress),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (device.connectionState.value == ConnectionState.CONNECTED || device.connectionState.value == ConnectionState.AVAILABLE) {
            when (device) {
                is AppleDevice -> {
                    Log.d(
                        TAG,
                        "Updating notification for Apple device ${device.macAddress.toRedactedString()}"
                    )

                    val updatedNotificationBuilder =
                        NotificationCompat.Builder(this, "device_${device.macAddress}")
                            .setSmallIcon(R.drawable.ic_airpods)
                            .setContentTitle(device.metadata.value.name)
                            .setContentText(device.state.value.battery.currentLevels())
                            .setContentIntent(pendingIntent)
                            .setCategory(Notification.CATEGORY_STATUS)
                            .setPriority(NotificationCompat.PRIORITY_LOW)
                            .setOngoing(true)
                    if (device.connectionState.value == ConnectionState.CONNECTED) {
                        val showModeButtons = getSharedPreferences("settings", MODE_PRIVATE)
                            .getBoolean(PREF_NOTIFICATION_MODE_BUTTONS, true)
                        if (showModeButtons) {
                            if (device.state.value.controlStates[ControlCommandIdentifier.ALLOW_OFF_OPTION]?.getOrNull(0) == 0x01.toByte()) {
                                updatedNotificationBuilder.addAction(
                                    R.drawable.ic_noise_cancellation,
                                    getString(R.string.off),
                                    PendingIntent.getService(
                                        this,
                                        notificationId + 1,
                                        Intent(this, LibrePodsService::class.java).apply {
                                            action = LibrePodsIntents.ACTION_SET_ANC_MODE
                                            putExtra(LibrePodsIntents.Extras.MAC_ADDRESS, device.macAddress.toString())
                                            putExtra(LibrePodsIntents.Extras.ANC_MODE, 1)
                                        },
                                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                    ),
                                )
                            }
                            updatedNotificationBuilder
                                .addAction(
                                    R.drawable.ic_transparency, // icon never shows up?? (tested on AOSP ROMs)
                                    getString(R.string.transparency),
                                    PendingIntent.getService(
                                        this,
                                        notificationId + 3,
                                        Intent(this, LibrePodsService::class.java).apply {
                                            action = LibrePodsIntents.ACTION_SET_ANC_MODE
                                            putExtra(LibrePodsIntents.Extras.MAC_ADDRESS, device.macAddress.toString())
                                            putExtra(LibrePodsIntents.Extras.ANC_MODE, 3)
                                        },
                                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                    ),
                                )
                                .addAction(
                                    R.drawable.ic_adaptive,
                                    getString(R.string.adaptive),
                                    PendingIntent.getService(
                                        this,
                                        notificationId + 4,
                                        Intent(this, LibrePodsService::class.java).apply {
                                            action = LibrePodsIntents.ACTION_SET_ANC_MODE
                                            putExtra(LibrePodsIntents.Extras.MAC_ADDRESS, device.macAddress.toString())
                                            putExtra(LibrePodsIntents.Extras.ANC_MODE, 4)
                                        },
                                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                    ),
                                )
                                .addAction(
                                    R.drawable.ic_noise_cancellation,
                                    getString(R.string.noise_cancellation),
                                    PendingIntent.getService(
                                        this,
                                        notificationId + 2,
                                        Intent(this, LibrePodsService::class.java).apply {
                                            action = LibrePodsIntents.ACTION_SET_ANC_MODE
                                            putExtra(LibrePodsIntents.Extras.MAC_ADDRESS, device.macAddress.toString())
                                            putExtra(LibrePodsIntents.Extras.ANC_MODE, 2)
                                        },
                                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                    ),
                                )
                        }
                    } else {
                        updatedNotificationBuilder.addAction(
                            R.drawable.ic_power,
                            getString(R.string.connect),
                            PendingIntent.getService(
                                this,
                                notificationId + 5,
                                Intent(this, LibrePodsService::class.java).apply {
                                    action = LibrePodsIntents.ACTION_CONNECT
                                    putExtra(LibrePodsIntents.Extras.MAC_ADDRESS, device.macAddress.toString())
                                },
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )
                        )
                    }

                    val updatedNotification = updatedNotificationBuilder.build()

                    notificationManager.notify(notificationId, updatedNotification)
                }
            }

        } else {
            notificationManager.cancel(notificationId)
        }
    }

    fun startForegroundNotification() {
        val disconnectedNotificationChannel = NotificationChannel(
            "foreground_service_status",
            getString(R.string.foreground_service_status),
            NotificationManager.IMPORTANCE_NONE
        )

        val hrmAlertChannel = NotificationChannel(
            "hrm_alert",
            getString(R.string.heart_rate_alert),
            NotificationManager.IMPORTANCE_HIGH
        )

        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(disconnectedNotificationChannel)
        notificationManager.createNotificationChannel(hrmAlertChannel)

        // Low battery was a notification before it became an alert around the camera
        notificationManager.deleteNotificationChannel(CHANNEL_LOW_BATTERY)

        // Android keeps the importance and sound of a channel from the first time on. Only the user can change them.
        val fullyChargedChannel = NotificationChannel(
            CHANNEL_FULLY_CHARGED,
            getString(R.string.fully_charged),
            NotificationManager.IMPORTANCE_LOW
        )
        notificationManager.createNotificationChannel(fullyChargedChannel)

        val notificationSettingsIntent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, "foreground_service_status")
        }

        val pendingIntentNotifDisable = PendingIntent.getActivity(
            this,
            0,
            notificationSettingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, "foreground_service_status")
            .setSmallIcon(R.drawable.ic_airpods).setContentTitle(getString(R.string.service_running))
            .setContentText(getString(R.string.foreground_notification_description))
            .setContentIntent(pendingIntentNotifDisable).setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW).setOngoing(true).build()

        try {
            startForeground(1, notification)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /** A level that isn't current is dimmed and has no ring. */
    private fun RemoteViews.showLevel(textId: Int, ringId: Int, battery: Battery?) {
        val isCurrent = battery?.isCurrent == true
        setTextViewText(textId, battery?.takeIf { isCurrent || it.level > 0 }?.let { "${it.level}%" } ?: "")
        setTextColor(textId, if (isCurrent) Color.WHITE else Color.argb(0x66, 0xFF, 0xFF, 0xFF))
        setProgressBar(ringId, 100, if (isCurrent) battery.level else 0, false)
    }

    fun updateWidgets() {
        // TODO: Room
        val widgetMobileBatteryEnabled = getSharedPreferences(
            "settings",
            MODE_PRIVATE
        ).getBoolean("show_phone_battery_in_widget", false)

        val appWidgetManager = AppWidgetManager.getInstance(this)
        val componentName = ComponentName(this, BatteryWidget::class.java)
        val widgetIds = appWidgetManager.getAppWidgetIds(componentName)

        val remoteViews = RemoteViews(packageName, R.layout.battery_widget).also { it ->
            val openActivityIntent = PendingIntent.getActivity(
                this,
                0,
                MainActivity.airPodsIntent(this),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            it.setOnClickPendingIntent(R.id.battery_widget, openActivityIntent)

            // TODO: device-specific widgets
            val pairs = devices.value.values.filterIsInstance<AppleDevice>()
            val device = pairs.firstOrNull { pair -> pair.state.value.battery.any { it.isCurrent && it.level > 0 } }
                ?: pairs.firstOrNull { pair -> pair.state.value.battery.any { it.level > 0 } }

            Log.d(TAG, "picked device: ${device?.macAddress?.toRedactedString()} for widget update")

            val leftBattery =
                device?.state?.value?.battery?.find { it.component == BatteryComponent.LEFT }
            val rightBattery =
                device?.state?.value?.battery?.find { it.component == BatteryComponent.RIGHT }
            val caseBattery =
                device?.state?.value?.battery?.find { it.component == BatteryComponent.CASE }

            it.showLevel(R.id.left_battery_widget, R.id.left_battery_progress, leftBattery)
            it.setViewVisibility(
                R.id.left_charging_icon,
                if (leftBattery?.status == BatteryStatus.CHARGING || leftBattery?.status == BatteryStatus.OPTIMIZED_CHARGING) View.VISIBLE else View.GONE
            )

            it.showLevel(R.id.right_battery_widget, R.id.right_battery_progress, rightBattery)
            it.setViewVisibility(
                R.id.right_charging_icon,
                if (rightBattery?.status == BatteryStatus.CHARGING || rightBattery?.status == BatteryStatus.OPTIMIZED_CHARGING) View.VISIBLE else View.GONE
            )

            it.showLevel(R.id.case_battery_widget, R.id.case_battery_progress, caseBattery)
            it.setViewVisibility(
                R.id.case_charging_icon,
                if (caseBattery?.status == BatteryStatus.CHARGING || caseBattery?.status == BatteryStatus.OPTIMIZED_CHARGING) View.VISIBLE else View.GONE
            )

            it.setViewVisibility(
                R.id.phone_battery_widget_container,
                if (widgetMobileBatteryEnabled) View.VISIBLE else View.GONE
            )
            if (widgetMobileBatteryEnabled) {
                val batteryManager = getSystemService(BatteryManager::class.java)
                val batteryLevel =
                    batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                val charging =
                    batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) == BatteryManager.BATTERY_STATUS_CHARGING
                it.setTextViewText(
                    R.id.phone_battery_widget, "$batteryLevel%"
                )
                it.setViewVisibility(
                    R.id.phone_charging_icon, if (charging) View.VISIBLE else View.GONE
                )
                it.setProgressBar(
                    R.id.phone_battery_progress, 100, batteryLevel, false
                )
            }
        }
        appWidgetManager.updateAppWidget(widgetIds, remoteViews)

        val noiseControlIds = appWidgetManager.getAppWidgetIds(
            ComponentName(this, NoiseControlWidget::class.java)
        )
        if (noiseControlIds.isNotEmpty()) {
            NoiseControlWidget.updateAppWidgets(this, appWidgetManager, noiseControlIds)
        }
    }

    /** Nothing holds the handover anymore, so the phone's sound goes back to the AirPods. No claim is needed. */
    private fun endHandover(device: Device<*, *, *>, why: String = "no other device has them anymore") {
        Log.i(TAG, "Smart Routing: ending the handover of ${device.macAddress.toRedactedString()}: $why")
        audioYieldedToOtherDevice.remove(device.macAddress)
        reportAudioCategorySoon()
        speakerVolumeJob?.cancel()
        clearYieldedAudioStrategies()
        restoreSpeakerAfterTakeover(airPodsComing = isAudioConnected(device.bluetoothDevice) == true)
        (device as? AppleDevice)?.let { alerts?.checkConnected(it) }
        if (isAudioConnected(device.bluetoothDevice) == true && !hasActiveA2dpDevice()) {
            setActiveAudioDevice(device.bluetoothDevice)
        }
    }

    /**
     * A bud going in reconnects audio only if this phone had the AirPods before they came out (LibrePods released
     * the audio then, or it's still connected), or if the AirPods are connected to no device and the "Connect when
     * no other device is connected" rule is on. Otherwise a put-in seen over BLE while a Mac had them connected this
     * phone, bypassing the connection rules.
     */
    private fun shouldReconnectOnPutIn(device: Device<*, *, *>): Boolean {
        if (reconnectsOnPutIn(device)) return true
        val accessoryState = (device as? AppleDevice)?.state?.value?.state
        Log.i(TAG, "Bud went in, but this phone didn't have ${device.macAddress.toRedactedString()} (AirPods: $accessoryState); leaving it to the connection rules")
        return false
    }

    private fun reconnectsOnPutIn(device: Device<*, *, *>): Boolean {
        if (device.macAddress in audioReleasedByLibrePods) return true
        if (isAudioConnected(device.bluetoothDevice) != false) return true
        val apple = device as? AppleDevice ?: return true
        return apple.state.value.state == AccessoryState.Disconnected &&
            apple.settings.value.alwaysConnectWhenAccessoryDisconnected
    }

    private fun processComponentStateChange(
        device: Device<*, *, *>,
        previousComponentState: Set<DeviceComponentState>,
        newComponentState: Set<DeviceComponentState>,
        disconnectWhenNotWearing: Boolean
    ) {
        val old = earPresenceOf(previousComponentState)
        val new = earPresenceOf(newComponentState)
        if (old == new) return

        // The state starts empty (unknown) and is never reset to empty, so an empty previous state is the first
        // reading after LibrePods started, not a bud going in. Treating it as one connected audio right after a
        // reboot, ignoring the connection rules, while a Mac was playing on the AirPods (2026-12-05 15:25).
        if (previousComponentState.isEmpty()) {
            Log.d(TAG, "earPresence: first reading $new for ${device.macAddress.toRedactedString()}; not a put-in")
            return
        }

        Log.d(TAG, "earPresence: $old -> $new")

        // Before the put-in rules, which then find the profiles as after any link that ended
        if (new != EarPresence.NONE) (device as? AppleDevice)?.let { endBlockAtPutIn(it) }

        if (old == EarPresence.NONE) {
            val audioHere = isAudioConnected(device.bluetoothDevice) == true
            updateSpot(device.macAddress) {
                it.putIn(SystemClock.elapsedRealtime(), MediaController.iPausedTheMedia, audioHere)
            }
            if (device is AppleDevice && ownSpots[device.macAddress]?.droppedAtPutIn() == true) {
                rejoinAfterDrop(device)
                return
            }
        }

        if (new == EarPresence.NONE && appDataRepository.settings.value.islandSettings.keepCompactVisible) {
            islandWindow.close()
        }

        var justEnabledA2dp = false

        // Read before the code below changes them
        val audioConnected = isAudioConnected(device.bluetoothDevice)
        var yielded = device.macAddress in audioYieldedToOtherDevice
        val handedOver = isHandedOver(
            yielded,
            (device as? AppleDevice)?.state?.value?.connectedDevices.orEmpty().map { it.macAddress.value },
            getLocalBluetoothMac()
        )
        val accessoryState = (device as? AppleDevice)?.state?.value?.state ?: AccessoryState.Unknown
        if (new == EarPresence.NONE) {
            MediaController.endSpeaking(device.macAddress.value, "both out")
            ownSpots.compute(device.macAddress) { _, spot ->
                (spot ?: OwnSpot()).budsOut(SystemClock.elapsedRealtime(), audioHere = audioConnected != false, handedOver = handedOver)
            }
        }
        val reconnectPending = pendingA2dpReceivers.containsKey(device.macAddress) || device.macAddress in droppedRejoins
        fun earMedia() = earDetectionMedia(audioConnected, yielded, justEnabledA2dp || reconnectPending, accessoryState)

        // The other device left while the buds were out: nothing holds the handover anymore
        if (old == EarPresence.NONE && yielded && !handedOver) {
            endHandover(device)
            yielded = false
        }

        when {
            old == EarPresence.NONE -> {
                val rejoin = rejoinAtPutIn(device)
                val advertByte = (device as? AppleDevice)?.state?.value?.advertByte?.let { "0x%02x".format(it) }
                val endedBlock = blocksEndedAtPutIn.remove(device.macAddress)
                    ?.let { SystemClock.elapsedRealtime() - it < PUT_IN_AFTER_BLOCK_MS } == true
                val afterBlock = connectsAfterBlock(endedBlock, isLinked(device.bluetoothDevice), accessoryState)
                Log.i(TAG, "Bud went in: ${device.macAddress.toRedactedString()} (AirPods: $accessoryState, advert byte $advertByte, rejoin: $rejoin, connects after a block: $afterBlock)")
                // Both buds were out. Past the limit nothing presses play; forgetting the pause at this first bud also
                // keeps the second one from counting as "one stayed in".
                val spot = ownSpots[device.macAddress]
                val now = SystemClock.elapsedRealtime()
                val resumes = if (rejoin == PutInRejoin.NORMAL) spot?.mayResumeAfterRejoin(now) == true else spot?.withinResumeLimit(now) == true
                val claimOnly = claimsWithoutPlaying(rejoin, MediaController.iPausedTheMedia, resumes, spot?.usedElsewhere == true)
                if (!resumes && MediaController.iPausedTheMedia) {
                    Log.i(TAG, "Out for too long, or another device used the AirPods since; not resuming")
                    MediaController.iPausedTheMedia = false
                }
                if (handedOver) {
                    // Connecting audio here makes Android switch the phone to the AirPods, and the next notification
                    // sound then takes them from the device that is using them.
                    Log.d(TAG, "Bud went in while ${device.macAddress.toRedactedString()} is handed over to another device; leaving the phone as it is")
                } else if (rejoin == PutInRejoin.NOT_OURS && device.macAddress !in audioReleasedByLibrePods &&
                    (device.macAddress in audioDisconnectingDevices || pendingAudioReleaseChecks.containsKey(device.macAddress))
                ) {
                    Log.d(
                        TAG,
                        "Audio for ${device.macAddress.toRedactedString()} is disconnecting externally; skipping ear-detection audio reconnect"
                    )
                } else if (isAutoConnectPaused(device.macAddress, "ear detection")) {
                    // Disconnected manually; wait for the user to connect again.
                } else if (rejoin == PutInRejoin.BOTH_SPOTS_TAKEN) {
                    Log.i(TAG, "Not rejoining ${device.macAddress.toRedactedString()}: both of their places are taken (AirPods: $accessoryState, advert byte $advertByte)")
                } else if (rejoin == PutInRejoin.NOT_OURS && !afterBlock && !shouldReconnectOnPutIn(device)) {
                    // The phone didn't have the AirPods; the connection rules decide.
                } else {
                    // Only here: the "connected" island showed on every put-in, also when the phone wasn't
                    // connected and stayed that way (a bud going in while a Mac had the AirPods).
                    if (rejoin == PutInRejoin.HANDED_OVER) {
                        // Before A2DP and HFP come up, or Android moves the phone's sound onto the AirPods and the
                        // next notification takes them from the device that is playing
                        Log.i(TAG, "Another device is playing on ${device.macAddress.toRedactedString()}; rejoining with the phone's sound left where it is")
                        audioYieldedToOtherDevice.add(device.macAddress)
                        yielded = true
                        yieldStrategiesToSpeaker()
                        // Muted like any handover, unless the phone is playing something on it right now
                        if (!MediaController.getMusicActive()) scheduleMuteSpeakerWhileYielded()
                        serviceCoroutineScope.launch {
                            delay(REJOIN_AUDIO_TIMEOUT_MS)
                            if (device.macAddress in audioYieldedToOtherDevice && isAudioConnected(device.bluetoothDevice) == false) {
                                cancelPendingA2dpReceiver(device.macAddress)
                                endHandover(device, "rejoining them failed")
                            }
                        }
                    } else {
                        showIsland(
                            device = device,
                            type = IslandType.CONNECTED
                        )
                        Log.i(TAG, "User put in at least one component, showing island.")
                        if (claimOnly && device is AppleDevice) claimWithoutPlaying(device)
                    }
                    Log.d(
                        TAG,
                        "User put in at least one component, enabling audio for device ${device.macAddress.toRedactedString()}"
                    )
                    // If A2DP isn't up yet (e.g. we released it when the buds came out),
                    // playing now would start on the phone speaker until A2DP connects.
                    // In that case only the waitForA2dpConnection callback below sends play.
                    val a2dpAlreadyConnected = try {
                        a2dpProxy?.getConnectionState(device.bluetoothDevice) == BluetoothProfile.STATE_CONNECTED
                    } catch (_: Exception) {
                        false
                    }
                    (device as? AppleDevice)?.let { endHold(it, "a bud went in") }
                    noteAudioRequest(device.macAddress)
                    allowAudio(device)
                    device.connectA2dp()
                    justEnabledA2dp = true

                    cancelPendingA2dpReceiver(device.macAddress)
                    pendingA2dpReceivers[device.macAddress] = device.waitForA2dpConnection(this) {
                        pendingA2dpReceivers.remove(device.macAddress)
                        // A2DP CONNECTED arrives ~250-400 ms before AudioPolicy moves media
                        // off the speaker; wait for the route (max 1.5 s) so play doesn't blip.
                        serviceCoroutineScope.launch(Dispatchers.Main) {
                            var waitedMs = 0
                            while (isMediaRoutedToSpeaker() && waitedMs < 1_500) {
                                delay(50)
                                waitedMs += 50
                            }
                            Log.d(TAG, "A2DP connected; sending deferred play after ${waitedMs}ms route wait")
                            // The AirPods can have gone to another device while A2DP was connecting
                            if (device.macAddress in audioYieldedToOtherDevice) MediaController.iPausedTheMedia = false
                            val resumesAfterRejoin = rejoin == PutInRejoin.NORMAL && MediaController.iPausedTheMedia
                            MediaController.sendPlay()
                            MediaController.iPausedTheMedia = false
                            if (resumesAfterRejoin) claimAfterRejoin(device)
                        }
                    }

                    if (MediaController.getMusicActive()) {
                        MediaController.userPlayedTheMedia = true
                    }
                    if (new == EarPresence.PARTIAL && a2dpAlreadyConnected && earMedia() == EarDetectionMedia.FOLLOW) {
                        MediaController.sendPlay()
                        MediaController.iPausedTheMedia = false
                    } else if (new == EarPresence.PARTIAL) {
                        Log.d(TAG, "A2DP not connected yet; deferring play until it connects")
                    }
                }
            }

            new == EarPresence.NONE -> {
                cancelPendingA2dpReceiver(device.macAddress)
                // Without the AirPods' audio this would pause the phone's speaker while a Mac has them
                if (earMedia() == EarDetectionMedia.FOLLOW) MediaController.sendPause(force = true)
                if (handedOver) {
                    // The profiles can be connected without carrying anything: releasing them dropped the handover,
                    // and the next put-in connected the phone again.
                    Log.d(TAG, "All components out of ${device.macAddress.toRedactedString()} while it's handed over to another device; releasing nothing")
                } else if (disconnectWhenNotWearing && isAudioConnected(device.bluetoothDevice) == false) {
                    // Ear state also arrives over BLE while another device has the AirPods. Marking audio as
                    // released here made the next put-in connect this phone, which never had them.
                    Log.d(TAG, "All components out of ${device.macAddress.toRedactedString()}, but this phone has no audio connection to them; nothing to release")
                } else if (disconnectWhenNotWearing) {
                    Log.d(
                        TAG,
                        "Disconnecting audio for device ${device.macAddress.toRedactedString()} because user took out all components and disconnectWhenNotWearing is true"
                    )
                    audioYieldedToOtherDevice.remove(device.macAddress)
                    clearYieldedAudioStrategies()
                    releaseAudio(device)
                    // After the mark: this phone then says it has given them up
                    reportAudioCategorySoon()
                    airPodsExpectedUntil = 0L
                    scheduleRestoreSpeakerVolume()
                }
            }
        }

        val media = earMedia()
        // Kept, an old pause started that video at the next put-in this phone did have the AirPods for, hours later
        if (media == EarDetectionMedia.FORGET) MediaController.iPausedTheMedia = false
        if (media != EarDetectionMedia.FOLLOW) {
            Log.d(TAG, "earPresence: this phone doesn't have the audio of ${device.macAddress.toRedactedString()} (yielded=$yielded, AirPods: $accessoryState); leaving media alone ($media)")
        }

        when {
            new == EarPresence.FULL -> {
                Log.d("AirPodsParser", "User put in all components.")
                MediaController.userPlayedTheMedia = false
                if (!justEnabledA2dp && media == EarDetectionMedia.FOLLOW) {
                    MediaController.sendPlay()
                    MediaController.iPausedTheMedia = false
                }
            }

            old == EarPresence.FULL -> {
                Log.d("AirPodsParser", "User took one out.")
                MediaController.userPlayedTheMedia = false
                if (new == EarPresence.PARTIAL && media == EarDetectionMedia.FOLLOW) {
                    MediaController.sendPause()
                }
            }
        }
    }

    private fun showHeartRateAlert(average: Int) {
        val notification = NotificationCompat.Builder(this, "hrm_alert")
            .setSmallIcon(R.drawable.ic_pulse_alert)
            .setContentTitle(getString(R.string.high_heart_rate))
            .setContentText(getString(R.string.high_heart_rate_notification_text, average))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(999, notification)
    }

    private val colorOsBatteryResendJobs = ConcurrentHashMap<MacAddress, Job>()

    /**
     * ColorOS clears a headset's status-bar battery whenever one of its audio profiles connects or
     * drops, and the AirPods drop HFP every ~50 s while another device has them (2026-12-14 14:11).
     * The levels only came back on the next battery change, so the bar was gone most of the time.
     * Send them again once the profile change has settled.
     */
    private fun scheduleColorOsBatteryResend(mac: MacAddress) {
        colorOsBatteryResendJobs.remove(mac)?.cancel()
        colorOsBatteryResendJobs[mac] = serviceCoroutineScope.launch {
            delay(COLOROS_BATTERY_RESEND_DELAY_MS)
            colorOsBatteryResendJobs.remove(mac)
            val device = devices.value[mac] as? AppleDevice ?: return@launch
            if (device.connectionState.value != ConnectionState.CONNECTED) return@launch
            broadcastColorOsBattery(device)
        }
    }

    private fun broadcastColorOsBattery(device: AppleDevice, disconnected: Boolean = false) {
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val payload = if (disconnected) {
            intArrayOf(-1, -1, -1, 4, 4, 4)
        } else {
            val batteries = device.state.value.battery
            if (batteries.isEmpty()) return
            val left = batteries.find { it.component == BatteryComponent.LEFT }
            val right = batteries.find { it.component == BatteryComponent.RIGHT }
            val caseBat = batteries.find { it.component == BatteryComponent.CASE }

            fun level(b: me.kavishdevar.librepods.core.devices.Battery?): Int =
                if (b != null && b.status != BatteryStatus.DISCONNECTED && b.level in 0..100) b.level else -1

            fun status(b: me.kavishdevar.librepods.core.devices.Battery?): Int = when (b?.status) {
                BatteryStatus.CHARGING, BatteryStatus.OPTIMIZED_CHARGING -> 1
                BatteryStatus.NOT_CHARGING -> 2
                else -> 4
            }

            intArrayOf(
                level(left),
                level(right),
                level(caseBat),
                status(left),
                status(right),
                status(caseBat)
            )
        }

        try {
            sendBroadcast(
                Intent(ACTION_INJECT_COLOROS_BATTERY).apply {
                    setPackage("com.android.bluetooth")
                    putExtra(EXTRA_COLOROS_BATTERY_MAC, device.macAddress.value)
                    putExtra(EXTRA_COLOROS_BATTERY_ARRAY, payload)
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to broadcast ColorOS battery update", e)
        }
    }

    // TODO: Shizuku
    private fun setAppleBluetoothMetadata(
        @Suppress("unused") device: AppleDevice
    ) {
        /* val macAddress = device.macAddress.value
        val metadata = device.metadata.value
        val spec = AirPodsSpecs.getSpec(metadata.model)

        shizuku.setMetadata(
            macAddress,
            BluetoothMetadata.METADATA_MAIN_ICON,
            resToUri(spec.primaryImageRes).toString().toByteArray()
        )
        shizuku.setMetadata(
            macAddress, BluetoothMetadata.METADATA_MODEL_NAME, metadata.modelNumber.toByteArray()
        )
        shizuku.setMetadata(
            macAddress,
            BluetoothMetadata.METADATA_DEVICE_TYPE,
            BluetoothMetadata.DEVICE_TYPE_UNTETHERED_HEADSET.toByteArray()
        )
        spec.caseImageRes?.let {
            shizuku.setMetadata(
                macAddress,
                BluetoothMetadata.METADATA_UNTETHERED_CASE_ICON,
                resToUri(it).toString().toByteArray()
            )
        }
//        shizuku.setMetadata(
//            macAddress,
//            BluetoothMetadata.METADATA_UNTETHERED_RIGHT_ICON,
//            resToUri(spec.components.find { it.type == DeviceComponent.RIGHT }.imageRes).toString().toByteArray()
//        )
//        shizuku.setMetadata(
//            macAddress,
//            BluetoothMetadata.METADATA_UNTETHERED_LEFT_ICON,
//            resToUri(spec.components.find { it.type == DeviceComponent.LEFT }.imageRes).toString().toByteArray()
//        )
        shizuku.setMetadata(
            macAddress,
            BluetoothMetadata.METADATA_MANUFACTURER_NAME,
            metadata.manufacturer.toByteArray()
        )
        shizuku.setMetadata(
            macAddress, BluetoothMetadata.METADATA_COMPANION_APP, "me.kavishdevar.librepods".toByteArray()
        )
        shizuku.setMetadata(
            macAddress,
            BluetoothMetadata.METADATA_UNTETHERED_CASE_LOW_BATTERY_THRESHOLD,
            "20".toByteArray()
        )
        shizuku.setMetadata(
            macAddress,
            BluetoothMetadata.METADATA_UNTETHERED_LEFT_LOW_BATTERY_THRESHOLD,
            "20".toByteArray()
        )
        shizuku.setMetadata(
            macAddress,
            BluetoothMetadata.METADATA_UNTETHERED_RIGHT_LOW_BATTERY_THRESHOLD,
            "20".toByteArray()
        )
        Log.d(TAG, "Metadata set for apple device ${device.macAddress.toRedactedString()}")
     */
    }
}

// TODO: move out of this file
private enum class EarPresence { NONE, PARTIAL, FULL }

private fun earPresenceOf(components: Set<DeviceComponentState>): EarPresence {
    if (components.isEmpty()) return EarPresence.NONE
    val inEarCount = components.count { it.status == ComponentStatus.IN_EAR }
    return when (inEarCount) {
        0 -> EarPresence.NONE
        components.size -> EarPresence.FULL
        else -> EarPresence.PARTIAL
    }
}

/** A shortcut's connect and LibrePods' disconnects go through the service, which may be holding the audio back. */
fun AppleDevice.connectByUser() {
    val service = LibrePodsService.instance
    if (service != null) service.userConnects(this) else connect()
}

fun AppleDevice.disconnectByUser() {
    val service = LibrePodsService.instance
    if (service != null) service.userDisconnects(this) else disconnect()
}
