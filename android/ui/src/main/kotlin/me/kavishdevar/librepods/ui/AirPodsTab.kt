package me.kavishdevar.librepods.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.Dialog
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
internal fun AirPodsTab(
    state: LibrePodsUiState,
    device: DeviceUiState,
    isConnecting: Boolean,
    actions: DeviceActions,
    dark: Boolean,
    windowBackdrop: CouiBackdrop?,
) {
    val info = device.info
    val isConnected = device.connected
    val battery = if (device.connection == DeviceConnectionState.Offline) device.battery.asStale() else device.battery
    val onBatteryTap: ((BatteryPart) -> Unit)? = state.host.demoTools?.let { tools ->
        { part -> if (isConnected) tools.onBatteryTap(device.id, part) }
    }
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var showForgetDialog by remember { mutableStateOf(false) }
    val showVersionSheet = remember { mutableStateOf(false) }
    val host = state.host
    val simulated = host.demoTools != null
    var serialRevealed by remember(device.id) { mutableStateOf(false) }

    // 3-way Hero Concept Switcher (hidden by default; toggleable in Settings -> Appearance)
    AnimatedVisibility(
        visible = state.showHeroSwitcher,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Column {
            Spacer(Modifier.height(8.dp))
            HeroConceptSwitcher(
                selectedConcept = state.selectedHeroConcept,
                onSelectConcept = { state.selectHeroConcept(it) },
                dark = dark,
            )
            Spacer(Modifier.height(10.dp))
        }
    }
    if (!state.showHeroSwitcher && !state.showHeroCard && state.selectedHeroConcept != 2) {
        Spacer(Modifier.height(6.dp))
    }

    // Selected Hero Concept with smooth transition
    AnimatedContent(
        targetState = state.selectedHeroConcept,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "heroConcept",
    ) { concept ->
        when (concept) {
            0 -> Ios26HeroHeader(
                info = info,
                battery = battery,
                dark = dark,
                inCard = state.showHeroCard,
                onBatteryTap = onBatteryTap,
            )
            1 -> KaseHeroCard(
                info = info,
                battery = battery,
                dark = dark,
                inCard = state.showHeroCard,
                onBatteryTap = onBatteryTap,
            )
            else -> StudioHeroCard(
                info = info,
                battery = battery,
                dark = dark,
                onBatteryTap = onBatteryTap,
            )
        }
    }

    // Status label + quick Connect button under the hero when Nearby or Offline.
    // Once connected it keeps its last look while it slides away.
    val away = remember(device.id) { AwayLook() }
    if (!isConnected) {
        away.nearby = device.nearby
        away.connecting = isConnecting
    }
    AnimatedVisibility(
        visible = !isConnected,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiText(
                text = if (away.nearby) stringResource(R.string.lpui_nearby) else stringResource(R.string.lpui_not_connected),
                kind = CouiTextKind.ItemSummary,
                color = pageColors.summary,
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (!away.connecting && !isConnected) {
                        view.couiTick()
                        actions.connect(device.id)
                    }
                },
                dark = dark,
                style = if (away.nearby || away.connecting) CouiButtonStyle.Primary else CouiButtonStyle.Secondary,
            ) {
                if (away.connecting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        CouiText(text = stringResource(R.string.lpui_connecting), kind = CouiTextKind.Button)
                    }
                } else {
                    CouiText(text = stringResource(R.string.lpui_connect), kind = CouiTextKind.Button)
                }
            }
        }
    }

    // Listening Mode selector (Design A: Apple Expanding; disabled & dimmed while disconnected)
    device.listeningMode?.let { listening ->
        SettingSlot(SettingSpecs.ListeningMode, dark) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                    .alpha(if (isConnected) 1f else 0.38f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CouiText(
                    text = stringResource(SettingSpecs.ListeningMode.title),
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                ListeningModeSelector(
                    listening = listening,
                    onSelect = { actions.setListeningMode(device.id, it) },
                    onAdaptiveLevelChange = { actions.setAdaptiveLevel(device.id, it) },
                    dark = dark,
                    darkPillStyle = state.darkPillStyle,
                    enabled = isConnected,
                )
            }
        }
    }

    // Quick Conversation Awareness toggle directly beneath Listening Mode
    device.conversationAwareness?.let { enabled ->
        Group {
            SwitchRow(
                setting = SettingSpecs.ConversationAwareness,
                checked = enabled,
                onCheckedChange = { actions.setConversationAwareness(device.id, it) },
                dark = dark,
                enabled = isConnected,
            )
        }
    }

    // Volume slider (toggleable from Settings -> Appearance; disabled while disconnected)
    AnimatedVisibility(
        visible = isAvailable(SettingSpecs.MediaVolume) && SettingSpecs.MediaVolume.isShown(state, device),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        SettingSlot(SettingSpecs.MediaVolume, dark) {
            VolumeControlGroup(
                volume = { state.mediaVolume },
                onVolumeChange = { state.mediaVolume = it },
                dark = dark,
                enabled = isConnected,
            )
        }
    }

    // Group 1 — Core iOS 27 AirPods Settings subpages (Simple rule: greyed out when disconnected)
    SettingGroup {
        row(SettingSpecs.AudioAndRouting) { NavRow(SettingSpecs.AudioAndRouting, dark, enabled = isConnected) }
        row(SettingSpecs.HearingHealth) { NavRow(SettingSpecs.HearingHealth, dark, enabled = isConnected) }
        row(SettingSpecs.ControlsAndGestures) { NavRow(SettingSpecs.ControlsAndGestures, dark, enabled = isConnected) }
        row(SettingSpecs.Accessibility) { NavRow(SettingSpecs.Accessibility, dark, enabled = isConnected) }
    }

    // Group 2 — Battery & Privacy/Sensors (greyed out when disconnected)
    SettingGroup {
        row(SettingSpecs.Battery) { NavRow(SettingSpecs.Battery, dark, enabled = isConnected) }
        row(SettingSpecs.PrivacyAndSensors) { NavRow(SettingSpecs.PrivacyAndSensors, dark, enabled = isConnected) }
    }

    // Group 3 — About (read-only cached info remains interactive; Name editing requires connection)
    Group(title = stringResource(R.string.lpui_about)) {
        SettingSlot(SettingSpecs.DeviceName, dark) {
            InlineEditableNameRow(
                name = info.name,
                dark = dark,
                editable = isConnected,
                onCommit = { actions.rename(device.id, it) },
            )
        }
        // Empty until the AirPods have connected to the host app once
        if (info.modelName.isNotEmpty()) {
            Divider()
            NavRow(
                title = stringResource(R.string.lpui_model_name),
                value = info.modelName,
                dark = dark,
                showChevron = false,
                copyValue = info.modelName,
            )
        }
        if (info.modelNumber.isNotEmpty()) {
            Divider()
            NavRow(
                title = stringResource(R.string.lpui_model_number),
                value = info.modelNumber,
                dark = dark,
                showChevron = false,
                copyValue = info.modelNumber,
            )
        }
        if (isAvailable(SettingSpecs.SerialNumber)) {
            Divider()
            NavRow(
                setting = SettingSpecs.SerialNumber,
                value = if (serialRevealed) info.serialNumber else info.serialMasked,
                dark = dark,
                showChevron = false,
                copyValue = info.serialNumber,
                onClick = { serialRevealed = !serialRevealed },
            )
        }
        if (isAvailable(SettingSpecs.FirmwareVersion)) {
            Divider()
            NavRow(
                setting = SettingSpecs.FirmwareVersion,
                value = info.firmwareVersion,
                dark = dark,
                copyValue = info.firmwareVersion,
                onClick = { showVersionSheet.value = true },
            )
        }
    }

    // Group 5 — Connection actions (IMG_0333)
    Group {
        ActionRow(
            title = when {
                device.connected -> stringResource(R.string.lpui_disconnect)
                isConnecting -> stringResource(R.string.lpui_connecting)
                else -> stringResource(R.string.lpui_connect)
            },
            dark = dark,
            enabled = !isConnecting,
            onClick = {
                if (device.connected) {
                    actions.disconnect(device.id)
                } else {
                    actions.connect(device.id)
                }
            },
        )
        if (simulated) {
            Divider()
            ActionRow(
                title = stringResource(R.string.lpui_forget_this_device),
                dark = dark,
                color = IosRed,
                onClick = { showForgetDialog = true },
            )
        }
    }

    HostRows(host.hostRows(MainTab.AirPods, device), dark)

    VersionInfoSheet(
        info = info,
        connected = device.connected,
        visible = showVersionSheet,
        dark = dark,
    )

    if (showForgetDialog) {
        Dialog(
            onDismissRequest = { showForgetDialog = false },
            title = stringResource(R.string.lpui_forget_title, info.name),
            message = stringResource(R.string.lpui_forget_message),
            actionRows = listOf(
                listOf(
                    CouiDialogAction(
                        text = stringResource(R.string.lpui_cancel),
                        onClick = {
                            view.couiTick()
                            showForgetDialog = false
                        },
                    ),
                    CouiDialogAction(
                        text = stringResource(R.string.lpui_forget_device),
                        style = CouiDialogActionStyle.Primary,
                        onClick = {
                            view.couiTick()
                            if (device.connected) actions.disconnect(device.id)
                            showForgetDialog = false
                        },
                    ),
                ),
            ),
            dark = dark,
            backdrop = windowBackdrop,
        )
    }
}

