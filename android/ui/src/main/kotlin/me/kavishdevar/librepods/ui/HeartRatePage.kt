package me.kavishdevar.librepods.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt
import com.itos.coui.text.Text as CouiText

/** What the heart rate page shows while it measures. */
sealed interface LiveHeartRate {
    /** The sensors need skin. */
    data object NotInEar : LiveHeartRate

    /** The host app gets no values, because another device has the AirPods and keeps them. */
    data object OtherDevice : LiveHeartRate

    /** No value yet. */
    data object Waiting : LiveHeartRate
    data class Value(val beatsPerMinute: Int) : LiveHeartRate
}

/** In beats per minute. */
val HeartRateLimitRange = 120..200

@Composable
internal fun PrivacyAndSensorsSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    val heartRate = state.common.values.heartRate
    fun change(change: (HeartRateSettings) -> HeartRateSettings) =
        state.common.update { it.copy(heartRate = change(it.heartRate)) }

    // It measures while this is collected, so only while the page is visible
    val measured = device?.id?.takeIf { heartRate.measure && device.connected }
    val live by remember(measured, actions) { measured?.let(actions::heartRate) ?: flowOf(null) }
        .collectAsStateWithLifecycle(initialValue = null)

    SubPageScaffold(SubRoute.PrivacyAndSensors, dark, onBack = { state.pop() }) {
        SettingGroup {
            row(SettingSpecs.MeasureHeartRate) {
                SwitchRow(
                    setting = SettingSpecs.MeasureHeartRate,
                    checked = heartRate.measure,
                    onCheckedChange = { on -> change { it.copy(measure = on) } },
                    dark = dark,
                )
            }
            if (heartRate.measure) row {
                LiveHeartRateRow(
                    live = live.takeIf { measured != null },
                    isConnected = measured != null,
                    onUseHere = { measured?.let(actions::measureHere) },
                    dark = dark,
                )
            }
        }

        SettingGroup {
            row(SettingSpecs.HeartRateInBackground) {
                DropdownRow(
                    setting = SettingSpecs.HeartRateInBackground,
                    selected = heartRate.background,
                    options = HeartRateBackground.entries,
                    labelFor = { stringResource(it.label) },
                    dark = dark,
                    enabled = heartRate.measure,
                    onSelect = { background -> change { it.copy(background = background) } },
                )
            }
            row(SettingSpecs.HighHeartRateAlert) {
                val isOn = device?.settings?.heartRateAlert == true
                SwitchRow(
                    setting = SettingSpecs.HighHeartRateAlert,
                    checked = isOn,
                    onCheckedChange = { on -> device?.let { actions.change(it.id, SettingChange.HeartRateAlert(on)) } },
                    dark = dark,
                    subtitle = stringResource(R.string.lpui_heart_rate_alert_page_only)
                        .takeIf { isOn && heartRate.background == HeartRateBackground.Off },
                    enabled = heartRate.measure,
                )
            }
            if (SettingSpecs.HeartRateLimit.isShown(state, device)) {
                row(SettingSpecs.HeartRateLimit) {
                    HeartRateLimitRow(
                        limit = device?.settings?.heartRateLimit ?: HeartRateLimitRange.first,
                        onChange = { limit -> device?.let { actions.change(it.id, SettingChange.HeartRateLimit(limit)) } },
                        dark = dark,
                        enabled = heartRate.measure,
                    )
                }
            }
        }

        SettingGroup {
            row(SettingSpecs.SaveToHealthConnect) {
                SwitchRow(
                    setting = SettingSpecs.SaveToHealthConnect,
                    checked = heartRate.healthConnect,
                    onCheckedChange = { on -> change { it.copy(healthConnect = on) } },
                    dark = dark,
                    enabled = heartRate.measure,
                )
            }
            row(SettingSpecs.AllowAppsToMeasure) {
                SwitchRow(
                    setting = SettingSpecs.AllowAppsToMeasure,
                    checked = heartRate.allowApps,
                    onCheckedChange = { on -> change { it.copy(allowApps = on) } },
                    dark = dark,
                    enabled = heartRate.measure,
                )
            }
        }
    }
}

@Composable
private fun LiveHeartRateRow(live: LiveHeartRate?, isConnected: Boolean, onUseHere: () -> Unit, dark: Boolean) {
    val view = LocalView.current
    val pageColors = CouiPageDefaults.themeColors(dark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val value = live as? LiveHeartRate.Value
        Icon(
            imageVector = AppIcons.heart(isLive = value != null),
            contentDescription = null,
            tint = if (value != null) IosRed else pageColors.summary,
            modifier = Modifier.size(26.dp),
        )
        if (value != null) {
            Text(
                text = stringResource(R.string.lpui_beats_per_minute, value.beatsPerMinute),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = pageColors.title,
            )
        } else {
            CouiText(
                text = stringResource(
                    when {
                        !isConnected -> R.string.lpui_heart_rate_not_connected
                        live == LiveHeartRate.NotInEar -> R.string.lpui_heart_rate_not_in_ear
                        live == LiveHeartRate.OtherDevice -> R.string.lpui_heart_rate_other_device
                        else -> R.string.lpui_heart_rate_waiting
                    },
                ),
                kind = CouiTextKind.ItemSummary,
                color = pageColors.summary,
                modifier = Modifier.weight(1f),
            )
        }
        if (live == LiveHeartRate.OtherDevice) {
            Button(
                onClick = {
                    view.couiTick()
                    onUseHere()
                },
                dark = dark,
                style = CouiButtonStyle.Secondary,
            ) {
                CouiText(text = stringResource(R.string.lpui_heart_rate_use_here), kind = CouiTextKind.Button)
            }
        }
    }
}

/** Only calls [onChange] once it's released. */
@Composable
private fun HeartRateLimitRow(limit: Int, onChange: (Int) -> Unit, dark: Boolean, enabled: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var dragged by remember { mutableStateOf<Float?>(null) }
    var lastStep by remember { mutableIntStateOf(-1) }

    SettingSlot(SettingSpecs.HeartRateLimit, dark) {
        @Suppress("NAME_SHADOWING")
        val enabled = enabled && LocalPageEnabled.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .inactive(!enabled)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CouiText(
                    text = stringResource(SettingSpecs.HeartRateLimit.title),
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title,
                    modifier = Modifier.weight(1f),
                )
                CouiText(
                    text = stringResource(R.string.lpui_beats_per_minute, dragged?.roundToInt() ?: limit),
                    kind = CouiTextKind.ItemValue,
                    color = pageColors.summary,
                )
            }
            Slider(
                modifier = Modifier.fillMaxWidth(),
                value = dragged ?: limit.toFloat(),
                valueRange = HeartRateLimitRange.first.toFloat()..HeartRateLimitRange.last.toFloat(),
                enabled = enabled,
                hapticEnabled = false,
                onValueChange = { next ->
                    val step = next.roundToInt()
                    if (step != lastStep) {
                        lastStep = step
                        view.couiSliderTick()
                    }
                    dragged = next
                },
                onValueChangeFinished = {
                    val picked = dragged?.roundToInt()
                    if (picked != null && picked != limit) onChange(picked)
                    dragged = null
                },
                dark = dark,
            )
        }
    }
}
