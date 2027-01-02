package me.kavishdevar.librepods.ui

import me.kavishdevar.librepods.ui.alerts.AlertPlatform
import me.kavishdevar.librepods.ui.alerts.AlertStyle
import me.kavishdevar.librepods.ui.alerts.CaseAlert
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.materialkolor.PaletteStyle
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun SettingsTab(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    val host = state.host
    val app = state.app.values

    // Only rows that open a page, each with a badge, like the AirPods page
    Group {
        NavRow(SettingSpecs.Appearance, dark)
        Divider()
        NavRow(
            setting = SettingSpecs.Overlays,
            value = stringResource(
                when {
                    app.overlayStyle == OverlayStyle.IslandAndCard ->
                        if (app.showsIslandOrCard && host.isGranted(AppPermission.DisplayOverApps)) {
                            R.string.lpui_style_island
                        } else {
                            R.string.lpui_off
                        }
                    (app.showsLiveAlerts(host.alertPlatform) || app.caseAlert == CaseAlert.Banner) &&
                        host.isGranted(AppPermission.LiveAlerts) -> R.string.lpui_overlays_live_alerts
                    else -> R.string.lpui_off
                },
            ),
            dark = dark,
        )
        Divider()
        NavRow(SettingSpecs.NotificationsAndQuickSettings, dark)
    }

    Group {
        NavRow(SettingSpecs.Advanced, dark)
        Divider()
        NavRow(SettingSpecs.About, dark, value = host.appVersion)
    }
}

