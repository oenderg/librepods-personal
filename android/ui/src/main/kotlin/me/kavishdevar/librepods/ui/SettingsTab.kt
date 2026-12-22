package me.kavishdevar.librepods.ui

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
import kotlin.math.roundToInt

@Composable
internal fun SettingsTab(
    state: LibrePodsUiState,
    dark: Boolean,
    windowBackdrop: CouiBackdrop?,
) {
    val view = LocalView.current
    var showResetDialog by remember { mutableStateOf(false) }

    // Core App Preferences
    Group {
        NavRow(
            title = "Appearance",
            dark = dark,
            leadingBadge = { SquircleIconBadge(AppIcons.appearance(), IosPurple) },
            onClick = { state.push(SubRoute.AppAppearance) },
        )
        Divider()
        HighlightSlot("icon_pack", state, dark) {
            IconPackDropdownRow(
                selected = state.iconPack,
                dark = dark,
                onSelect = { state.selectIconPack(it) },
            )
        }
        Divider()
        NavRow(
            title = "Overlays & Live Alerts",
            value = if (state.liveUpdateChipEnabled) "Live Chip" else if (state.dynamicIslandEnabled) "Island" else "Off",
            dark = dark,
            leadingBadge = { SquircleIconBadge(AppIcons.overlays(), IosTeal) },
            onClick = { state.push(SubRoute.AppOverlays) },
        )
    }

    // Live Outline / Fill toggle for the extra icon packs
    AnimatedVisibility(
        visible = state.iconPack.supportsOutlineFill,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        IconPackStyleGroup(state = state, dark = dark)
    }

    // Interaction
    Group(title = "Interaction") {
        HighlightSlot("notification_mode_buttons", state, dark) {
            SwitchRow(
                title = "Notification Mode Buttons",
                subtitle = "Show listening mode toggles in the persistent notification",
                checked = state.notificationModeButtons,
                onCheckedChange = { state.notificationModeButtons = it },
                dark = dark,
            )
        }
        Divider()
        HighlightSlot("takeover_non_mediasession", state, dark) {
            SwitchRow(
                title = "Takeover Non-MediaSession Audio",
                subtitle = "Claim audio for games and apps without a MediaSession",
                checked = state.takeoverNonMediaSession,
                onCheckedChange = { state.takeoverNonMediaSession = it },
                dark = dark,
            )
        }
        Divider()
        NavRow(
            title = "Quick Settings Tile",
            value = state.qsTileBehavior.shortLabel,
            dark = dark,
            onClick = { state.push(SubRoute.AppQuickSettingsTile) },
        )
    }

    // Advanced
    Group(title = "Advanced") {
        HighlightSlot("act_as_apple_device", state, dark) {
            SwitchRow(
                title = "Act as an Apple Device",
                subtitle = "Requires LSPosed Bluetooth scope",
                checked = state.actAsAppleDevice,
                onCheckedChange = { state.actAsAppleDevice = it },
                dark = dark,
            )
        }
        Divider()
        HighlightSlot("debug_mode", state, dark) {
            SwitchRow(
                title = "Debug Mode",
                subtitle = "Expose protocol diagnostics and experimental controls",
                checked = state.debugMode,
                onCheckedChange = { state.debugMode = it },
                dark = dark,
            )
        }
        Divider()
        NavRow(
            title = "BLE Scanning Settings",
            dark = dark,
            leadingBadge = { SquircleIconBadge(AppIcons.bluetoothSearch(), IosOrange) },
            onClick = { state.push(SubRoute.AppBleSettings) },
        )
        Divider()
        NavRow(
            title = "UI Experiments",
            dark = dark,
            onClick = { state.push(SubRoute.AppUiExperiments) },
        )
    }

    // About section at the bottom of Settings
    Group(title = "About") {
        NavRow(
            title = "About LibrePods",
            value = "v1.0-ui",
            dark = dark,
            leadingBadge = { SquircleIconBadge(AppIcons.info(), IosGrayBadge) },
            onClick = { state.push(SubRoute.AppAbout) },
        )
        Divider()
        NavRow(
            title = "Open Source Licenses",
            dark = dark,
            onClick = { state.push(SubRoute.AppLicenses) },
        )
        Divider()
        ActionRow(
            title = "Reset App Settings",
            dark = dark,
            color = IosRed,
            onClick = { showResetDialog = true },
        )
    }

    if (showResetDialog) {
        Dialog(
            onDismissRequest = { showResetDialog = false },
            title = "Reset App Settings?",
            message = "This will restore default appearance, overlay, and interaction preferences.",
            actionRows = listOf(
                listOf(
                    CouiDialogAction(
                        text = "Cancel",
                        onClick = {
                            view.couiTick()
                            showResetDialog = false
                        },
                    ),
                    CouiDialogAction(
                        text = "Reset",
                        style = CouiDialogActionStyle.Primary,
                        onClick = {
                            view.couiTick()
                            state.selectHeroConcept(0)
                            state.updateShowHeroSwitcher(false)
                            state.updateShowHeroCard(false)
                            state.updateSpringOverscroll(false)
                            state.updateShowVolumeSlider(true)
                            state.resetThemeSettings()
                            state.qsTileBehavior = QsTileBehavior.Dialog
                            showResetDialog = false
                        },
                    ),
                ),
            ),
            dark = dark,
            backdrop = windowBackdrop,
        )
    }
}

