package me.kavishdevar.librepods.services

import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AppleDevice
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Research (branch research/hires-mic): AirPods hi-res mic as the system microphone.
 *
 * Armed (dynamic AudioPolicy that hands every MIC-type recorder our injected audio) only while
 * the feature is enabled, the AirPods are connected and at least one bud is in an ear; otherwise
 * apps get the phone's own mic.
 *
 * The injector's remote-submix input only exists while the injector AudioTrack is playing: after
 * ~0.5 s without data AudioFlinger drops the track for underrun, APM calls stopOutput() and marks
 * AUDIO_DEVICE_IN_REMOTE_SUBMIX unavailable, so recorders fall back to the built-in mic (seen on
 * device 2026-11-27 22:27). Keeping the track fed all the time would hold an audio wakelock, so the
 * track stays idle while armed. When any MIC-type recorder starts (AudioRecordingCallback), we start
 * the AACP 0x58 stream but only start the track once the first AirPods audio is decoded (~1 s):
 * until then the recorder keeps the phone mic instead of getting silence, and if the AirPods never
 * deliver it simply stays there. APM then re-routes active recorders to the now-available submix;
 * after that, gaps are filled with silence so the submix input doesn't disappear mid-recording. With silent start
 * ([KEY_SILENT_START]) plain recordings get silence right away instead. The stream keeps running for the linger
 * time ([KEY_LINGER_S]) after the last recorder stops. After STOP, [A2dpStreamRestart] suspends and resumes A2DP instead of upstream's disconnect.
 */
class HiResMicManager(private val context: Context) {
    companion object {
        private const val TAG = "HiResMic"
        const val PREFS = "hires_mic"
        const val KEY_ENABLED = "enabled"
        /** true: only recordings whose Bluetooth-mic request the module redirected get the hi-res mic. */
        const val KEY_ONLY_BT_APPS = "only_bt_apps"
        /** Experimental: keep app calls on A2DP with the hi-res mic (module blocks their SCO). Off by default. */
        const val KEY_VOIP = "voip"
        /** DeepFilterNet3 noise suppression on the hi-res mic. Off by default. */
        const val KEY_NOISE_REDUCTION = "noise_reduction"
        /**
         * Plain recordings start on our submix with silence until the AirPods' audio arrives, so they never switch
         * mics mid-sentence (the switch reopens the app's input: a gap and an audible jump). The first ~0.2–0.5 s is
         * silent, as on an iPhone. Off: the phone mic covers that moment, then the recording switches. On by default.
         */
        const val KEY_SILENT_START = "silent_start"
        /** How long the AirPods' mic keeps running after the last recording ends, in seconds (0–60). Default 0. */
        const val KEY_LINGER_S = "linger_s"
        const val MAX_LINGER_S = 60
        /**
         * Instead of the linger time, stop once no app has played audio for [QUIET_MS], or after [KEY_QUIET_MAX_S]
         * seconds at the latest. Stopping restarts A2DP 0.8 s later (400 ms of silence), which with a 0 s linger
         * muted 1.1 s of Gemini's spoken reply (2026-12-05 19:45:56). On by default: Android itself closes the
         * Bluetooth call link as soon as an app lets go of it, so the gap is unavoidable, but this moves it to
         * a moment when nothing is playing.
         */
        const val KEY_WAIT_FOR_QUIET = "wait_for_quiet"
        const val DEFAULT_WAIT_FOR_QUIET = true
        const val KEY_QUIET_MAX_S = "quiet_max_s"
        const val MIN_QUIET_MAX_S = 5
        const val DEFAULT_QUIET_MAX_S = 10
        const val MAX_QUIET_MAX_S = 60
        private const val QUIET_MS = 1_000L
        private const val PLAYER_STATE_STARTED = 2  // AudioPlaybackConfiguration.PLAYER_STATE_STARTED (system API)
        // Set while Conversation Awareness is off because of the stream, so it's restored even if the app dies.
        private const val KEY_CA_PAUSED = "ca_paused_by_stream"
        private const val REDIRECT_WINDOW_MS = 10_000L
        private const val SAMPLE_RATE = 64_000
        // The remote submix only takes up to 48 kHz; at 64 kHz it fell back to 8 kHz (phone-call bandwidth).
        private const val INJECT_RATE = 48_000
        private const val STALL_MS = 2_000L
        private const val START_DELAY_MS = 600L
        // A2dpStreamRestart's suspend/resume after a STOP is over by then (800 ms + 400 ms gap).
        private const val A2DP_RESTART_DONE_MS = 1_300L
        private const val MAX_RESTARTS = 3
        private val ELD_ASC = byteArrayOf(0xF8.toByte(), 0xE6.toByte(), 0x30, 0x00)
        private const val RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET = 2
        private const val ROUTE_FLAG_LOOP_BACK = 2
        // Sources of plain recordings (voice messages, recorder and camera apps). Assistants (VOICE_RECOGNITION) and
        // calls (VOICE_COMMUNICATION) may open the call link right after their recorder starts; these don't.
        private val PLAIN_SOURCES = setOf(
            MediaRecorder.AudioSource.DEFAULT, MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.CAMCORDER,
            MediaRecorder.AudioSource.UNPROCESSED
        )
        private val PRESETS = setOf(
            MediaRecorder.AudioSource.DEFAULT, MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.CAMCORDER, MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, MediaRecorder.AudioSource.UNPROCESSED
        )
        private const val POLL_MS = 10L
        // Only pad real outages. AUs arrive in bursts, so padding short gaps chops speech
        // ("robotic" voice, 28 dropouts/s in Standard recording 16). AudioFlinger drops an
        // underrunning track after ~500 ms, so padding after 150 ms is early enough.
    }

