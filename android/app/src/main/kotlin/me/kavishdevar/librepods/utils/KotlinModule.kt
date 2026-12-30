package me.kavishdevar.librepods.utils

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.AttributionSource
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.ImageView
import androidx.core.net.toUri
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "LibrePodsHook"
const val ACTION_INJECT_COLOROS_BATTERY = "me.kavishdevar.librepods.ACTION_INJECT_COLOROS_BATTERY"
const val EXTRA_COLOROS_BATTERY_MAC = "mac"
const val EXTRA_COLOROS_BATTERY_ARRAY = "battery"
/** Remote pref: refuse assistant SCO for AirPods so the assistant records through the hi-res mic path. */
const val PREF_HIRES_BLOCK_SCO = "hires_block_sco"
/** Sent by the module to LibrePods when it refused an app's Bluetooth-mic request (extra: uid). */
const val ACTION_HIRES_SCO_REDIRECTED = "me.kavishdevar.librepods.HIRES_SCO_REDIRECTED"
/** Remote pref: when Bluetooth turns on, don't let Android reconnect AirPods; LibrePods' connection rules decide. */
const val PREF_HOLD_BT_AUTOCONNECT = "hold_bt_autoconnect"
/** Remote pref (experimental): keep app calls (VoIP) off the AirPods' call link so they can use A2DP + the hi-res mic. */
const val PREF_HIRES_VOIP = "hires_voip"
/** Sent by the module (system_server) when it kept an app's call off the AirPods' call link (extras: uid). */
const val ACTION_HIRES_VOIP_SCO_BLOCKED = "me.kavishdevar.librepods.HIRES_VOIP_SCO_BLOCKED"
// LibrePods -> module: the hi-res mic settings the module acts on (extras "blockSco", "voip"). Remote preferences
// alone went stale: after turning the hi-res mic off, the Bluetooth process kept refusing Gemini's call link
// (2026-12-05 19:38), so LibrePods also pushes them. Only senders holding MODIFY_AUDIO_ROUTING are accepted.
const val ACTION_HIRES_STATE = "me.kavishdevar.librepods.HIRES_STATE"
// Module -> LibrePods: please send ACTION_HIRES_STATE now (sent once the module's receiver is registered).
const val ACTION_HIRES_STATE_REQUEST = "me.kavishdevar.librepods.HIRES_STATE_REQUEST"

/** Where the app in an app call wants its audio, as it would pick it with Bluetooth headphones connected. */
private enum class VoipRoute { AIRPODS, EARPIECE, SPEAKER }

