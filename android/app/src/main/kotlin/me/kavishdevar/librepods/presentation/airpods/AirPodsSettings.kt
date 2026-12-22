package me.kavishdevar.librepods.presentation.airpods

import android.content.SharedPreferences
import androidx.core.content.edit
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AppleSettings
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.ui.DeviceSettings
import me.kavishdevar.librepods.ui.MicrophoneMode
import me.kavishdevar.librepods.ui.SettingChange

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
    )
}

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
    else -> null
}

/** What LibrePods has to remember about it, or null if only the AirPods do. */
internal fun SettingChange.savedIn(saved: AppleSettings): AppleSettings? = when (this) {
    is SettingChange.EarDetection -> saved.copy(earDetectionEnabled = on)
    is SettingChange.DisconnectWhenNotWearing -> saved.copy(disconnectWhenNotWearing = on)
    else -> null
}

/** The AirPods keep these, but never report them. LibrePods's own copy can be gone after a disconnect. */
internal val NeverReported = setOf(ControlCommandIdentifier.MIC_MODE)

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