@Composable
internal fun AppAppearanceSubPage(state: LibrePodsUiState, dark: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current

    SubPageScaffold(SubRoute.AppAppearance, dark, onBack = { state.pop() }) {
        Group(title = stringResource(R.string.lpui_theme_and_colors)) {
            SettingSlot(SettingSpecs.ThemeMode, dark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CouiText(
                        text = stringResource(SettingSpecs.ThemeMode.title),
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                    SegmentedControl(
                        modifier = Modifier.fillMaxWidth(),
                        labels = ThemeColorMode.entries.map { stringResource(it.label) },
                        selectedIndex = ThemeColorMode.entries.indexOf(state.themeColorMode),
                        onSelected = { idx ->
                            view.couiTick()
                            state.selectThemeColorMode(ThemeColorMode.entries[idx])
                        },
                        dark = dark,
                        small = true,
                    )
                }
            }
            AnimatedVisibility(
                visible = SettingSpecs.DarkStyle.isShown(state, null),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Divider()
                    SettingSlot(SettingSpecs.DarkStyle, dark) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CouiText(
                                text = stringResource(SettingSpecs.DarkStyle.title),
                                kind = CouiTextKind.ItemTitle,
                                color = pageColors.title,
                            )
                            SegmentedControl(
                                modifier = Modifier.fillMaxWidth(),
                                labels = DarkThemeStyle.entries.map { stringResource(it.label) },
                                selectedIndex = DarkThemeStyle.entries.indexOf(state.darkThemeStyle),
                                onSelected = { idx ->
                                    view.couiTick()
                                    state.selectDarkThemeStyle(DarkThemeStyle.entries[idx])
                                },
                                dark = dark,
                                small = true,
                            )
                        }
                    }
                }
            }
            Divider()
            SwitchRow(
                setting = SettingSpecs.FollowMaterialColors,
                checked = state.followMaterialColors,
                onCheckedChange = { state.updateFollowMaterialColors(it) },
                dark = dark,
            )
            AnimatedVisibility(
                visible = state.followMaterialColors,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Divider()
                    ThemeSeedColorStrip(state = state, dark = dark)
                    Divider()
                    SwitchRow(
                        setting = SettingSpecs.DynamicColor,
                        checked = state.dynamicColor,
                        onCheckedChange = { state.updateDynamicColor(it) },
                        dark = dark,
                    )
                    Divider()
                    DropdownRow(
                        setting = SettingSpecs.PaletteStyle,
                        selected = state.paletteStyle,
                        options = PaletteStyles,
                        labelFor = { stringResource(it.label) },
                        dark = dark,
                        onSelect = { state.selectPaletteStyle(it) },
                    )
                }
            }
        }

        Group(title = stringResource(R.string.lpui_badges)) {
            BadgePreviewStrip()
            Divider()
            SwitchRow(
                setting = SettingSpecs.ColorfulBadges,
                checked = state.colorfulBadges,
                onCheckedChange = { state.updateColorfulBadges(it) },
                dark = dark,
            )
            Divider()
            DropdownRow(
                setting = SettingSpecs.BadgeStyle,
                selected = state.badgeStyle,
                options = BadgeStyle.entries,
                labelFor = { stringResource(it.label) },
                dark = dark,
                onSelect = { state.selectBadgeStyle(it) },
            )
        }

        Group(title = stringResource(R.string.lpui_layout_and_icons)) {
            SettingSlot(SettingSpecs.PageScale, dark) {
                PageScaleSliderRow(
                    pageScale = state.pageScale,
                    dark = dark,
                    onCommitScale = { state.updatePageScale(it) },
                )
            }
            Divider()
            SwitchRow(
                setting = SettingSpecs.HeroCard,
                checked = state.showHeroCard,
                onCheckedChange = { state.updateShowHeroCard(it) },
                dark = dark,
            )
            Divider()
            SwitchRow(
                setting = SettingSpecs.DeviceTileCard,
                checked = state.showDeviceTileCard,
                onCheckedChange = { state.updateShowDeviceTileCard(it) },
                dark = dark,
            )
            Divider()
            SwitchRow(
                setting = SettingSpecs.PodBatteryIcons,
                checked = state.usePodBatteryIcons,
                onCheckedChange = { state.updateUsePodBatteryIcons(it) },
                dark = dark,
            )
            Divider()
            SwitchRow(
                setting = SettingSpecs.SpringOverscroll,
                checked = state.springOverscroll,
                onCheckedChange = { state.updateSpringOverscroll(it) },
                dark = dark,
            )
            Divider()
            SwitchRow(
                setting = SettingSpecs.ContourGlow,
                checked = state.contourGlow,
                onCheckedChange = { state.updateContourGlow(it) },
                dark = dark,
            )
            Divider()
            val ctx = LocalContext.current
            SwitchRow(
                setting = SettingSpecs.PredictiveBack,
                checked = state.predictiveBack,
                onCheckedChange = { state.updatePredictiveBack(it, ctx) },
                dark = dark,
            )
            Divider()
            DropdownRow(
                setting = SettingSpecs.PageTransition,
                selected = state.pageTransitionStyle,
                options = PageTransitionStyle.entries,
                labelFor = { stringResource(it.label) },
                dark = dark,
                onSelect = { state.selectPageTransitionStyle(it) },
            )
            if (isAvailable(SettingSpecs.ShowVolumeSlider)) {
                Divider()
                SwitchRow(
                    setting = SettingSpecs.ShowVolumeSlider,
                    checked = state.showVolumeSlider,
                    onCheckedChange = { state.updateShowVolumeSlider(it) },
                    dark = dark,
                )
            }
            Divider()
            DropdownRow(
                setting = SettingSpecs.SearchButton,
                selected = state.searchPlacement,
                options = SearchPlacement.entries,
                labelFor = { stringResource(it.label) },
                dark = dark,
                onSelect = { state.selectSearchPlacement(it) },
            )
            Divider()
            SwitchRow(
                setting = SettingSpecs.HideNavbarTitles,
                checked = state.hideNavBarTitles,
                onCheckedChange = { state.toggleHideNavBarTitles(it) },
                dark = dark,
            )
            Divider()
            SwitchRow(
                setting = SettingSpecs.CustomAirPodsIcon,
                checked = state.alwaysCustomAirPodsTabIcon,
                onCheckedChange = { state.toggleAlwaysCustomAirPodsTabIcon(it) },
                dark = dark,
            )
            Divider()
            SwitchRow(
                setting = SettingSpecs.CustomDevicesIcon,
                checked = state.alwaysCustomDevicesTabIcon,
                onCheckedChange = { state.toggleAlwaysCustomDevicesTabIcon(it) },
                dark = dark,
            )
            Divider()
            SettingSlot(SettingSpecs.IconPack, dark) {
                IconPackDropdownRow(
                    selected = state.iconPack,
                    dark = dark,
                    onSelect = { state.selectIconPack(it) },
                )
            }
        }

        IconPackStyleGroup(state = state, dark = dark)
    }
}

