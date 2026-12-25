package me.kavishdevar.librepods.presentation.airpods

import android.content.SharedPreferences
import androidx.core.content.edit
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.ui.ConnectionRule
import me.kavishdevar.librepods.ui.DeviceSettings
import me.kavishdevar.librepods.ui.HeartRateLimitRange
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.MicrophoneMode
import me.kavishdevar.librepods.ui.PressDuration
import me.kavishdevar.librepods.ui.PressGesture
import me.kavishdevar.librepods.ui.PressSpeed
import me.kavishdevar.librepods.ui.SettingChange
import me.kavishdevar.librepods.ui.SwipeWait
import me.kavishdevar.librepods.ui.TakeoverRule
import kotlin.math.roundToInt

/*
 * The settings on the pages behind the shared AirPods page: how the AirPods encode them, in both directions.
 */

/**
 * [controls] are the AirPods' values, [saved] is what LibrePods keeps itself. A setting is left out if the model
 * doesn't have it, if it needs premium, or as long as its value is unknown.
 */
internal fun deviceSettings(
    capabilities: Set<BaseCapability>,
    controls: ControlValues,
    saved: AppleSettings,
    isPremium: Boolean,
    canDisconnectAudio: Boolean,
): DeviceSettings {
    fun premium(identifier: ControlCommandIdentifier, capability: BaseCapability? = null): Boolean? =
        if (isPremium && (capability == null || capability in capabilities)) controls.isOn(identifier) else null

    return DeviceSettings(
        // The same rule as in LibrePodsService, which also counts an unknown value as on
        earDetection = controls.isOn(ControlCommandIdentifier.EAR_DETECTION_CONFIG) != false || saved.earDetectionEnabled,
        disconnectWhenNotWearing = saved.disconnectWhenNotWearing,
        canDisconnectAudio = canDisconnectAudio,
        personalizedVolume = premium(ControlCommandIdentifier.ADAPTIVE_VOLUME_CONFIG, BaseCapability.ADAPTIVE_VOLUME),
        pauseWhenAsleep = premium(ControlCommandIdentifier.SLEEP_DETECTION_CONFIG, BaseCapability.SLEEP_DETECTION),
        microphone = when (controls.byte(ControlCommandIdentifier.MIC_MODE)?.toInt()) {
            1 -> MicrophoneMode.AlwaysRight
            2 -> MicrophoneMode.AlwaysLeft
            else -> MicrophoneMode.Automatic
        },
        holdModes = if (BaseCapability.STEM_CONFIG in capabilities) controls.holdModes.orEmpty() else null,
        muteGesture = when (controls[ControlCommandIdentifier.CALL_MANAGEMENT_CONFIG]?.getOrNull(1)?.toInt()) {
            2 -> PressGesture.PressTwice
            else -> PressGesture.PressOnce
        },
        // Without premium it can only be turned off, like on the old page
        headGestures = saved.headGesturesEnabled.takeIf { BaseCapability.HEAD_GESTURES in capabilities && (isPremium || it) },
        pressSpeed = when (controls.byte(ControlCommandIdentifier.DOUBLE_CLICK_INTERVAL)?.toInt()) {
            1 -> PressSpeed.Slower
            2 -> PressSpeed.Slowest
            else -> PressSpeed.Default
        },
        pressDuration = when (controls.byte(ControlCommandIdentifier.CLICK_HOLD_INTERVAL)?.toInt()) {
            1 -> PressDuration.Shorter
            2 -> PressDuration.Shortest
            else -> PressDuration.Default
        },
        oneAirPodAnc = premium(ControlCommandIdentifier.ONE_BUD_ANC_MODE),
        toneVolume = controls.toneVolume?.takeIf { isPremium }?.toFloat(),
        volumeSwipe = premium(ControlCommandIdentifier.VOLUME_SWIPE_MODE, BaseCapability.SWIPE_FOR_VOLUME),
        swipeWait = if (BaseCapability.SWIPE_FOR_VOLUME in capabilities) {
            when (controls.byte(ControlCommandIdentifier.VOLUME_SWIPE_INTERVAL)?.toInt()) {
                1 -> SwipeWait.Longer
                2 -> SwipeWait.Longest
                else -> SwipeWait.Default
            }
        } else {
            null
        },
        optimizedChargeLimit = controls.isOn(ControlCommandIdentifier.DYNAMIC_END_OF_CHARGE),
        en352 = premium(ControlCommandIdentifier.PPE_TOGGLE_CONFIG, BaseCapability.PPE),
        connectionRule = when (controls.byte(ControlCommandIdentifier.SMART_ROUTING_MODE)?.toInt()) {
            1 -> ConnectionRule.Automatically
            2 -> ConnectionRule.WhenLastConnected
            else -> null
        },
        connectWhenFree = saved.alwaysConnectWhenAccessoryDisconnected,
        incomingCalls = TakeoverRule(
            whenFree = saved.connectOnPhoneWhenAccessoryDisconnected,
            whenIdle = saved.connectOnPhoneWhenAccessoryIdle,
            whenPlaying = saved.connectOnPhoneWhenAccessoryMusic,
        ),
        media = TakeoverRule(
            whenFree = saved.connectOnMediaWhenAccessoryDisconnected,
            whenIdle = saved.connectOnMediaWhenAccessoryIdle,
            whenPlaying = saved.connectOnMediaWhenAccessoryMusic,
        ),
        heartRateAlert = saved.hrmAlertEnabled.takeIf { BaseCapability.HRM in capabilities },
        heartRateLimit = saved.hrmAlertThreshold.coerceIn(HeartRateLimitRange).takeIf { BaseCapability.HRM in capabilities },
    )
}

