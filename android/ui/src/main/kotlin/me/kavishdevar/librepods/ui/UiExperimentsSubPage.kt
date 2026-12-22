package me.kavishdevar.librepods.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.segmentbutton.SegmentedControl

/** Design alternatives and test tools that aren't meant to be regular settings. */
@Composable
internal fun AppUiExperimentsSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(SubRoute.AppUiExperiments, dark, onBack = { state.pop() }) {
        Group(title = stringResource(R.string.lpui_airpods_hero)) {
            SwitchRow(
                setting = SettingSpecs.HeroSwitcher,
                checked = state.showHeroSwitcher,
                onCheckedChange = { state.updateShowHeroSwitcher(it) },
                dark = dark,
            )
        }
        AirPodsTabIconGroup(state = state, dark = dark)
        DevicesTabIconGroup(state = state, dark = dark)
        state.host.demoTools?.experiments?.invoke(state, dark)
    }
}

@Composable
private fun AirPodsTabIconGroup(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    val view = LocalView.current
    Group(title = stringResource(R.string.lpui_airpods_tab_icon)) {
        SwitchRow(
            setting = SettingSpecs.CustomAirPodsIcon,
            checked = state.alwaysCustomAirPodsTabIcon,
            onCheckedChange = { state.toggleAlwaysCustomAirPodsTabIcon(it) },
            dark = dark,
        )
        AnimatedVisibility(
            visible = state.customAirPodsTabIcon,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                Divider()
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    SegmentedControl(
                        modifier = Modifier.fillMaxWidth(),
                        labels = AirPodsTabIconPose.entries.map { stringResource(it.label) },
                        selectedIndex = AirPodsTabIconPose.entries.indexOf(state.airPodsTabIconPose),
                        onSelected = { idx ->
                            val next = AirPodsTabIconPose.entries[idx]
                            if (next != state.airPodsTabIconPose) {
                                view.couiTick()
                                state.selectAirPodsTabIconPose(next)
                            }
                        },
                        dark = dark,
                        small = true,
                    )
                }
                Divider()
                when (state.airPodsTabIconPose) {
                    AirPodsTabIconPose.Max -> {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            SegmentedControl(
                                modifier = Modifier.fillMaxWidth(),
                                labels = AirPodsMaxTabIconStyle.entries.map { stringResource(it.label) },
                                selectedIndex = AirPodsMaxTabIconStyle.entries.indexOf(state.airPodsMaxTabIconStyle),
                                onSelected = { idx ->
                                    val next = AirPodsMaxTabIconStyle.entries[idx]
                                    if (next != state.airPodsMaxTabIconStyle) {
                                        view.couiTick()
                                        state.selectAirPodsMaxTabIconStyle(next)
                                    }
                                },
                                dark = dark,
                                small = true,
                            )
                        }
                    }
                    AirPodsTabIconPose.Case -> {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            SegmentedControl(
                                modifier = Modifier.fillMaxWidth(),
                                labels = AirPodsCaseTabIconStyle.entries.map { stringResource(it.label) },
                                selectedIndex = AirPodsCaseTabIconStyle.entries.indexOf(state.airPodsCaseTabIconStyle),
                                onSelected = { idx ->
                                    val next = AirPodsCaseTabIconStyle.entries[idx]
                                    if (next != state.airPodsCaseTabIconStyle) {
                                        view.couiTick()
                                        state.selectAirPodsCaseTabIconStyle(next)
                                    }
                                },
                                dark = dark,
                                small = true,
                            )
                        }
                    }
                    else -> {
                        SwitchRow(
                            setting = SettingSpecs.SolidEarTips,
                            subtitle = stringResource(
                                if (state.tablerAirPodsSolidTips) R.string.lpui_solid_ear_tips_on else R.string.lpui_solid_ear_tips_off,
                            ),
                            checked = state.tablerAirPodsSolidTips,
                            onCheckedChange = { state.toggleTablerAirPodsSolidTips(it) },
                            dark = dark,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DevicesTabIconGroup(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    Group(title = stringResource(R.string.lpui_devices_tab_icon)) {
        SwitchRow(
            setting = SettingSpecs.CustomDevicesIcon,
            checked = state.alwaysCustomDevicesTabIcon,
            onCheckedChange = { state.toggleAlwaysCustomDevicesTabIcon(it) },
            dark = dark,
        )
    }
}
