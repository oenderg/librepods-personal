package me.kavishdevar.librepods.services

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.net.toUri
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacketLog
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.ControlCommandPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.bluetooth.aacp.types.MessageOpcode
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.core.devices.PacketDestination
import me.kavishdevar.librepods.presentation.activities.MainActivity
import me.kavishdevar.librepods.presentation.airpods.controlValue
import me.kavishdevar.librepods.presentation.airpods.hasListeningModes
import me.kavishdevar.librepods.presentation.airpods.listeningModeOf
import me.kavishdevar.librepods.presentation.airpods.listeningModeState
import me.kavishdevar.librepods.presentation.airpods.toDeviceBattery
import me.kavishdevar.librepods.presentation.airpods.toDeviceInfo
import me.kavishdevar.librepods.presentation.overlays.AlertWindowActions
import me.kavishdevar.librepods.receivers.LiveAlertReceiver
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.BatteryCharge
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.alerts.AlertDevice
import me.kavishdevar.librepods.ui.alerts.AlertPlatform
import me.kavishdevar.librepods.ui.alerts.AlertWindow
import me.kavishdevar.librepods.ui.alerts.AlertWindows
import me.kavishdevar.librepods.ui.alerts.LiveAlert
import me.kavishdevar.librepods.ui.alerts.LiveAlertIntents
import me.kavishdevar.librepods.ui.alerts.LiveAlerts
import me.kavishdevar.librepods.ui.alerts.LowPart
import me.kavishdevar.librepods.ui.alerts.shapeOf

/**
 * Turns what happens to the AirPods into the alerts around the camera, drawn as live updates or by the app's [windows].
 * Can be called from any thread: everything runs on the main one. Only decides what is said, never what happens with the
 * AirPods.
 */
