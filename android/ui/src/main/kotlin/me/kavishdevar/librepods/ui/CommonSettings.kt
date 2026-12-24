package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Settings behind the AirPods tab that the host app keeps itself and that count for every pair. Those of one pair are
 * in [DeviceSettings]. "Reset App Settings" leaves both alone.
 */
@Immutable
data class CommonSettings(
    /** After Bluetooth turns on, AirPods only connect if the connection rules allow it. */
    val rulesWhenBluetoothTurnsOn: Boolean = false,
    val hiResMic: HiResMicSettings = HiResMicSettings(),
    /** Low battery and fully charged. */
    val chargingNotifications: Boolean = false,
    val heartRate: HeartRateSettings = HeartRateSettings(),
    val access: PhoneAccess = PhoneAccess(),
)

/** What the host app may do on this phone. Some of the [CommonSettings] do nothing without it. */
@Immutable
data class PhoneAccess(
    /** Changing where audio goes, which only the root module allows. */
    val audioRouting: Boolean = true,
    /** LSPosed is turned on for Bluetooth. */
    val bluetoothHook: Boolean = true,
    /** LSPosed is turned on for System Framework. */
    val systemHook: Boolean = true,
)

@Immutable
data class HiResMicSettings(
    val enabled: Boolean = false,
    val onlyBluetoothApps: Boolean = true,
    val appCalls: Boolean = false,
    val noiseReduction: Boolean = false,
    /** Only does something while [onlyBluetoothApps] is off. */
    val silentStart: Boolean = true,
    val waitForQuiet: Boolean = true,
    /** Only counts while [waitForQuiet] is on. */
    val maxWaitSeconds: Int = 10,
    /** Only counts while [waitForQuiet] is off. */
    val keepOnSeconds: Int = 0,
)

/** When LibrePods measures while its heart rate page isn't open. */
enum class HeartRateBackground(val key: String, @param:StringRes val label: Int) {
    Off("off", R.string.lpui_off),
    Every5Minutes("every_5_minutes", R.string.lpui_every_5_minutes),
    Always("always", R.string.lpui_always);

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: Off
    }
}

@Immutable
data class HeartRateSettings(
    /** The general switch: the others do nothing without it. */
    val measure: Boolean = false,
    val background: HeartRateBackground = HeartRateBackground.Off,
    val healthConnect: Boolean = true,
    val allowApps: Boolean = false,
)

/** Keeps the [CommonSettings] of the host app. */
interface CommonSettingsStore {
    /** Backed by Compose state, so that pages follow a change from anywhere. */
    val values: CommonSettings

    /** [CommonSettings.access] can't be changed here. */
    fun update(change: (CommonSettings) -> CommonSettings)
}

/** Settings that don't do anything and are lost on restart. */
class SimulatedCommonSettings(
    initial: CommonSettings = CommonSettings(rulesWhenBluetoothTurnsOn = true, hiResMic = HiResMicSettings(enabled = true)),
) : CommonSettingsStore {
    override var values by mutableStateOf(initial)
        private set

    override fun update(change: (CommonSettings) -> CommonSettings) {
        values = change(values).copy(access = values.access)
    }
}
