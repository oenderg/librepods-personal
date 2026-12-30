package dev.oenderg.librepods.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import me.kavishdevar.librepods.ui.DropdownRow
import me.kavishdevar.librepods.ui.LibrePodsUiState
import me.kavishdevar.librepods.ui.NavRow
import me.kavishdevar.librepods.ui.SettingSlot
import me.kavishdevar.librepods.ui.SettingSpec
import me.kavishdevar.librepods.ui.SubRoute
import me.kavishdevar.librepods.ui.SwitchRow

internal val LiveAlertTest = SettingSpec(
    key = "live_alert_test",
    title = R.string.live_alert_test,
    page = SubRoute.AppUiExperiments,
    keywords = R.string.live_alert_test_keywords,
)

/** Sends test alerts for the simulated AirPods, see [DemoAlerts]. */
@Composable
internal fun LiveAlertTestGroup(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    val app = LocalContext.current.applicationContext as LibrePodsUiApplication
    val alerts = app.alerts
    val modes = app.fakeDevices.state.devices.firstOrNull { it.connected }?.listeningMode

    Group(title = "Live Alert Test", footer = alerts.status) {
        SettingSlot(LiveAlertTest, dark) {
            DropdownRow(
                title = "Form",
                selected = alerts.form,
                options = DemoForm.entries,
                labelFor = { it.label },
                dark = dark,
                onSelect = { alerts.form = it },
            )
        }
        Divider()
        SwitchRow(
            title = "Send After 5 Seconds",
            checked = alerts.delayed,
            onCheckedChange = { alerts.delayed = it },
            dark = dark,
        )
        Divider()
        SwitchRow(
            title = "Off Mode Allowed",
            subtitle = "Four listening mode buttons",
            checked = modes?.offAllowed == true,
            onCheckedChange = { allowed ->
                app.fakeDevices.state.devices.filter { it.listeningMode != null }
                    .forEach { app.fakeDevices.setOffModeAllowed(it.id, allowed) }
            },
            dark = dark,
        )
        DemoEvent.entries.forEach { event ->
            Divider()
            NavRow(title = event.label, dark = dark, showChevron = false, onClick = { alerts.send(event) })
        }
    }
}
