package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetDefaults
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
    // Closed again for another pair, so that a sheet never writes to one it wasn't opened for
    val showIncomingCalls = remember(device?.id) { mutableStateOf(false) }
    val showMedia = remember(device?.id) { mutableStateOf(false) }

    SubPageScaffold(SubRoute.AutomaticConnections, dark, onBack = { state.pop() }) {
        val settings = device?.settings ?: return@SubPageScaffold
        val common = state.common.values

        Group {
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

        SettingGroup(title = stringResource(R.string.lpui_connection_rules)) {
            row(SettingSpecs.IncomingCalls) {
                val rule = settings.incomingCalls
                val missing = rule?.choice != TakeoverChoice.Never && !state.host.isGranted(AppPermission.Phone)
                NavRow(
                    setting = SettingSpecs.IncomingCalls,
                    value = rule?.shortLabel(),
                    dark = dark,
                    subtitle = if (missing) stringResource(R.string.lpui_calls_need_phone) else null,
                    isWarning = missing,
                    opensChoices = true,
                    onClick = { showIncomingCalls.value = true },
                )
            }
            row(SettingSpecs.MediaPlayback) {
                NavRow(
                    setting = SettingSpecs.MediaPlayback,
                    value = settings.media?.shortLabel(),
                    dark = dark,
                    opensChoices = true,
                    onClick = { showMedia.value = true },
                )
            }
            // For every pair: the app keeps it, not the AirPods
            row(SettingSpecs.TakeoverNonMediaSession) {
                SwitchRow(
                    setting = SettingSpecs.TakeoverNonMediaSession,
                    checked = state.app.values.takeoverNonMediaSession,
                    onCheckedChange = { on -> state.app.update { it.copy(takeoverNonMediaSession = on) } },
                    dark = dark,
                )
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

    // Outside of the page, which is greyed out while the AirPods are away
    device?.settings?.incomingCalls?.let { rule ->
        TakeoverSheet(SettingSpecs.IncomingCalls.title, showIncomingCalls, dark) {
            IncomingCallsChoices(
                rule = rule,
                needsPermission = !state.host.isGranted(AppPermission.Phone),
                dark = dark,
                onAllow = { state.host.request(AppPermission.Phone) },
                onPick = { choice ->
                    if (choice != null) actions.change(device.id, SettingChange.IncomingCalls(choice))
                    showIncomingCalls.value = false
                },
            )
        }
    }
    device?.settings?.media?.let { rule ->
        TakeoverSheet(SettingSpecs.MediaPlayback.title, showMedia, dark) {
            MediaChoices(
                rule = rule,
                dark = dark,
                onPick = { choice ->
                    if (choice != null) actions.change(device.id, SettingChange.Media(choice))
                    showMedia.value = false
                },
            )
        }
    }
}

@Composable
private fun TakeoverRule.shortLabel() = stringResource(choice?.shortLabel ?: R.string.lpui_custom)

@Composable
private fun TakeoverSheet(@StringRes title: Int, visible: MutableState<Boolean>, dark: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    BottomSheet(
        visible = visible,
        sheetHeight = null,
        // Swiping down on the choices closes it too, not only on the title
        nestedScrollEnabled = true,
        colors = CouiDialogDefaults.themeColors(dark),
        material = if (CouiDialogDefaults.isMaterialSupported()) CouiSheetDefaults.material(dark) else null,
        titleContent = {
            Text(
                text = stringResource(title),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = CouiPageDefaults.themeColors(dark).title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingButton = CouiSheetButton(
            label = stringResource(R.string.lpui_done),
            onClick = {
                view.couiTick()
                visible.value = false
            },
        ),
    ) {
        content()
    }
}

@Composable
internal fun IncomingCallsChoices(
    rule: TakeoverRule,
    needsPermission: Boolean,
    dark: Boolean,
    onAllow: () -> Unit,
    onPick: (TakeoverChoice?) -> Unit,
) = TakeoverChoices(
    rule = rule,
    title = stringResource(R.string.lpui_incoming_calls_choices),
    note = stringResource(R.string.lpui_incoming_calls_footer),
    dark = dark,
    onPick = onPick,
) {
    if (needsPermission) {
        SheetCard(dark) { ActionRow(title = stringResource(R.string.lpui_allow_phone_permission), dark = dark, onClick = onAllow) }
        SheetNote(stringResource(R.string.lpui_calls_need_phone), dark)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
internal fun MediaChoices(rule: TakeoverRule, dark: Boolean, onPick: (TakeoverChoice?) -> Unit) = TakeoverChoices(
    rule = rule,
    title = stringResource(R.string.lpui_media_choices),
    note = stringResource(R.string.lpui_media_footer),
    dark = dark,
    onPick = onPick,
)

/** [onPick] gets null if the tapped row is already the saved one. */
@Composable
private fun TakeoverChoices(
    rule: TakeoverRule,
    title: String,
    note: String,
    dark: Boolean,
    onPick: (TakeoverChoice?) -> Unit,
    top: @Composable () -> Unit = {},
) {
    val current = rule.choice
    // Kept until the sheet is gone: without its row, the sheet would shrink while it slides away
    val custom = remember { rule.takeIf { it.choice == null } }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        top()
        SheetNote(title, dark)
        SheetCard(dark) {
            TakeoverChoice.entries.forEachIndexed { idx, choice ->
                if (idx > 0) Divider()
                CheckRow(
                    title = stringResource(choice.label),
                    selected = current == choice,
                    dark = dark,
                    onClick = { onPick(choice.takeIf { it != current }) },
                )
            }
            if (custom != null) {
                Divider()
                CheckRow(
                    title = stringResource(R.string.lpui_custom),
                    subtitle = stringResource(custom.customDescription),
                    selected = current == null,
                    dark = dark,
                    onClick = { onPick(null) },
                )
            }
        }
        SheetNote(note, dark)
    }
}

@Composable
private fun SheetCard(dark: Boolean, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(CouiPageDefaults.shape)
            .background(CouiPageDefaults.themeColors(dark).card),
    ) {
        content()
    }
}

@Composable
private fun SheetNote(text: String, dark: Boolean) = CouiText(
    text = text,
    kind = CouiTextKind.ItemSummary,
    color = CouiPageDefaults.themeColors(dark).summary,
    modifier = Modifier.padding(horizontal = 16.dp),
)