/** One bit for each listening mode that press and hold cycles through. Null while nobody knows them. */
internal val ControlValues.holdModes: Set<ListeningMode>?
    get() = byte(ControlCommandIdentifier.LISTENING_MODE_CONFIGS)?.toInt()?.let { bits ->
        ListeningMode.entries.filter { bits and it.holdBit != 0 }.toSet()
    }

private val ListeningMode.holdBit: Int
    get() = when (this) {
        ListeningMode.Off -> 0x01
        ListeningMode.NoiseCancellation -> 0x02
        ListeningMode.Transparency -> 0x04
        ListeningMode.Adaptive -> 0x08
    }

/** The AirPods need two modes to switch between. */
internal const val MinHoldModes = 2

/** In percent. */
internal val ControlValues.toneVolume: Int?
    get() = byte(ControlCommandIdentifier.CHIME_VOLUME)?.toInt()

/** A value for the AirPods. */
internal class ControlChange(val identifier: ControlCommandIdentifier, vararg bytes: Int) {
    val value = ByteArray(bytes.size) { bytes[it].toByte() }

    constructor(identifier: ControlCommandIdentifier, on: Boolean) : this(identifier, if (on) 1 else 2)
}

/** What to send to the AirPods, or null if there's nothing to tell them. */
internal fun SettingChange.toControlChange(): ControlChange? = when (this) {
    is SettingChange.EarDetection -> ControlChange(ControlCommandIdentifier.EAR_DETECTION_CONFIG, on)
    is SettingChange.PersonalizedVolume -> ControlChange(ControlCommandIdentifier.ADAPTIVE_VOLUME_CONFIG, on)
    is SettingChange.PauseWhenAsleep -> ControlChange(ControlCommandIdentifier.SLEEP_DETECTION_CONFIG, on)
    is SettingChange.Microphone -> ControlChange(
        ControlCommandIdentifier.MIC_MODE,
        when (mode) {
            MicrophoneMode.Automatic -> 0
            MicrophoneMode.AlwaysRight -> 1
            MicrophoneMode.AlwaysLeft -> 2
        },
    )
    is SettingChange.HoldModes -> if (modes.size < MinHoldModes) {
        null
    } else {
        ControlChange(ControlCommandIdentifier.LISTENING_MODE_CONFIGS, modes.sumOf { it.holdBit })
    }
    is SettingChange.MuteGesture -> ControlChange(
        ControlCommandIdentifier.CALL_MANAGEMENT_CONFIG,
        0,
        when (gesture) {
            PressGesture.PressOnce -> 3
            PressGesture.PressTwice -> 2
        },
    )
    is SettingChange.Speed -> ControlChange(
        ControlCommandIdentifier.DOUBLE_CLICK_INTERVAL,
        when (speed) {
            PressSpeed.Default -> 0
            PressSpeed.Slower -> 1
            PressSpeed.Slowest -> 2
        },
    )
    is SettingChange.Duration -> ControlChange(
        ControlCommandIdentifier.CLICK_HOLD_INTERVAL,
        when (duration) {
            PressDuration.Default -> 0
            PressDuration.Shorter -> 1
            PressDuration.Shortest -> 2
        },
    )
    is SettingChange.OneAirPodAnc -> ControlChange(ControlCommandIdentifier.ONE_BUD_ANC_MODE, on)
    // The AirPods send the second byte along with the volume, and always this one
    is SettingChange.ToneVolume -> ControlChange(ControlCommandIdentifier.CHIME_VOLUME, percent.roundToInt(), 0x50)
    is SettingChange.VolumeSwipe -> ControlChange(ControlCommandIdentifier.VOLUME_SWIPE_MODE, on)
    is SettingChange.Wait -> ControlChange(
        ControlCommandIdentifier.VOLUME_SWIPE_INTERVAL,
        when (wait) {
            SwipeWait.Default -> 0
            SwipeWait.Longer -> 1
            SwipeWait.Longest -> 2
        },
    )
    is SettingChange.OptimizedChargeLimit -> ControlChange(ControlCommandIdentifier.DYNAMIC_END_OF_CHARGE, on)
    is SettingChange.En352 -> ControlChange(ControlCommandIdentifier.PPE_TOGGLE_CONFIG, on)
    is SettingChange.Connection ->
        ControlChange(ControlCommandIdentifier.SMART_ROUTING_MODE, on = rule == ConnectionRule.Automatically)
    // Only LibrePods uses these
    is SettingChange.DisconnectWhenNotWearing, is SettingChange.HeadGestures,
    is SettingChange.ConnectWhenFree, is SettingChange.IncomingCalls, is SettingChange.Media,
    is SettingChange.HeartRateAlert, is SettingChange.HeartRateLimit,
    -> null
    // HearingSettings
    is SettingChange.LoudSoundReduction, is SettingChange.CustomizeTransparency, is SettingChange.Transparency,
    is SettingChange.ConversationBoost,
    -> null
}