private class AwayLook(var nearby: Boolean = false, var connecting: Boolean = false)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InlineEditableNameRow(
    name: String,
    dark: Boolean,
    editable: Boolean = true,
    onCommit: (String) -> Unit,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    val context = LocalContext.current
    val label = stringResource(SettingSpecs.DeviceName.title)
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    var editing by remember { mutableStateOf(false) }
    val textFieldState = rememberTextFieldState(initialText = name)
    var hadFocus by remember { mutableStateOf(false) }
    var sawImeVisible by remember { mutableStateOf(false) }
    var showCopied by remember(name) { mutableStateOf(false) }
    var rowSize by remember { mutableStateOf(IntSize.Zero) }

    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeVisible = imeBottomPx > 0
    val extraRevealBottomPx = with(density) { 24.dp.toPx() }

    suspend fun scrollRowAboveKeyboard() {
        val rect = if (rowSize.width > 0 && rowSize.height > 0) {
            Rect(0f, 0f, rowSize.width.toFloat(), rowSize.height.toFloat() + extraRevealBottomPx)
        } else {
            null
        }
        bringIntoViewRequester.bringIntoView(rect)
    }

    fun commitAndClose() {
        if (!editing) return
        val trimmed = textFieldState.text.toString().trim()
        if (trimmed.isNotEmpty() && trimmed != name) {
            onCommit(trimmed)
        } else {
            textFieldState.setTextAndPlaceCursorAtEnd(name)
        }
        editing = false
        hadFocus = false
        sawImeVisible = false
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    fun cancelEdit() {
        if (!editing) return
        // Flip editing = false before clearing focus so onFocusChanged never commits the draft
        editing = false
        hadFocus = false
        sawImeVisible = false
        textFieldState.setTextAndPlaceCursorAtEnd(name)
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    LaunchedEffect(showCopied) {
        if (showCopied) {
            delay(1400L)
            showCopied = false
        }
    }

    LaunchedEffect(editable) {
        if (!editable && editing) {
            cancelEdit()
        }
    }

    LaunchedEffect(editing) {
        if (editing) {
            textFieldState.setTextAndPlaceCursorAtEnd(name)
            hadFocus = false
            sawImeVisible = false
            focusRequester.requestFocus()
            keyboardController?.show()
            delay(120L)
            scrollRowAboveKeyboard()
        }
    }

    LaunchedEffect(editing, imeVisible, imeBottomPx) {
        if (!editing) return@LaunchedEffect
        if (imeVisible) {
            sawImeVisible = true
            scrollRowAboveKeyboard()
        } else if (sawImeVisible) {
            // User dismissed the keyboard (Back gesture or IME hide key) -> commit inline edit
            commitAndClose()
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { rowSize = it }
            .bringIntoViewRequester(bringIntoViewRequester)
            .defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight)
            .then(
                if (!editing) {
                    Modifier
                        .couiButtonFeedback(dark = dark, interactionSource = interactionSource, enabled = true, list = true)
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                if (editable) {
                                    view.couiTick()
                                    editing = true
                                }
                            },
                            onLongClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                context.copyTextToClipboard(label, name)
                                showCopied = true
                            },
                        )
                } else {
                    Modifier
                },
            )
            .padding(
                PaddingValues(
                    horizontal = CouiPageDefaults.rowPadding,
                    vertical = CouiPageDefaults.contentPadding,
                ),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiText(
            text = label,
            kind = CouiTextKind.ItemTitle,
            color = pageColors.title,
        )
        Spacer(Modifier.width(12.dp))
        if (editing) {
            BasicTextField(
                state = textFieldState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    color = pageColors.title,
                    textAlign = TextAlign.End,
                ),
                cursorBrush = SolidColor(pageColors.accent),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
                onKeyboardAction = {
                    view.couiTick()
                    commitAndClose()
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) {
                            if (keyEvent.type == KeyEventType.KeyDown) {
                                view.couiTick()
                                commitAndClose()
                            }
                            true
                        } else {
                            false
                        }
                    }
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            hadFocus = true
                        } else if (hadFocus) {
                            commitAndClose()
                        }
                    },
                decorator = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        if (textFieldState.text.isEmpty()) {
                            CouiText(
                                text = stringResource(R.string.lpui_device_name_placeholder),
                                kind = CouiTextKind.ItemValue,
                                color = pageColors.summary.copy(alpha = 0.55f),
                            )
                        }
                        innerTextField()
                    }
                },
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable {
                        view.couiTick()
                        cancelEdit()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.lpui_cancel),
                    tint = pageColors.summary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(2.dp))
            val canSave = textFieldState.text.isNotBlank()
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canSave) {
                        view.couiTick()
                        commitAndClose()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AppIcons.check(),
                    contentDescription = stringResource(R.string.lpui_save_name),
                    tint = if (canSave) pageColors.accent else pageColors.summary.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd,
            ) {
                AnimatedContent(
                    targetState = if (showCopied) stringResource(R.string.lpui_copied) else name,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "inlineNameValue",
                ) { displayText ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (showCopied) {
                            Icon(
                                imageVector = AppIcons.check(),
                                contentDescription = null,
                                tint = pageColors.accent,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        CouiText(
                            text = displayText,
                            kind = CouiTextKind.ItemValue,
                            color = if (showCopied) pageColors.accent else pageColors.summary,
                        )
                    }
                }
            }
        }
    }
}

