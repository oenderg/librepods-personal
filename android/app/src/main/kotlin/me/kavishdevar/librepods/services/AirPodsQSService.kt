/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

@file:OptIn(ExperimentalEncodingApi::class)

package me.kavishdevar.librepods.services

import android.annotation.SuppressLint
import android.app.Dialog
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.NoiseControlMode
import me.kavishdevar.librepods.presentation.activities.MainActivity
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.BatteryTileLook
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.TileBattery
import me.kavishdevar.librepods.ui.batteryTileIcon
import me.kavishdevar.librepods.ui.batteryTileLabel
import me.kavishdevar.librepods.ui.batteryTileName
import me.kavishdevar.librepods.ui.onTile
import me.kavishdevar.librepods.ui.tilePopupDialog
import me.kavishdevar.librepods.ui.R as uiR
import kotlin.io.encoding.ExperimentalEncodingApi

class AirPodsQSService : TileService() {

    private var listeningScope: CoroutineScope? = null
    private var deviceObserveJob: Job? = null
    private var activeDialog: Dialog? = null

    private var currentDevice: AppleDevice? = null
    private var currentAncMode: Int = NoiseControlMode.TRANSPARENCY.ordinal + 1
    private var battery: TileBattery? = null
    private var allowOffMode: Boolean = false
    private var isAirPodsConnected: Boolean = false
    private var reconnecting: Boolean = false

    private val handler = Handler(Looper.getMainLooper())
    private val clearReconnecting = Runnable {
        reconnecting = false
        updateTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        Log.d(TAG, "onStartListening")

        listeningScope?.cancel()
        val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        listeningScope = scope

        val service = LibrePodsService.instance
        if (service != null) {
            scope.launch {
                service.devices.collectLatest { devicesMap ->
                    val appleDevices = devicesMap.values.filterIsInstance<AppleDevice>()
                    val target = appleDevices.firstOrNull {
                        it.connectionState.value == ConnectionState.CONNECTED
                    } ?: appleDevices.firstOrNull()

                    observeDevice(scope, target)
                }
            }
        } else {
            currentDevice = null
            isAirPodsConnected = false
            updateTile()
        }
    }

