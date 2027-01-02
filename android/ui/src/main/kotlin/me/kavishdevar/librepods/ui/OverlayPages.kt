package me.kavishdevar.librepods.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Scaffold
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.TopAppBar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class IslandPreviewMode {
    Off,
    Expanded,
    Compact,
}

@Composable
internal fun AppCustomizeIslandSubPage(state: LibrePodsUiState, dark: Boolean) {
    val host = state.host
    val island = state.app.values.island
    val containerSize = LocalWindowInfo.current.containerSize
    val screenWidth = (if (containerSize.width > 0) containerSize.width else 1080).toFloat()
    val screenHeight = (if (containerSize.height > 0) containerSize.height else 2400).toFloat()

    var previewMode by remember { mutableStateOf(IslandPreviewMode.Off) }
    var showResetDialog by remember { mutableStateOf(false) }

    fun change(block: IslandConfig.() -> IslandConfig) =
        state.app.update { it.copy(island = it.island.block()) }

    DisposableEffect(Unit) {
        onDispose { host.hideIslandPreview() }
    }

    val previewBar: (@Composable () -> Unit)? = if (host.supportsOverlayPreview) {
        {
            OverlayPreviewBar(
                displayOverAppsGranted = host.isGranted(AppPermission.DisplayOverApps),
                dark = dark,
                onRequestPermission = { host.request(AppPermission.DisplayOverApps) },
            ) {
                val view = LocalView.current
                val pageColors = CouiPageDefaults.themeColors(dark)
                CouiText(
                    text = stringResource(R.string.lpui_overlay_preview),
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                )
                SegmentedControl(
                    modifier = Modifier.fillMaxWidth(),
                    labels = listOf(
                        stringResource(R.string.lpui_off),
                        stringResource(R.string.lpui_island_expanded),
                        stringResource(R.string.lpui_island_compact),
                    ),
                    selectedIndex = previewMode.ordinal,
                    onSelected = { idx ->
                        view.couiTick()
                        val next = IslandPreviewMode.entries[idx]
                        previewMode = next
                        when (next) {
                            IslandPreviewMode.Off -> host.hideIslandPreview()
                            IslandPreviewMode.Expanded -> host.showIslandPreview(expanded = true)
                            IslandPreviewMode.Compact -> host.showIslandPreview(expanded = false)
                        }
                    },
                    dark = dark,
                    small = true,
                )
            }
        }
    } else {
        null
    }

    OverlayPageScaffold(
        page = SubRoute.AppCustomizeIsland,
        dark = dark,
        onBack = { state.pop() },
        bottomBar = previewBar,
    ) {
        SettingGroup {
            row(SettingSpecs.IslandKeepCompactVisible) {
                SwitchRow(
                    setting = SettingSpecs.IslandKeepCompactVisible,
                    checked = island.keepCompactVisible,
                    onCheckedChange = { change { copy(keepCompactVisible = it) } },
                    dark = dark,
                    subtitle = if (host.supportsOverlayPreview && !host.isAccessibilityOverlayEnabled) {
                        stringResource(R.string.lpui_island_below_status_bar)
                    } else {
                        SettingSpecs.IslandKeepCompactVisible.subtitle()
                    },
                )
            }
            row(SettingSpecs.IslandAccessibilityService) {
                NavRow(
                    setting = SettingSpecs.IslandAccessibilityService,
                    value = stringResource(
                        if (host.isAccessibilityOverlayEnabled) R.string.lpui_on else R.string.lpui_off,
                    ),
                    dark = dark,
                    onClick = host::openAccessibilitySettings,
                )
            }
            row(SettingSpecs.IslandOffsetX) {
                OverlaySlider(
                    setting = SettingSpecs.IslandOffsetX,
                    value = island.offsetX,
                    valueRange = -(screenWidth / 2f)..(screenWidth / 2f),
                    snapPoints = listOf(0f),
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(offsetX = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandOffsetY) {
                OverlaySlider(
                    setting = SettingSpecs.IslandOffsetY,
                    value = island.offsetY,
                    valueRange = 0f..(screenHeight / 4f),
                    snapPoints = listOf(40f),
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(offsetY = it) } },
                    dark = dark,
                )
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_island_expanded)) {
            row(SettingSpecs.IslandExpandedOpacity) {
                OverlaySlider(
                    setting = SettingSpecs.IslandExpandedOpacity,
                    value = island.expandedBackgroundAlpha,
                    valueRange = 0f..1f,
                    round = ::roundOpacity,
                    formatValue = { percentText((it * 100f).roundToInt()) },
                    onValueChange = { change { copy(expandedBackgroundAlpha = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandExpandedIcon) {
                OverlayIconRow(
                    setting = SettingSpecs.IslandExpandedIcon,
                    monochrome = island.expandedUseMonochrome,
                    onSelect = { change { copy(expandedUseMonochrome = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandListeningModeControls) {
                SwitchRow(
                    setting = SettingSpecs.IslandListeningModeControls,
                    checked = island.showListeningModeControl,
                    onCheckedChange = { change { copy(showListeningModeControl = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandExpandedBatteryStyle) {
                DropdownRow(
                    setting = SettingSpecs.IslandExpandedBatteryStyle,
                    selected = island.expandedBatteryStyle,
                    options = OverlayBatteryStyle.entries,
                    labelFor = { stringResource(it.label) },
                    dark = dark,
                    onSelect = { change { copy(expandedBatteryStyle = it) } },
                )
            }
            row(SettingSpecs.IslandExpandedTapAction) {
                OverlayTapActionRow(
                    setting = SettingSpecs.IslandExpandedTapAction,
                    openAppOnTap = island.expandedOpenAppOnTap,
                    otherActionLabel = R.string.lpui_island_collapse,
                    longPressOpenSubtitle = R.string.lpui_island_long_press_open,
                    longPressOtherSubtitle = R.string.lpui_island_long_press_collapse,
                    onSelect = { change { copy(expandedOpenAppOnTap = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandFontSize) {
                OverlaySlider(
                    setting = SettingSpecs.IslandFontSize,
                    value = island.fontSize,
                    valueRange = 12f..28f,
                    snapPoints = listOf(12f, 16f, 20f, 24f, 28f),
                    formatValue = { spText(it) },
                    onValueChange = { change { copy(fontSize = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandExpandedWidth) {
                OverlaySlider(
                    setting = SettingSpecs.IslandExpandedWidth,
                    value = island.expandedWidth,
                    valueRange = 0f..screenWidth,
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(expandedWidth = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandExpandedHeight) {
                OverlaySlider(
                    setting = SettingSpecs.IslandExpandedHeight,
                    value = island.expandedHeight,
                    valueRange = 0f..(screenHeight / 4f),
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(expandedHeight = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandExpandedBorderRadius) {
                OverlaySlider(
                    setting = SettingSpecs.IslandExpandedBorderRadius,
                    value = island.expandedBorderRadius,
                    valueRange = 0f..150f,
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(expandedBorderRadius = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandExpandedBorderWidth) {
                OverlaySlider(
                    setting = SettingSpecs.IslandExpandedBorderWidth,
                    value = island.expandedBorderWidth,
                    valueRange = 0f..4f,
                    round = ::roundTenths,
                    formatValue = { pxDecimalText(it) },
                    onValueChange = { change { copy(expandedBorderWidth = it) } },
                    dark = dark,
                )
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_island_compact)) {
            row(SettingSpecs.IslandCompactIcon) {
                OverlayIconRow(
                    setting = SettingSpecs.IslandCompactIcon,
                    monochrome = island.compactUseMonochrome,
                    onSelect = { change { copy(compactUseMonochrome = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandCompactBatteryStyle) {
                DropdownRow(
                    setting = SettingSpecs.IslandCompactBatteryStyle,
                    selected = island.compactBatteryStyle,
                    options = OverlayBatteryStyle.entries,
                    labelFor = { stringResource(it.label) },
                    dark = dark,
                    onSelect = { change { copy(compactBatteryStyle = it) } },
                )
            }
            row(SettingSpecs.IslandCompactTapAction) {
                // Matches IslandContent.kt: compactOpenAppOnTap == true opens the app on tap and expands on long press
                OverlayTapActionRow(
                    setting = SettingSpecs.IslandCompactTapAction,
                    openAppOnTap = island.compactOpenAppOnTap,
                    otherActionLabel = R.string.lpui_island_expand,
                    longPressOpenSubtitle = R.string.lpui_island_long_press_open,
                    longPressOtherSubtitle = R.string.lpui_island_long_press_expand,
                    onSelect = { change { copy(compactOpenAppOnTap = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandCompactWidth) {
                OverlaySlider(
                    setting = SettingSpecs.IslandCompactWidth,
                    value = island.compactWidth,
                    valueRange = 0f..screenWidth,
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(compactWidth = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandCompactHeight) {
                OverlaySlider(
                    setting = SettingSpecs.IslandCompactHeight,
                    value = island.compactHeight,
                    valueRange = 0f..(screenHeight / 4f),
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(compactHeight = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandCompactBorderRadius) {
                OverlaySlider(
                    setting = SettingSpecs.IslandCompactBorderRadius,
                    value = island.compactBorderRadius,
                    valueRange = 0f..150f,
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(compactBorderRadius = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.IslandCompactBorderWidth) {
                OverlaySlider(
                    setting = SettingSpecs.IslandCompactBorderWidth,
                    value = island.compactBorderWidth,
                    valueRange = 0f..4f,
                    round = ::roundTenths,
                    formatValue = { pxDecimalText(it) },
                    onValueChange = { change { copy(compactBorderWidth = it) } },
                    dark = dark,
                )
            }
        }

        Group {
            ActionRow(
                title = stringResource(R.string.lpui_island_reset),
                dark = dark,
                color = IosRed,
                onClick = { showResetDialog = true },
            )
        }
    }

    if (showResetDialog) {
        OverlayResetDialog(
            title = stringResource(R.string.lpui_island_reset_title),
            message = stringResource(R.string.lpui_island_reset_message),
            dark = dark,
            onDismiss = { showResetDialog = false },
            onConfirm = {
                state.app.update { it.copy(island = IslandConfig()) }
                showResetDialog = false
            },
        )
    }
}

@Composable
internal fun AppCustomizeCardSubPage(state: LibrePodsUiState, dark: Boolean) {
    val host = state.host
    val card = state.app.values.card
    val containerSize = LocalWindowInfo.current.containerSize
    val screenWidth = (if (containerSize.width > 0) containerSize.width else 1080).toFloat()
    val screenHeight = (if (containerSize.height > 0) containerSize.height else 2400).toFloat()

    var previewing by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    fun change(block: ProximityCardConfig.() -> ProximityCardConfig) =
        state.app.update { it.copy(card = it.card.block()) }

    DisposableEffect(Unit) {
        onDispose { host.hideCardPreview() }
    }

    val previewBar: (@Composable () -> Unit)? = if (host.supportsOverlayPreview) {
        {
            OverlayPreviewBar(
                displayOverAppsGranted = host.isGranted(AppPermission.DisplayOverApps),
                dark = dark,
                onRequestPermission = { host.request(AppPermission.DisplayOverApps) },
            ) {
                val view = LocalView.current
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        view.couiTick()
                        val next = !previewing
                        previewing = next
                        if (next) host.showCardPreview() else host.hideCardPreview()
                    },
                    dark = dark,
                    style = if (previewing) CouiButtonStyle.Secondary else CouiButtonStyle.Primary,
                ) {
                    CouiText(
                        text = stringResource(
                            if (previewing) R.string.lpui_overlay_hide_preview else R.string.lpui_overlay_show_preview,
                        ),
                        kind = CouiTextKind.Button,
                    )
                }
            }
        }
    } else {
        null
    }

    OverlayPageScaffold(
        page = SubRoute.AppCustomizeCard,
        dark = dark,
        onBack = { state.pop() },
        bottomBar = previewBar,
    ) {
        SettingGroup {
            row(SettingSpecs.CardOpacity) {
                OverlaySlider(
                    setting = SettingSpecs.CardOpacity,
                    value = card.backgroundAlpha,
                    valueRange = 0f..1f,
                    round = ::roundOpacity,
                    formatValue = { percentText((it * 100f).roundToInt()) },
                    onValueChange = { change { copy(backgroundAlpha = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.CardShowCloseButton) {
                SwitchRow(
                    setting = SettingSpecs.CardShowCloseButton,
                    checked = card.showCloseButton,
                    onCheckedChange = { change { copy(showCloseButton = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.CardShowConnectButton) {
                SwitchRow(
                    setting = SettingSpecs.CardShowConnectButton,
                    checked = card.showConnectButton,
                    onCheckedChange = { change { copy(showConnectButton = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.CardUseVideo) {
                SwitchRow(
                    setting = SettingSpecs.CardUseVideo,
                    checked = card.useVideo,
                    onCheckedChange = { change { copy(useVideo = it) } },
                    dark = dark,
                )
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_size_and_position)) {
            row(SettingSpecs.CardOffsetY) {
                OverlaySlider(
                    setting = SettingSpecs.CardOffsetY,
                    value = card.offsetY,
                    valueRange = 0f..(screenHeight / 4f),
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(offsetY = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.CardWidth) {
                OverlaySlider(
                    setting = SettingSpecs.CardWidth,
                    value = card.width,
                    valueRange = 0f..screenWidth,
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(width = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.CardHeight) {
                OverlaySlider(
                    setting = SettingSpecs.CardHeight,
                    value = card.height,
                    valueRange = 0f..(screenHeight / 2f),
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(height = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.CardBorderRadius) {
                OverlaySlider(
                    setting = SettingSpecs.CardBorderRadius,
                    value = card.borderRadius,
                    valueRange = 0f..150f,
                    formatValue = { pxText(it) },
                    onValueChange = { change { copy(borderRadius = it) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.CardBorderWidth) {
                OverlaySlider(
                    setting = SettingSpecs.CardBorderWidth,
                    value = card.borderWidth,
                    valueRange = 0f..4f,
                    round = ::roundTenths,
                    formatValue = { dpDecimalText(it) },
                    onValueChange = { change { copy(borderWidth = it) } },
                    dark = dark,
                )
            }
        }

        Group {
            ActionRow(
                title = stringResource(R.string.lpui_card_reset),
                dark = dark,
                color = IosRed,
                onClick = { showResetDialog = true },
            )
        }
    }

    if (showResetDialog) {
        OverlayResetDialog(
            title = stringResource(R.string.lpui_card_reset_title),
            message = stringResource(R.string.lpui_card_reset_message),
            dark = dark,
            onDismiss = { showResetDialog = false },
            onConfirm = {
                state.app.update { it.copy(card = ProximityCardConfig()) }
                showResetDialog = false
            },
        )
    }
}

@Composable
private fun OverlayPageScaffold(
    page: SubRoute,
    dark: Boolean,
    onBack: () -> Unit,
    bottomBar: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val pageColors = CouiPageDefaults.themeColors(dark)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = pageColors.background,
        topBar = {
            TopAppBar(
                title = {
                    BasicText(
                        text = stringResource(page.title),
                        style = LocalCouiTextStyle.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                dark = dark,
                colors = CouiTopAppBarDefaults.colors(
                    titleColor = pageColors.title,
                    dark = dark,
                ),
                navigationIcon = { BackButton(onBack, dark) },
            )
        },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        Column(modifier = Modifier.fillMaxSize()) {
            // Keep the scrollable area strictly above the bar so content never overlaps or bleeds behind it
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .appVerticalScroll(scrollState)
                    .padding(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        bottom = if (bottomBar == null) innerPadding.calculateBottomPadding() + 24.dp else 24.dp,
                    ),
                content = content,
            )
            bottomBar?.invoke()
        }
    }
}

@Composable
private fun OverlayPreviewBar(
    displayOverAppsGranted: Boolean,
    dark: Boolean,
    onRequestPermission: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val barColor = pageColors.card.compositeOver(pageColors.background)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(barColor)
            .navigationBarsPadding(),
    ) {
        Divider()
        if (displayOverAppsGranted) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        } else {
            NavRow(
                title = stringResource(R.string.lpui_style_island_permission),
                subtitle = stringResource(R.string.lpui_style_island_permission_note),
                isWarning = true,
                dark = dark,
                onClick = onRequestPermission,
            )
        }
    }
}

@Composable
private fun OverlayIconRow(
    setting: SettingSpec,
    monochrome: Boolean,
    onSelect: (Boolean) -> Unit,
    dark: Boolean,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    SettingSlot(setting, dark) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiText(
                text = stringResource(setting.title),
                kind = CouiTextKind.ItemTitle,
                color = pageColors.title,
            )
            SegmentedControl(
                modifier = Modifier.fillMaxWidth(),
                labels = listOf(
                    stringResource(R.string.lpui_overlay_icon_image),
                    stringResource(R.string.lpui_overlay_icon_monochrome),
                ),
                selectedIndex = if (monochrome) 1 else 0,
                onSelected = { idx ->
                    val next = idx == 1
                    if (next != monochrome) {
                        view.couiTick()
                        onSelect(next)
                    }
                },
                dark = dark,
                small = true,
            )
        }
    }
}

@Composable
private fun OverlayTapActionRow(
    setting: SettingSpec,
    openAppOnTap: Boolean,
    otherActionLabel: Int,
    longPressOpenSubtitle: Int,
    longPressOtherSubtitle: Int,
    onSelect: (Boolean) -> Unit,
    dark: Boolean,
) {
    val options = remember { listOf(true, false) }
    SettingSlot(setting, dark) {
        DropdownRow(
            title = stringResource(setting.title),
            subtitle = stringResource(if (openAppOnTap) longPressOtherSubtitle else longPressOpenSubtitle),
            selected = openAppOnTap,
            options = options,
            labelFor = {
                stringResource(if (it) R.string.lpui_open_librepods else otherActionLabel)
            },
            dark = dark,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun OverlaySlider(
    setting: SettingSpec,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    formatValue: @Composable (Float) -> String,
    dark: Boolean,
    snapPoints: List<Float> = emptyList(),
    round: (Float) -> Float = { it.roundToInt().toFloat() },
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    val snapDistance = (valueRange.endInclusive - valueRange.start) * 0.025f
    var lastValue by remember { mutableFloatStateOf(Float.NaN) }

    SettingSlot(setting, dark) {
        val usable = LocalPageEnabled.current
        val drag = rememberSliderDrag(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            usable = usable,
            rounded = { snappedOverlayValue(it, valueRange, snapPoints, snapDistance, round) },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    text = formatValue(drag.shown),
                    kind = CouiTextKind.ItemValue,
                    color = pageColors.summary,
                )
            }
            Slider(
                modifier = Modifier.fillMaxWidth(),
                value = drag.position,
                valueRange = valueRange,
                enabled = usable,
                hapticEnabled = false,
                onValueChange = { position ->
                    if (drag.moveTo(position)) onValueChange(drag.shown)
                    if (drag.shown != lastValue) {
                        lastValue = drag.shown
                        view.couiSliderTick()
                    }
                },
                onValueChangeFinished = drag::release,
                dark = dark,
            )
        }
    }
}

@Composable
private fun OverlayResetDialog(
    title: String,
    message: String,
    dark: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val view = LocalView.current
    Dialog(
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        actionRows = listOf(
            listOf(
                CouiDialogAction(
                    text = stringResource(R.string.lpui_cancel),
                    onClick = {
                        view.couiTick()
                        onDismiss()
                    },
                ),
                CouiDialogAction(
                    text = stringResource(R.string.lpui_reset),
                    style = CouiDialogActionStyle.Primary,
                    onClick = {
                        view.couiTick()
                        onConfirm()
                    },
                ),
            ),
        ),
        dark = dark,
    )
}

internal fun snappedOverlayValue(
    raw: Float,
    range: ClosedFloatingPointRange<Float>,
    snapPoints: List<Float>,
    snapDistance: Float,
    round: (Float) -> Float,
): Float {
    val clamped = raw.coerceIn(range.start, range.endInclusive)
    val snap = snapPoints.firstOrNull { abs(clamped - it) <= snapDistance }
    return (snap ?: round(clamped)).coerceIn(range.start, range.endInclusive)
}

private fun roundOpacity(value: Float): Float = (value * 100f).roundToInt() / 100f

private fun roundTenths(value: Float): Float = (value * 10f).roundToInt() / 10f

@Composable
private fun pxText(value: Float): String = stringResource(R.string.lpui_pixels, value.roundToInt())

@Composable
private fun pxDecimalText(value: Float): String =
    stringResource(R.string.lpui_pixels_decimal, String.format(Locale.US, "%.1f", value))

@Composable
private fun dpDecimalText(value: Float): String =
    stringResource(R.string.lpui_dp_decimal, String.format(Locale.US, "%.1f", value))

@Composable
private fun spText(value: Float): String = stringResource(R.string.lpui_sp, value.roundToInt())
