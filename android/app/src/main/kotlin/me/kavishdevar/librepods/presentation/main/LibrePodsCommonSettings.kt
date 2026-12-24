package me.kavishdevar.librepods.presentation.main

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import me.kavishdevar.librepods.data.xposed.XposedRemotePref
import me.kavishdevar.librepods.services.AirPodsPreferences
import me.kavishdevar.librepods.services.HiResMicManager
import me.kavishdevar.librepods.services.LibrePodsService
import me.kavishdevar.librepods.ui.CommonSettings
import me.kavishdevar.librepods.ui.CommonSettingsStore
import me.kavishdevar.librepods.ui.HeartRateSettings
import me.kavishdevar.librepods.ui.HiResMicSettings
import me.kavishdevar.librepods.ui.PhoneAccess
import me.kavishdevar.librepods.utils.PREF_HOLD_BT_AUTOCONNECT

/**
 * LibrePods's settings for all AirPods. Each stays where the old pages, [HiResMicManager] and the LSPosed module read
 * it, and only what was changed is written.
 */
internal class LibrePodsCommonSettings(
    /** [HiResMicManager] listens to these, so changes apply right away. */
    private val micPrefs: SharedPreferences,
    /** [LibrePodsService] listens to these. */
    private val airPodsPrefs: SharedPreferences,
    private val modulePrefs: XposedRemotePref,
    private val access: () -> PhoneAccess,
    /** Saving is on by itself once it's allowed. */
    private val canSaveToHealthConnect: () -> Boolean,
) : CommonSettingsStore {
    override var values by mutableStateOf(read())
        private set

    // Kept here: the preferences hold their listeners weakly
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }

    init {
        micPrefs.registerOnSharedPreferenceChangeListener(listener)
        airPodsPrefs.registerOnSharedPreferenceChangeListener(listener)
    }

    /** LSPosed doesn't tell when it becomes available, so this has to be called then. */
    fun refresh() {
        values = read()
    }

    private fun read() = CommonSettings(
        rulesWhenBluetoothTurnsOn = modulePrefs.getBoolean(PREF_HOLD_BT_AUTOCONNECT, false),
        hiResMic = HiResMicSettings(
            enabled = micPrefs.getBoolean(HiResMicManager.KEY_ENABLED, false),
            onlyBluetoothApps = micPrefs.getBoolean(HiResMicManager.KEY_ONLY_BT_APPS, true),
            appCalls = micPrefs.getBoolean(HiResMicManager.KEY_VOIP, false),
            noiseReduction = micPrefs.getBoolean(HiResMicManager.KEY_NOISE_REDUCTION, false),
            silentStart = micPrefs.getBoolean(HiResMicManager.KEY_SILENT_START, true),
            waitForQuiet = micPrefs.getBoolean(HiResMicManager.KEY_WAIT_FOR_QUIET, HiResMicManager.DEFAULT_WAIT_FOR_QUIET),
            maxWaitSeconds = micPrefs.getInt(HiResMicManager.KEY_QUIET_MAX_S, HiResMicManager.DEFAULT_QUIET_MAX_S)
                .coerceIn(HiResMicManager.MIN_QUIET_MAX_S, HiResMicManager.MAX_QUIET_MAX_S),
            keepOnSeconds = micPrefs.getInt(HiResMicManager.KEY_LINGER_S, 0).coerceIn(0, HiResMicManager.MAX_LINGER_S),
        ),
        access = access(),
    ).with(AirPodsPreferences.read(airPodsPrefs, saveToHealthConnect = canSaveToHealthConnect()))

    override fun update(change: (CommonSettings) -> CommonSettings) {
        val old = values
        val new = change(old)
        if (new.hiResMic != old.hiResMic) {
            micPrefs.edit {
                fun put(key: String, value: (HiResMicSettings) -> Boolean) {
                    if (value(new.hiResMic) != value(old.hiResMic)) putBoolean(key, value(new.hiResMic))
                }
                put(HiResMicManager.KEY_ENABLED) { it.enabled }
                put(HiResMicManager.KEY_ONLY_BT_APPS) { it.onlyBluetoothApps }
                put(HiResMicManager.KEY_VOIP) { it.appCalls }
                put(HiResMicManager.KEY_NOISE_REDUCTION) { it.noiseReduction }
                put(HiResMicManager.KEY_SILENT_START) { it.silentStart }
                put(HiResMicManager.KEY_WAIT_FOR_QUIET) { it.waitForQuiet }
                if (new.hiResMic.maxWaitSeconds != old.hiResMic.maxWaitSeconds) {
                    putInt(HiResMicManager.KEY_QUIET_MAX_S, new.hiResMic.maxWaitSeconds)
                }
                if (new.hiResMic.keepOnSeconds != old.hiResMic.keepOnSeconds) {
                    putInt(HiResMicManager.KEY_LINGER_S, new.hiResMic.keepOnSeconds)
                }
            }
        }
        new.forService().save(airPodsPrefs, old = old.forService())
        if (new.rulesWhenBluetoothTurnsOn != old.rulesWhenBluetoothTurnsOn) {
            modulePrefs.putBoolean(PREF_HOLD_BT_AUTOCONNECT, new.rulesWhenBluetoothTurnsOn)
        }
        refresh()
    }
}

private fun CommonSettings.with(saved: AirPodsPreferences) = copy(
    chargingNotifications = saved.chargingNotifications,
    heartRate = HeartRateSettings(
        measure = saved.measureHeartRate,
        background = saved.heartRateBackground,
        healthConnect = saved.saveToHealthConnect,
        allowApps = saved.allowAppsToMeasure,
    ),
)

private fun CommonSettings.forService() = AirPodsPreferences(
    chargingNotifications = chargingNotifications,
    measureHeartRate = heartRate.measure,
    heartRateBackground = heartRate.background,
    saveToHealthConnect = heartRate.healthConnect,
    allowAppsToMeasure = heartRate.allowApps,
)
