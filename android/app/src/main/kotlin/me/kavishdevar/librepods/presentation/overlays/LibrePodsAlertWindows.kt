package me.kavishdevar.librepods.presentation.overlays

import android.content.Context
import android.provider.Settings
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.services.lowestAirPod
import me.kavishdevar.librepods.ui.alerts.AlertForm
import me.kavishdevar.librepods.ui.alerts.AlertWindow
import me.kavishdevar.librepods.ui.alerts.AlertWindows
import me.kavishdevar.librepods.ui.alerts.LiveAlert
import me.kavishdevar.librepods.ui.alerts.ShapedAlert

/** What the Island and the card need from the alerts, by the pair they are about. */
internal interface AlertWindowActions {
    fun device(id: String): AppleDevice?
    fun open(id: String)

    /** The Island's Undo. */
    fun undoFromIsland(id: String)

    /** The card's Connect button. */
    fun connectFromCard(id: String)

    /** The user closed the card. */
    fun cardClosed(id: String)
}

/**
 * Draws alerts with the Island and the card, in place of live updates. What is shown and when is decided where the live
 * alerts' is: this only fills the windows.
 */
internal class LibrePodsAlertWindows(
    private val context: Context,
    private val island: IslandWindow,
    private val card: ProximityCardWindow,
    private val actions: AlertWindowActions,
) : AlertWindows {
    override val allowed get() = Settings.canDrawOverlays(context)

    override fun show(shaped: ShapedAlert, inPlace: Boolean) {
        val alert = shaped.alert
        val device = actions.device(alert.device.id) ?: return
        val state = device.state.value
        when (alert) {
            is LiveAlert.CaseOpen -> if (inPlace) {
                card.updateConnect(alert.connect)
                card.updateBatteries(state.battery)
            } else {
                card.show(
                    name = alert.device.name,
                    batteries = state.battery,
                    spec = AirPodsSpecs.getSpec(device.metadata.value.model),
                    connect = alert.connect,
                    onConnect = { actions.connectFromCard(alert.device.id) },
                    onDismissed = { actions.cardClosed(alert.device.id) },
                )
            }
            is LiveAlert.Connected, is LiveAlert.Moved -> {
                val controls = state.controlStates
                val mode = controls[ControlCommandIdentifier.LISTENING_MODE]?.getOrNull(0)?.toInt() ?: 3
                val strength = controls[ControlCommandIdentifier.AUTO_ANC_STRENGTH]?.getOrNull(0)?.toInt() ?: 50
                // Only the mode changes under a showing Island
                if (inPlace) return island.updateNoiseControl(mode, strength)
                island.show(
                    name = alert.device.name,
                    batteryLevel = state.battery.lowestAirPod() ?: 0,
                    type = when {
                        alert is LiveAlert.Moved -> IslandType.MOVED_TO_OTHER_DEVICE
                        (alert as LiveAlert.Connected).takenOver -> IslandType.TAKING_OVER
                        else -> IslandType.CONNECTED
                    },
                    otherDeviceName = (alert as? LiveAlert.Moved)?.to,
                    onReverseAction = { actions.undoFromIsland(alert.device.id) },
                    openApp = { actions.open(alert.device.id) },
                    showOffListeningMode = controls[ControlCommandIdentifier.ALLOW_OFF_OPTION]?.getOrNull(0)?.toInt() == 1,
                    noiseControlModeValue = mode,
                    onNoiseControlModeChanged = { device.setControlCommand(ControlCommandIdentifier.LISTENING_MODE, it) },
                    adaptiveStrength = strength,
                    onAdaptiveStrengthChanged = { device.setControlCommand(ControlCommandIdentifier.AUTO_ANC_STRENGTH, it) },
                    forcedState = if (shaped.form == AlertForm.Pill) IslandState.COMPACT else IslandState.EXPANDED,
                )
            }
            // Never drawn by a window, see shapeOf
            is LiveAlert.ModeChanged, is LiveAlert.LowBattery -> Unit
        }
    }

    override fun close(window: AlertWindow) = when (window) {
        AlertWindow.Island -> island.close()
        AlertWindow.Card -> card.close()
    }
}