@Composable
private fun IconPackStyleGroup(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    val view = LocalView.current
    Group(title = stringResource(R.string.lpui_icon_pack_style, stringResource(state.iconPack.label))) {
        BadgePreviewStrip()
        Divider()
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            SegmentedControl(
                modifier = Modifier.fillMaxWidth(),
                labels = listOf(stringResource(R.string.lpui_icon_pack_filled), stringResource(R.string.lpui_icon_pack_outline)),
                selectedIndex = if (state.iconPackFilled) 0 else 1,
                onSelected = { idx ->
                    val next = idx == 0
                    if (next != state.iconPackFilled) {
                        view.couiTick()
                        state.toggleIconPackFilled(next)
                    }
                },
                dark = dark,
                small = true,
            )
        }
    }
}

@Composable
private fun BadgePreviewStrip() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SquircleIconBadge(AppIcons.volume(badge = true), IosRed)
        SquircleIconBadge(AppIcons.hearingHealth(badge = true), IosBlue)
        SquircleIconBadge(AppIcons.battery(), IosGreen)
        SquircleIconBadge(AppIcons.appearance(), IosPurple)
        SquircleIconBadge(AppIcons.overlays(), IosTeal)
        SquircleIconBadge(AppIcons.bluetoothSearch(), IosOrange)
    }
}

@Composable
private fun ThemeSeedColorStrip(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    val view = LocalView.current
    val isAmoled = dark && state.darkThemeStyle == DarkThemeStyle.Amoled

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item(key = "wallpaper_dynamic") {
                SeedColorSwatchButton(
                    seedColor = Color.Unspecified,
                    selected = state.dynamicColor,
                    dark = dark,
                    amoled = isAmoled,
                    paletteStyle = state.paletteStyle,
                    onClick = {
                        view.couiTick()
                        state.updateDynamicColor(true)
                    },
                )
            }
        }
        items(ThemeSeedColorOptions, key = { it }) { argb ->
            SeedColorSwatchButton(
                seedColor = Color(argb),
                selected = !state.dynamicColor && state.seedColorArgb == argb,
                dark = dark,
                amoled = isAmoled,
                paletteStyle = state.paletteStyle,
                onClick = {
                    view.couiTick()
                    state.selectSeedColor(argb)
                },
            )
        }
    }
}