@SuppressLint("DiscouragedApi", "PrivateApi")
class KotlinModule: XposedModule() {
    private val injectedBatteryByMac = ConcurrentHashMap<String, IntArray>()
    private val colorOsReceiverRegistered = AtomicBoolean(false)
    @Volatile
    private var oplusRemoteDevicesExt: Any? = null

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        log(Log.INFO, TAG, "module initialized at :: ${param.processName}")
        log(Log.INFO, TAG, "framework: $frameworkName($frameworkVersionCode) API $apiVersion")
    }

    // Set only in system_server: the classloader its hooks were installed with.
    @Volatile private var systemServerClassLoader: ClassLoader? = null

    /**
     * In system_server, the "audio" service is the AudioService object itself, loaded by the services classloader.
     * Elsewhere it's a binder proxy, so this returns null (Settings also runs as uid 1000).
     */
    private fun findSystemServerClassLoader(): ClassLoader? = runCatching {
        val svc = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "audio")
        svc?.takeIf { it.javaClass.name == "com.android.server.audio.AudioService" }?.javaClass?.classLoader
    }.getOrNull()

    override fun onSystemServerStarting(param: io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam) {
        systemServerClassLoader = param.classLoader
        listenForHiResState("system_server") { systemContext() }
        hookVoipScoBlock(param.classLoader)
        hookVoipPhoneState(param.classLoader)
        hookVoipVolumeStream(param.classLoader)
        hookVoipRouteChoice(param.classLoader)
    }

    /**
     * Hot reload (autoHotReload): only system_server takes part. Its hooks are plain Java hooks with no threads,
     * receivers or native state, so the new generation can just replace them. The Bluetooth process has a native
     * hook (libfluoride_hooks) and a broadcast receiver that can't be retired safely, and Settings has nothing worth
     * it, so those decline and keep the old code until the process restarts.
     */
    override fun onHotReloading(param: io.github.libxposed.api.XposedModuleInterface.HotReloadingParam): Boolean {
        val cl = systemServerClassLoader ?: findSystemServerClassLoader() ?: run {
            log(Log.INFO, TAG, "hot reload declined in this process (only system_server reloads)")
            return false
        }
        param.setSavedInstanceState(arrayOf<Any?>(cl, voipModeHidden, audioService, voipUid, voipRoute.name, phoneStateAdapter))
        log(Log.INFO, TAG, "hot reload: handing system_server over to the new module code")
        return true
    }

    override fun onHotReloaded(param: io.github.libxposed.api.XposedModuleInterface.HotReloadedParam) {
        // Older module versions saved just the classloader; fall back to finding it if the state is missing.
        val raw = param.savedInstanceState
        val saved = raw as? Array<*>
        val cl = saved?.getOrNull(0) as? ClassLoader ?: raw as? ClassLoader ?: findSystemServerClassLoader()
        voipModeHidden = saved?.getOrNull(1) as? Boolean ?: false
        audioService = saved?.getOrNull(2)
        voipUid = saved?.getOrNull(3) as? Int ?: -1
        voipRoute = (saved?.getOrNull(4) as? String)?.let { n -> VoipRoute.entries.firstOrNull { it.name == n } } ?: VoipRoute.AIRPODS
        phoneStateAdapter = saved?.getOrNull(5)
        param.oldHookHandles.forEach { runCatching { it.unhook() } }
        if (cl == null) {
            log(Log.WARN, TAG, "hot reloaded without a system_server classloader; old hooks removed")
            return
        }
        systemServerClassLoader = cl
        hookVoipScoBlock(cl)
        hookVoipPhoneState(cl)
        hookVoipVolumeStream(cl)
        hookVoipRouteChoice(cl)
        listenForHiResState("system_server") { systemContext() }
        log(Log.INFO, TAG, "hot reloaded: system_server hooks replaced (${param.oldHookHandles.size} old hooks removed)")
    }

    private fun voipEnabled(): Boolean = pushedVoip ?: runCatching {
        getRemotePreferences("me.kavishdevar.librepods").getBoolean(PREF_HIRES_VOIP, false)
    }.getOrDefault(false)

    private fun blockAssistantSco(): Boolean = pushedBlockSco ?: runCatching {
        getRemotePreferences("me.kavishdevar.librepods").getBoolean(PREF_HIRES_BLOCK_SCO, false)
    }.getOrDefault(false)

    // Last hi-res mic settings LibrePods pushed to this process (null until the first one: then remote preferences).
    @Volatile private var pushedBlockSco: Boolean? = null
    @Volatile private var pushedVoip: Boolean? = null
    private val hiResStateListening = AtomicBoolean(false)

    private fun systemContext(): Context? = runCatching {
        val at = Class.forName("android.app.ActivityThread").getMethod("currentActivityThread").invoke(null)
        at?.javaClass?.getMethod("getSystemContext")?.invoke(at) as? Context
    }.getOrNull()

    private fun currentApplication(): Context? = runCatching {
        Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? Context
    }.getOrNull()

    /** Registers for ACTION_HIRES_STATE once the process has a context (retries for up to a minute). */
    private fun listenForHiResState(where: String, context: () -> Context?) {
        val main = Handler(Looper.getMainLooper())
        var tries = 0
        lateinit var attempt: Runnable
        attempt = Runnable {
            if (hiResStateListening.get()) return@Runnable
            val ctx = context()
            if (ctx == null) {
                if (++tries < 60) main.postDelayed(attempt, 1_000)
                else log(Log.WARN, TAG, "hi-res state: no context in $where; using remote preferences only")
                return@Runnable
            }
            try {
                ctx.registerReceiver(object : BroadcastReceiver() {
                    override fun onReceive(c: Context, i: Intent) {
                        pushedBlockSco = i.getBooleanExtra("blockSco", false)
                        pushedVoip = i.getBooleanExtra("voip", false)
                        log(Log.INFO, TAG, "hi-res state in $where: block assistant SCO = $pushedBlockSco, voip = $pushedVoip")
                    }
                }, IntentFilter(ACTION_HIRES_STATE), "android.permission.MODIFY_AUDIO_ROUTING", null, Context.RECEIVER_EXPORTED)
                hiResStateListening.set(true)
                ctx.sendBroadcast(Intent(ACTION_HIRES_STATE_REQUEST).setPackage("me.kavishdevar.librepods"))
                log(Log.INFO, TAG, "hi-res state: listening in $where")
            } catch (e: Throwable) {
                log(Log.WARN, TAG, "hi-res state: register failed in $where: ${e.message}")
            }
        }
        main.post(attempt)
    }

    /** AirPods connected over A2DP right now (checked through the Bluetooth service, not AudioService). */
    private fun airPodsOnA2dp(): Boolean = runCatching {
        @Suppress("DEPRECATION")
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return false
        if (adapter.getProfileConnectionState(android.bluetooth.BluetoothProfile.A2DP) != android.bluetooth.BluetoothProfile.STATE_CONNECTED) return false
        val d = adapter.bondedDevices.firstOrNull { d ->
            d.uuids?.any { it.uuid.toString().equals(AACP_UUID, ignoreCase = true) } == true &&
                (d.javaClass.getMethod("isConnected").invoke(d) as Boolean)
        } ?: return false
        airPodsAddress = d.address
        true
    }.getOrDefault(false)

    @Volatile private var airPodsAddress: String? = null

    /**
     * Apps see Bluetooth addresses masked ("XX:XX:XX:XX:12:34", Android 14+) and pass them back that way, so a plain
     * comparison never matched and picking the AirPods again mid-call did nothing (2026-12-02 22:55). Compare the
     * part that stays visible.
     */
    private fun isAirPodsAddress(address: String?): Boolean {
        val real = airPodsAddress ?: (if (airPodsOnA2dp()) airPodsAddress else null) ?: return false
        if (address == null) return false
        return address.equals(real, ignoreCase = true) ||
            (address.startsWith("XX:XX:XX:XX:", ignoreCase = true) && address.takeLast(5).equals(real.takeLast(5), ignoreCase = true))
    }

    private fun notifyVoipCall(ctx: Context?, uid: Int, onAirPods: Boolean = true) {
        val context = ctx ?: runCatching {
            // system_server's own context, for calls that never asked for SCO (no AudioDeviceBroker context yet).
            val at = Class.forName("android.app.ActivityThread")
            at.getMethod("getSystemContext").invoke(at.getMethod("currentActivityThread").invoke(null)) as Context
        }.getOrNull()
        val token = android.os.Binder.clearCallingIdentity()
        try {
            // Foreground queue: the background one was stuck for 77 s right after a boot (2026-12-02 22:44).
            context?.sendBroadcast(
                Intent(ACTION_HIRES_VOIP_SCO_BLOCKED).setPackage("me.kavishdevar.librepods").putExtra("uid", uid)
                    .putExtra("onAirPods", onAirPods).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            )
        } catch (t: Throwable) {
            log(Log.WARN, TAG, "VoIP: broadcast failed: ${t.message}")
        } finally {
            android.os.Binder.restoreCallingIdentity(token)
        }
    }

    /**
     * Experimental: during any call (MODE_IN_COMMUNICATION included) the audio policy engine removes A2DP from the
     * phone strategy, and on this phone A2DP is offloaded on the primary output, so a render policy mix can't
     * override it either. For an app call (uid >= 10000) while the AirPods are on A2DP, tell the native policy
     * NORMAL instead: call audio then follows the media rules (AirPods by default, earpiece/speaker still selectable).
     * AudioService keeps the real mode. Same idea as the MicBypass LSPosed module.
     */
    private fun hookVoipPhoneState(cl: ClassLoader) {
        val cls = try {
            Class.forName("com.android.server.audio.AudioSystemAdapter", false, cl)
        } catch (_: ClassNotFoundException) {
            log(Log.INFO, TAG, "AudioSystemAdapter not found; skipping VoIP phone-state hook")
            return
        }
        val m = cls.declaredMethods.firstOrNull {
            it.name == "setPhoneState" && it.parameterTypes.contentEquals(arrayOf(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType))
        } ?: run {
            log(Log.WARN, TAG, "AudioSystemAdapter.setPhoneState(int, int) not found; skipping VoIP phone-state hook")
            return
        }
        try {
            hook(m).intercept { chain ->
                val mode = chain.args[0] as Int
                val uid = chain.args[1] as Int
                phoneStateAdapter = chain.thisObject
                if (mode != android.media.AudioManager.MODE_IN_COMMUNICATION || uid < 10000 || !voipEnabled() || !airPodsOnA2dp()) {
                    if (mode != android.media.AudioManager.MODE_IN_COMMUNICATION) { voipUid = -1; voipRoute = VoipRoute.AIRPODS }
                    val result = chain.proceed()
                    setVoipModeHidden(false)
                    return@intercept result
                }
                // A new app call starts on the AirPods, like a call app does with Bluetooth headphones connected.
                if (uid != voipUid) { voipUid = uid; voipRoute = VoipRoute.AIRPODS }
                if (voipRoute != VoipRoute.AIRPODS) {
                    // The app picked the earpiece or speaker: real call mode, normal call routing, phone mic.
                    val result = chain.proceed()
                    setVoipModeHidden(false)
                    return@intercept result
                }
                log(Log.INFO, TAG, "VoIP: app call (uid $uid) on the AirPods; telling the audio policy NORMAL so it stays on A2DP")
                notifyVoipCall(voipContext, uid)
                val result = chain.proceed(arrayOf(android.media.AudioManager.MODE_NORMAL, uid))
                setVoipModeHidden(true)
                result
            }
            log(Log.INFO, TAG, "Hooked AudioSystemAdapter.setPhoneState for app calls")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "VoIP phone-state hook failed: ${t.message}")
        }
    }

    @Volatile private var voipContext: Context? = null

    /** True while [hookVoipPhoneState] hides an app call's mode from the audio policy (the call is on A2DP). */
    @Volatile private var voipModeHidden = false
    /** The AudioService instance, captured by [hookVoipVolumeStream]. */
    @Volatile private var audioService: Any? = null

    /** The app in the current app call (uid from setPhoneState) and the output it picked. */
    @Volatile private var voipUid = -1
    @Volatile private var voipRoute = VoipRoute.AIRPODS
    /** The AudioSystemAdapter, so the phone state can be sent again when the route changes mid-call. */
    @Volatile private var phoneStateAdapter: Any? = null

    /**
     * The call app picked another output. Send the phone state again (the setPhoneState hook hides the mode only on
     * the AirPods route), tell LibrePods, and let AudioService recompute its call route.
     */
    private fun applyVoipRoute(route: VoipRoute, why: String) {
        val uid = voipUid
        if (uid < 0 || route == voipRoute) return
        // Apps clear their call device while hanging up, after AudioService has already left call mode (Nagram
        // 2026-12-02 23:03:01); re-sending IN_COMMUNICATION then could race the real NORMAL and leave the policy in a call.
        val mode = runCatching { audioService?.javaClass?.getMethod("getMode")?.invoke(audioService) as? Int }.getOrNull()
        if (mode != null && mode != android.media.AudioManager.MODE_IN_COMMUNICATION) {
            log(Log.INFO, TAG, "VoIP route: ignoring $route from uid $uid, the call is over (mode $mode)")
            return
        }
        voipRoute = route
        log(Log.INFO, TAG, "VoIP route: uid $uid -> $route ($why)")
        val token = android.os.Binder.clearCallingIdentity()
        try {
            phoneStateAdapter?.let { a ->
                runCatching {
                    a.javaClass.getDeclaredMethod("setPhoneState", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                        .apply { isAccessible = true }.invoke(a, android.media.AudioManager.MODE_IN_COMMUNICATION, uid)
                }.onFailure { log(Log.WARN, TAG, "VoIP route: setPhoneState failed: ${it.message}") }
            }
            if (route != VoipRoute.AIRPODS) notifyVoipCall(voipContext, uid, onAirPods = false)
            runCatching {
                val svc = audioService ?: return@runCatching
                val f = svc.javaClass.getDeclaredField("mDeviceBroker").apply { isAccessible = true }
                val broker = f.get(svc) ?: return@runCatching
                broker.javaClass.getDeclaredMethod("postUpdateCommunicationRouteClient", String::class.java)
                    .apply { isAccessible = true }.invoke(broker, "LibrePods app call route")
            }.onFailure { log(Log.WARN, TAG, "VoIP route: route update failed: ${it.message}") }
        } finally {
            android.os.Binder.restoreCallingIdentity(token)
        }
    }

    /**
     * Experimental: let the call app choose between the AirPods, the earpiece and the speaker, as with Bluetooth headphones.
     *
     * Call apps (Nagram 2026-12-02, decompiled) show "Bluetooth" only when getCommunicationDevice() is a Bluetooth call
     * device (SCO / LE / hearing aid); during a hidden app call it was the A2DP link, so the picker showed the earpiece.
     * Picking the earpiece was a no-op because the policy thought the mode was NORMAL. So: track what the app asks for
     * (setCommunicationDevice / clearCommunicationDevice / setSpeakerphoneOn), hide the mode only on the AirPods route,
     * and answer getCommunicationDevice() with the AirPods (SCO) for that app while it is on the AirPods.
     */
    private fun hookVoipRouteChoice(cl: ClassLoader) {
        val cls = try {
            Class.forName("com.android.server.audio.AudioService", false, cl)
        } catch (_: ClassNotFoundException) {
            log(Log.INFO, TAG, "AudioService not found; skipping VoIP route hooks")
            return
        }
        val adaCls = Class.forName("android.media.AudioDeviceAttributes", false, cl)
        val setDev = cls.declaredMethods.firstOrNull {
            it.name == "setCommunicationDevice" && it.parameterTypes.size == 3 && it.parameterTypes[1] == adaCls
        }
        val speaker = cls.declaredMethods.firstOrNull {
            it.name == "setSpeakerphoneOn" && it.parameterTypes.size == 3 && it.parameterTypes[1] == Boolean::class.javaPrimitiveType
        }
        val getDev = cls.declaredMethods.firstOrNull { it.name == "getCommunicationDevice" && it.parameterTypes.isEmpty() }
        if (setDev == null || speaker == null || getDev == null) {
            log(Log.WARN, TAG, "VoIP route hooks: AudioService methods not found (set=${setDev != null} speaker=${speaker != null} get=${getDev != null})")
            return
        }
        try {
            hook(setDev).intercept { chain ->
                if (audioService == null) audioService = chain.thisObject
                val uid = (chain.args[2] as? android.content.AttributionSource)?.uid ?: -1
                if (uid >= 0 && uid == voipUid) {
                    val ada = chain.args[1]
                    val type = ada?.let { runCatching { adaCls.getMethod("getType").invoke(it) as Int }.getOrNull() }
                    val address = ada?.let { runCatching { adaCls.getMethod("getAddress").invoke(it) as String }.getOrNull() }
                    when {
                        ada == null -> applyVoipRoute(VoipRoute.EARPIECE, "app cleared its call device")
                        type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO && isAirPodsAddress(address) ->
                            applyVoipRoute(VoipRoute.AIRPODS, "app picked the AirPods")
                        type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> applyVoipRoute(VoipRoute.SPEAKER, "app picked the speaker")
                        type == android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> applyVoipRoute(VoipRoute.EARPIECE, "app picked the earpiece")
                    }
                }
                chain.proceed()
            }
            hook(speaker).intercept { chain ->
                val uid = (chain.args[2] as? android.content.AttributionSource)?.uid ?: -1
                if (uid >= 0 && uid == voipUid) {
                    val on = chain.args[1] as Boolean
                    if (on) applyVoipRoute(VoipRoute.SPEAKER, "app turned the speaker on")
                    // Off only undoes the speaker (Android ignores it for other routes too).
                    else if (voipRoute == VoipRoute.SPEAKER) applyVoipRoute(VoipRoute.EARPIECE, "app turned the speaker off")
                }
                chain.proceed()
            }
            hook(getDev).intercept { chain ->
                // Read before AudioService clears the calling identity.
                val uid = android.os.Binder.getCallingUid()
                val address = airPodsAddress
                if (uid == voipUid && voipModeHidden && voipRoute == VoipRoute.AIRPODS && address != null) {
                    runCatching {
                        adaCls.getConstructor(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
                            .newInstance(2 /* ROLE_OUTPUT */, android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO, address)
                    }.getOrNull() ?: chain.proceed()
                } else chain.proceed()
            }
            log(Log.INFO, TAG, "Hooked AudioService call device choice for app calls")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "VoIP route hooks failed: ${t.message}")
        }
    }

    private fun setVoipModeHidden(hidden: Boolean) {
        if (voipModeHidden == hidden) return
        voipModeHidden = hidden
        // Let AudioService pick the volume-driving stream again now (it otherwise waits for a playback or route
        // change, which can come before the mode change at the end of a call and leave the call level on the AirPods).
        val svc = audioService ?: return
        runCatching { svc.javaClass.getDeclaredMethod("postUpdateContextualVolumes").apply { isAccessible = true }.invoke(svc) }
            .onSuccess { log(Log.INFO, TAG, "VoIP volume: ${if (hidden) "call" else "media"} volume drives the AirPods") }
            .onFailure { log(Log.WARN, TAG, "VoIP volume: postUpdateContextualVolumes failed: ${it.message}") }
    }

    /**
     * Experimental: give an app call on A2DP its own volume, like a call on the Bluetooth call link.
     *
     * Over A2DP the AirPods' level is the stream that drives absolute volume (AVRCP). In call mode AudioService picks
     * VOICE_CALL, except when the call stream goes to A2DP, where it falls back to MUSIC ("TODO(b/382704431): remove
     * to allow STREAM_VOICE_CALL to drive abs volume over A2DP", same on Android 17 / ColorOS 17). So during our app
     * calls the media slider set the call level and the call slider and volume keys did nothing (2026-12-02 22:30).
     * Returning VOICE_CALL makes the call volume drive the AirPods; the audio policy then plays other streams
     * relative to it (adjustDeviceAttenuationForAbsVolume), so music keeps its own level.
     */
    private fun hookVoipVolumeStream(cl: ClassLoader) {
        val cls = try {
            Class.forName("com.android.server.audio.AudioService", false, cl)
        } catch (_: ClassNotFoundException) {
            log(Log.INFO, TAG, "AudioService not found; skipping VoIP volume hook")
            return
        }
        val m = cls.declaredMethods.firstOrNull {
            it.name == "getBluetoothContextualVolumeStream" && it.parameterTypes.contentEquals(arrayOf(Int::class.javaPrimitiveType))
        } ?: run {
            log(Log.WARN, TAG, "getBluetoothContextualVolumeStream(int) not found; skipping VoIP volume hook")
            return
        }
        try {
            hook(m).intercept { chain ->
                if (audioService == null) audioService = chain.thisObject
                val result = chain.proceed()
                if (voipModeHidden && chain.args[0] == android.media.AudioManager.MODE_IN_COMMUNICATION &&
                    result == android.media.AudioManager.STREAM_MUSIC
                ) android.media.AudioManager.STREAM_VOICE_CALL else result
            }
            log(Log.INFO, TAG, "Hooked AudioService.getBluetoothContextualVolumeStream for app call volume")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "VoIP volume hook failed: ${t.message}")
        }
    }

    /**
     * Experimental: an app call (not a phone call) that asks for the AirPods as its communication device would open
     * the Bluetooth call link (SCO), which suspends A2DP and drops the mic to call quality. When the remote pref
     * is on, drop that request so the call stays on A2DP; LibrePods then routes call audio there and feeds the
     * hi-res mic. Phone calls (Telecom managed calls) are never touched.
     */
    private fun hookVoipScoBlock(cl: ClassLoader) {
        val cls = try {
            Class.forName("com.android.server.audio.AudioDeviceBroker", false, cl)
        } catch (_: ClassNotFoundException) {
            log(Log.INFO, TAG, "AudioDeviceBroker not found; skipping VoIP SCO hook")
            return
        }
        val methods = cls.declaredMethods.filter { it.name == "setCommunicationRouteForClient" }
        if (methods.isEmpty()) {
            log(Log.WARN, TAG, "setCommunicationRouteForClient not found; skipping VoIP SCO hook")
            return
        }
        val adaCls = Class.forName("android.media.AudioDeviceAttributes", false, cl)
        for (m in methods) {
            try {
                hook(m).intercept { chain ->
                    val args = chain.args
                    val device = args.firstOrNull { it != null && adaCls.isInstance(it) }
                    val type = device?.let { runCatching { adaCls.getMethod("getType").invoke(it) as Int }.getOrNull() }
                    if (device == null || type != android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO) return@intercept chain.proceed()
                    val enabled = voipEnabled()
                    // Only when the AirPods are on A2DP: otherwise blocking SCO would leave the call no way to them.
                    if (!enabled || !airPodsOnA2dp()) return@intercept chain.proceed()
                    val uid = args.firstNotNullOfOrNull { a ->
                        when (a) {
                            is android.content.AttributionSource -> a.uid
                            else -> null
                        }
                    } ?: (args.getOrNull(1) as? Int) ?: -1
                    val ctx = runCatching {
                        val f = cls.getDeclaredField("mContext"); f.isAccessible = true; f.get(chain.thisObject) as Context
                    }.getOrNull()
                    if (ctx != null) voipContext = ctx
                    val token = android.os.Binder.clearCallingIdentity()
                    try {
                        val address = runCatching { adaCls.getMethod("getAddress").invoke(device) as String }.getOrNull()
                        val airPods = address != null && runCatching {
                            @Suppress("DEPRECATION")
                            BluetoothAdapter.getDefaultAdapter().getRemoteDevice(address).uuids
                                ?.any { it.uuid.toString().equals(AACP_UUID, ignoreCase = true) } == true
                        }.getOrDefault(false)
                        val managedCall = ctx != null && runCatching {
                            (ctx.getSystemService(Context.TELECOM_SERVICE) as android.telecom.TelecomManager).isInManagedCall
                        }.getOrDefault(true)
                        if (!airPods || managedCall || uid < 10000) {
                            log(Log.INFO, TAG, "VoIP SCO hook: letting SCO through (uid $uid, airPods=$airPods, managedCall=$managedCall)")
                            return@intercept chain.proceed()
                        }
                        log(Log.INFO, TAG, "VoIP SCO hook: kept uid $uid off the AirPods call link; clearing its route so it goes to A2DP")
                    } finally {
                        android.os.Binder.restoreCallingIdentity(token)
                    }
                    notifyVoipCall(ctx, uid)
                    // Same request without a device: drops any earpiece/speaker choice, so the call follows the
                    // default route, which is A2DP while the policy thinks the mode is NORMAL.
                    val newArgs = args.toTypedArray().also { a -> a[a.indexOfFirst { it != null && adaCls.isInstance(it) }] = null }
                    chain.proceed(newArgs)
                }
                log(Log.INFO, TAG, "Hooked AudioDeviceBroker.setCommunicationRouteForClient (${m.parameterTypes.joinToString { it.simpleName }})")
            } catch (t: Throwable) {
                log(Log.ERROR, TAG, "VoIP SCO hook failed: ${t.message}")
            }
        }
    }

    @SuppressLint("UnsafeDynamicallyLoadedCode")
    override fun onPackageLoaded(param: PackageLoadedParam) {
        log(Log.INFO, TAG, "onPackageLoaded :: ${param.packageName}")

        if (param.packageName == "com.google.android.bluetooth" || param.packageName == "com.android.bluetooth") {
            log(Log.INFO, TAG, "Bluetooth app detected, hooking l2c_fcr_chk_chan_modes")
            try {
                if (param.isFirstPackage) {
                    val abi = android.os.Build.SUPPORTED_ABIS.first()
                    val soName = "libfluoride_hooks.so"

                    val candidates = buildList {
                        add("${moduleApplicationInfo.sourceDir}!/lib/$abi/$soName")

                        moduleApplicationInfo.splitSourceDirs?.forEach { split ->
                            add("$split!/lib/$abi/$soName")
                        }
                    }

                    var loaded = false

                    for (path in candidates) {
                        try {
                            log(Log.INFO, TAG, "Trying to load native lib from $path")
                            System.load(path)
                            log(Log.INFO, TAG, "Loaded native lib from $path")
                            loaded = true
                            break
                        } catch (e: Throwable) {
                            log(Log.WARN, TAG, "Failed to load from $path: ${e.message}")
                        }
                    }

                    if (!loaded) {
                        log(Log.ERROR, TAG, "Could not load $soName from base or splits")
                        return
                    }

                    val remotePrefValue = getRemotePreferences("me.kavishdevar.librepods").getBoolean("vendor_id_hook", false)
                    log(Log.INFO, TAG, "sdp hook enabled (remote pref): $remotePrefValue")
                    NativeBridge.setSdpHook(remotePrefValue)
                    log(Log.INFO, TAG, "Native library loaded successfully")

                    hookColorOsBluetoothBattery(param)
                    hookHiResScoBlock(param)
                    hookBluetoothOnAutoConnect(param)
                    hookQuietProfileRestore(param)
                    pushAirPodsForFirstKeyRule(param.defaultClassLoader)
                }
            } catch (e: Exception) {
                log(Log.ERROR, TAG, "Failed to load native library: ${e.message}")
            }
        }

        if (param.packageName == "com.google.android.settings") {
            hookSettingsController(param, "com.google.android.settings.bluetooth.AdvancedBluetoothDetailsHeaderController")
        }

        if (param.packageName == "com.android.settings") {
            hookSettingsController(param, "com.android.settings.bluetooth.AdvancedBluetoothDetailsHeaderController")
        }
    }

    /**
     * Hooks ColorOS's OplusRemoteDevicesExtImpl & OplusAdapterServiceExtImpl inside
     * com.android.bluetooth so LibrePods can feed live AirPods L/R/Case battery into
     * ColorOS's native TWS battery pipeline (Bluetooth Settings, QS, Fluid Cloud, Status Bar).
     *
     * OplusRemoteDevicesExtImpl lives in /system_ext/framework/oplus_bluetooth_common_ext.jar
     * (loaded dynamically by OplusBTFactory), so we hook RemoteDevices's constructor in
     * Bluetooth.apk's classloader and obtain the live mOplusRemoteDevice instance + its
     * classloader from there. Safely no-ops on non-ColorOS ROMs.
     */
    private val colorOsHooksInstalled = AtomicBoolean(false)

    // Research (hi-res mic): assistants like Gemini call HeadsetService.startVoiceRecognition, which opens
    // the HFP call link (SCO) and puts the AirPods in call mode. While LibrePods' hi-res mic is on, refuse it
    // for AirPods so the assistant records through the normal mic path, which LibrePods feeds with the
    // AirPods' hi-res stream. Cellular calls (connectAudio) and VoIP (startScoUsingVirtualVoiceCall) are untouched.
    private fun hookHiResScoBlock(param: PackageLoadedParam) {
        listenForHiResState("Bluetooth") { currentApplication() }
        val cls = try {
            Class.forName("com.android.bluetooth.hfp.HeadsetService", false, param.defaultClassLoader)
        } catch (_: ClassNotFoundException) {
            log(Log.INFO, TAG, "HeadsetService not found; skipping hi-res SCO hook")
            return
        }
        try {
            val m = cls.getDeclaredMethod("startVoiceRecognition", BluetoothDevice::class.java)
            hook(m).intercept { chain ->
                val device = chain.args.getOrNull(0) as? BluetoothDevice
                val block = blockAssistantSco()
                val airPods = device != null && runCatching {
                    device.uuids?.any { it.uuid.toString().equals(AACP_UUID, ignoreCase = true) } == true
                }.getOrDefault(false)
                if (block && airPods) {
                    val uid = android.os.Binder.getCallingUid()
                    log(Log.INFO, TAG, "hi-res mic: refused startVoiceRecognition for AirPods (uid $uid); the assistant keeps the normal mic path")
                    // Tell LibrePods so it feeds this recording with the hi-res mic (other recordings keep the phone mic).
                    (chain.thisObject as? Context)?.let { ctx ->
                        val token = android.os.Binder.clearCallingIdentity()
                        try {
                            ctx.sendBroadcast(
                                Intent(ACTION_HIRES_SCO_REDIRECTED)
                                    .setPackage("me.kavishdevar.librepods")
                                    .putExtra("uid", uid)
                            )
                        } catch (e: Throwable) {
                            log(Log.WARN, TAG, "hi-res mic: redirect broadcast failed: ${e.message}")
                        } finally {
                            android.os.Binder.restoreCallingIdentity(token)
                        }
                    }
                    false
                } else {
                    chain.proceed()
                }
            }
            log(Log.INFO, TAG, "Hooked HeadsetService.startVoiceRecognition for the hi-res mic")
        } catch (e: Throwable) {
            log(Log.ERROR, TAG, "Failed to hook startVoiceRecognition: ${e.message}")
        }
    }

    // When PhonePolicy.autoConnect() last ran (elapsedRealtime). Oplus runs part of it later on another thread
    // (2026-12-05 15:21: autoConnectA2dp came 100 ms after autoConnect, on a handler thread), so a thread-local
    // flag missed it: count calls within this window as part of the Bluetooth-on reconnect.
    @Volatile private var bluetoothOnAutoConnectAt = 0L
    private val BLUETOOTH_ON_AUTOCONNECT_WINDOW_MS = 10_000L

    private fun isAirPods(device: BluetoothDevice?): Boolean = device != null && runCatching {
        hasAacpService(device.uuids.orEmpty().map { it.uuid.toString() })
    }.getOrDefault(false)

    /**
     * Tells libfluoride_hooks which paired devices are AirPods, for their exception to ColorOS's first-key rule. They
     * are read from AdapterService itself: asked through the public BluetoothAdapter, this process got none, without
     * an error (2026-12-29). Refreshed once the hook is in, when Bluetooth's state changes, when a pairing or a
     * device's services change and when a device connects. Every result that differs from the last one is logged.
     */
    private fun pushAirPodsForFirstKeyRule(classLoader: ClassLoader) {
        val main = Handler(Looper.getMainLooper())
        var tries = 0
        var lastResult: String? = null

        fun push(trigger: String) {
            val result = try {
                val (state, airPods) = readPairedAirPods(classLoader) ?: (null to null)
                if (airPods == null) {
                    "no AdapterService, nothing listed"
                } else {
                    NativeBridge.setFirstKeyExempt(packBluetoothAddresses(airPods.addresses))
                    "adapter state $state, $airPods"
                }
            } catch (e: Throwable) {
                // Class names only: a message could carry an address
                val cause = (e as? InvocationTargetException)?.targetException ?: e
                "couldn't list the paired devices: ${cause.javaClass.name}"
            }
            if (result != lastResult) log(Log.INFO, TAG, "first-key rule ($trigger): $result")
            lastResult = result
        }

        lateinit var attempt: Runnable
        attempt = Runnable {
            val ctx = currentApplication()
            // 0 until the Bluetooth app has loaded its native library and it is patched
            val hook = NativeBridge.firstKeyHookState()
            if (ctx == null || hook == 0) {
                if (++tries < 60) main.postDelayed(attempt, 1_000)
                else log(Log.WARN, TAG, "first-key rule: gave up after a minute, ${if (ctx == null) "no context" else "the hook was never tried"}")
                return@Runnable
            }
            // Missing symbol (not ColorOS) or a failed hook: the native side has said which
            if (hook < 0) return@Runnable
            try {
                val filter = IntentFilter().apply {
                    addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                    addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                    addAction(BluetoothDevice.ACTION_UUID)
                    addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                }
                // Protected broadcasts, so only the system and Bluetooth can send them
                ctx.registerReceiver(object : BroadcastReceiver() {
                    override fun onReceive(c: Context, i: Intent) = push(i.action.orEmpty().substringAfterLast('.'))
                }, filter, Context.RECEIVER_EXPORTED)
            } catch (e: Throwable) {
                log(Log.WARN, TAG, "first-key rule: couldn't watch the paired devices: ${e.message}")
            }
            push("start")
        }
        main.post(attempt)
    }

    /** The adapter's state and the paired AirPods, or null while there is no AdapterService. */
    private fun readPairedAirPods(classLoader: ClassLoader): Pair<Any?, PairedAirPods>? {
        val serviceClass = Class.forName("com.android.bluetooth.btservice.AdapterService", false, classLoader)
        fun method(name: String, vararg parameters: Class<*>) =
            serviceClass.getDeclaredMethod(name, *parameters).apply { isAccessible = true }
        // Renamed from getAdapterService in newer Android versions
        val instance = runCatching { method("deprecatedGetAdapterService") }.getOrElse { method("getAdapterService") }
        val service = instance.invoke(null) ?: return null
        val state = runCatching { method("getState").invoke(service) }.getOrNull()
        val getUuids = method("getRemoteUuids", BluetoothDevice::class.java)
        val bonded = (method("getBondedDevices").invoke(service) as Collection<*>).filterIsInstance<BluetoothDevice>()
        return state to pairedAirPods(bonded, { it.address }) { device ->
            (getUuids.invoke(service, device) as Array<*>?)?.map { it.toString() }
        }
    }

    /**
     * Whenever Bluetooth turns on (at boot, too), Android reconnects the most recently used audio device:
     * PhonePolicy.onBluetoothStateChange -> autoConnect -> autoConnectHeadset / autoConnectA2dp / autoConnectHidHost.
     * That ran ~20 s before LibrePods started, so the AirPods switched to the phone even while a Mac had them
     * (2026-12-05). With [PREF_HOLD_BT_AUTOCONNECT] on, skip AirPods there and let LibrePods' connection rules
     * connect them. Oplus' extension also calls the per-profile methods (through PhonePolicyWrapper); calls outside
     * the window after autoConnect are only logged, so link-loss and other reconnects behave as before.
     */
    private fun hookBluetoothOnAutoConnect(param: PackageLoadedParam) {
        val cls = try {
            Class.forName("com.android.bluetooth.btservice.PhonePolicy", false, param.defaultClassLoader)
        } catch (_: ClassNotFoundException) {
            log(Log.INFO, TAG, "PhonePolicy not found; skipping the Bluetooth-on auto-connect hook")
            return
        }
        try {
            hook(cls.getDeclaredMethod("autoConnect")).intercept { chain ->
                bluetoothOnAutoConnectAt = android.os.SystemClock.elapsedRealtime()
                chain.proceed()
            }
        } catch (e: Throwable) {
            log(Log.ERROR, TAG, "Failed to hook PhonePolicy.autoConnect: ${e.message}")
            return
        }
        var hooked = 0
        for (name in listOf("autoConnectHeadset", "autoConnectA2dp", "autoConnectHidHost")) {
            val m = try {
                cls.getDeclaredMethod(name, BluetoothDevice::class.java)
            } catch (e: Throwable) {
                log(Log.WARN, TAG, "PhonePolicy.$name not found: ${e.message}")
                continue
            }
            hook(m).intercept { chain ->
                val device = chain.args.getOrNull(0) as? BluetoothDevice
                if (!isAirPods(device)) return@intercept chain.proceed()
                val who = device?.address?.takeLast(5)
                val sinceBluetoothOn = android.os.SystemClock.elapsedRealtime() - bluetoothOnAutoConnectAt
                val fromBluetoothOn = bluetoothOnAutoConnectAt != 0L && sinceBluetoothOn < BLUETOOTH_ON_AUTOCONNECT_WINDOW_MS
                // Who asked: the Bluetooth app's own frames, minus the hook framework.
                val caller = Throwable().stackTrace
                    .filter { (it.className.startsWith("com.android.bluetooth") || it.className.startsWith("com.oplus")) }
                    .take(4)
                    .joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}" }
                    .ifEmpty { "unknown caller" }
                val hold = fromBluetoothOn && runCatching {
                    getRemotePreferences("me.kavishdevar.librepods").getBoolean(PREF_HOLD_BT_AUTOCONNECT, false)
                }.getOrDefault(false)
                if (hold) {
                    log(Log.INFO, TAG, "auto-connect: skipped $name(..$who) ${sinceBluetoothOn} ms after Bluetooth turned on ($caller); LibrePods' connection rules decide")
                    null
                } else {
                    val why = if (fromBluetoothOn) "setting off" else "not right after Bluetooth turned on"
                    log(Log.INFO, TAG, "auto-connect: $name(..$who) allowed, $why ($caller)")
                    chain.proceed()
                }
            }
            hooked++
        }
        log(Log.INFO, TAG, "Hooked PhonePolicy auto-connect ($hooked of 3 profile methods)")
    }

    /**
     * Turning Media audio / Phone calls back on connects the profile at once. After the AirPods' link timed out with
     * both buds out, that brought them back while they lay on the table, and they then dropped the phone as a bud
     * went in (2026-12-29). LibrePods sends that one change with [ATTRIBUTION_NO_RECONNECT], and the connect made
     * while it is saved is refused. The policy stays on, so the Bluetooth menu works. Any error here, or no hook at
     * all, lets the connect through.
     */
    private fun hookQuietProfileRestore(param: PackageLoadedParam) {
        val quiet = QuietConnects<BluetoothDevice>()
        for ((profile, pkg, name) in listOf(Triple("A2DP", "a2dp", "A2dp"), Triple("HFP", "hfp", "Headset"))) {
            try {
                fun load(suffix: String) =
                    Class.forName("com.android.bluetooth.$pkg.$name$suffix", false, param.defaultClassLoader)
                val connect = load("Service").getDeclaredMethod("connect", BluetoothDevice::class.java)
                val setPolicy = load("ServiceBinder").getDeclaredMethod(
                    "setConnectionPolicy",
                    BluetoothDevice::class.java, Int::class.javaPrimitiveType, AttributionSource::class.java
                )
                hook(connect).intercept { chain ->
                    val device = chain.args.getOrNull(0) as? BluetoothDevice
                    if (runCatching { quiet.covers(device) }.getOrDefault(false)) {
                        log(Log.INFO, TAG, "quiet restore: refused the $profile connect to ..${device?.address?.takeLast(5)}; the policy stays on")
                        false
                    } else chain.proceed()
                }
                hook(setPolicy).intercept { chain ->
                    val device = runCatching {
                        val source = chain.args.getOrNull(2) as? AttributionSource
                        (chain.args.getOrNull(0) as? BluetoothDevice)?.takeIf {
                            asksForNoConnect(source?.attributionTag, chain.args.getOrNull(1) as? Int, Binder.getCallingUid(), librePodsUid())
                        }
                    }.getOrNull()
                    quiet.during(device) { chain.proceed() }
                }
                log(Log.INFO, TAG, "Hooked $profile connect for quiet restores")
            } catch (e: Throwable) {
                log(Log.WARN, TAG, "quiet restore: can't hook $profile, it connects as before: ${e.javaClass.name}")
            }
        }
    }

    private fun librePodsUid(): Int? = runCatching {
        currentApplication()?.packageManager?.getPackageUid("me.kavishdevar.librepods", 0)
    }.getOrNull()

    private fun hookColorOsBluetoothBattery(param: PackageLoadedParam) {
        val cl = param.defaultClassLoader
        val remoteDevicesClass = try {
            Class.forName("com.android.bluetooth.btservice.RemoteDevices", false, cl)
        } catch (_: ClassNotFoundException) {
            log(Log.INFO, TAG, "RemoteDevices not found; skipping ColorOS battery hook")
            return
        }

        val oplusField = try {
            remoteDevicesClass.getDeclaredField("mOplusRemoteDevice").apply { isAccessible = true }
        } catch (_: NoSuchFieldException) {
            log(Log.INFO, TAG, "RemoteDevices.mOplusRemoteDevice not present (non-ColorOS); skipping")
            return
        }

        try {
            for (ctor in remoteDevicesClass.declaredConstructors) {
                hook(ctor).intercept { chain ->
                    val result = chain.proceed()
                    val remoteDevices = chain.thisObject
                    val instance = remoteDevices?.let { oplusField.get(it) }
                    if (instance != null && !instance.javaClass.name.contains("IOplusRemoteDevice")) {
                        oplusRemoteDevicesExt = instance
                        installColorOsExtHooks(instance)
                        registerColorOsBatteryReceiverIfNeeded(instance, instance.javaClass)
                    }
                    result
                }
            }
            log(Log.INFO, TAG, "Hooked RemoteDevices constructor for ColorOS battery injection")
        } catch (e: Throwable) {
            log(Log.ERROR, TAG, "Failed to hook RemoteDevices constructor: ${e.message}")
        }
    }

    private fun installColorOsExtHooks(remoteDevicesExt: Any) {
        if (!colorOsHooksInstalled.compareAndSet(false, true)) return
        val remoteDevicesExtClass = remoteDevicesExt.javaClass
        val extCl = remoteDevicesExtClass.classLoader
        try {
            val getBatteryInfoMethod = remoteDevicesExtClass.getDeclaredMethod(
                "getBatteryInfo",
                BluetoothDevice::class.java
            )
            hook(getBatteryInfoMethod).intercept { chain ->
                val device = chain.args.getOrNull(0) as? BluetoothDevice
                val mac = device?.address?.uppercase()
                val injected = mac?.let { injectedBatteryByMac[it] }
                if (injected != null) {
                    injected.copyOf()
                } else {
                    chain.proceed()
                }
            }

            runCatching {
                val is3rdEarBudsMethod = remoteDevicesExtClass.getDeclaredMethod(
                    "is3rdEarBudsDevice",
                    BluetoothDevice::class.java
                )
                hook(is3rdEarBudsMethod).intercept { chain ->
                    val device = chain.args.getOrNull(0) as? BluetoothDevice
                    val mac = device?.address?.uppercase()
                    if (mac != null && injectedBatteryByMac.containsKey(mac)) {
                        true
                    } else {
                        chain.proceed()
                    }
                }
            }.onFailure {
                log(Log.WARN, TAG, "Could not hook OplusRemoteDevicesExtImpl.is3rdEarBudsDevice: ${it.message}")
            }

            runCatching {
                val adapterExtClass = Class.forName(
                    "com.oplus.bluetooth.btservice.OplusAdapterServiceExtImpl",
                    false,
                    extCl
                )
                val checkIsAirpodsMethod = adapterExtClass.getDeclaredMethod(
                    "checkIsAirpodsDevice",
                    BluetoothDevice::class.java
                )
                hook(checkIsAirpodsMethod).intercept { chain ->
                    val device = chain.args.getOrNull(0) as? BluetoothDevice
                    val mac = device?.address?.uppercase()
                    if (mac != null && injectedBatteryByMac.containsKey(mac)) {
                        true
                    } else {
                        chain.proceed()
                    }
                }
            }.onFailure {
                log(Log.WARN, TAG, "Could not hook OplusAdapterServiceExtImpl.checkIsAirpodsDevice: ${it.message}")
            }

            log(Log.INFO, TAG, "Installed ColorOS battery hooks on ${remoteDevicesExtClass.name}")
        } catch (e: Throwable) {
            colorOsHooksInstalled.set(false)
            log(Log.ERROR, TAG, "Failed to install ColorOS ext hooks: ${e.message}")
        }
    }

    private fun registerColorOsBatteryReceiverIfNeeded(
        remoteDevicesExt: Any,
        remoteDevicesExtClass: Class<*>
    ) {
        if (!colorOsReceiverRegistered.compareAndSet(false, true)) return
        try {
            val adapterField = remoteDevicesExtClass.getDeclaredField("mAdapterService").apply {
                isAccessible = true
            }
            val adapterContext = adapterField.get(remoteDevicesExt) as? Context
            if (adapterContext == null) {
                colorOsReceiverRegistered.set(false)
                return
            }

            val setTransportMethod = runCatching {
                remoteDevicesExtClass.getDeclaredMethod(
                    "setOplusDeviceProtocolTransport",
                    BluetoothDevice::class.java,
                    Int::class.javaPrimitiveType
                ).apply { isAccessible = true }
            }.getOrNull()

            val notifyBatteryMethod = remoteDevicesExtClass.getDeclaredMethod(
                "notifyBatteryLevelChanged",
                BluetoothDevice::class.java,
                IntArray::class.java
            ).apply { isAccessible = true }

            // ColorOS's doReportBatteryLevelChanged() sets the system (status bar) level to min(left, right) and only
            // treats a missing bud as 0, so with one bud worn and the other unknown (-1) it computes -1 and clears
            // the level. AdapterService.setBatteryLevel(device, level, fromHfp) lets us set it ourselves then.
            val setSystemBatteryMethod = runCatching {
                adapterContext.javaClass.getMethod(
                    "setBatteryLevel",
                    BluetoothDevice::class.java,
                    Int::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType
                )
            }.onFailure {
                log(Log.WARN, TAG, "AdapterService.setBatteryLevel not found; one-bud status bar battery stays off: ${it.message}")
            }.getOrNull()

            val receiver = object : BroadcastReceiver() {
                @SuppressLint("MissingPermission")
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action != ACTION_INJECT_COLOROS_BATTERY) return
                    val mac = intent.getStringExtra(EXTRA_COLOROS_BATTERY_MAC)?.uppercase() ?: return
                    val battery = intent.getIntArrayExtra(EXTRA_COLOROS_BATTERY_ARRAY)
                    if (battery == null || battery.size < 6) {
                        injectedBatteryByMac.remove(mac)
                        return
                    }

                    val allDisconnected = battery[0] < 0 && battery[1] < 0 && battery[2] < 0
                    if (allDisconnected) {
                        injectedBatteryByMac.remove(mac)
                    } else {
                        injectedBatteryByMac[mac] = battery.copyOf(6)
                    }

                    val ext = oplusRemoteDevicesExt ?: return
                    try {
                        @Suppress("DEPRECATION")
                        val device = BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(mac) ?: return
                        if (!allDisconnected) {
                            setTransportMethod?.invoke(ext, device, 0)
                        }
                        notifyBatteryMethod.invoke(ext, device, battery.copyOf(6))
                        log(Log.INFO, TAG, "Injected ColorOS battery for ${mac.take(8)}: ${battery.contentToString()}")
                        val oneBudLevel = when {
                            battery[0] > 0 && battery[1] < 0 -> battery[0]
                            battery[1] > 0 && battery[0] < 0 -> battery[1]
                            else -> -1
                        }
                        if (oneBudLevel > 0 && setSystemBatteryMethod != null) {
                            setSystemBatteryMethod.invoke(adapterContext, device, oneBudLevel, false)
                            log(Log.INFO, TAG, "Set system battery for ${mac.take(8)} to $oneBudLevel% (one bud known)")
                        }
                    } catch (e: Throwable) {
                        log(Log.WARN, TAG, "Failed to inject ColorOS battery: ${e.message}")
                    }
                }
            }

            adapterContext.registerReceiver(
                receiver,
                IntentFilter(ACTION_INJECT_COLOROS_BATTERY),
                "android.permission.BLUETOOTH_PRIVILEGED",
                null,
                Context.RECEIVER_EXPORTED
            )
            log(Log.INFO, TAG, "Registered ColorOS battery injection receiver in com.android.bluetooth")
        } catch (e: Throwable) {
            colorOsReceiverRegistered.set(false)
            log(Log.ERROR, TAG, "Failed to register ColorOS battery receiver: ${e.message}")
        }
    }

    private fun hookSettingsController(param: PackageLoadedParam, className: String) {
        log(Log.INFO, TAG, "Settings app detected, hooking Bluetooth icon handling")
        try {
            val headerControllerClass = Class.forName(className, false, param.defaultClassLoader)
            val updateIconMethod = headerControllerClass.getDeclaredMethod(
                "updateIcon",
                ImageView::class.java,
                String::class.java
            )

            hook(updateIconMethod).intercept { chain ->
                try {
                    log(Log.INFO, TAG, "Bluetooth icon hook called with args: ${chain.args.joinToString(", ")}")
                    val imageView = chain.args[0] as? ImageView
                    val iconUri = chain.args[1] as? String

                    if (imageView == null || iconUri == null) {
                        return@intercept chain.proceed()
                    }

                    val uri = iconUri.toUri()
                    if (!uri.toString().startsWith("android.resource://me.kavishdevar.librepods")) {
                        return@intercept chain.proceed()
                    }

                    log(Log.INFO, TAG, "Handling AirPods icon URI: $uri")

                    Handler(Looper.getMainLooper()).post {
                        try {
                            val context = imageView.context
                            val packageName = uri.authority ?: return@post
                            val packageContext = context.createPackageContext(
                                packageName,
                                Context.CONTEXT_IGNORE_SECURITY
                            )

                            val resPath = uri.pathSegments
                            if (resPath.size >= 2 && resPath[0] == "drawable") {
                                val resourceName = resPath[1]
                                val resourceId = packageContext.resources.getIdentifier(
                                    resourceName, "drawable", packageName
                                )

                                if (resourceId != 0) {
                                    val drawable = packageContext.resources.getDrawable(
                                        resourceId, packageContext.theme
                                    )
                                    imageView.setImageDrawable(drawable)
                                    imageView.alpha = 1.0f
                                    log(Log.INFO, TAG, "Successfully loaded icon from resource: $resourceName")
                                } else {
                                    log(Log.ERROR, TAG, "Resource not found: $resourceName")
                                }
                            }
                        } catch (e: Exception) {
                            log(Log.ERROR, TAG, "Error loading resource from URI $uri: ${e.message}")
                        }
                    }
                    null
                } catch (e: Exception) {
                    log(Log.ERROR, TAG, "Error in Bluetooth icon hook: ${e.message}")
                    chain.proceed()
                }
            }

            log(Log.INFO, TAG, "Successfully hooked updateIcon method in Bluetooth settings")
        } catch (e: Exception) {
            log(Log.ERROR, TAG, "Failed to hook Bluetooth icon handler: ${e.message}")
        }
    }
}


object NativeBridge {
    external fun setSdpHook(enabled: Boolean)
    external fun setFirstKeyExempt(addresses: ByteArray)
    external fun firstKeyHookState(): Int
}
