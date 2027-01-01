package dev.oenderg.librepods.ui

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.BatteryCharge
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.DeviceBattery
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.ListeningModeState
import me.kavishdevar.librepods.ui.alerts.AlertDevice
import me.kavishdevar.librepods.ui.alerts.AlertForm
import me.kavishdevar.librepods.ui.alerts.AlertPlatform
import me.kavishdevar.librepods.ui.alerts.CaseConnect
import me.kavishdevar.librepods.ui.alerts.LiveAlert
import me.kavishdevar.librepods.ui.alerts.LiveAlertIntents
import me.kavishdevar.librepods.ui.alerts.LiveAlerts
import me.kavishdevar.librepods.ui.alerts.LowPart
import me.kavishdevar.librepods.ui.alerts.ShapedAlert
import me.kavishdevar.librepods.ui.alerts.shapeOf

/** The events LibrePods would show an alert for. */
internal enum class DemoEvent(val label: String) {
    Connected("Connected"),
    TakenOver("Taken Over"),
    Moved("Moved to Mac"),
    Squeeze("Listening Mode Squeeze"),
    AirPodsLow("AirPods Low"),
    CaseLow("Case Low"),
    BothLow("AirPods and Case Low"),
    InARow("Several in a Row"),
    OpenCase("Case: Open"),
    OpenLowCase("Case: Open, Battery Low"),
    OpenConnectCase("Case: Open, Connect Button"),
    TakeOneOut("Case: Take One Out"),
    TakeBothOut("Case: Take Both Out"),
    CaseConnect("Case: Connect Button"),
    CaseConnecting("Case: Connecting"),
    CaseConnected("Case: Connected, Mode Buttons"),
    BothBackIn("Case: Both Back In"),
    CloseCase("Case: Close"),
}

/** Which form a test alert takes. */
internal enum class DemoForm(val label: String) {
    Settings("As in Settings"),
    Pill("Pill"),
    Banner("Banner"),
    BannerButtons("Banner with Buttons"),
}

