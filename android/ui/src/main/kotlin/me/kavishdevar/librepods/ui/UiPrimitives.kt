package me.kavishdevar.librepods.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.input.CouiHapticFeedback
import com.itos.coui.input.performCouiHapticFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import me.kavishdevar.librepods.ui.alerts.glyph
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.shape.CouiShape
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.TopAppBar
import com.itos.coui.topappbar.TopAppBarButton

/** COUI-Kit's glass bars and buttons need Android 14. */
@get:ChecksSdkIntAtLeast(api = 34)
internal val supportsGlass: Boolean
    // The preview renderer crashes on it
    @Composable get() = Build.VERSION.SDK_INT >= 34 && !LocalInspectionMode.current

private val TickHaptic =
    if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK

internal fun View.couiTick(isSwitch: Boolean = false) {
    if (isSwitch) {
        performCouiHapticFeedback(CouiHapticFeedback.Switch)
    } else {
        performHapticFeedback(TickHaptic)
    }
}

private var lastSliderTickMs = 0L

internal fun View.couiSliderTick() {
    // 18ms matches the measured tap machine-gun cadence (~55 ticks/sec):
    // full Prebaked=TICK(STRONG) impulse (~15-18ms) with zero <10ms HAL drops.
    val now = SystemClock.uptimeMillis()
    if (now - lastSliderTickMs < 18L) return
    lastSliderTickMs = now
    performHapticFeedback(TickHaptic)
}

internal val IosBlue = Color(0xFF0A84FF)
internal val IosGreen = Color(0xFF34C759)
internal val IosRed = Color(0xFFFF3B30)
internal val IosGrayBadge = Color(0xFF8E8E93)
internal val IosOrange = Color(0xFFFF9F0A)
internal val IosPurple = Color(0xFFBF5AF2)
internal val IosTeal = Color(0xFF30B0C7)

internal fun subtleSurfaceColor(dark: Boolean): Color =
    if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.055f)

@Composable
internal fun SquircleIconBadge(
    icon: ImageVector,
    backgroundColor: Color,
    contentDescription: String? = null,
) {
    val colorful = LocalColorfulBadges.current
    val style = LocalBadgeStyle.current
    val couiColors = CouiTheme.colorScheme

    if (style == BadgeStyle.None) {
        Box(
            modifier = Modifier.size(30.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (colorful) backgroundColor else couiColors.accent,
                modifier = Modifier.size(22.dp),
            )
        }
        return
    }

    val shape = when (style) {
        BadgeStyle.Android -> RoundedCornerShape(8.dp)
        BadgeStyle.CouiKit -> CouiShape(8.dp, 3f)
        BadgeStyle.Round -> CircleShape
        BadgeStyle.None -> CircleShape
    }
    val containerColor = if (colorful) backgroundColor else couiColors.accent
    val iconTint = if (colorful) Color.White else couiColors.onAccent

    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
    }
}