internal class LibrePodsAlerts(
    private val context: Context,
    private val settings: () -> AppSettings,
    /** Whether A2DP or HFP to the AirPods is connected, null while that isn't known. */
    private val audioHere: (AppleDevice) -> Boolean?,
    /** While another device has the AirPods. */
    private val handedOver: (MacAddress) -> Boolean,
    /** While another device is connected to the AirPods too. */
    private val shared: (AppleDevice) -> Boolean,
    /** Whether a bud going into an ear brings the audio here by itself. */
    private val putInBringsAudio: (AppleDevice) -> Boolean,
    /** The Connect button of the case's banner. */
    private val connect: (AppleDevice) -> Unit,
    windows: (AlertWindowActions) -> AlertWindows,
) : LiveAlertIntents, AlertWindowActions {
    private val handler = Handler(Looper.getMainLooper())
    private val alerts by lazy { LiveAlerts(context, this, AlertPlatform.current, windows(this)) }

    private val startedAt = SystemClock.elapsedRealtime()

    private class AlertedPair(val device: AppleDevice, startedAt: Long) {
        val mode = ListeningModeChangeRule()
        val connected = ConnectedAlertRule(startedAt)
        var read = AACPPacketLog()
        /** Takes them back after they moved away. */
        var undo: (() -> Unit)? = null
        var caseRedrawPending = false
        /** When an AirPod last moved, which its battery report follows. */
        var movedAt = 0L
        val case = CaseBannerRule()
        /** The case's banner as it was last posted, null without one. */
        var banner: CaseBanner? = null
        var caseWake: Runnable? = null
    }

    private val pairs = mutableMapOf<MacAddress, AlertedPair>()

    init {
        // Takes down what a process before this one left behind
        onMain { alerts }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == handler.looper) block() else handler.post(block)
    }

    private fun pair(device: AppleDevice) = pairs.getOrPut(device.macAddress) { AlertedPair(device, startedAt) }

    private fun show(alert: LiveAlert, stillTrue: () -> Boolean = { true }, onShown: () -> Unit = {}) {
        val shaped = settings().shapeOf(alert, AlertPlatform.current) ?: return
        val outcome = alerts.show(shaped, stillTrue, onShown)
        Log.i(TAG, "${alert.javaClass.simpleName} alert: $outcome")
    }

    /** Call with every change of a pair's state. */
    fun onState(device: AppleDevice, previous: AppleState, state: AppleState) = onMain {
        val pair = pair(device)
        val now = SystemClock.elapsedRealtime()
        // Before the messages: a mode that changed with a bud isn't one to tell
        if (state.componentState != previous.componentState) {
            pair.movedAt = now
            if (pair.mode.budsChanged(now)) alerts.closeModeChange(device.macAddress.value)
        }
        // The link was opened anew
        if (previous.reportedOwner != null && state.reportedOwner == null) pair.mode.ownerUnknown()
        // Before the messages: with the banner up they aren't told
        updateCaseBanner(pair)
        readMessages(pair, state, now)
        if (state.controlStates[ControlCommandIdentifier.LISTENING_MODE]?.firstOrNull() !=
            previous.controlStates[ControlCommandIdentifier.LISTENING_MODE]?.firstOrNull()
        ) {
            modes(device)?.let { alerts.follow(device.macAddress.value, it) }
        }
        if (pair.banner != null && (state.battery != previous.battery || state.componentState != previous.componentState)) {
            redrawCaseSoon(pair)
        }
        // Audio that connects or goes is reported on its own, see checkConnected
        if (state.componentState != previous.componentState) checkConnectedNow(device)
    }

    /**
     * Where an AirPod is and its battery come in separate reports. Waiting for both gives one redraw with all of it.
     */
    private fun redrawCaseSoon(pair: AlertedPair) {
        if (pair.caseRedrawPending) return
        pair.caseRedrawPending = true
        handler.postDelayed({
            pair.caseRedrawPending = false
            redrawCase(pair)
        }, CASE_REDRAW_DELAY_MS)
    }

    private fun redrawCase(pair: AlertedPair) {
        val banner = pair.banner ?: return
        settings().shapeOf(caseOpen(pair.device, pair.device.state.value, banner), AlertPlatform.current)?.let(alerts::updateCase)
    }

    /** Asks the rule about the case's banner again and does what changed: shows, redraws or closes it. */
    private fun updateCaseBanner(pair: AlertedPair) {
        val device = pair.device
        val state = device.state.value
        val rule = pair.case
        val inCase = state.budsInCase()
        // Asking the system about the audio with every report would be a waste while there is no banner
        val asks = rule.asksAboutAudio(state.caseLidSeen, inCase)
        val now = SystemClock.elapsedRealtime()
        val banner = rule.update(
            lid = state.caseLidSeen,
            inCase = inCase,
            inEar = state.inEar().isNotEmpty(),
            audioHere = asks && audioHere(device) == true && !handedOver(device.macAddress),
            putInBringsAudio = asks && putInBringsAudio(device),
            modeKnown = asks && modes(device) != null,
            modeButtons = asks && settings().listeningModeButtons && hasListeningModes(device.metadata.value),
            now = now,
        )

        pair.caseWake?.let(handler::removeCallbacks)
        pair.caseWake = rule.wakeAt?.let { at ->
            Runnable { updateCaseBanner(pair) }.also { handler.postDelayed(it, at - now) }
        }

        val before = pair.banner
        pair.banner = banner
        when {
            banner == null -> if (before != null) alerts.closeCase(device.macAddress.value)
            // Back after both AirPods were out
            before == null -> show(caseOpen(device, state, banner), stillTrue = { pair.banner != null })
            // A button that comes with an AirPod moving waits for its battery, like the rest
            banner != before -> if (now - pair.movedAt < CASE_REDRAW_DELAY_MS) redrawCaseSoon(pair) else redrawCase(pair)
        }
    }

    private fun AppleState.inEar() = componentState.filter { it.status == ComponentStatus.IN_EAR }.map { it.component }

    private fun readMessages(pair: AlertedPair, state: AppleState, now: Long) {
        val log = state.aacpPackets
        // It starts over as a connection ends
        val continues = log.continues(pair.read)
        if (!continues) pair.mode.startOver()
        val messages = log.since(if (continues) pair.read.end else 0)
        pair.read = log
        for (packet in messages) {
            if (packet.opcode == MessageOpcode.CONVERSATION_AWARENESS) {
                packet.payload.getOrNull(3)?.let { pair.mode.awareness(it.toInt(), now) }
                continue
            }
            if (packet !is ControlCommandPacket) continue
            val identifier = packet.controlCommand.identifier
            if (packet.destination != PacketDestination.HOST) {
                if (identifier in ModeSettings) pair.mode.sent(now)
                continue
            }
            val value = packet.controlCommand.value.firstOrNull() ?: continue
            if (identifier == ControlCommandIdentifier.OWNS_CONNECTION) {
                pair.mode.owner(value == 1.toByte(), shared(pair.device), now)
                continue
            }
            if (identifier != ControlCommandIdentifier.LISTENING_MODE || listeningModeOf(value) == null) continue
            if (pair.mode.reported(value, now, handedOver(pair.device.macAddress), shared(pair.device))) {
                modes(pair.device)?.let { show(LiveAlert.ModeChanged(alertDevice(pair.device), it)) }
            }
        }
    }

    /** Call when the audio of a pair connected or went, or a handover ended. */
    fun checkConnected(device: AppleDevice) = onMain {
        updateCaseBanner(pair(device))
        checkConnectedNow(device)
    }

    private fun checkConnectedNow(device: AppleDevice) {
        val buds = device.state.value.componentState
        // Nothing is known about the buds before the first report
        if (buds.isEmpty()) return
        val worn = buds.any { it.status == ComponentStatus.IN_EAR }
        // Only asked while it matters
        val audio = if (worn) audioHere(device) ?: return else false
        val due = pair(device).connected.update(
            worn = worn,
            audioHere = audio,
            handedOver = handedOver(device.macAddress),
            now = SystemClock.elapsedRealtime(),
        )
        if (due) connected(device, takenOver = false)
    }

    /** The phone took the AirPods over from another device. */
    fun takenOver(device: AppleDevice) = onMain {
        pair(device).connected.takenOver()
        connected(device, takenOver = true)
    }

    private fun connected(device: AppleDevice, takenOver: Boolean) {
        val battery = device.state.value.battery.toDeviceBattery()
        val level = battery.headset ?: listOfNotNull(battery.left, battery.right).minByOrNull { it.percent } ?: BatteryReading(0)
        show(LiveAlert.Connected(alertDevice(device), level, modes(device), takenOver))
    }

    fun moved(device: AppleDevice, to: String, undo: () -> Unit) = onMain {
        pair(device).undo = undo
        show(LiveAlert.Moved(alertDevice(device), to))
    }

    /** What opening the case shows. */
    val caseAlert get() = settings().caseAlert

    /** The case was opened. The banner closes and comes back by itself from here on, see [CaseBannerRule]. */
    fun caseOpened(device: AppleDevice) = onMain {
        val pair = pair(device)
        // Another alert or a timeout can have taken the last one down unnoticed: this one is new
        if (pair.case.opened()) pair.banner = null
        updateCaseBanner(pair)
    }

    private fun caseOpen(device: AppleDevice, state: AppleState, banner: CaseBanner): LiveAlert.CaseOpen {
        val battery = state.battery.toDeviceBattery()
        // An AirPod in the case shows as charging there, also when it's full
        fun BatteryReading?.placed(bud: DeviceComponent, component: BatteryComponent) =
            this?.copy(charge = if (state.isInCase(bud, component)) BatteryCharge.Charging else BatteryCharge.None)
        return LiveAlert.CaseOpen(
            device = alertDevice(device),
            left = battery.left.placed(DeviceComponent.LEFT, BatteryComponent.LEFT),
            right = battery.right.placed(DeviceComponent.RIGHT, BatteryComponent.RIGHT),
            case = battery.case,
            modes = if (banner.modes) modes(device) else null,
            connect = banner.connect,
        )
    }

    /** [said] is called once the warning is shown. [stillTrue] is asked if it had to wait. */
    fun lowBattery(device: AppleDevice, part: LowPart, level: Int, stillTrue: () -> Boolean, said: () -> Unit) = onMain {
        show(LiveAlert.LowBattery(alertDevice(device), part, BatteryReading(level)), stillTrue, said)
    }

    /** After a change of who draws the alerts, see [LiveAlerts.takeDown]. */
    fun styleChanged() = onMain { alerts.takeDown() }

    override fun device(id: String) = pairs[MacAddress(id)]?.device

    override fun open(id: String) =
        context.startActivity(MainActivity.airPodsIntent(context, MacAddress(id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    override fun undoFromIsland(id: String) = onMain {
        // An Island that stayed after its time isn't the showing alert
        alerts.windowClosed(AlertWindow.Island)
        takeBack(MacAddress(id))
    }

    override fun connectFromCard(id: String) = onMain {
        pairs[MacAddress(id)]?.let(::pressedConnect)
    }

    override fun cardClosed(id: String) = onMain {
        alerts.windowClosed(AlertWindow.Card)
        pairs[MacAddress(id)]?.let(::swipedCase)
    }

    private fun pressedConnect(pair: AlertedPair) {
        connect(pair.device)
        pair.case.connect(SystemClock.elapsedRealtime())
        updateCaseBanner(pair)
        // The press shows at once
        redrawCase(pair)
    }

    private fun swipedCase(pair: AlertedPair) {
        pair.case.swiped()
        updateCaseBanner(pair)
    }

    /** Undo. Taken back some other way in the meantime, there's nothing to do. */
    private fun takeBack(mac: MacAddress) {
        val pair = pairs[mac] ?: return
        val undo = pair.undo ?: return
        pair.undo = null
        if (!handedOver(mac)) return
        undo()
        pair.connected.takenOver()
        connected(pair.device, takenOver = true)
    }

    /** A button of an alert. */
    fun onAction(intent: Intent) = onMain {
        val mac = MacAddress(intent.getStringExtra(EXTRA_DEVICE) ?: return@onMain)
        val pair = pairs[mac] ?: return@onMain
        when (intent.action) {
            ACTION_CONNECT -> pressedConnect(pair)

            ACTION_DISMISSED -> if (alerts.dismissed(intent.getIntExtra(EXTRA_NOTIFICATION, -1))) swipedCase(pair)

            ACTION_SET_MODE -> {
                val mode = ListeningMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: return@onMain
                pair.device.setControlCommand(ControlCommandIdentifier.LISTENING_MODE, mode.controlValue)
            }

            ACTION_UNDO -> {
                alerts.dismiss()
                takeBack(mac)
            }
        }
    }

    fun clear() = onMain {
        handler.removeCallbacksAndMessages(null)
        alerts.clear()
    }

    private fun modes(device: AppleDevice) = device.state.value.controlStates.let { controls ->
        listeningModeState(
            metadata = device.metadata.value,
            controls = controls,
            mode = listeningModeOf(controls[ControlCommandIdentifier.LISTENING_MODE]?.firstOrNull()),
        )
    }

    private fun alertDevice(device: AppleDevice): AlertDevice {
        val info = device.metadata.value.toDeviceInfo()
        return AlertDevice(
            id = device.macAddress.value,
            name = info.name,
            pods = info.images.main,
            case = info.images.case.takeIf { !info.overEar },
            left = info.images.left,
            right = info.images.right,
            overEar = info.overEar,
        )
    }

    override val smallIcon = R.drawable.ic_airpods

    override fun open(device: AlertDevice): PendingIntent = PendingIntent.getActivity(
        context,
        device.id.hashCode(),
        MainActivity.airPodsIntent(context, MacAddress(device.id)),
        PendingIntentFlags,
    )

    override fun setMode(device: AlertDevice, mode: ListeningMode) = action(ACTION_SET_MODE, device, mode.name)

    override fun undo(device: AlertDevice) = action(ACTION_UNDO, device, "")

    override fun connect(device: AlertDevice) = action(ACTION_CONNECT, device, "")

    override fun dismissed(device: AlertDevice, notification: Int) =
        action(ACTION_DISMISSED, device, "$notification") { putExtra(EXTRA_NOTIFICATION, notification) }

    private fun action(action: String, device: AlertDevice, mode: String, extras: Intent.() -> Unit = {}): PendingIntent {
        val intent = Intent(context, LiveAlertReceiver::class.java)
            .setAction(action)
            // Tells the buttons' intents apart
            .setData("alert:${device.id}/$mode".toUri())
            .putExtra(EXTRA_DEVICE, device.id)
            .putExtra(EXTRA_MODE, mode)
            .apply(extras)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntentFlags)
    }

    private companion object {
        const val TAG = "LibrePodsAlerts"
        const val CASE_REDRAW_DELAY_MS = 500L
        const val ACTION_SET_MODE = "me.kavishdevar.librepods.ALERT_SET_MODE"
        const val ACTION_UNDO = "me.kavishdevar.librepods.ALERT_UNDO"
        const val ACTION_CONNECT = "me.kavishdevar.librepods.ALERT_CONNECT"
        const val ACTION_DISMISSED = "me.kavishdevar.librepods.ALERT_DISMISSED"
        const val EXTRA_NOTIFICATION = "notification"
        const val EXTRA_DEVICE = "device"
        const val EXTRA_MODE = "mode"
        const val PendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        /** Changing one of these makes the AirPods report a mode. */
        val ModeSettings = setOf(
            ControlCommandIdentifier.LISTENING_MODE,
            ControlCommandIdentifier.ALLOW_OFF_OPTION,
            ControlCommandIdentifier.LISTENING_MODE_CONFIGS,
        )
    }
}
