package dev.oenderg.librepods.ui

import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import me.kavishdevar.librepods.ui.DropdownRow
import me.kavishdevar.librepods.ui.LibrePodsUiState
import me.kavishdevar.librepods.ui.NavRow
import me.kavishdevar.librepods.ui.OverlayStyle
import me.kavishdevar.librepods.ui.SettingSlot
import me.kavishdevar.librepods.ui.SettingSpec
import me.kavishdevar.librepods.ui.SubRoute
import me.kavishdevar.librepods.ui.SwitchRow
import me.kavishdevar.librepods.ui.alerts.AlertPlatform

internal val LiveAlertTest = SettingSpec(
    key = "live_alert_test",
    title = R.string.live_alert_test,
    page = SubRoute.AppOverlays,
    keywords = R.string.live_alert_test_keywords,
)

internal data class DemoPlatform(val label: String, val platform: AlertPlatform)

private val DemoPlatformPresets = listOf(
    DemoPlatform("ColorOS Fluid Cloud", AlertPlatform(fluidCloud = true, sdk = Build.VERSION_CODES.CINNAMON_BUN)),
    DemoPlatform("Android 17", AlertPlatform(fluidCloud = false, sdk = Build.VERSION_CODES.CINNAMON_BUN)),
    DemoPlatform("Android 16", AlertPlatform(fluidCloud = false, sdk = Build.VERSION_CODES.BAKLAVA)),
    DemoPlatform("Android 15", AlertPlatform(fluidCloud = false, sdk = Build.VERSION_CODES.VANILLA_ICE_CREAM)),
)

internal fun demoPlatformOptions(current: AlertPlatform): List<DemoPlatform> = buildList {
    if (DemoPlatformPresets.none { it.platform == current }) {
        add(DemoPlatform("This Phone", current))
    }
    addAll(DemoPlatformPresets)
}

internal fun demoPlatformLabel(platform: AlertPlatform, current: AlertPlatform): String {
    val preset = DemoPlatformPresets.firstOrNull { it.platform == platform }
    return when {
        preset != null && platform == current -> "${preset.label} (This Phone)"
        preset != null -> preset.label
        platform == current -> "This Phone"
        platform.fluidCloud -> "Fluid Cloud (SDK ${platform.sdk})"
        else -> "Android (SDK ${platform.sdk})"
    }
}

/** Sends test alerts for the simulated AirPods, see [DemoAlerts]. */
@Composable
internal fun LiveAlertTestGroup(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    val context = LocalContext.current
    val app = context.applicationContext as LibrePodsUiApplication
    val alerts = app.alerts
    val modes = app.fakeDevices.state.devices.firstOrNull { it.connected }?.listeningMode
    val currentPlatform = AlertPlatform.current
    val platformOptions = remember(currentPlatform) { demoPlatformOptions(currentPlatform) }
    val selectedPlatform = platformOptions.firstOrNull { it.platform == alerts.platform }
        ?: DemoPlatform(demoPlatformLabel(alerts.platform, currentPlatform), alerts.platform)
    val footer = if (state.app.values.overlayStyle == OverlayStyle.IslandAndCard && alerts.form == DemoForm.Settings) {
        "Island & Card has no demo window — use Low Battery or another Form\n${alerts.status}"
    } else {
        alerts.status
    }

    Group(title = "Live Alert Test", footer = footer) {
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
        DropdownRow(
            title = "Platform",
            selected = selectedPlatform,
            options = platformOptions,
            labelFor = { demoPlatformLabel(it.platform, currentPlatform) },
            dark = dark,
            onSelect = { alerts.platform = it.platform },
        )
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
        listOf("Open Full Screen Page" to false, "Open Sideways Page" to true).forEach { (title, landscape) ->
            Divider()
            NavRow(
                title = title,
                subtitle = "Send with a delay, then open this",
                dark = dark,
                onClick = {
                    context.startActivity(
                        Intent(context, FullScreenTestActivity::class.java)
                            .putExtra(FullScreenTestActivity.EXTRA_LANDSCAPE, landscape),
                    )
                },
            )
        }
        DemoEvent.entries.forEach { event ->
            Divider()
            NavRow(title = event.label, dark = dark, showChevron = false, onClick = { alerts.send(event) })
        }
    }
}
