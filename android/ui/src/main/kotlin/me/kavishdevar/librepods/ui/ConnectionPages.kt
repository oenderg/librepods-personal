package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText

/** When the phone takes AirPods that aren't connected to it, by what they do at that moment. */
@Immutable
data class TakeoverRule(
    /** They aren't connected to anything. */
    val whenFree: Boolean,
    /** Another device has them, but plays nothing. */
    val whenIdle: Boolean,
    /** Another device is playing on them. */
    val whenPlaying: Boolean,
) {
    /** Null for a combination that isn't one of the choices. It stays until one of them is picked. */
    val choice: TakeoverChoice? get() = TakeoverChoice.entries.firstOrNull { it.rule == this }
}

enum class TakeoverChoice(@param:StringRes val label: Int, @param:StringRes val shortLabel: Int, val rule: TakeoverRule) {
    Never(
        R.string.lpui_takeover_never,
        R.string.lpui_takeover_never,
        TakeoverRule(whenFree = false, whenIdle = false, whenPlaying = false),
    ),
    WhenFree(
        R.string.lpui_takeover_when_free,
        R.string.lpui_takeover_when_free_short,
        TakeoverRule(whenFree = true, whenIdle = false, whenPlaying = false),
    ),
    WhenIdle(
        R.string.lpui_takeover_when_idle,
        R.string.lpui_takeover_when_idle_short,
        TakeoverRule(whenFree = true, whenIdle = true, whenPlaying = false),
    ),
    WhenPlaying(
        R.string.lpui_takeover_when_playing,
        R.string.lpui_takeover_when_playing_short,
        TakeoverRule(whenFree = true, whenIdle = true, whenPlaying = true),
    ),
}

/** Says what a combination does that isn't a [TakeoverChoice]. */
@get:StringRes
internal val TakeoverRule.customDescription: Int
    get() = when {
        whenFree -> R.string.lpui_takeover_custom_free_or_playing
        whenIdle && whenPlaying -> R.string.lpui_takeover_custom_idle_or_playing
        whenIdle -> R.string.lpui_takeover_custom_idle
        else -> R.string.lpui_takeover_custom_playing
    }

@Composable
internal fun AutomaticConnectionsSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    SubPageScaffold(SubRoute.AutomaticConnections, dark, onBack = { state.pop() }) {
        val settings = device?.settings ?: return@SubPageScaffold
        val common = state.common.values

        Group(footer = stringResource(R.string.lpui_connection_rule_footer)) {
            ConnectionRule.entries.forEachIndexed { idx, rule ->
                if (idx > 0) Divider()
                CheckRow(
                    title = stringResource(rule.label),
                    selected = settings.connectionRule == rule,
                    dark = dark,
                    onClick = {
                        if (settings.connectionRule != rule) actions.change(device.id, SettingChange.Connection(rule))
                    },
                )
            }
        }

        CouiText(
            text = stringResource(R.string.lpui_rules_note),
            kind = CouiTextKind.ItemSummary,
            color = CouiPageDefaults.themeColors(dark).summary,
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 16.dp),
        )
        SettingGroup(footer = stringResource(R.string.lpui_rules_footer)) {
            row(SettingSpecs.IncomingCalls) {
                val rule = settings.incomingCalls
                val missing = rule?.choice != TakeoverChoice.Never && !state.host.isGranted(AppPermission.Phone)
                NavRow(
                    setting = SettingSpecs.IncomingCalls,
                    value = rule?.shortLabel(),
                    dark = dark,
                    subtitle = if (missing) stringResource(R.string.lpui_calls_need_phone) else null,
                    isWarning = missing,
                )
            }
            row(SettingSpecs.MediaPlayback) {
                NavRow(setting = SettingSpecs.MediaPlayback, value = settings.media?.shortLabel(), dark = dark)
            }
        }
        SettingGroup {
            row(SettingSpecs.ConnectWhenFree) {
                SwitchRow(
                    setting = SettingSpecs.ConnectWhenFree,
                    checked = settings.connectWhenFree == true,
                    onCheckedChange = { actions.change(device.id, SettingChange.ConnectWhenFree(it)) },
                    dark = dark,
                )
            }
            row(SettingSpecs.RulesWhenBluetoothTurnsOn) {
                NeedingSwitchRow(
                    setting = SettingSpecs.RulesWhenBluetoothTurnsOn,
                    checked = common.rulesWhenBluetoothTurnsOn,
                    missing = R.string.lpui_needs_bluetooth_hook.takeUnless { common.access.bluetoothHook },
                    onCheckedChange = { on -> state.common.update { it.copy(rulesWhenBluetoothTurnsOn = on) } },
                    dark = dark,
                )
            }
        }
    }
}

@Composable
private fun TakeoverRule.shortLabel() = stringResource(choice?.shortLabel ?: R.string.lpui_custom)

@Composable
internal fun IncomingCallsSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    SubPageScaffold(SubRoute.IncomingCalls, dark, onBack = { state.pop() }, usableWhileAway = true) {
        val rule = device?.settings?.incomingCalls ?: return@SubPageScaffold
        if (!state.host.isGranted(AppPermission.Phone)) {
            Group(footer = stringResource(R.string.lpui_calls_need_phone)) {
                ActionRow(
                    title = stringResource(R.string.lpui_allow_phone_permission),
                    dark = dark,
                    onClick = { state.host.request(AppPermission.Phone) },
                )
            }
        }
        TakeoverChoices(
            rule = rule,
            title = stringResource(R.string.lpui_incoming_calls_choices),
            footer = stringResource(R.string.lpui_incoming_calls_footer),
            dark = dark,
            onPick = { actions.change(device.id, SettingChange.IncomingCalls(it)) },
        )
    }
}

@Composable
internal fun MediaPlaybackSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    SubPageScaffold(SubRoute.MediaPlayback, dark, onBack = { state.pop() }, usableWhileAway = true) {
        TakeoverChoices(
            rule = device?.settings?.media ?: return@SubPageScaffold,
            title = stringResource(R.string.lpui_media_choices),
            footer = stringResource(R.string.lpui_media_footer),
            dark = dark,
            onPick = { actions.change(device.id, SettingChange.Media(it)) },
        )
    }
}

@Composable
private fun TakeoverChoices(
    rule: TakeoverRule,
    title: String,
    footer: String,
    dark: Boolean,
    onPick: (TakeoverChoice) -> Unit,
) {
    val current = rule.choice
    Group(title = title, footer = footer) {
        TakeoverChoice.entries.forEachIndexed { idx, choice ->
            if (idx > 0) Divider()
            CheckRow(
                title = stringResource(choice.label),
                selected = current == choice,
                dark = dark,
                onClick = { if (current != choice) onPick(choice) },
            )
        }
        if (current == null) {
            Divider()
            CheckRow(
                title = stringResource(R.string.lpui_custom),
                subtitle = stringResource(rule.customDescription),
                selected = true,
                dark = dark,
                onClick = {},
            )
        }
    }
}