internal fun Context.copyTextToClipboard(label: String, text: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** False on a page whose AirPods are away: everything on it is greyed out then, except what doesn't need them. */
internal val LocalPageEnabled = staticCompositionLocalOf { true }

/** Greys out something that can't do that itself, and keeps touches from it. */
internal fun Modifier.inactive(inactive: Boolean): Modifier = if (!inactive) this else alpha(0.38f).pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NavRow(
    title: String,
    dark: Boolean,
    value: String? = null,
    subtitle: String? = null,
    /** Shows [subtitle] in red. */
    isWarning: Boolean = false,
    leadingBadge: (@Composable () -> Unit)? = null,
    showChevron: Boolean = true,
    /** The arrows of a menu instead of the chevron, for a row that opens a list of choices and not a page. */
    opensChoices: Boolean = false,
    /** A box with an arrow out of it instead of the chevron, for a row that leaves for the browser. */
    opensWeb: Boolean = false,
    copyValue: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    @Suppress("NAME_SHADOWING")
    val enabled = enabled && LocalPageEnabled.current
    val pageColors = CouiPageDefaults.themeColors(dark)
    val summaryColor = if (isWarning) IosRed else pageColors.summary
    val view = LocalView.current
    val context = LocalContext.current
    var showCopied by remember(title, copyValue) { mutableStateOf(false) }
    val contentAlpha = if (enabled) 1f else 0.38f
    val effectiveOnClick = if (enabled) onClick else null

    LaunchedEffect(showCopied) {
        if (showCopied) {
            delay(1400L)
            showCopied = false
        }
    }

    val trailingContent: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value != null || showCopied) {
                Spacer(Modifier.width(8.dp))
                AnimatedContent(
                    targetState = if (showCopied) stringResource(R.string.lpui_copied) else (value ?: ""),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "navRowValue",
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
                            color = if (showCopied) pageColors.accent else pageColors.summary.copy(alpha = pageColors.summary.alpha * contentAlpha),
                        )
                    }
                }
            }
            if (showChevron && onClick != null) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = when {
                        opensChoices -> AppIcons.dropdownIndicator()
                        opensWeb -> AppIcons.openInBrowser()
                        else -> AppIcons.chevronRight()
                    },
                    contentDescription = if (opensWeb) stringResource(R.string.lpui_opens_in_browser) else null,
                    tint = pageColors.summary.copy(alpha = 0.7f * contentAlpha),
                    modifier = Modifier.size(if (opensChoices) 18.dp else 20.dp),
                )
            }
        }
    }

    if (copyValue != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight)
                .couiButtonFeedback(dark = dark, interactionSource = interactionSource, enabled = enabled, list = true)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = {
                        if (effectiveOnClick != null) {
                            view.couiTick()
                            effectiveOnClick()
                        }
                    },
                    onLongClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        context.copyTextToClipboard(title, copyValue)
                        showCopied = true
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
            if (leadingBadge != null) {
                Box(
                    Modifier
                        .padding(end = CouiPageDefaults.iconSpacing)
                        .size(30.dp)
                        .graphicsLayer { alpha = contentAlpha },
                    contentAlignment = Alignment.Center,
                ) {
                    leadingBadge()
                }
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(CouiPageDefaults.summarySpacing),
            ) {
                CouiText(
                    text = title,
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title.copy(alpha = pageColors.title.alpha * contentAlpha),
                )
                if (subtitle != null) {
                    CouiText(
                        text = subtitle,
                        kind = CouiTextKind.ItemSummary,
                        color = summaryColor.copy(alpha = summaryColor.alpha * contentAlpha),
                    )
                }
            }
            trailingContent()
        }
    } else {
        Item(
            icon = if (leadingBadge != null) {
                {
                    Box(modifier = Modifier.graphicsLayer { alpha = contentAlpha }) {
                        leadingBadge()
                    }
                }
            } else {
                null
            },
            iconSize = 30.dp,
            dark = dark,
            onClick = if (effectiveOnClick != null) {
                {
                    view.couiTick()
                    effectiveOnClick()
                }
            } else {
                null
            },
            summary = if (subtitle != null) {
                {
                    CouiText(
                        text = subtitle,
                        kind = CouiTextKind.ItemSummary,
                        color = summaryColor.copy(alpha = summaryColor.alpha * contentAlpha),
                    )
                }
            } else {
                null
            },
            trailing = trailingContent,
            title = {
                CouiText(
                    text = title,
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title.copy(alpha = pageColors.title.alpha * contentAlpha),
                )
            },
        )
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    dark: Boolean,
    subtitle: String? = null,
    /** Shows [subtitle] in red. */
    isWarning: Boolean = false,
    enabled: Boolean = true,
) {
    @Suppress("NAME_SHADOWING")
    val enabled = enabled && LocalPageEnabled.current
    val pageColors = CouiPageDefaults.themeColors(dark)
    val summaryColor = if (isWarning) IosRed else pageColors.summary
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .couiButtonFeedback(dark = dark, interactionSource = interactionSource, enabled = enabled, list = true)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = {
                    view.couiTick(isSwitch = true)
                    onCheckedChange(it)
                },
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = if (enabled) pageColors.title else pageColors.title.copy(alpha = 0.4f),
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                CouiText(
                    text = subtitle,
                    kind = CouiTextKind.ItemSummary,
                    color = if (enabled) summaryColor else summaryColor.copy(alpha = 0.4f),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            onDragCheckedChange = {
                view.couiTick(isSwitch = true)
                onCheckedChange(it)
            },
            dark = dark,
            enabled = enabled,
        )
    }
}

@Composable
internal fun ListeningModeIcon(mode: ListeningMode, dark: Boolean) {
    Image(
        painter = painterResource(mode.glyph),
        contentDescription = null,
        colorFilter = ColorFilter.tint(CouiTheme.colorSchemeFor(dark).accent),
        modifier = Modifier.size(22.dp),
    )
}