    private fun observeDevice(scope: CoroutineScope, device: AppleDevice?) {
        deviceObserveJob?.cancel()
        currentDevice = device
        battery = null
        if (device == null) {
            isAirPodsConnected = false
            updateTile()
            return
        }

        deviceObserveJob = scope.launch {
            val id = device.macAddress.value
            // With the saved levels and the rule for old ones, as on the pages
            val batteries = (application as LibrePodsApplication).sharedUi.airPods.state
                .map { it.device(id)?.battery?.onTile() }
                .distinctUntilChanged()
            combine(device.connectionState, device.state, device.metadata, batteries) { connState, appleState, _, levels ->
                Triple(connState, appleState, levels)
            }.collectLatest { (connState, appleState, levels) ->
                battery = levels
                val connected = connState == ConnectionState.CONNECTED
                isAirPodsConnected = connected
                if (connected) {
                    reconnecting = false
                    handler.removeCallbacks(clearReconnecting)
                }
                allowOffMode = appleState.controlStates[ControlCommandIdentifier.ALLOW_OFF_OPTION]
                    ?.getOrNull(0)?.toInt() == 1
                currentAncMode = appleState.controlStates[ControlCommandIdentifier.LISTENING_MODE]
                    ?.getOrNull(0)?.toInt()
                    ?: NoiseControlMode.TRANSPARENCY.ordinal + 1
                updateTile()
            }
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        Log.d(TAG, "onStopListening")
        // Do NOT dismiss activeDialog here: showing a QS dialog causes SystemUI (e.g. ColorOS)
        // to pause the tile and invoke onStopListening() immediately after showDialog().
        deviceObserveJob?.cancel()
        deviceObserveJob = null
        listeningScope?.cancel()
        listeningScope = null
        handler.removeCallbacks(clearReconnecting)
    }

    override fun onDestroy() {
        dismissActiveDialog()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        Log.d(TAG, "onClick - Connected: $isAirPodsConnected, Mode: $currentAncMode")
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val behavior = prefs.getString(PREF_QS_TILE_BEHAVIOR, BEHAVIOR_DIALOG)
        if (!isAirPodsConnected) {
            val disconnected = prefs.getString(PREF_QS_TILE_DISCONNECTED_BEHAVIOR, DISCONNECTED_CONNECT)
            val shouldReconnect = behavior == BEHAVIOR_CONNECT_TOGGLE ||
                behavior == BEHAVIOR_CYCLE_ALL ||
                behavior == BEHAVIOR_CYCLE_SELECTED ||
                disconnected != DISCONNECTED_FOLLOW_TAP
            if (shouldReconnect) {
                reconnect()
            } else if (behavior == BEHAVIOR_OPEN_APP) {
                launchMainActivity()
            } else {
                showListeningModeDialog()
            }
            return
        }

        when (behavior) {
            BEHAVIOR_OPEN_APP -> launchMainActivity()
            BEHAVIOR_CONNECT_TOGGLE -> currentDevice?.let { device ->
                CoroutineScope(Dispatchers.IO).launch { device.disconnectByUser() }
            }
            BEHAVIOR_CYCLE_ALL -> cycleAncMode(selectedOnly = false)
            BEHAVIOR_CYCLE_SELECTED -> cycleAncMode(selectedOnly = true)
            else -> showListeningModeDialog()
        }
    }

    private fun dismissActiveDialog() {
        try {
            activeDialog?.dismiss()
        } catch (_: Exception) {
        }
        activeDialog = null
    }

    private fun showListeningModeDialog() {
        val device = currentDevice ?: run {
            launchMainActivity()
            return
        }
        activeDialog?.takeIf { it.isShowing }?.let { open ->
            // Android refuses a new dialog right after one is dismissed. Showing the open one again only closes the shade
            runCatching { showDialog(open) }.onFailure { Log.w(TAG, "Failed to show the open QS dialog again", it) }
            return
        }
        dismissActiveDialog()

        try {
            // Made here if the app hasn't been opened since the process started
            val ui = (application as LibrePodsApplication).sharedUi
            val id = device.macAddress.value
            val dialog = tilePopupDialog(
                context = this,
                state = ui.state,
                device = {
                    val devices by ui.airPods.state.collectAsState()
                    devices.device(id)
                },
                actions = ui.airPods,
                onOpenApp = ::launchMainActivity,
                connectingDeviceId = {
                    val devices by ui.airPods.state.collectAsState()
                    devices.connectingDeviceId
                },
            )
            dialog.setOnDismissListener { if (activeDialog === dialog) activeDialog = null }
            activeDialog = dialog
            showDialog(dialog)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show QS dialog, falling back", e)
            dismissActiveDialog()
            if (isAirPodsConnected) cycleAncMode() else launchMainActivity()
        }
    }

    private fun reconnect() {
        if (reconnecting) {
            Log.d(TAG, "Tile clicked while already reconnecting.")
            return
        }
        val service = LibrePodsService.instance
        val device = currentDevice
            ?: service?.devices?.value?.values?.filterIsInstance<AppleDevice>()?.firstOrNull()
        if (service == null || device == null) {
            Log.d(TAG, "Tile clicked while disconnected with no service/device; opening app.")
            launchMainActivity()
            return
        }
        Log.d(TAG, "Tile clicked while disconnected; reconnecting to ${device.macAddress.toRedactedString()}.")
        reconnecting = true
        updateTile()
        device.connectByUser()
        handler.removeCallbacks(clearReconnecting)
        handler.postDelayed(clearReconnecting, RECONNECT_TIMEOUT_MS)
    }

    private fun launchMainActivity() {
        try {
            val intent = MainActivity.airPodsIntent(this)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                @SuppressLint("StartActivityAndCollapseDeprecated")
                startActivityAndCollapse(intent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error launching MainActivity", e)
        }
    }

    private fun cycleAncMode(selectedOnly: Boolean = false) {
        val device = currentDevice ?: return
        val nextMode = getNextAncMode(selectedOnly)
        Log.d(TAG, "Cycling ANC mode from $currentAncMode to $nextMode (selectedOnly=$selectedOnly)")
        CoroutineScope(Dispatchers.IO).launch {
            device.setControlCommand(
                ControlCommandIdentifier.LISTENING_MODE,
                nextMode
            )
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val fallback = getString(uiR.string.lpui_airpods)
        val metadata = currentDevice?.metadata?.value
        val deviceName = metadata?.name?.takeIf { it.isNotBlank() }
        val modelName = metadata?.modelName?.takeIf { it.isNotBlank() }

        val look = BatteryTileLook.read(getSharedPreferences("settings", MODE_PRIVATE))
        // Nearby AirPods tell their levels without a connection, but old ones say nothing about now
        val levels = battery?.takeIf { isAirPodsConnected || it.all.none(BatteryReading::stale) }
        val mode = currentAncMode.takeIf { isAirPodsConnected }
        val modeName = mode?.let(::getModeLabel)
        val status = modeName ?: deviceName ?: fallback
        val isReconnecting = reconnecting && !isAirPodsConnected

        // Keep the tile clickable while disconnected so a tap can reconnect.
        tile.state = if (isAirPodsConnected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        // ColorOS hides tile.subtitle for third-party tiles, so show Reconnecting in the label too.
        tile.label = if (isReconnecting) {
            getString(R.string.reconnecting)
        } else {
            batteryTileLabel(
                text = look.text,
                battery = levels,
                deviceName = deviceName,
                modelName = modelName,
                modeName = modeName,
                fallback = fallback,
            )
        }
        tile.contentDescription = when {
            isReconnecting -> getString(R.string.reconnecting)
            levels != null -> "$status, ${batteryTileName(levels)}"
            else -> status
        }
        tile.subtitle = when {
            isAirPodsConnected -> deviceName ?: fallback
            reconnecting -> getString(R.string.reconnecting)
            else -> getString(R.string.tap_to_reconnect)
        }
        tile.icon = if (look.ring && levels != null) {
            Icon.createWithBitmap(batteryTileIcon(this, levels, mode?.let(::listeningMode), look))
        } else {
            Icon.createWithResource(this, if (mode != null) getModeIcon(mode) else R.drawable.ic_airpods_square)
        }

        try {
            tile.updateTile()
        } catch (e: Exception) {
            Log.e(TAG, "Error updating tile", e)
        }
    }

    private fun getAvailableModes(selectedOnly: Boolean = false): List<Int> {
        val all = mutableListOf(
            NoiseControlMode.TRANSPARENCY.ordinal + 1,
            NoiseControlMode.ADAPTIVE.ordinal + 1,
            NoiseControlMode.NOISE_CANCELLATION.ordinal + 1
        )
        if (allowOffMode) {
            all.add(0, NoiseControlMode.OFF.ordinal + 1)
        }
        if (!selectedOnly) return all

        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val mask = prefs.getInt(PREF_QS_TILE_CYCLE_MODES, DEFAULT_CYCLE_MODES_MASK)

        val filtered = all.filter { mode ->
            val bit = when (mode) {
                NoiseControlMode.OFF.ordinal + 1 -> MODE_BIT_OFF
                NoiseControlMode.NOISE_CANCELLATION.ordinal + 1 -> MODE_BIT_ANC
                NoiseControlMode.TRANSPARENCY.ordinal + 1 -> MODE_BIT_TRANSPARENCY
                NoiseControlMode.ADAPTIVE.ordinal + 1 -> MODE_BIT_ADAPTIVE
                else -> 0
            }
            (mask and bit) != 0
        }
        return if (filtered.size >= 2) filtered else all
    }

    private fun getNextAncMode(selectedOnly: Boolean = false): Int {
        val availableModes = getAvailableModes(selectedOnly)
        val currentIndex = availableModes.indexOf(currentAncMode)
        val nextIndex = (currentIndex + 1) % availableModes.size
        return availableModes[nextIndex]
    }

    private fun getModeLabel(mode: Int): String {
        return when (mode) {
            NoiseControlMode.OFF.ordinal + 1 -> getString(R.string.off)
            NoiseControlMode.TRANSPARENCY.ordinal + 1 -> getString(R.string.transparency)
            NoiseControlMode.ADAPTIVE.ordinal + 1 -> getString(R.string.adaptive)
            NoiseControlMode.NOISE_CANCELLATION.ordinal + 1 -> getString(R.string.noise_cancellation)
            else -> getString(R.string.listening_mode)
        }
    }

    private fun listeningMode(mode: Int): ListeningMode? = when (mode) {
        NoiseControlMode.OFF.ordinal + 1 -> ListeningMode.Off
        NoiseControlMode.TRANSPARENCY.ordinal + 1 -> ListeningMode.Transparency
        NoiseControlMode.ADAPTIVE.ordinal + 1 -> ListeningMode.Adaptive
        NoiseControlMode.NOISE_CANCELLATION.ordinal + 1 -> ListeningMode.NoiseCancellation
        else -> null
    }

    private fun getModeIcon(mode: Int): Int {
        return when (mode) {
            NoiseControlMode.OFF.ordinal + 1 -> R.drawable.ic_noise_cancellation
            NoiseControlMode.TRANSPARENCY.ordinal + 1 -> R.drawable.ic_transparency
            NoiseControlMode.ADAPTIVE.ordinal + 1 -> R.drawable.ic_adaptive
            NoiseControlMode.NOISE_CANCELLATION.ordinal + 1 -> R.drawable.ic_noise_cancellation
            else -> R.drawable.ic_airpods_square
        }
    }

    override fun onTileAdded() {
        super.onTileAdded()
        Log.d(TAG, "Tile added")
    }

    companion object {
        private const val TAG = "AirPodsQSService"
        private const val RECONNECT_TIMEOUT_MS = 6_000L

        const val PREF_QS_TILE_BEHAVIOR = "qs_tile_behavior"
        const val PREF_QS_TILE_DISCONNECTED_BEHAVIOR = "qs_tile_disconnected_behavior"
        const val PREF_QS_TILE_HOLD_BEHAVIOR = "qs_tile_hold_behavior"
        const val PREF_QS_TILE_CYCLE_MODES = "qs_tile_cycle_modes"

        const val BEHAVIOR_DIALOG = "dialog"
        const val BEHAVIOR_CYCLE_ALL = "cycle_all"
        const val BEHAVIOR_CYCLE_SELECTED = "cycle_selected"
        const val BEHAVIOR_CONNECT_TOGGLE = "connect_toggle"
        const val BEHAVIOR_OPEN_APP = "open_app"

        const val DISCONNECTED_CONNECT = "connect"
        const val DISCONNECTED_FOLLOW_TAP = "follow_tap"

        const val MODE_BIT_OFF = 0x01
        const val MODE_BIT_ANC = 0x02
        const val MODE_BIT_TRANSPARENCY = 0x04
        const val MODE_BIT_ADAPTIVE = 0x08
        const val DEFAULT_CYCLE_MODES_MASK = MODE_BIT_ANC or MODE_BIT_TRANSPARENCY or MODE_BIT_ADAPTIVE
    }
}