    private val am = context.getSystemService(AudioManager::class.java)
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val main = Handler(Looper.getMainLooper())

    // Inputs
    private var device: AppleDevice? = null
    private var worn = false
    private var enabled = prefs.getBoolean(KEY_ENABLED, false)
    @Volatile private var onlyBtApps = prefs.getBoolean(KEY_ONLY_BT_APPS, true)
    @Volatile private var voip = prefs.getBoolean(KEY_VOIP, false)
    @Volatile private var noiseReduction = prefs.getBoolean(KEY_NOISE_REDUCTION, false)
    @Volatile private var silentStart = prefs.getBoolean(KEY_SILENT_START, true)
    // An app call whose call link the module blocked: allowed to use the hi-res mic in MODE_IN_COMMUNICATION.
    @Volatile private var voipCall = false
    // Set when the module refuses an app's Bluetooth-mic request; the next recording gets the hi-res mic.
    @Volatile private var redirectedAt = 0L
    // When the last STOP was sent: A2dpStreamRestart suspends A2DP 0.8–1.2 s later, so don't START into that.
    @Volatile private var stoppedAt = 0L
    @Volatile private var redirectSession = false

    // Armed state
    private var policy: Any? = null
    private var track: AudioTrack? = null
    private var callbackRegistered = false