@Composable
internal fun CheckRow(
    title: String,
    selected: Boolean,
    dark: Boolean,
    subtitle: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    @Suppress("NAME_SHADOWING")
    val enabled = enabled && LocalPageEnabled.current
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    val contentAlpha = if (enabled) 1f else 0.38f
    Item(
        icon = leadingIcon,
        iconSize = 24.dp,
        dark = dark,
        enabled = enabled,
        onClick = {
            view.couiTick()
            onClick()
        },
        summary = if (subtitle != null) {
            { CouiText(text = subtitle, kind = CouiTextKind.ItemSummary, color = pageColors.summary.copy(alpha = pageColors.summary.alpha * contentAlpha)) }
        } else {
            null
        },
        trailing = {
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = AppIcons.check(),
                    contentDescription = stringResource(R.string.lpui_selected),
                    tint = pageColors.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        title = {
            CouiText(text = title, kind = CouiTextKind.ItemTitle, color = pageColors.title.copy(alpha = pageColors.title.alpha * contentAlpha))
        },
    )
}

@Composable
fun <T : Any> DropdownRow(
    title: String,
    selected: T,
    options: List<T>,
    labelFor: @Composable (T) -> String,
    dark: Boolean,
    subtitle: String? = null,
    leadingBadge: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    @Suppress("NAME_SHADOWING")
    val enabled = enabled && LocalPageEnabled.current
    val contentAlpha = if (enabled) 1f else 0.38f
    val pageColors = CouiPageDefaults.themeColors(dark)
    val density = LocalDensity.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }
    var tapX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier.alpha(contentAlpha).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.firstOrNull()?.let { change ->
                        if (change.pressed) tapX = change.position.x
                    }
                }
            }
        },
    ) {
        if (subtitle == null) {
            Item(
                icon = leadingBadge,
                iconSize = 30.dp,
                dark = dark,
                enabled = enabled,
                onClick = {
                    view.couiTick()
                    expanded = true
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(8.dp))
                        CouiText(
                            text = labelFor(selected),
                            kind = CouiTextKind.ItemValue,
                            color = pageColors.summary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = AppIcons.dropdownIndicator(),
                            contentDescription = null,
                            tint = pageColors.summary.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
                title = {
                    CouiText(
                        text = title,
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        } else {
            // Render subtitle full-width below the [Title | Value ↕] row so changing the
            // selected value's width can never reflow or re-wrap the subtitle.
            val interactionSource = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight)
                    .couiButtonFeedback(dark = dark, interactionSource = interactionSource, enabled = enabled, list = true)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = {
                            view.couiTick()
                            expanded = true
                        },
                    )
                    .padding(
                        horizontal = CouiPageDefaults.rowPadding,
                        vertical = CouiPageDefaults.contentPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(CouiPageDefaults.summarySpacing),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leadingBadge != null) {
                        Box(
                            modifier = Modifier
                                .padding(end = CouiPageDefaults.iconSpacing)
                                .size(30.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            leadingBadge()
                        }
                    }
                    CouiText(
                        text = title,
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    CouiText(
                        text = labelFor(selected),
                        kind = CouiTextKind.ItemValue,
                        color = pageColors.summary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = AppIcons.dropdownIndicator(),
                        contentDescription = null,
                        tint = pageColors.summary.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                CouiText(
                    text = subtitle,
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                    modifier = Modifier.padding(
                        start = if (leadingBadge != null) 30.dp + CouiPageDefaults.iconSpacing else 0.dp,
                    ),
                )
            }
        }
        val menuOffsetX = with(density) { (tapX.toDp() - 96.dp).coerceAtLeast(16.dp) }
        Menu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(menuOffsetX, 0.dp),
            items = options.map { opt ->
                CouiMenuItem(
                    value = opt,
                    text = labelFor(opt),
                    selected = opt == selected,
                )
            },
            onItemClick = { item ->
                view.couiTick()
                onSelect(item.value)
                expanded = false
            },
        )
    }
}

@Composable
fun ActionRow(
    title: String,
    dark: Boolean,
    color: Color = CouiTheme.colorSchemeFor(dark).accent,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    @Suppress("NAME_SHADOWING")
    val enabled = enabled && LocalPageEnabled.current
    val view = LocalView.current
    Item(
        dark = dark,
        onClick = if (enabled) {
            {
                view.couiTick()
                onClick()
            }
        } else {
            null
        },
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = if (enabled) color else color.copy(alpha = 0.38f),
            )
        },
    )
}

@Composable
internal fun Modifier.appVerticalScroll(state: ScrollState): Modifier =
    if (LocalSpringOverscroll.current) couiVerticalScroll(state) else verticalScroll(state)

/** COUI's glass top bar button, or a plain round one before Android 14. */
@Composable
internal fun TopBarButton(
    onClick: () -> Unit,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    if (supportsGlass) {
        TopAppBarButton(onClick = onClick, style = CouiTopAppBarButtonDefaults.style(dark = dark)) { content() }
    } else {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(subtleSurfaceColor(dark))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit, dark: Boolean) {
    val view = LocalView.current
    TopBarButton(
        onClick = {
            view.couiTick()
            onBack()
        },
        dark = dark,
    ) {
        Icon(
            imageVector = AppIcons.back(),
            contentDescription = stringResource(R.string.lpui_back),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun SubPageScaffold(
    page: SubRoute,
    dark: Boolean,
    onBack: () -> Unit,
    /** Below the host's rows. */
    footer: @Composable () -> Unit = {},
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .appVerticalScroll(scrollState)
                .padding(innerPadding)
                .padding(bottom = 36.dp),
        ) {
            val scope = LocalSettingScope.current
            val enabled = page.tab != MainTab.AirPods || scope.device?.connected == true
            CompositionLocalProvider(LocalPageEnabled provides enabled) {
                content()
                HostRows(scope.state.host.hostRows(page, scope.device.takeIf { page.tab == MainTab.AirPods }), dark)
                footer()
            }
        }
    }
}