/** The host's own pages, see [LibrePodsUiHost.hostRows]. */
@Composable
internal fun HostRows(groups: List<HostRowGroup>?, dark: Boolean) {
    groups?.forEach { group ->
        Group(title = group.title?.let { stringResource(it) }) {
            group.rows.forEachIndexed { index, row ->
                if (index > 0) Divider()
                NavRow(
                    title = stringResource(row.title),
                    subtitle = row.subtitle?.let { stringResource(it) },
                    value = row.value?.let { stringResource(it) },
                    dark = dark,
                    onClick = row.onClick,
                )
            }
        }
    }
}

@Composable
private fun VolumeControlGroup(
    volume: () -> Float,
    onVolumeChange: (Float) -> Unit,
    dark: Boolean,
    enabled: Boolean = true,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    val current = volume()
    var lastStep by remember { mutableIntStateOf((current * 20f).roundToInt()) }

    Group(title = stringResource(R.string.lpui_volume)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.38f)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.volume(),
                        contentDescription = stringResource(R.string.lpui_volume),
                        tint = pageColors.summary,
                        modifier = Modifier.size(18.dp),
                    )
                    CouiText(
                        text = stringResource(SettingSpecs.MediaVolume.title),
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                }
                CouiText(
                    text = percentText((current * 100).roundToInt()),
                    kind = CouiTextKind.ItemValue,
                    color = pageColors.summary,
                )
            }
            Slider(
                modifier = Modifier.fillMaxWidth(),
                value = current,
                enabled = enabled,
                hapticEnabled = false,
                onValueChange = { next ->
                    if (!enabled) return@Slider
                    onVolumeChange(next)
                    val step = (next * 20f).roundToInt()
                    if (step != lastStep) {
                        lastStep = step
                        view.couiSliderTick()
                    }
                },
                dark = dark,
            )
        }
    }
}