@Composable
private fun SeedColorSwatchButton(
    seedColor: Color,
    selected: Boolean,
    dark: Boolean,
    amoled: Boolean,
    paletteStyle: PaletteStyle,
    onClick: () -> Unit,
) {
    val swatchScheme = rememberGeneratedMaterialScheme(
        seedColor = seedColor,
        isDark = dark,
        isAmoled = amoled,
        style = paletteStyle,
    )
    val tileBg = if (amoled) Color.White.copy(alpha = 0.08f) else swatchScheme.surfaceContainerHighest
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1.0f,
        label = "swatchScale",
    )

    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(tileBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(40.dp)) {
            drawArc(
                color = swatchScheme.primaryContainer,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
            )
            drawArc(
                color = swatchScheme.tertiaryContainer,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = true,
            )
        }
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .border(2.dp, swatchScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(swatchScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AppIcons.check(),
                            contentDescription = stringResource(R.string.lpui_selected_color),
                            tint = swatchScheme.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = !selected,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(swatchScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun PageScaleSliderRow(
    pageScale: Float,
    dark: Boolean,
    onCommitScale: (Float) -> Unit,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var draftScale by remember { mutableFloatStateOf(pageScale) }
    var lastPercent by remember { mutableIntStateOf((pageScale * 100f).roundToInt()) }

    LaunchedEffect(pageScale) {
        draftScale = pageScale
        lastPercent = (pageScale * 100f).roundToInt()
    }

    val draftPercent = (draftScale * 100f).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                CouiText(
                    text = stringResource(SettingSpecs.PageScale.title),
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title,
                )
                CouiText(
                    text = stringResource(R.string.lpui_page_scale_description),
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (draftPercent != 100) {
                    CouiText(
                        text = stringResource(R.string.lpui_reset),
                        kind = CouiTextKind.ItemValue,
                        color = pageColors.summary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                view.couiTick()
                                draftScale = 1.0f
                                lastPercent = 100
                                onCommitScale(1.0f)
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                CouiText(
                    text = percentText(draftPercent),
                    kind = CouiTextKind.ItemValue,
                    color = pageColors.accent,
                )
            }
        }
        Slider(
            modifier = Modifier.fillMaxWidth(),
            value = draftScale,
            valueRange = PageScaleMin..PageScaleMax,
            hapticEnabled = false,
            onValueChange = { next ->
                val pct = (next * 100f).roundToInt()
                if (pct != lastPercent) {
                    lastPercent = pct
                    view.couiSliderTick()
                }
                draftScale = next
            },
            onValueChangeFinished = {
                val snapped = ((draftScale * 100f).roundToInt() / 100f).coerceIn(PageScaleMin, PageScaleMax)
                draftScale = snapped
                onCommitScale(snapped)
            },
            dark = dark,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CouiText(text = percentText(80), kind = CouiTextKind.ItemSummary, color = pageColors.summary)
            CouiText(text = percentText(110), kind = CouiTextKind.ItemSummary, color = pageColors.summary)
        }
    }
}

@Composable
private fun DiscreteAxisSliderRow(
    title: String,
    valueLabel: String,
    minLabel: String,
    maxLabel: String,
    index: Int,
    stopCount: Int,
    dark: Boolean,
    onIndexChange: (Int) -> Unit,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    val maxIdx = (stopCount - 1).coerceAtLeast(1)
    val fraction = index.toFloat() / maxIdx.toFloat()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(text = title, kind = CouiTextKind.ItemTitle, color = pageColors.title)
            CouiText(text = valueLabel, kind = CouiTextKind.ItemValue, color = pageColors.accent)
        }
        Slider(
            modifier = Modifier.fillMaxWidth(),
            value = fraction,
            steps = (stopCount - 2).coerceAtLeast(0),
            showTickMarks = true,
            hapticEnabled = false,
            onValueChange = { next ->
                val nextIdx = (next * maxIdx).roundToInt().coerceIn(0, maxIdx)
                if (nextIdx != index) {
                    view.couiSliderTick()
                    onIndexChange(nextIdx)
                }
            },
            dark = dark,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CouiText(text = minLabel, kind = CouiTextKind.ItemSummary, color = pageColors.summary)
            CouiText(text = maxLabel, kind = CouiTextKind.ItemSummary, color = pageColors.summary)
        }
    }
}

@Composable
private fun IconPackDropdownRow(
    selected: IconPack,
    dark: Boolean,
    onSelect: (IconPack) -> Unit,
) {
    DropdownRow(
        title = stringResource(SettingSpecs.IconPack.title),
        selected = selected,
        options = IconPack.entries,
        labelFor = { stringResource(it.label) },
        dark = dark,
        onSelect = onSelect,
    )
}

@Composable
internal fun AppOverlaysSubPage(state: LibrePodsUiState, dark: Boolean) {
    val app = state.app.values
    val platform = state.host.alertPlatform
    fun change(change: AppSettings.() -> AppSettings) = state.app.update { it.change() }
    val island = app.overlayStyle == OverlayStyle.IslandAndCard
    SubPageScaffold(SubRoute.AppOverlays, dark, onBack = { state.pop() }) {
        OverlayStyleGroup(
            selected = app.overlayStyle,
            // Asked for once, under the choice, and only while something would be shown
            askToDisplayOverApps = app.showsIslandOrCard && !state.host.isGranted(AppPermission.DisplayOverApps),
            dark = dark,
            ask = { state.host.request(AppPermission.DisplayOverApps) },
        ) { change { copy(overlayStyle = it) } }

        // Under the choice, "Live Alerts" or "Island" here would only repeat it
        SettingGroup(title = stringResource(R.string.lpui_airpods)) {
            row(SettingSpecs.ConnectedAlert) {
                if (island) {
                    IslandRow(SettingSpecs.ConnectedAlert, app.connectedAlert, dark) { change { copy(connectedAlert = it) } }
                } else {
                    AlertStyleRow(SettingSpecs.ConnectedAlert, app.connectedAlert, platform, dark) {
                        change { copy(connectedAlert = it) }
                    }
                }
            }
            if (!island) {
                row(SettingSpecs.AlertModeButtons) {
                    SwitchRow(
                        setting = SettingSpecs.AlertModeButtons,
                        checked = app.listeningModeButtons,
                        onCheckedChange = { on -> change { copy(listeningModeButtons = on) } },
                        dark = dark,
                    )
                }
            }
            row(SettingSpecs.MovedAlert) {
                if (island) {
                    IslandRow(SettingSpecs.MovedAlert, app.movedAlert, dark) { change { copy(movedAlert = it) } }
                } else {
                    AlertStyleRow(SettingSpecs.MovedAlert, app.movedAlert, platform, dark) { change { copy(movedAlert = it) } }
                }
            }
            if (island) {
                row(SettingSpecs.CustomizeIsland) {
                    NavRow(setting = SettingSpecs.CustomizeIsland, dark = dark)
                }
            } else {
                row(SettingSpecs.ModeChangeAlerts) {
                    SwitchRow(
                        setting = SettingSpecs.ModeChangeAlerts,
                        checked = app.modeChangeAlerts,
                        onCheckedChange = { on -> change { copy(modeChangeAlerts = on) } },
                        dark = dark,
                    )
                }
                row(SettingSpecs.PillSymbols) {
                    SwitchRow(
                        setting = SettingSpecs.PillSymbols,
                        checked = app.pillSymbols,
                        onCheckedChange = { on -> change { copy(pillSymbols = on) } },
                        dark = dark,
                    )
                }
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_pop_up_card)) {
            row(SettingSpecs.CaseAlert) {
                DropdownRow(
                    setting = SettingSpecs.CaseAlert,
                    selected = app.caseAlert,
                    options = CaseAlert.entries,
                    labelFor = { stringResource(if (island && it == CaseAlert.Banner) R.string.lpui_case_card_option else it.label) },
                    dark = dark,
                    isOn = app.caseAlert != CaseAlert.Off,
                    permission = AppPermission.LiveAlerts.takeUnless { island },
                    onSelect = { alert -> change { copy(caseAlert = alert) } },
                )
            }
            if (island) {
                row(SettingSpecs.CustomizeCard) {
                    NavRow(setting = SettingSpecs.CustomizeCard, dark = dark)
                }
            }
        }

        state.host.demoTools?.overlays?.invoke(state, dark)
    }
}

@Composable
private fun OverlayStyleGroup(
    selected: OverlayStyle,
    askToDisplayOverApps: Boolean,
    dark: Boolean,
    ask: () -> Unit,
    onSelect: (OverlayStyle) -> Unit,
) {
    SettingSlot(SettingSpecs.Style, dark) {
        Group(
            title = stringResource(SettingSpecs.Style.title),
            // Low battery has no window of its own
            footer = stringResource(R.string.lpui_style_island_footer).takeIf { selected == OverlayStyle.IslandAndCard },
        ) {
            OverlayStyle.entries.forEachIndexed { index, style ->
                if (index > 0) Divider()
                CheckRow(
                    title = stringResource(style.label),
                    subtitle = stringResource(style.description),
                    selected = selected == style,
                    dark = dark,
                    onClick = { onSelect(style) },
                )
                if (style == OverlayStyle.IslandAndCard) {
                    val warningColor = if (dark) Color(0xFFFFD60A) else Color(0xFFB26A00)
                    AnimatedVisibility(
                        visible = selected == OverlayStyle.IslandAndCard,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(warningColor.copy(alpha = if (dark) 0.14f else 0.10f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = warningColor,
                                modifier = Modifier.size(16.dp),
                            )
                            CouiText(
                                text = stringResource(R.string.lpui_style_island_warning),
                                kind = CouiTextKind.ItemSummary,
                                color = warningColor,
                            )
                        }
                    }
                }
            }
            if (askToDisplayOverApps && selected == OverlayStyle.IslandAndCard) {
                Divider()
                NavRow(
                    title = stringResource(R.string.lpui_style_island_permission),
                    subtitle = stringResource(R.string.lpui_style_island_permission_note),
                    isWarning = true,
                    dark = dark,
                    onClick = ask,
                )
            }
        }
    }
}

/** The choices of [AlertStyleRow] by the Island's names: its expanded and its compact form. */
@Composable
private fun IslandRow(setting: SettingSpec, selected: AlertStyle, dark: Boolean, onSelect: (AlertStyle) -> Unit) {
    DropdownRow(
        setting = setting,
        selected = selected,
        options = AlertStyle.entries,
        labelFor = {
            stringResource(
                when (it) {
                    AlertStyle.Banner -> R.string.lpui_island_expanded
                    AlertStyle.Pill -> R.string.lpui_island_compact
                    AlertStyle.Off -> it.label
                },
            )
        },
        dark = dark,
        isOn = selected != AlertStyle.Off,
        permission = null,
        onSelect = onSelect,
    )
}

private val AppSettings.showsIslandOrCard: Boolean
    get() = connectedAlert != AlertStyle.Off || movedAlert != AlertStyle.Off || caseAlert != CaseAlert.Off

private fun AppSettings.showsLiveAlerts(platform: AlertPlatform): Boolean =
    connectedAlert != AlertStyle.Off || movedAlert != AlertStyle.Off || (modeChangeAlerts && platform.hasPills)

@Composable
private fun AlertStyleRow(
    setting: SettingSpec,
    selected: AlertStyle,
    platform: AlertPlatform,
    dark: Boolean,
    onSelect: (AlertStyle) -> Unit,
) {
    // Without pills a saved one acts as a banner, which is what shows
    val shown = if (!platform.hasPills && selected == AlertStyle.Pill) AlertStyle.Banner else selected
    DropdownRow(
        setting = setting,
        selected = shown,
        options = if (platform.hasPills) AlertStyle.entries else AlertStyle.entries - AlertStyle.Pill,
        labelFor = { stringResource(it.label) },
        dark = dark,
        isOn = selected != AlertStyle.Off,
        onSelect = onSelect,
    )
}

@Composable
internal fun AppNotificationsSubPage(state: LibrePodsUiState, dark: Boolean) {
    val app = state.app.values
    val disconnectedActionEnabled =
        app.tileTapAction == QsTileTapAction.OpenSheet || app.tileTapAction == QsTileTapAction.OpenApp
    SubPageScaffold(SubRoute.AppNotifications, dark, onBack = { state.pop() }) {
        Group(title = stringResource(R.string.lpui_notification)) {
            SwitchRow(
                setting = SettingSpecs.BatteryNotification,
                checked = app.batteryNotification,
                onCheckedChange = { on -> state.app.update { it.copy(batteryNotification = on) } },
                dark = dark,
            )
            Divider()
            SwitchRow(
                setting = SettingSpecs.NotificationModeButtons,
                checked = app.notificationModeButtons,
                onCheckedChange = { on -> state.app.update { it.copy(notificationModeButtons = on) } },
                dark = dark,
                enabled = app.batteryNotification,
            )
        }

        BatteryTileGroup(app.batteryTile, dark) { look -> state.app.update { it.copy(batteryTile = look) } }

        Group(title = stringResource(R.string.lpui_quick_settings_tile)) {
            DropdownRow(
                setting = SettingSpecs.TapAction,
                selected = app.tileTapAction,
                options = QsTileTapAction.entries,
                labelFor = { stringResource(it.label) },
                dark = dark,
                onSelect = { action -> state.app.update { it.copy(tileTapAction = action) } },
            )
            Divider()
            DropdownRow(
                setting = SettingSpecs.DisconnectedAction,
                selected = app.tileDisconnectedAction,
                options = QsTileDisconnectedAction.entries,
                labelFor = { stringResource(it.label) },
                dark = dark,
                enabled = disconnectedActionEnabled,
                onSelect = { action -> state.app.update { it.copy(tileDisconnectedAction = action) } },
            )
            Divider()
            DropdownRow(
                setting = SettingSpecs.HoldAction,
                selected = app.tileHoldAction,
                options = QsTileHoldAction.entries,
                labelFor = { stringResource(it.label) },
                dark = dark,
                onSelect = { action -> state.app.update { it.copy(tileHoldAction = action) } },
            )
        }

        AnimatedVisibility(
            visible = SettingSpecs.ModesToCycle.isShown(state, null),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            SettingSlot(SettingSpecs.ModesToCycle, dark) {
                Group(
                    title = stringResource(SettingSpecs.ModesToCycle.title),
                    footer = stringResource(R.string.lpui_modes_to_cycle_footer),
                ) {
                    ListeningMode.entries.forEachIndexed { idx, mode ->
                        if (idx > 0) Divider()
                        CheckRow(
                            title = stringResource(mode.label),
                            subtitle = stringResource(mode.description),
                            selected = mode in app.tileModes,
                            dark = dark,
                            leadingIcon = { ListeningModeIcon(mode, dark) },
                            onClick = {
                                app.tileModes.toggled(mode)?.let { modes -> state.app.update { it.copy(tileModes = modes) } }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppAdvancedSubPage(state: LibrePodsUiState, dark: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current
    val app = state.app.values
    fun change(change: AppSettings.() -> AppSettings) = state.app.update { it.change() }
    var showResetDialog by remember { mutableStateOf(false) }

    SubPageScaffold(SubRoute.AppAdvanced, dark, onBack = { state.pop() }) {
        Group {
            SwitchRow(
                setting = SettingSpecs.ActAsAppleDevice,
                checked = app.actAsAppleDevice && app.canActAsAppleDevice,
                onCheckedChange = { on -> change { copy(actAsAppleDevice = on) } },
                dark = dark,
                subtitle = if (app.canActAsAppleDevice) SettingSpecs.ActAsAppleDevice.subtitle() else stringResource(R.string.lpui_needs_bluetooth_hook),
                enabled = app.canActAsAppleDevice,
            )
            Divider()
            NavRow(SettingSpecs.BleScanning, dark)
            if (isAvailable(SettingSpecs.UiExperiments)) {
                Divider()
                NavRow(SettingSpecs.UiExperiments, dark)
            }
            if (isAvailable(SettingSpecs.NewDesign)) {
                Divider()
                SwitchRow(
                    setting = SettingSpecs.NewDesign,
                    checked = app.newDesign,
                    onCheckedChange = { on -> change { copy(newDesign = on) } },
                    dark = dark,
                )
            }
        }

        Group {
            ActionRow(
                title = stringResource(R.string.lpui_reset_app_settings),
                dark = dark,
                color = IosRed,
                onClick = { showResetDialog = true },
            )
        }
    }

    if (showResetDialog) {
        Dialog(
            onDismissRequest = { showResetDialog = false },
            title = stringResource(R.string.lpui_reset_app_settings_title),
            message = stringResource(R.string.lpui_reset_app_settings_message),
            actionRows = listOf(
                listOf(
                    CouiDialogAction(
                        text = stringResource(R.string.lpui_cancel),
                        onClick = {
                            view.couiTick()
                            showResetDialog = false
                        },
                    ),
                    CouiDialogAction(
                        text = stringResource(R.string.lpui_reset),
                        style = CouiDialogActionStyle.Primary,
                        onClick = {
                            view.couiTick()
                            state.reset(context)
                            showResetDialog = false
                        },
                    ),
                ),
            ),
            dark = dark,
        )
    }
}

@Composable
internal fun AppBleSettingsSubPage(state: LibrePodsUiState, dark: Boolean) {
    val app = state.app.values
    val delayStops = listOf(0, 500, 750, 1000, 1500, 2000, 2500)
    // The host can have another value saved. It stays until the slider is moved.
    val delayIdx = delayStops.indices.minBy { abs(delayStops[it] - app.bleReportDelayMs) }

    SubPageScaffold(SubRoute.AppBleSettings, dark, onBack = { state.pop() }) {
        SettingSlot(SettingSpecs.ScanMode, dark) {
            Group(
                title = stringResource(SettingSpecs.ScanMode.title),
                footer = stringResource(R.string.lpui_scan_mode_footer),
            ) {
                BleScanMode.entries.forEachIndexed { idx, mode ->
                    if (idx > 0) Divider()
                    CheckRow(
                        title = stringResource(mode.label),
                        subtitle = stringResource(mode.description),
                        selected = app.bleScanMode == mode,
                        dark = dark,
                        onClick = { state.app.update { it.copy(bleScanMode = mode) } },
                    )
                }
            }
        }

        Group(title = stringResource(R.string.lpui_report_delay_group)) {
            SettingSlot(SettingSpecs.ReportDelay, dark) {
                DiscreteAxisSliderRow(
                    title = stringResource(SettingSpecs.ReportDelay.title),
                    valueLabel = stringResource(R.string.lpui_milliseconds, app.bleReportDelayMs),
                    minLabel = stringResource(R.string.lpui_milliseconds, delayStops.first()),
                    maxLabel = stringResource(R.string.lpui_milliseconds, delayStops.last()),
                    index = delayIdx,
                    stopCount = delayStops.size,
                    dark = dark,
                    onIndexChange = { idx -> state.app.update { it.copy(bleReportDelayMs = delayStops[idx]) } },
                )
            }
        }
    }
}

@Composable
internal fun AppAboutSubPage(state: LibrePodsUiState, dark: Boolean) {
    // After the host's rows, which are links
    val licenses: @Composable () -> Unit = { Group { NavRow(SettingSpecs.Licenses, dark) } }
    SubPageScaffold(SubRoute.AppAbout, dark, onBack = { state.pop() }, footer = licenses) {
        Group(title = stringResource(R.string.lpui_app)) {
            val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}"
            val androidLabel =
                stringResource(R.string.lpui_android_version, Build.VERSION.RELEASE, Build.VERSION.SDK_INT)
            val versionLabel = state.host.appVersion
            NavRow(stringResource(R.string.lpui_version), value = versionLabel, dark = dark, showChevron = false, copyValue = versionLabel)
            Divider()
            NavRow(stringResource(R.string.lpui_device), value = deviceLabel, dark = dark, showChevron = false, copyValue = deviceLabel)
            Divider()
            NavRow(stringResource(R.string.lpui_android), value = androidLabel, dark = dark, showChevron = false, copyValue = androidLabel)
        }
    }
}

@Composable
internal fun AppLicensesSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(SubRoute.AppLicenses, dark, onBack = { state.pop() }) {
        Group {
            NavRow(stringResource(R.string.lpui_librepods), subtitle = stringResource(R.string.lpui_license_librepods), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_coui_kit), subtitle = stringResource(R.string.lpui_license_coui_kit), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_jetpack_compose), subtitle = stringResource(R.string.lpui_license_compose), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_materialkolor), subtitle = stringResource(R.string.lpui_license_materialkolor), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_icon_pack_material_symbols), subtitle = stringResource(R.string.lpui_license_material_symbols), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_icon_pack_keyline), subtitle = stringResource(R.string.lpui_license_keyline), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_icon_pack_phosphor), subtitle = stringResource(R.string.lpui_license_phosphor), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_icon_pack_remix), subtitle = stringResource(R.string.lpui_license_remix), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_icon_pack_mingcute), subtitle = stringResource(R.string.lpui_license_mingcute), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_icon_pack_ionicons), subtitle = stringResource(R.string.lpui_license_ionicons), dark = dark, showChevron = false)
            Divider()
            NavRow(stringResource(R.string.lpui_icon_pack_tabler), subtitle = stringResource(R.string.lpui_license_tabler), dark = dark, showChevron = false)
        }
    }
}