    // Stream state
    private var streaming = false
    private var stopJob: Job? = null
    private var startJob: Job? = null
    private var collectJob: Job? = null
    private var worker: Thread? = null
    @Volatile private var workerRunning = false
    @Volatile private var lastAuAt = 0L
    private var restarts = 0
    private val queue = LinkedBlockingQueue<ByteArray>(1024)

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == KEY_ONLY_BT_APPS) {
            onlyBtApps = p.getBoolean(KEY_ONLY_BT_APPS, true)
            Log.i(TAG, "onlyBtApps=$onlyBtApps")
        }
        if (key == KEY_ENABLED) {
            enabled = p.getBoolean(KEY_ENABLED, false)
            Log.i(TAG, "enabled=$enabled")
            reconcile()
        }
        if (key == KEY_NOISE_REDUCTION) {
            noiseReduction = p.getBoolean(KEY_NOISE_REDUCTION, false)
            Log.i(TAG, "noiseReduction=$noiseReduction")
        }
        if (key == KEY_SILENT_START) {
            silentStart = p.getBoolean(KEY_SILENT_START, true)
            Log.i(TAG, "silentStart=$silentStart")
        }
        if (key == KEY_VOIP) {
            voip = p.getBoolean(KEY_VOIP, false)
            Log.i(TAG, "voip=$voip")
            reconcile()
        }
    }

    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            onRecorders(configs)
        }
    }

    // Calls: once Android opens the Bluetooth call link (HFP/SCO) the AirPods ignore the 0x58 stream,
    // and 0x58 START/STOP sent during a call was followed by the AirPods dropping the whole connection
    // when the next call opened SCO (2026-12-02 17:49). So stay disarmed while a call is set up.
    private val modeListener = AudioManager.OnModeChangedListener { mode ->
        if (mode == AudioManager.MODE_NORMAL && voipCall) {
            voipCall = false
            Log.i(TAG, "app call ended")
            // Conversation Awareness stayed off for the whole call; bring it back now, not after the linger.
            resumeConversationAwareness(device)
        }
        if (!voipCall && appCallOnA2dp()) startVoipCall("call mode with the AirPods' A2DP link as call device")
        reconcile()
    }

    /**
     * An app call the module keeps on A2DP: AudioService then reports the AirPods' A2DP link as the communication
     * device, which it never does otherwise (A2DP isn't a valid call device). Checked here too because the module's
     * broadcast can be late: right after a boot it waited 77 s behind a stuck boot broadcast (2026-12-02 22:44), so most
     * of that call used the phone mic.
     */
    private fun appCallOnA2dp(): Boolean =
        enabled && voip && am.mode == AudioManager.MODE_IN_COMMUNICATION &&
            am.communicationDevice?.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP

    /** The app call left the AirPods (earpiece or speaker): the phone mic takes over, like with Bluetooth headphones. */
    @Synchronized
    private fun endVoipCall(why: String) {
        if (!voipCall) return
        voipCall = false
        Log.i(TAG, "app call off the AirPods ($why); phone mic")
        resumeConversationAwareness(device)
        reconcile()
    }

    @Synchronized
    private fun startVoipCall(why: String) {
        val first = !voipCall
        voipCall = true
        if (first) Log.i(TAG, "app call on the AirPods over A2DP ($why); giving it the hi-res mic")
        // Off for the whole call (incl. while muted), like during a call on the iPhone.
        device?.let { pauseConversationAwareness(it) }
        // Routing is done by the module (audio policy sees MODE_NORMAL); the render mix couldn't move call
        // audio here because A2DP is offloaded on the primary output (VoipA2dpRoute, kept for reference).
        redirectedAt = System.currentTimeMillis()
        reconcile()
        if (policy != null) onRecorders(am.activeRecordingConfigurations)
    }

    // From the module in system_server: it kept an app call off the AirPods' call link.
    private val voipReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val uid = intent.getIntExtra("uid", -1)
            if (intent.getBooleanExtra("onAirPods", true)) startVoipCall("module, uid $uid")
            else endVoipCall("the call app picked the earpiece or speaker")
        }
    }
    // Only used to notice the start of an app call on the AirPods. Leaving the AirPods comes from the module's
    // broadcast: the call device AudioService dispatches can be stale during a switch (2026-12-02 22:59:13 it said
    // "earpiece" right after the app went speaker -> AirPods, while audio was on A2DP, and the mic fell back to the phone).
    private val commDeviceListener = AudioManager.OnCommunicationDeviceChangedListener {
        if (!voipCall && appCallOnA2dp()) startVoipCall("A2DP link became the call device") else reconcile()
    }

    // Some apps open the Bluetooth call link without a mode change or communication device
    // (Gemini voice, 2026-12-02 18:33: mode 7, SCO opened by the stack); the headset's audio
    // state broadcast is the one signal every path sends, from the moment SCO starts connecting.
    @Volatile private var scoState = BluetoothHeadset.STATE_AUDIO_DISCONNECTED
    private val scoReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val state = intent.getIntExtra(BluetoothHeadset.EXTRA_STATE, BluetoothHeadset.STATE_AUDIO_DISCONNECTED)
            if (state == scoState) return
            scoState = state
            Log.i(TAG, "Bluetooth call link: ${when (state) {
                BluetoothHeadset.STATE_AUDIO_CONNECTING -> "connecting"
                BluetoothHeadset.STATE_AUDIO_CONNECTED -> "connected"
                else -> "disconnected"
            }}")
            reconcile()
        }
    }

    private val redirectReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val uid = intent.getIntExtra("uid", -1)
            Log.i(TAG, "module redirected a Bluetooth-mic request (uid $uid); giving that recording the hi-res mic")
            synchronized(this@HiResMicManager) {
                redirectedAt = System.currentTimeMillis()
                if (policy != null) onRecorders(am.activeRecordingConfigurations)
            }
        }
    }

    // During an app call on the AirPods, every recorder gets the hi-res mic: apps like Nagram close their recorder on
    // mute and open a new one on unmute, long after their one Bluetooth-mic request (2026-12-02 22:17, unmuted after
    // 3.5 min and stayed on the phone mic).
    private fun redirectPending(): Boolean =
        voipCall || redirectSession || System.currentTimeMillis() - redirectedAt < REDIRECT_WINDOW_MS

    fun callActive(): Boolean =
        scoState != BluetoothHeadset.STATE_AUDIO_DISCONNECTED ||
            (am.mode != AudioManager.MODE_NORMAL && !(voipCall && am.mode == AudioManager.MODE_IN_COMMUNICATION)) ||
            am.communicationDevice?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO

    // Also pushed as a broadcast: the module's remote preferences went stale in the Bluetooth process, which kept
    // refusing Gemini's call link after the hi-res mic was turned off (2026-12-05 19:38).
    private var pushedState: Pair<Boolean, Boolean>? = null
    private fun pushModuleState(force: Boolean = false) {
        val state = enabled to (enabled && voip)
        if (!force && state == pushedState) return
        runCatching {
            context.sendBroadcast(
                Intent(me.kavishdevar.librepods.utils.ACTION_HIRES_STATE)
                    .putExtra("blockSco", state.first)
                    .putExtra("voip", state.second)
            )
        }.onSuccess {
            pushedState = state
            Log.i(TAG, "module state pushed: block assistant SCO = ${state.first}, keep app calls on A2DP = ${state.second}")
        }.onFailure { Log.w(TAG, "module state push failed", it) }
    }

    // The module asks when its receiver comes up (Bluetooth or system_server restarted).
    private val stateRequestReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            synchronized(this@HiResMicManager) { pushModuleState(force = true) }
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        am.addOnModeChangedListener(context.mainExecutor, modeListener)
        am.addOnCommunicationDeviceChangedListener(context.mainExecutor, commDeviceListener)
        // Exported: the broadcast comes from the Bluetooth app, which NOT_EXPORTED filters out
        // (seen 18:37:37: AudioService got it, we didn't). The action is a protected broadcast.
        context.registerReceiver(scoReceiver, IntentFilter(BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED), Context.RECEIVER_EXPORTED)
        // Only the Bluetooth app (which holds BLUETOOTH_PRIVILEGED) can send this.
        context.registerReceiver(
            redirectReceiver, IntentFilter(me.kavishdevar.librepods.utils.ACTION_HIRES_SCO_REDIRECTED),
            "android.permission.BLUETOOTH_PRIVILEGED", null, Context.RECEIVER_EXPORTED
        )
        context.registerReceiver(
            stateRequestReceiver, IntentFilter(me.kavishdevar.librepods.utils.ACTION_HIRES_STATE_REQUEST),
            "android.permission.BLUETOOTH_PRIVILEGED", null, Context.RECEIVER_EXPORTED
        )
        pushModuleState(force = true)
        // Sent by system_server, which holds every permission.
        context.registerReceiver(
            voipReceiver, IntentFilter(me.kavishdevar.librepods.utils.ACTION_HIRES_VOIP_SCO_BLOCKED),
            "android.permission.BLUETOOTH_PRIVILEGED", null, Context.RECEIVER_EXPORTED
        )
    }

    fun release() {
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        runCatching { am.removeOnModeChangedListener(modeListener) }
        runCatching { am.removeOnCommunicationDeviceChangedListener(commDeviceListener) }
        runCatching { context.unregisterReceiver(scoReceiver) }
        runCatching { context.unregisterReceiver(redirectReceiver) }
        runCatching { context.unregisterReceiver(voipReceiver) }
        runCatching { context.unregisterReceiver(stateRequestReceiver) }
        synchronized(this) { disarm("service destroyed") }
    }

    /** Called whenever the connected AirPods or their ear state change (null = none connected). */
    @Synchronized
    fun update(device: AppleDevice?, worn: Boolean) {
        if (device === this.device && worn == this.worn) return
        if (device !== this.device && streaming) stopStream("device changed", sendStop = false)
        if (worn != this.worn) restarts = 0
        this.device = device
        this.worn = worn
        Log.i(TAG, "update: connected=${device != null} worn=$worn enabled=$enabled")
        // A previous stream may have ended without restoring it (app killed, link dropped).
        if (device != null && !streaming && prefs.getBoolean(KEY_CA_PAUSED, false)) resumeConversationAwareness(device)
        reconcile()
    }

    // Tell the Xposed module (Bluetooth process) whether to refuse assistant SCO for the AirPods.
    private var syncedBlockSco: Boolean? = null
    private var syncedVoip: Boolean? = null
    private var syncRetryJob: Job? = null
    private fun syncModulePref() {
        pushModuleState()
        val wantVoip = enabled && voip
        if (syncedBlockSco == enabled && syncedVoip == wantVoip) return
        val pref = me.kavishdevar.librepods.data.xposed.XposedRemotePrefImpl()
        if (!pref.isAvailable()) {
            // The Xposed service binds a moment after the app starts; try again shortly.
            if (syncRetryJob?.isActive != true) syncRetryJob = scope.launch {
                repeat(30) {
                    delay(2_000)
                    if (pref.isAvailable()) { synchronized(this@HiResMicManager) { syncModulePref() }; return@launch }
                }
            }
            return
        }
        runCatching {
            pref.putBoolean(me.kavishdevar.librepods.utils.PREF_HIRES_BLOCK_SCO, enabled)
            pref.putBoolean(me.kavishdevar.librepods.utils.PREF_HIRES_VOIP, wantVoip)
        }
            .onSuccess {
                syncedBlockSco = enabled; syncedVoip = wantVoip
                Log.i(TAG, "module: block assistant SCO = $enabled, keep app calls on A2DP = $wantVoip")
            }
            .onFailure { Log.w(TAG, "module pref sync failed", it) }
    }

    @Synchronized
    private fun reconcile() {
        syncModulePref()
        val inCall = callActive()
        val shouldArm = enabled && device != null && worn && !inCall
        if (shouldArm && policy == null) arm()
        if (!shouldArm && policy != null) disarm(
            when {
                !enabled -> "disabled"
                device == null -> "disconnected"
                !worn -> "not worn"
                else -> if (scoState != BluetoothHeadset.STATE_AUDIO_DISCONNECTED) "Bluetooth call link" else "call (mode ${am.mode})"
            }
        )
        if (policy != null) onRecorders(am.activeRecordingConfigurations)
    }

    // --- Arming: route MIC-type recorders to our remote submix --------------------------------

    private fun arm() {
        try {
            val ruleCls = Class.forName("android.media.audiopolicy.AudioMixingRule")
            val ruleBuilderCls = Class.forName("android.media.audiopolicy.AudioMixingRule\$Builder")
            val mixCls = Class.forName("android.media.audiopolicy.AudioMix")
            val mixBuilderCls = Class.forName("android.media.audiopolicy.AudioMix\$Builder")
            val policyCls = Class.forName("android.media.audiopolicy.AudioPolicy")
            val policyBuilderCls = Class.forName("android.media.audiopolicy.AudioPolicy\$Builder")
            val setCapturePreset = AudioAttributes.Builder::class.java.getMethod("setCapturePreset", Int::class.javaPrimitiveType)

            val rb = ruleBuilderCls.getConstructor().newInstance()
            val addMixRule = ruleBuilderCls.getMethod("addMixRule", Int::class.javaPrimitiveType, Any::class.java)
            for (preset in intArrayOf(
                MediaRecorder.AudioSource.DEFAULT, MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.CAMCORDER, MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION, MediaRecorder.AudioSource.UNPROCESSED
            )) {
                val ab = AudioAttributes.Builder()
                setCapturePreset.invoke(ab, preset)
                addMixRule.invoke(rb, RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET, ab.build())
            }
            val rule = ruleBuilderCls.getMethod("build").invoke(rb)
            val format = AudioFormat.Builder()
                .setSampleRate(INJECT_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()
            val mb = mixBuilderCls.getConstructor(ruleCls).newInstance(rule)
            mixBuilderCls.getMethod("setFormat", AudioFormat::class.java).invoke(mb, format)
            mixBuilderCls.getMethod("setRouteFlags", Int::class.javaPrimitiveType).invoke(mb, ROUTE_FLAG_LOOP_BACK)
            val mix = mixBuilderCls.getMethod("build").invoke(mb)
            val pb = policyBuilderCls.getConstructor(Context::class.java).newInstance(context)
            policyBuilderCls.getMethod("addMix", mixCls).invoke(pb, mix)
            val p = policyBuilderCls.getMethod("build").invoke(pb)
            val res = AudioManager::class.java.getMethod("registerAudioPolicy", policyCls).invoke(am, p) as Int
            if (res != 0) {
                Log.e(TAG, "registerAudioPolicy failed: $res")
                return
            }
            policy = p
            track = policyCls.getMethod("createAudioTrackSource", mixCls).invoke(p, mix) as AudioTrack?
            if (!callbackRegistered) {
                am.registerAudioRecordingCallback(recordingCallback, main)
                callbackRegistered = true
            }
            restarts = 0
            Log.i(TAG, "armed: MIC-type recorders now get the AirPods mic (track=${track != null})")
        } catch (t: Throwable) {
            Log.e(TAG, "arm failed", t)
        }
    }

    private fun disarm(reason: String) {
        startJob?.cancel(); startJob = null
        if (streaming) stopStream(reason, sendStop = device != null)
        if (callbackRegistered) {
            runCatching { am.unregisterAudioRecordingCallback(recordingCallback) }
            callbackRegistered = false
        }
        runCatching { track?.stop(); track?.release() }
        track = null
        val p = policy ?: return
        runCatching {
            AudioManager::class.java.getMethod("unregisterAudioPolicy", Class.forName("android.media.audiopolicy.AudioPolicy"))
                .invoke(am, p)
        }.onFailure { Log.e(TAG, "unregister failed", it) }
        policy = null
        Log.i(TAG, "disarmed ($reason): apps use the phone mic again")
    }

    // --- Recorders: start on demand, linger before STOP -------------------------------------

    private fun onRecorders(configs: List<AudioRecordingConfiguration>) {
        synchronized(this) {
            if (policy == null) return
            val ours = configs.filter { it.clientAudioSource in PRESETS }
            val desc = ours.map { "src${it.clientAudioSource}@${deviceName(it.audioDevice)}" }
            if (ours.isNotEmpty()) {
                stopJob?.cancel(); stopJob = null
                if (!streaming && callActive()) {
                    Log.i(TAG, "recorders: $desc; Bluetooth call link is up, not starting the stream")
                } else if (!streaming && restarts >= MAX_RESTARTS) {
                    Log.i(TAG, "recorders: $desc; AirPods sent no audio earlier, staying on the phone mic")
                } else if (!streaming && onlyBtApps && !redirectPending()) {
                    Log.i(TAG, "recorders: $desc; no Bluetooth-mic request, leaving them on the phone mic")
                } else if (!streaming && startJob == null && ours.all { it.clientAudioSource in PLAIN_SOURCES } &&
                    am.mode == AudioManager.MODE_NORMAL && !redirectPending() &&
                    System.currentTimeMillis() - stoppedAt > A2DP_RESTART_DONE_MS
                ) {
                    // A plain recording with nobody asking for the Bluetooth mic: start right away, so the phone mic
                    // only covers the AirPods' own start (~400 ms) instead of ~1 s. People start talking right after
                    // tapping record in a voice message.
                    Log.i(TAG, "recorder(s) started: $desc; plain recording, starting stream now")
                    startStream(silent = silentStart)
                } else if (!streaming && startJob == null) {
                    // Apps that want the Bluetooth mic (Gemini voice) open the call link right after
                    // their recorder starts; even one START/STOP pair at that moment crashed the AirPods
                    // (2026-12-02 18:39:49, call link 11 ms after START). Wait, then check again.
                    Log.i(TAG, "recorder(s) started: $desc; starting stream in ${START_DELAY_MS} ms unless a call link opens")
                    startJob = scope.launch {
                        delay(START_DELAY_MS)
                        synchronized(this@HiResMicManager) {
                            startJob = null
                            when {
                                policy == null || streaming -> {}
                                callActive() -> Log.i(TAG, "Bluetooth call link opened; not starting the stream")
                                !recordersActive() -> Log.i(TAG, "recorders gone before the stream started")
                                else -> {
                                    if (onlyBtApps) redirectSession = true
                                    startStream()
                                }
                            }
                        }
                    }
                } else if (!streaming) {
                    Log.i(TAG, "recorders: $desc; stream start pending")
                } else {
                    Log.i(TAG, "recorders: $desc")
                    // A recorder came back during the linger: pause Conversation Awareness again.
                    device?.let { pauseConversationAwareness(it) }
                }
            } else if (streaming && stopJob == null) {
                // Apps like Bluetooth Ear take the call link without ever entering call mode, so the mode listener
                // never ends their "call"; end it here once their recording is gone.
                if (voipCall && am.mode == AudioManager.MODE_NORMAL) {
                    voipCall = false
                    Log.i(TAG, "app call ended (recording stopped, no call mode)")
                }
                // Muting an app call closes its recorder; keep the stream until the call ends (the mode listener
                // calls reconcile then), so unmuting is instant and the buds don't need an A2DP restart mid-call.
                if (voipCall) {
                    Log.i(TAG, "app call muted or between recorders; keeping the stream until the call ends")
                    return
                }
                // Nobody is talking into the mic any more, so Conversation Awareness can work again during the linger.
                resumeConversationAwareness(device)
                // Read here, so a change applies to the next stop. 0 stops right away (still off this thread: stopping
                // joins the decode thread).
                if (prefs.getBoolean(KEY_WAIT_FOR_QUIET, DEFAULT_WAIT_FOR_QUIET)) {
                    val maxS = prefs.getInt(KEY_QUIET_MAX_S, DEFAULT_QUIET_MAX_S).coerceIn(MIN_QUIET_MAX_S, MAX_QUIET_MAX_S)
                    Log.i(TAG, "no recorders left; stopping stream once audio is quiet (at most ${maxS}s) unless one comes back")
                    stopJob = scope.launch {
                        val start = System.currentTimeMillis()
                        var quietSince = 0L
                        val reason: String
                        while (true) {
                            val now = System.currentTimeMillis()
                            val playing = othersPlaying()
                            if (playing.isNotEmpty()) quietSince = 0L else if (quietSince == 0L) quietSince = now
                            if (quietSince != 0L && now - quietSince >= QUIET_MS) {
                                reason = "audio quiet after ${(now - start) / 100 / 10.0}s"; break
                            }
                            if (now - start >= maxS * 1000L) {
                                reason = "still playing after ${maxS}s (${playing.joinToString()})"; break
                            }
                            delay(200)
                        }
                        synchronized(this@HiResMicManager) {
                            stopJob = null
                            if (streaming) stopStream(reason, sendStop = true)
                        }
                    }
                    return
                }
                val lingerS = prefs.getInt(KEY_LINGER_S, 0).coerceIn(0, MAX_LINGER_S)
                Log.i(TAG, "no recorders left; stopping stream in ${lingerS}s unless one comes back")
                stopJob = scope.launch {
                    delay(lingerS * 1000L)
                    synchronized(this@HiResMicManager) {
                        stopJob = null
                        if (streaming) stopStream("idle ${lingerS}s", sendStop = true)
                    }
                }
            }
        }
    }

    /** Usages of other apps' players that are playing right now (our injector track doesn't count). */
    private fun othersPlaying(): List<String> = runCatching {
        val st = android.media.AudioPlaybackConfiguration::class.java.getMethod("getPlayerState")
        val uidM = android.media.AudioPlaybackConfiguration::class.java.getMethod("getClientUid")
        val me = android.os.Process.myUid()
        am.activePlaybackConfigurations
            .filter { st.invoke(it) as Int == PLAYER_STATE_STARTED && uidM.invoke(it) as Int != me }
            .map { "usage ${it.audioAttributes.usage}" }
    }.getOrElse {
        if (!playerCheckFailed) { playerCheckFailed = true; Log.w(TAG, "can't read player states; treating audio as quiet", it) }
        emptyList()
    }
    private var playerCheckFailed = false

    private fun recordersActive(): Boolean =
        am.activeRecordingConfigurations.any { it.clientAudioSource in PRESETS }

    private fun deviceName(d: AudioDeviceInfo?): String = when (d?.type) {
        null -> "none"
        AudioDeviceInfo.TYPE_REMOTE_SUBMIX -> "airpods-submix"
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "phone-mic"
        else -> "type${d.type}"
    }

    // --- Stream -------------------------------------------------------------------------------

    // Set by startStream for the decode loop: feed silence until the AirPods' audio arrives (plain recordings only;
    // an assistant or call has already been recording the phone mic during the 600 ms wait, so silence would cut it).
    // A phone-mic bridge instead (recording the phone mic ourselves) got only silence, since Android doesn't let
    // LibrePods record in the background, and its second recorder made the app's capture drop out (2026-12-05 19:24).
    @Volatile private var silentThisStream = false

    /** Called just before each stream START: the AirPods then take this phone as their audio source. */
    var onStreamStarting: (() -> Unit)? = null

    private fun startStream(silent: Boolean = false) {
        val d = device ?: return
        silentThisStream = silent
        queue.clear()
        lastAuAt = System.currentTimeMillis()
        collectJob = scope.launch {
            d.microphoneFrames.collect { frame ->
                lastAuAt = System.currentTimeMillis()
                if (!queue.offer(frame.accessUnit)) Log.w(TAG, "queue full, dropping AU")
            }
        }
        workerRunning = true
        worker = Thread({ decodeLoop() }, "HiResMic").also { it.start() }
        streaming = true
        // Debug: cacheDir/hires_codec holds a codec ID to request instead of 130 (0x82).
        val codec = runCatching { java.io.File(context.cacheDir, "hires_codec").readText().trim().toInt() }.getOrDefault(0x82)
        pauseConversationAwareness(d)
        onStreamStarting?.invoke()
        val sent = d.requestMicrophoneStream(codec)
        Log.i(TAG, "stream START sent=$sent codec=$codec")
    }

    /**
     * Conversation Awareness reacts to the wearer's own voice, so during a recording it kept taking the AirPods
     * out of ANC every few seconds. iPadOS keeps ANC while recording, so turn it off for the stream.
     */
    private fun pauseConversationAwareness(d: AppleDevice) {
        val on = d.state.value.controlStates[ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG]?.getOrNull(0) == 0x01.toByte()
        if (!on) return
        if (d.setControlCommand(ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG, false)) {
            prefs.edit().putBoolean(KEY_CA_PAUSED, true).apply()
            Log.i(TAG, "Conversation Awareness paused for the stream")
        }
    }

    private fun resumeConversationAwareness(d: AppleDevice?) {
        if (!prefs.getBoolean(KEY_CA_PAUSED, false) || d == null) return
        val current = d.state.value.controlStates[ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG]?.getOrNull(0)
        // Turned back on meanwhile (by the user): nothing to restore.
        if (current == 0x01.toByte()) { prefs.edit().putBoolean(KEY_CA_PAUSED, false).apply(); return }
        if (d.setControlCommand(ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG, true)) {
            prefs.edit().putBoolean(KEY_CA_PAUSED, false).apply()
            Log.i(TAG, "Conversation Awareness restored")
        }
    }

    private fun stopStream(reason: String, sendStop: Boolean) {
        // Keep the window open a little after a redirected session ends, so an assistant's next turn
        // (which may not ask for the Bluetooth mic again) still gets the hi-res mic.
        if (redirectSession) { redirectSession = false; redirectedAt = System.currentTimeMillis() }
        stopJob?.cancel(); stopJob = null
        if (sendStop) {
            stoppedAt = System.currentTimeMillis()
            runCatching { device?.endMicrophoneStream(resetA2dp = false) }
                .onSuccess { A2dpStreamRestart.afterMicStop(context, scope, ::callActive) }
                .onFailure { Log.w(TAG, "STOP failed", it) }
        }
        if (!voipCall) resumeConversationAwareness(device)
        collectJob?.cancel(); collectJob = null
        workerRunning = false
        worker?.join(1000); worker = null
        runCatching { track?.pause(); track?.flush(); track?.playbackRate = INJECT_RATE }
        streaming = false
        Log.i(TAG, "stream STOP ($reason, sent=$sendStop)")
    }

    private fun decodeLoop() {
        var codec: MediaCodec? = null
        val agc = Agc()
        val meter = LevelMeter()
        try {
            val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectELD)
                setByteBuffer("csd-0", ByteBuffer.wrap(ELD_ASC))
                setInteger(MediaFormat.KEY_IS_ADTS, 0)
            }
            codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(fmt, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var pts = 0L
            var lastLog = System.currentTimeMillis()
            var aus = 0
            val startedAt = System.currentTimeMillis()
            val resampler = Resampler64To48()
            val injector = track?.let { t ->
                HiResInjector(t, INJECT_RATE) {
                    Log.i(TAG, "first audio in the submix after ${System.currentTimeMillis() - startedAt} ms " +
                        "(capacity ${t.bufferCapacityInFrames * 1000 / INJECT_RATE} ms); recorders move to the AirPods mic")
                }
            }
            var lostAus = 0
            val dump = StageDump.openIfEnabled(context.cacheDir)
            // Created right at START: the model loads in ~300 ms and the AirPods' first audio takes ~400 ms, so
            // it's ready before the recorders move over. Created on first use if noise reduction is turned on
            // mid-stream; audio passes through until the model is loaded.
            var noiseFilter: HiResNoiseFilter? = if (noiseReduction) HiResNoiseFilter(context) else null
            // 48 kHz audio on its way to the recorders: noise filter, then the injector. Returns what was sent.
            fun emit(out: ByteArray): ByteArray {
                dump?.out?.write(out)
                val filtered = if (noiseReduction) {
                    (noiseFilter ?: HiResNoiseFilter(context).also { noiseFilter = it }).process(out)
                } else out
                dump?.nr?.write(filtered)
                injector?.offer(filtered)
                return filtered
            }
            // Silent start: keep the injector playing silence until the AirPods' audio arrives. Playing is what moves
            // the recorders to our submix, so they move right away instead of mid-sentence.
            var feedSilence = silentThisStream && injector != null
            val silence10ms = ByteArray(INJECT_RATE / 100 * 2)
            fun topUpSilence() {
                val inj = injector ?: return
                // Enough to start playback (it waits for 100 ms), then only a little, so the AirPods' audio
                // doesn't queue up behind it.
                val want = if (inj.playing) 20 else 110
                while (inj.queuedMs() < want) emit(silence10ms)
            }
            if (feedSilence) {
                Log.i(TAG, "silent start: recorders move to the AirPods mic now, silent until its audio arrives")
                topUpSilence()
            }
            fun drainOutput() {
                while (true) {
                    val o = codec.dequeueOutputBuffer(info, 0)
                    if (o < 0) break
                    val buf = codec.getOutputBuffer(o)!!
                    val pcm = ByteArray(info.size)
                    buf.position(info.offset); buf.get(pcm)
                    codec.releaseOutputBuffer(o, false)
                    meter.add(pcm)
                    dump?.dec?.write(pcm)
                    agc.process(pcm)
                    dump?.agc?.write(pcm)
                    val out = resampler.process(pcm)
                    if (feedSilence) {
                        feedSilence = false
                        Log.i(TAG, "silent start: AirPods audio after ${System.currentTimeMillis() - startedAt} ms")
                    }
                    emit(out)
                }
            }
            try {
                while (workerRunning) {
                    if (feedSilence) topUpSilence()
                    val au = queue.poll(POLL_MS, TimeUnit.MILLISECONDS)
                    if (au != null) {
                        dump?.au(au)
                        // Never drop an AU: if the decoder has no free input slot, drain output and retry.
                        var i = codec.dequeueInputBuffer(5_000)
                        var tries = 0
                        while (i < 0 && tries < 20 && workerRunning) { drainOutput(); i = codec.dequeueInputBuffer(5_000); tries++ }
                        if (i >= 0) {
                            codec.getInputBuffer(i)!!.apply { clear(); put(au) }
                            codec.queueInputBuffer(i, 0, au.size, pts, 0)
                            pts += 7_500
                            aus++
                        } else {
                            lostAus++
                        }
                    }
                    drainOutput()
                    val now = System.currentTimeMillis()
                    if (now - lastLog >= 1000) {
                        Log.i(TAG, "level: ${meter.report()} agcGain=${"%.1f".format(agc.gainDb)} dB aus=$aus" +
                            (injector?.let { " buf=${it.bufferedMs()}ms queue=${it.queuedMs()}ms rate=${it.rate} trimmed=${it.trimmedFrames}" } ?: "") +
                            (if (lostAus > 0) " lostAus=$lostAus" else "") +
                            (noiseFilter?.takeIf { noiseReduction }?.let { " ${it.report()}" } ?: ""))
                        aus = 0
                        lastLog = now
                    }
                    if (now - lastAuAt > STALL_MS) {
                        lastAuAt = now
                        scope.launch { onStall() }
                    }
                }
            } finally {
                injector?.stop()
                noiseFilter?.release()
                dump?.close()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "decode loop failed", t)
        } finally {
            runCatching { codec?.stop(); codec?.release() }
        }
    }

    private fun onStall() {
        synchronized(this) {
            if (!streaming || !worn || device == null || callActive()) return
            if (restarts >= MAX_RESTARTS) {
                Log.w(TAG, "no audio from the AirPods; giving up after $restarts restarts until the ear state changes")
                stopStream("no audio", sendStop = true)
                return
            }
            if (!recordersActive()) return
            restarts++
            Log.w(TAG, "no audio for ${STALL_MS}ms; restarting stream ($restarts/$MAX_RESTARTS)")
            stopStream("stall", sendStop = true)
            startStream()
        }
    }
}