/** What LibrePods has to remember about it, or null if only the AirPods do. */
internal fun SettingChange.savedIn(saved: AppleSettings): AppleSettings? = when (this) {
    is SettingChange.EarDetection -> saved.copy(earDetectionEnabled = on)
    is SettingChange.DisconnectWhenNotWearing -> saved.copy(disconnectWhenNotWearing = on)
    is SettingChange.HeadGestures -> saved.copy(headGesturesEnabled = on)
    is SettingChange.ConnectWhenFree -> saved.copy(alwaysConnectWhenAccessoryDisconnected = on)
    is SettingChange.IncomingCalls -> saved.copy(
        connectOnPhoneWhenAccessoryDisconnected = choice.rule.whenFree,
        connectOnPhoneWhenAccessoryIdle = choice.rule.whenIdle,
        connectOnPhoneWhenAccessoryMusic = choice.rule.whenPlaying,
    )
    is SettingChange.Media -> saved.copy(
        connectOnMediaWhenAccessoryDisconnected = choice.rule.whenFree,
        connectOnMediaWhenAccessoryIdle = choice.rule.whenIdle,
        connectOnMediaWhenAccessoryMusic = choice.rule.whenPlaying,
    )
    is SettingChange.HeartRateAlert -> saved.copy(hrmAlertEnabled = on)
    is SettingChange.HeartRateLimit -> saved.copy(hrmAlertThreshold = beatsPerMinute)
    else -> null
}

/**
 * The AirPods keep these, but don't report them, not even when they connect (AirPods Pro 3). LibrePods's own copy can be
 * gone after a disconnect. If they do report one, the reported value counts.
 */
internal val NeverReported = setOf(
    ControlCommandIdentifier.MIC_MODE,
    ControlCommandIdentifier.LISTENING_MODE_CONFIGS,
    ControlCommandIdentifier.SMART_ROUTING_MODE,
)

/** The [NeverReported] values that were sent last. Not in the Room database, whose version would have to change. */
internal class RememberedControls(private val prefs: SharedPreferences, private val macAddress: MacAddress) {
    var values: ControlValues = NeverReported.mapNotNull { identifier ->
        prefs.getInt(key(identifier), -1).takeIf { it >= 0 }?.let { identifier to byteArrayOf(it.toByte()) }
    }.toMap()
        private set

    fun remember(controls: ControlValues) {
        val new = controls.filter { (identifier, value) ->
            identifier in NeverReported && value.isNotEmpty() && !value.contentEquals(values[identifier])
        }
        if (new.isEmpty()) return
        values = values + new
        prefs.edit { new.forEach { (identifier, value) -> putInt(key(identifier), value[0].toInt() and 0xFF) } }
    }

    private fun key(identifier: ControlCommandIdentifier) = "${macAddress.value}/${identifier.name}"
}