/** Sends the alerts of [LiveAlerts] for the simulated AirPods. */
internal class DemoAlerts(
    private val app: Application,
    private val devices: FakeDevices,
    private val settings: () -> AppSettings,
) : LiveAlertIntents {
    private var made: LiveAlerts? = null
    private val alerts get() = made ?: LiveAlerts(app, this, platform).also { made = it }

    private var pretended by mutableStateOf(AlertPlatform.current)

    /** The phone's own, or over adb another one to see what it would get. */
    var platform: AlertPlatform
        get() = pretended
        set(new) {
            if (new == pretended) return
            made?.clear()
            made = null
            pretended = new
        }
    private val handler = Handler(Looper.getMainLooper())

    var form by mutableStateOf(DemoForm.Settings)
    var delayed by mutableStateOf(false)
    var status by mutableStateOf("Nothing sent yet")
        private set

    private val device: DeviceUiState?
        get() = devices.state.devices.firstOrNull { it.connected } ?: devices.state.devices.firstOrNull()

    fun send(event: DemoEvent) {
        if (!delayed) return fire(event)
        note("${event.label} in 5 s: lock or turn the phone now")
        handler.postDelayed({ fire(event) }, DelayMillis)
    }

    /** Over adb only, to try a long name. */
    var testName: String? = null

    /** Over adb only, to try the open case with another level of the case, such as a low one. */
    var testCaseLevel: Int? = null

    fun fire(event: DemoEvent) {
        val device = device ?: return note("No simulated AirPods")
        val alert = AlertDevice(
            id = device.id,
            name = testName ?: device.info.name,
            pods = device.info.images.main,
            case = device.info.images.case.takeIf { !device.info.overEar },
            left = device.info.images.left,
            right = device.info.images.right,
            overEar = device.info.overEar,
        )
        val battery = device.battery
        val level = battery.headset ?: listOfNotNull(battery.left, battery.right).minByOrNull { it.percent } ?: BatteryReading(0)
        val modes = device.listeningMode
        when (event) {
            DemoEvent.Connected -> show(LiveAlert.Connected(alert, level, modes))
            DemoEvent.TakenOver -> show(LiveAlert.Connected(alert, level, modes, takenOver = true))
            DemoEvent.Moved -> show(LiveAlert.Moved(alert, "Mac"))
            DemoEvent.Squeeze -> {
                if (modes == null) return note("These AirPods have no listening modes")
                val next = modes.modes[(modes.modes.indexOf(modes.mode) + 1) % modes.modes.size]
                devices.setListeningMode(device.id, next)
                show(LiveAlert.ModeChanged(alert, modes.copy(mode = next)))
            }
            DemoEvent.AirPodsLow -> show(LiveAlert.LowBattery(alert, LowPart.AirPods, BatteryReading(LowLevel)))
            DemoEvent.CaseLow -> show(LiveAlert.LowBattery(alert, LowPart.Case, BatteryReading(LowLevel)))
            DemoEvent.BothLow -> {
                fire(DemoEvent.AirPodsLow)
                fire(DemoEvent.CaseLow)
            }
            DemoEvent.InARow -> listOf(DemoEvent.Connected, DemoEvent.Squeeze, DemoEvent.Squeeze, DemoEvent.Moved)
                .forEachIndexed { index, next -> handler.postDelayed({ fire(next) }, index * RowPauseMillis) }
            DemoEvent.OpenCase -> showCase(alert, battery, leftIn = true, rightIn = true)
            DemoEvent.OpenLowCase ->
                showCase(alert, battery.copy(case = BatteryReading(LowLevel)), leftIn = true, rightIn = true)
            DemoEvent.OpenConnectCase ->
                showCase(alert, battery, leftIn = true, rightIn = true, connect = CaseConnect.Offer)
            DemoEvent.TakeOneOut -> showCase(alert, battery, leftIn = false, rightIn = true, update = true)
            DemoEvent.TakeBothOut -> showCase(alert, battery, leftIn = false, rightIn = false, update = true)
            DemoEvent.CaseConnect ->
                showCase(alert, battery, leftIn = false, rightIn = true, update = true, connect = CaseConnect.Offer)
            DemoEvent.CaseConnecting ->
                showCase(alert, battery, leftIn = false, rightIn = true, update = true, connect = CaseConnect.Connecting)
            DemoEvent.CaseConnected -> showCase(alert, battery, leftIn = false, rightIn = true, update = true, modes = modes)
            // LibrePods brings the banner back as a new one
            DemoEvent.BothBackIn -> showCase(alert, battery, leftIn = true, rightIn = true)
            DemoEvent.CloseCase -> {
                alerts.closeCase(alert.id)
                note("Case closed")
            }
        }
    }

    /** An AirPod in the case charges. */
    private fun showCase(
        alert: AlertDevice,
        battery: DeviceBattery,
        leftIn: Boolean,
        rightIn: Boolean,
        update: Boolean = false,
        modes: ListeningModeState? = null,
        connect: CaseConnect? = null,
    ) {
        fun BatteryReading?.placed(inCase: Boolean) =
            this?.copy(charge = if (inCase) BatteryCharge.Charging else BatteryCharge.None)
        if (battery.case == null) return note("These AirPods have no case")
        val own = battery.case.let { level -> testCaseLevel?.let { level?.copy(percent = it) } ?: level }
        val case = LiveAlert.CaseOpen(alert, battery.left.placed(leftIn), battery.right.placed(rightIn), own, modes, connect)
        if (update) shapeOf(case)?.let(alerts::updateCase) else show(case)
    }

    private fun show(alert: LiveAlert) {
        val shaped = shapeOf(alert) ?: return note("Off in Settings")
        show(shaped)
    }

    private fun show(shaped: ShapedAlert) {
        val outcome = alerts.show(shaped, onShown = { note("Shown as ${shaped.form.name.lowercase()}") })
        when (outcome) {
            LiveAlerts.Outcome.Shown -> Unit
            LiveAlerts.Outcome.Waiting -> note("Waits for the showing one, or until a pill can be seen")
            LiveAlerts.Outcome.Dropped -> note("Dropped: screen off or locked, or the open case says it already")
            LiveAlerts.Outcome.NotAllowed ->
                note(if (shaped.window == null) "Notifications or live updates aren't allowed" else "The demo has no Island or card")
        }
    }

    private fun shapeOf(alert: LiveAlert): ShapedAlert? {
        val current = settings()
        val withoutButtons = if (alert is LiveAlert.Connected) alert.copy(modes = null) else alert
        val bySetting = if (alert is LiveAlert.Connected && !current.listeningModeButtons) withoutButtons else alert
        return when (form) {
            DemoForm.Settings -> current.shapeOf(alert, platform)
            DemoForm.Pill -> ShapedAlert(bySetting, AlertForm.Pill, current.pillSymbols)
            DemoForm.Banner -> ShapedAlert(withoutButtons, AlertForm.Banner, current.pillSymbols)
            DemoForm.BannerButtons -> ShapedAlert(alert, AlertForm.Banner, current.pillSymbols)
        }
    }

    private fun note(text: String) {
        status = text
        Log.i(TAG, text)
    }

    fun setMode(deviceId: String, mode: ListeningMode) {
        devices.setListeningMode(deviceId, mode)
        val modes = devices.state.devices.firstOrNull { it.id == deviceId }?.listeningMode ?: return
        alerts.follow(deviceId, modes)
        note("Button: ${mode.name}")
    }

    fun undo() {
        note("Undo")
        alerts.dismiss()
        fire(DemoEvent.TakenOver)
    }

    /** The Connect button of the open case: connected a moment later. */
    fun connect() {
        fire(DemoEvent.CaseConnecting)
        handler.postDelayed({ fire(DemoEvent.CaseConnected) }, ConnectMillis)
    }

    fun dismissed(notification: Int) {
        if (alerts.dismissed(notification)) note("Case banner swiped away")
    }

    override val smallIcon = R.drawable.ic_airpods_chip

    override fun open(device: AlertDevice): PendingIntent = PendingIntent.getActivity(
        app,
        0,
        Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    override fun setMode(device: AlertDevice, mode: ListeningMode) = broadcast(
        requestCode = 1 + mode.ordinal,
        Intent(DemoAlertReceiver.ACTION_SET_MODE)
            .putExtra(DemoAlertReceiver.EXTRA_DEVICE, device.id)
            .putExtra(DemoAlertReceiver.EXTRA_MODE, mode.name),
    )

    override fun undo(device: AlertDevice) = broadcast(requestCode = 0, Intent(DemoAlertReceiver.ACTION_UNDO))

    override fun connect(device: AlertDevice) = broadcast(requestCode = 0, Intent(DemoAlertReceiver.ACTION_CONNECT))

    override fun dismissed(device: AlertDevice, notification: Int) = broadcast(
        requestCode = 0,
        Intent(DemoAlertReceiver.ACTION_DISMISSED)
            // Tells the notifications' intents apart
            .setData(Uri.parse("demo:dismissed/$notification"))
            .putExtra(DemoAlertReceiver.EXTRA_NOTIFICATION, notification),
    )

    private fun broadcast(requestCode: Int, intent: Intent): PendingIntent = PendingIntent.getBroadcast(
        app,
        requestCode,
        intent.setClass(app, DemoAlertReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val TAG = "DemoAlerts"
        const val DelayMillis = 5_000L
        const val RowPauseMillis = 1_500L
        const val LowLevel = 20
        const val ConnectMillis = 2_000L
    }
}

/**
 * The buttons of the alerts. Test alerts can also be sent over adb:
 * `adb shell am broadcast -n dev.oenderg.librepods.ui/.DemoAlertReceiver -a dev.oenderg.librepods.ui.TEST_ALERT
 * --es event Connected --es form BannerButtons`. `--ei case 15` sets the case's level in the open case. With `--ez fluid true` or `--ei sdk 35` the alerts and their settings
 * are those of such a phone, until the app is stopped.
 */
class DemoAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as LibrePodsUiApplication
        val alerts = app.alerts
        when (intent.action) {
            ACTION_SET_MODE -> {
                val mode = ListeningMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: return
                alerts.setMode(intent.getStringExtra(EXTRA_DEVICE) ?: return, mode)
            }
            ACTION_UNDO -> alerts.undo()
            ACTION_CONNECT -> alerts.connect()
            ACTION_DISMISSED -> alerts.dismissed(intent.getIntExtra(EXTRA_NOTIFICATION, -1))
            ACTION_TEST -> {
                intent.getStringExtra("form")?.let { name ->
                    DemoForm.entries.firstOrNull { it.name == name }?.let { alerts.form = it }
                }
                if (intent.hasExtra("fluid") || intent.hasExtra("sdk")) {
                    alerts.platform = AlertPlatform(
                        fluidCloud = intent.getBooleanExtra("fluid", AlertPlatform.current.fluidCloud),
                        sdk = intent.getIntExtra("sdk", AlertPlatform.current.sdk),
                    )
                }
                if (intent.hasExtra("name")) alerts.testName = intent.getStringExtra("name")?.ifEmpty { null }
                if (intent.hasExtra("case")) alerts.testCaseLevel = intent.getIntExtra("case", -1).takeIf { it >= 0 }
                if (intent.hasExtra("symbols")) {
                    app.uiState.app.update { it.copy(pillSymbols = intent.getBooleanExtra("symbols", false)) }
                }
                if (intent.hasExtra("off")) {
                    app.fakeDevices.state.devices.filter { it.listeningMode != null }
                        .forEach { app.fakeDevices.setOffModeAllowed(it.id, intent.getBooleanExtra("off", false)) }
                }
                DemoEvent.entries.firstOrNull { it.name == intent.getStringExtra("event") }?.let(alerts::fire)
            }
        }
    }

    companion object {
        const val ACTION_TEST = "dev.oenderg.librepods.ui.TEST_ALERT"
        const val ACTION_SET_MODE = "dev.oenderg.librepods.ui.ALERT_SET_MODE"
        const val ACTION_UNDO = "dev.oenderg.librepods.ui.ALERT_UNDO"
        const val ACTION_CONNECT = "dev.oenderg.librepods.ui.ALERT_CONNECT"
        const val ACTION_DISMISSED = "dev.oenderg.librepods.ui.ALERT_DISMISSED"
        const val EXTRA_NOTIFICATION = "notification"
        const val EXTRA_DEVICE = "device"
        const val EXTRA_MODE = "mode"
    }
}
