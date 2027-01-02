package dev.oenderg.librepods.ui

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.service.quicksettings.TileService
import me.kavishdevar.librepods.ui.BatteryCharge
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.DeviceBattery
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.TilePopupForm
import me.kavishdevar.librepods.ui.tilePopupDialog

/*
 * The popup of LibrePods's Quick Settings tile, with the simulated AirPods. Over adb:
 * am broadcast -n dev.oenderg.librepods.ui/.TilePopupTestReceiver --es form Sheet --es scene normal
 * cmd statusbar add-tile dev.oenderg.librepods.ui/.TilePopupTestService
 * cmd statusbar expand-settings; cmd statusbar click-tile dev.oenderg.librepods.ui/.TilePopupTestService
 */

private var popupForm = TilePopupForm.Sheet

class TilePopupTestService : TileService() {
    override fun onClick() {
        super.onClick()
        val app = application as LibrePodsUiApplication
        showDialog(
            tilePopupDialog(
                context = this,
                form = popupForm,
                state = app.uiState,
                device = { app.fakeDevices.state.devices.firstOrNull() },
                actions = app.fakeDevices,
                onOpenApp = {
                    val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
                },
            ),
        )
    }
}

class TilePopupTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        popupForm = intent.getStringExtra("form")?.let(TilePopupForm::valueOf) ?: popupForm
        val devices = (context.applicationContext as LibrePodsUiApplication).fakeDevices
        devices.reset()
        val scene = intent.getStringExtra("scene") ?: return
        devices.prepare(scene)
    }
}

private fun FakeDevices.prepare(scene: String) {
    val id = state.devices.first().id
    // The first pair as the scene needs it
    update(id) { device ->
        val listening = checkNotNull(device.listeningMode)
        val quiet = listening.copy(mode = ListeningMode.NoiseCancellation)
        when (scene) {
            "normal" -> device.copy(listeningMode = quiet)
            "adaptive" -> device.copy(listeningMode = listening.copy(mode = ListeningMode.Adaptive, adaptiveLevel = 0.65f))
            "full" -> device.copy(
                info = device.info.copy(name = "Living Room AirPods Pro for Travel and Work"),
                listeningMode = quiet.copy(offAllowed = true),
                battery = DeviceBattery(
                    left = BatteryReading(64),
                    right = BatteryReading(91, BatteryCharge.Charging),
                    case = BatteryReading(38),
                ),
            )
            "old" -> device.copy(
                listeningMode = quiet,
                battery = DeviceBattery(
                    left = BatteryReading(72, stale = true),
                    right = BatteryReading(70, stale = true),
                    case = null,
                ),
            )
            "basic" -> device.copy(
                info = device.info.copy(name = "AirPods Pro"),
                listeningMode = quiet.copy(adaptiveSupported = false),
                conversationAwareness = null,
            )
            else -> device
        }
    }
}