@Composable
internal fun AppAppearanceSubPage(state: LibrePodsUiState, dark: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current

    SubPageScaffold(title = "Appearance", dark = dark, onBack = { state.pop() }) {
        Group(title = "Theme & Colors") {
            HighlightSlot("theme_color_mode", state, dark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CouiText(
                        text = "Theme Mode",
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                    SegmentedControl(
                        modifier = Modifier.fillMaxWidth(),
                        labels = ThemeColorMode.entries.map { it.label },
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
                visible = state.themeColorMode != ThemeColorMode.Light,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Divider()
                    HighlightSlot("dark_theme_style", state, dark) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CouiText(
                                text = "Dark Style",
                                kind = CouiTextKind.ItemTitle,
                                color = pageColors.title,
                            )
                            SegmentedControl(
                                modifier = Modifier.fillMaxWidth(),
                                labels = DarkThemeStyle.entries.map { it.label },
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
            HighlightSlot("follow_material_colors", state, dark) {
                SwitchRow(
                    title = "Follow Material Colors",
                    subtitle = "Apply Material You and custom palette colors to COUI surfaces",
                    checked = state.followMaterialColors,
                    onCheckedChange = { state.updateFollowMaterialColors(it) },
                    dark = dark,
                )
            }
            AnimatedVisibility(
                visible = state.followMaterialColors,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Divider()
                    ThemeSeedColorStrip(state = state, dark = dark)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Divider()
                        HighlightSlot("dynamic_color", state, dark) {
                            SwitchRow(
                                title = "Dynamic Color",
                                subtitle = "Generate palette from your system wallpaper",
                                checked = state.dynamicColor,
                                onCheckedChange = { state.updateDynamicColor(it) },
                                dark = dark,
                            )
                        }
                    }
                    Divider()
                    HighlightSlot("palette_style", state, dark) {
                        DropdownRow(
                            title = "Palette Style",
                            selected = state.paletteStyle,
                            options = PaletteStyles,
                            labelFor = { it.label },
                            dark = dark,
                            onSelect = { state.selectPaletteStyle(it) },
                        )
                    }
                }
            }
        }

        Group(title = "Badges") {
            BadgePreviewStrip()
            Divider()
            HighlightSlot("colorful_badges", state, dark) {
                SwitchRow(
                    title = "Colorful Badges",
                    checked = state.colorfulBadges,
                    onCheckedChange = { state.updateColorfulBadges(it) },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("badge_style", state, dark) {
                DropdownRow(
                    title = "Badge Style",
                    selected = state.badgeStyle,
                    options = BadgeStyle.entries,
                    labelFor = { it.label },
                    dark = dark,
                    onSelect = { state.selectBadgeStyle(it) },
                )
            }
        }

        Group(title = "Layout & Icons") {
            HighlightSlot("page_scale", state, dark) {
                PageScaleSliderRow(
                    pageScale = state.pageScale,
                    dark = dark,
                    onCommitScale = { state.updatePageScale(it) },
                )
            }
            Divider()
            HighlightSlot("show_hero_card", state, dark) {
                SwitchRow(
                    title = "Hero Card",
                    checked = state.showHeroCard,
                    onCheckedChange = { state.updateShowHeroCard(it) },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("show_device_tile_card", state, dark) {
                SwitchRow(
                    title = "Device Tile Card",
                    checked = state.showDeviceTileCard,
                    onCheckedChange = { state.updateShowDeviceTileCard(it) },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("use_pod_battery_icons", state, dark) {
                SwitchRow(
                    title = "Pod Battery Icons",
                    subtitle = "Show AirPod silhouettes instead of L/R circles on Devices",
                    checked = state.usePodBatteryIcons,
                    onCheckedChange = { state.updateUsePodBatteryIcons(it) },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("spring_overscroll", state, dark) {
                SwitchRow(
                    title = "Spring Overscroll",
                    checked = state.springOverscroll,
                    onCheckedChange = { state.updateSpringOverscroll(it) },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("contour_glow", state, dark) {
                SwitchRow(
                    title = "Contour Glow",
                    checked = state.contourGlow,
                    onCheckedChange = { state.updateContourGlow(it) },
                    dark = dark,
                )
            }
            Divider()
            val ctx = LocalContext.current
            HighlightSlot("predictive_back", state, dark) {
                SwitchRow(
                    title = "Predictive Back Gesture",
                    checked = state.predictiveBack,
                    onCheckedChange = { state.updatePredictiveBack(it, ctx) },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("page_transition", state, dark) {
                DropdownRow(
                    title = "Page Transition",
                    selected = state.pageTransitionStyle,
                    options = PageTransitionStyle.entries,
                    labelFor = { it.label },
                    dark = dark,
                    onSelect = { state.selectPageTransitionStyle(it) },
                )
            }
            Divider()
            HighlightSlot("show_volume_slider", state, dark) {
                SwitchRow(
                    title = "Show Volume Slider",
                    subtitle = "Display media volume slider below the AirPods hero",
                    checked = state.showVolumeSlider,
                    onCheckedChange = { state.updateShowVolumeSlider(it) },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("search_placement", state, dark) {
                DropdownRow(
                    title = "Search Button",
                    selected = state.searchPlacement,
                    options = SearchPlacement.entries,
                    labelFor = { it.label },
                    dark = dark,
                    onSelect = { state.selectSearchPlacement(it) },
                )
            }
            Divider()
            HighlightSlot("hide_nav_bar_titles", state, dark) {
                SwitchRow(
                    title = "Hide Navbar Titles",
                    subtitle = "Show centered icons only in the bottom navigation bar",
                    checked = state.hideNavBarTitles,
                    onCheckedChange = { state.toggleHideNavBarTitles(it) },
                    dark = dark,
                )
            }
            Divider()
            IconPackDropdownRow(
                selected = state.iconPack,
                dark = dark,
                onSelect = { state.selectIconPack(it) },
            )
        }

        AnimatedVisibility(
            visible = state.iconPack.supportsOutlineFill,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            IconPackStyleGroup(state = state, dark = dark)
        }
    }
}

@Composable
private fun IconPackStyleGroup(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    val view = LocalView.current
    Group(title = "${state.iconPack.label} Style") {
        BadgePreviewStrip()
        Divider()
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            SegmentedControl(
                modifier = Modifier.fillMaxWidth(),
                labels = listOf("Filled", "Outline"),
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
                            contentDescription = "Selected color",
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
                    text = "Page Scale",
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title,
                )
                CouiText(
                    text = "Adjust overall interface density",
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
                        text = "Reset",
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
                    text = "$draftPercent%",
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
            CouiText(text = "80%", kind = CouiTextKind.ItemSummary, color = pageColors.summary)
            CouiText(text = "110%", kind = CouiTextKind.ItemSummary, color = pageColors.summary)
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
        title = "Icon Pack",
        selected = selected,
        options = IconPack.entries,
        labelFor = { it.label },
        dark = dark,
        onSelect = onSelect,
    )
}

@Composable
internal fun AppOverlaysSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Overlays & Live Alerts", dark = dark, onBack = { state.pop() }) {
        Group(title = "Status Bar Feedback") {
            HighlightSlot("live_update_chip", state, dark) {
                SwitchRow(
                    title = "Android 16+ Live Update Chip",
                    subtitle = "Show battery & takeover alerts in Fluid Cloud / Live Alerts",
                    checked = state.liveUpdateChipEnabled,
                    onCheckedChange = { state.liveUpdateChipEnabled = it },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("dynamic_island", state, dark) {
                SwitchRow(
                    title = "Dynamic Island Overlay",
                    subtitle = "Draw custom status-bar overlay window on connect",
                    checked = state.dynamicIslandEnabled,
                    onCheckedChange = { state.dynamicIslandEnabled = it },
                    dark = dark,
                )
            }
        }

        Group(title = "Pop-Up Card") {
            HighlightSlot("proximity_card", state, dark) {
                SwitchRow(
                    title = "Proximity Card",
                    subtitle = "Show iOS-style bottom sheet when opening the charging case",
                    checked = state.proximityCardEnabled,
                    onCheckedChange = { state.proximityCardEnabled = it },
                    dark = dark,
                )
            }
        }
    }
}

@Composable
internal fun AppQuickSettingsTileSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Quick Settings Tile", dark = dark, onBack = { state.pop() }) {
        Group(title = "Tap Behavior") {
            QsTileBehavior.entries.forEachIndexed { idx, opt ->
                if (idx > 0) Divider()
                CheckRow(
                    title = opt.label,
                    selected = state.qsTileBehavior == opt,
                    dark = dark,
                    onClick = { state.qsTileBehavior = opt },
                )
            }
        }

        if (state.qsTileBehavior == QsTileBehavior.CycleSelected) {
            Group(
                title = "Modes to Cycle",
                footer = "Select at least two listening modes to cycle through when tapping the Quick Settings tile.",
            ) {
                ListeningMode.entries.forEachIndexed { idx, mode ->
                    if (idx > 0) Divider()
                    val selected = mode in state.qsTileCycleModes
                    CheckRow(
                        title = mode.label,
                        subtitle = mode.description,
                        selected = selected,
                        dark = dark,
                        onClick = {
                            if (selected) {
                                if (state.qsTileCycleModes.size > 2) state.qsTileCycleModes.remove(mode)
                            } else {
                                state.qsTileCycleModes.add(mode)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun AppBleSettingsSubPage(state: LibrePodsUiState, dark: Boolean) {
    val delayStops = listOf(50, 100, 250, 500, 750, 1000, 1500, 2000, 2500)
    val delayIdx = delayStops.indexOf(state.bleReportDelayMs).coerceAtLeast(0)

    SubPageScaffold(title = "BLE Scanning Settings", dark = dark, onBack = { state.pop() }) {
        Group(
            title = "Scan Mode",
            footer = "Do not change these settings unless you experience connection or battery issues.",
        ) {
            BleScanMode.entries.forEachIndexed { idx, mode ->
                if (idx > 0) Divider()
                CheckRow(
                    title = mode.label,
                    subtitle = mode.description,
                    selected = state.bleScanMode == mode,
                    dark = dark,
                    onClick = { state.bleScanMode = mode },
                )
            }
        }

        Group(title = "Report Delay") {
            DiscreteAxisSliderRow(
                title = "BLE Report Delay",
                valueLabel = "${state.bleReportDelayMs} ms",
                minLabel = "50 ms",
                maxLabel = "2500 ms",
                index = delayIdx,
                stopCount = delayStops.size,
                dark = dark,
                onIndexChange = { idx -> state.bleReportDelayMs = delayStops[idx] },
            )
        }
    }
}

@Composable
internal fun AppAboutSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "About LibrePods", dark = dark, onBack = { state.pop() }) {
        Group(title = "App") {
            val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}"
            val androidLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            NavRow("Version", value = "1.0-ui (COUI-Kit Rewrite)", dark = dark, showChevron = false, copyValue = "1.0-ui (COUI-Kit Rewrite)")
            Divider()
            NavRow("Device", value = deviceLabel, dark = dark, showChevron = false, copyValue = deviceLabel)
            Divider()
            NavRow("Android", value = androidLabel, dark = dark, showChevron = false, copyValue = androidLabel)
        }
        Group(title = "Community") {
            NavRow("GitHub Repository", value = "librepods", dark = dark, onClick = { })
            Divider()
            NavRow("Discord Community", value = "Join", dark = dark, onClick = { })
            Divider()
            NavRow("Report an Issue", value = "GitHub", dark = dark, onClick = { })
        }
    }
}

@Composable
internal fun AppLicensesSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Open Source Licenses", dark = dark, onBack = { state.pop() }) {
        Group {
            NavRow("LibrePods", subtitle = "GNU GPL v3.0", dark = dark, showChevron = false)
            Divider()
            NavRow("COUI-Kit", subtitle = "MPL 2.0 · ColorOS 17 Compose UI", dark = dark, showChevron = false)
            Divider()
            NavRow("Jetpack Compose", subtitle = "Apache 2.0", dark = dark, showChevron = false)
        }
    }
}
