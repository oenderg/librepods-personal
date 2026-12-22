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
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.segmentbutton.SegmentedControl

/** Design alternatives and test tools that aren't meant to be regular settings. */
@Composable
internal fun AppUiExperimentsSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "UI Experiments", dark = dark, onBack = { state.pop() }) {
        Group(title = "AirPods Hero") {
            HighlightSlot("show_hero_switcher", state, dark) {
                SwitchRow(
                    title = "Hero Style Switcher",
                    checked = state.showHeroSwitcher,
                    onCheckedChange = { state.updateShowHeroSwitcher(it) },
                    dark = dark,
                )
            }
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
    val customActive = state.iconPack == IconPack.Tabler || state.alwaysCustomAirPodsTabIcon
    Group(title = "AirPods Tab Icon") {
        HighlightSlot("always_custom_airpods_tab_icon", state, dark) {
            SwitchRow(
                title = "Always Use Custom Pods Icon",
                subtitle = "Show our AirPods icon regardless of Icon Pack",
                checked = state.alwaysCustomAirPodsTabIcon,
                onCheckedChange = { state.toggleAlwaysCustomAirPodsTabIcon(it) },
                dark = dark,
            )
        }
        AnimatedVisibility(
            visible = customActive,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                Divider()
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    SegmentedControl(
                        modifier = Modifier.fillMaxWidth(),
                        labels = AirPodsTabIconPose.entries.map { it.label },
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
                                labels = AirPodsMaxTabIconStyle.entries.map { it.label },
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
                                labels = AirPodsCaseTabIconStyle.entries.map { it.label },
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
                            title = "Solid Ear Tips",
                            subtitle = if (state.tablerAirPodsSolidTips) {
                                "V6 outline + V4 solid tips (selected)"
                            } else {
                                "V6 outline + V6 open tips (selected)"
                            },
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
    Group(title = "Devices Tab Icon") {
        HighlightSlot("always_custom_devices_tab_icon", state, dark) {
            SwitchRow(
                title = "Always Use Custom Devices Icon",
                subtitle = "Show our Max + Case icon regardless of Icon Pack",
                checked = state.alwaysCustomDevicesTabIcon,
                onCheckedChange = { state.toggleAlwaysCustomDevicesTabIcon(it) },
                dark = dark,
            )
        }
    }
}
