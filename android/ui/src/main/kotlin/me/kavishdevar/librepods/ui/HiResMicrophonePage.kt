package me.kavishdevar.librepods.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import kotlin.math.roundToInt

internal val KeepOnSteps = listOf(0, 5, 10, 15, 20, 30, 45, 60)
internal val MaxWaitSteps = KeepOnSteps.filter { it >= 10 }

/** Whether recordings really get it. It can also be turned on where it doesn't work. */
internal val CommonSettings.isHiResMicOn: Boolean get() = hiResMic.enabled && access.audioRouting

@Composable
internal fun HiResMicrophoneSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(SubRoute.HiResMicrophone, dark, onBack = { state.pop() }) {
        val access = state.common.values.access
        val mic = state.common.values.hiResMic
        val isOn = state.common.values.isHiResMicOn
        fun change(change: (HiResMicSettings) -> HiResMicSettings) =
            state.common.update { it.copy(hiResMic = change(it.hiResMic)) }

        SettingGroup(footer = stringResource(R.string.lpui_applies_to_all_airpods)) {
            row(SettingSpecs.HiResMic) {
                NeedingSwitchRow(
                    setting = SettingSpecs.HiResMic,
                    checked = mic.enabled,
                    missing = R.string.lpui_needs_root_module.takeUnless { access.audioRouting },
                    onCheckedChange = { on -> change { it.copy(enabled = on) } },
                    dark = dark,
                )
            }
        }

        SettingGroup {
            row(SettingSpecs.HiResMicBluetoothApps) {
                NeedingSwitchRow(
                    setting = SettingSpecs.HiResMicBluetoothApps,
                    checked = mic.onlyBluetoothApps,
                    missing = R.string.lpui_hi_res_mic_bluetooth_apps_needs_hook.takeUnless { access.bluetoothHook },
                    onCheckedChange = { on -> change { it.copy(onlyBluetoothApps = on) } },
                    dark = dark,
                    enabled = isOn,
                )
            }
            row(SettingSpecs.HiResMicAppCalls) {
                NeedingSwitchRow(
                    setting = SettingSpecs.HiResMicAppCalls,
                    checked = mic.appCalls,
                    missing = R.string.lpui_needs_system_hook.takeUnless { access.systemHook },
                    onCheckedChange = { on -> change { it.copy(appCalls = on) } },
                    dark = dark,
                    enabled = isOn,
                )
            }
            row(SettingSpecs.HiResMicNoiseReduction) {
                SwitchRow(
                    setting = SettingSpecs.HiResMicNoiseReduction,
                    checked = mic.noiseReduction,
                    onCheckedChange = { on -> change { it.copy(noiseReduction = on) } },
                    dark = dark,
                    enabled = isOn,
                )
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_recording_start_and_end)) {
            row(SettingSpecs.HiResMicSilentStart) {
                SwitchRow(
                    setting = SettingSpecs.HiResMicSilentStart,
                    checked = mic.silentStart,
                    onCheckedChange = { on -> change { it.copy(silentStart = on) } },
                    dark = dark,
                    subtitle = if (mic.onlyBluetoothApps) {
                        stringResource(R.string.lpui_hi_res_mic_silent_start_unused)
                    } else {
                        SettingSpecs.HiResMicSilentStart.subtitle()
                    },
                    enabled = isOn && !mic.onlyBluetoothApps,
                )
            }
            row(SettingSpecs.HiResMicWaitForQuiet) {
                SwitchRow(
                    setting = SettingSpecs.HiResMicWaitForQuiet,
                    checked = mic.waitForQuiet,
                    onCheckedChange = { on -> change { it.copy(waitForQuiet = on) } },
                    dark = dark,
                    enabled = isOn,
                )
            }
            if (mic.waitForQuiet) {
                row(SettingSpecs.HiResMicMaxWait) {
                    SecondsSlider(
                        setting = SettingSpecs.HiResMicMaxWait,
                        seconds = mic.maxWaitSeconds,
                        steps = MaxWaitSteps,
                        onChange = { seconds -> change { it.copy(maxWaitSeconds = seconds) } },
                        dark = dark,
                        enabled = isOn,
                    )
                }
            } else {
                row(SettingSpecs.HiResMicKeepOn) {
                    SecondsSlider(
                        setting = SettingSpecs.HiResMicKeepOn,
                        seconds = mic.keepOnSeconds,
                        steps = KeepOnSteps,
                        onChange = { seconds -> change { it.copy(keepOnSeconds = seconds) } },
                        dark = dark,
                        enabled = isOn,
                    )
                }
            }
        }
    }
}

/** Where [seconds] is on a slider with evenly spaced [steps]. Between two of them if it's none itself. */
internal fun sliderPosition(seconds: Int, steps: List<Int>): Float {
    val next = steps.indexOfFirst { it >= seconds }
    return when {
        next < 0 -> steps.lastIndex.toFloat()
        next == 0 -> 0f
        else -> next - (steps[next] - seconds).toFloat() / (steps[next] - steps[next - 1])
    }
}

/** Only calls [onChange] once it's released, so that a value between two [steps] stays until then. */
@Composable
private fun SecondsSlider(
    setting: SettingSpec,
    seconds: Int,
    steps: List<Int>,
    onChange: (Int) -> Unit,
    dark: Boolean,
    enabled: Boolean,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var dragged by remember { mutableStateOf<Float?>(null) }
    var lastStep by remember { mutableIntStateOf(-1) }
    val shown = dragged?.let { steps[it.roundToInt()] } ?: seconds

    SettingSlot(setting, dark) {
        @Suppress("NAME_SHADOWING")
        val enabled = enabled && LocalPageEnabled.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .inactive(!enabled)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiText(
                    text = stringResource(setting.title),
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title,
                    modifier = Modifier.weight(1f),
                )
                CouiText(
                    text = if (shown == 0) stringResource(R.string.lpui_off) else stringResource(R.string.lpui_seconds, shown),
                    kind = CouiTextKind.ItemValue,
                    color = pageColors.summary,
                )
            }
            setting.subtitle()?.let { CouiText(text = it, kind = CouiTextKind.ItemSummary, color = pageColors.summary) }
            Slider(
                modifier = Modifier.fillMaxWidth(),
                value = dragged ?: sliderPosition(seconds, steps),
                valueRange = 0f..steps.lastIndex.toFloat(),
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
                    val picked = dragged?.let { steps[it.roundToInt()] }
                    if (picked != null && picked != seconds) onChange(picked)
                    dragged = null
                },
                dark = dark,
            )
        }
    }
}
