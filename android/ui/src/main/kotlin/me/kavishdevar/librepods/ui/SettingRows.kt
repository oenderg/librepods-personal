package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import kotlinx.coroutines.delay

/*
 * Rows for a SettingSpec. They take their texts from it, are left out when it isn't available, and light up when
 * search leads to them.
 */

@Stable
internal class SettingScope(val state: LibrePodsUiState, private val devices: () -> DevicesUiState) {
    val device: DeviceUiState? get() = devices().activeDevice

    fun open(route: SubRoute) = state.push(route, device?.id)

    fun isAvailable(setting: SettingSpec): Boolean = setting.isAvailable(state.host, device)
}

internal val LocalSettingScope = staticCompositionLocalOf<SettingScope> { error("Only inside a shared page") }

/** For what surrounds a row, such as its divider: the row itself checks this on its own. */
@Composable
internal fun isAvailable(setting: SettingSpec): Boolean {
    val scope = LocalSettingScope.current
    val available by remember(scope, setting) { derivedStateOf { scope.isAvailable(setting) } }
    return available
}

@Composable
internal fun SettingSpec.subtitle(): String? =
    if (isReady) description?.let { stringResource(it) } else stringResource(R.string.lpui_not_available_yet)

internal class SettingGroupScope {
    internal val rows = mutableListOf<Pair<SettingSpec?, @Composable () -> Unit>>()

    fun row(setting: SettingSpec, content: @Composable () -> Unit) {
        rows += setting to content
    }

    /** For a row that isn't a setting. */
    fun row(content: @Composable () -> Unit) {
        rows += null to content
    }
}

/** A group with dividers between the rows that are available. Without any, it's left out with its title and footer. */
@Composable
internal fun SettingGroup(title: String? = null, footer: String? = null, build: SettingGroupScope.() -> Unit) {
    val rows = SettingGroupScope().apply(build).rows.filter { (setting, _) -> setting == null || isAvailable(setting) }
    if (rows.isEmpty()) return
    Group(title = title, footer = footer) {
        rows.forEachIndexed { index, (_, content) ->
            if (index > 0) Divider()
            content()
        }
    }
}

/** Makes [content] the row of [setting], for rows with a layout of their own. */
@Composable
fun SettingSlot(setting: SettingSpec, dark: Boolean, content: @Composable () -> Unit) {
    if (!isAvailable(setting)) return
    // Search opens the page behind a link instead of pointing at the link
    val isLink = setting.opens != null && setting.isReady
    CompositionLocalProvider(LocalPageEnabled provides (LocalPageEnabled.current || !setting.needsConnection)) {
        if (isLink) content() else HighlightSlot(setting.key, LocalSettingScope.current.state, dark, content)
    }
}

@Composable
internal fun SwitchRow(
    setting: SettingSpec,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    dark: Boolean,
    subtitle: String? = setting.subtitle(),
    /** Shows [subtitle] in red. */
    isWarning: Boolean = false,
    enabled: Boolean = true,
) {
    val ready = setting.isReady
    val host = LocalSettingScope.current.state.host
    val permission = setting.permission
    val switch = PermissionSwitch(on = checked && ready, isGranted = permission == null || host.isGranted(permission))
    SettingSlot(setting, dark) {
        SwitchRow(
            title = stringResource(setting.title),
            checked = switch.checked,
            onCheckedChange = { switch.tap(onCheckedChange, ask = { permission?.let(host::request) }) },
            dark = dark,
            subtitle = if (permission != null && switch.isMissing) stringResource(permission.hint) else subtitle,
            isWarning = isWarning || switch.isMissing,
            enabled = enabled && ready,
        )
    }
}

/**
 * A switch for something that the phone doesn't allow while [missing] says what is needed. It can't be turned on then,
 * but still off.
 */
@Composable
internal fun NeedingSwitchRow(
    setting: SettingSpec,
    checked: Boolean,
    @StringRes missing: Int?,
    onCheckedChange: (Boolean) -> Unit,
    dark: Boolean,
    enabled: Boolean = true,
) = SwitchRow(
    setting = setting,
    checked = checked,
    onCheckedChange = onCheckedChange,
    dark = dark,
    subtitle = if (missing != null) stringResource(missing) else setting.subtitle(),
    isWarning = missing != null && checked && enabled,
    enabled = enabled && (missing == null || checked),
)

@Composable
internal fun <T : Any> DropdownRow(
    setting: SettingSpec,
    selected: T,
    options: List<T>,
    labelFor: @Composable (T) -> String,
    dark: Boolean,
    enabled: Boolean = true,
    /** False for a choice that doesn't need the setting's permission, such as "Off". */
    isOn: Boolean = true,
    /** What the choice needs, where that differs between choices. */
    permission: AppPermission? = setting.permission,
    onSelect: (T) -> Unit,
) {
    if (!setting.isReady) {
        SettingSlot(setting, dark) {
            NavRow(title = stringResource(setting.title), dark = dark, subtitle = setting.subtitle(), enabled = false)
        }
        return
    }
    val host = LocalSettingScope.current.state.host
    SettingSlot(setting, dark) {
        if (permission != null && isOn && !host.isGranted(permission)) {
            // Like a switch that misses its permission: a tap asks for it
            NavRow(
                title = stringResource(setting.title),
                dark = dark,
                value = labelFor(selected),
                subtitle = stringResource(permission.hint),
                isWarning = true,
                showChevron = false,
                enabled = enabled,
                onClick = { host.request(permission) },
            )
        } else {
            DropdownRow(
                title = stringResource(setting.title),
                selected = selected,
                options = options,
                labelFor = labelFor,
                dark = dark,
                subtitle = setting.description?.let { stringResource(it) },
                enabled = enabled,
                onSelect = onSelect,
            )
        }
    }
}

/** Opens the page of [setting], or calls [onClick] if it has none. */
@Composable
internal fun NavRow(
    setting: SettingSpec,
    dark: Boolean,
    title: String = stringResource(setting.title),
    value: String? = null,
    subtitle: String? = setting.subtitle(),
    /** Shows [subtitle] in red. */
    isWarning: Boolean = false,
    showChevron: Boolean = true,
    opensChoices: Boolean = false,
    copyValue: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val scope = LocalSettingScope.current
    val ready = setting.isReady
    SettingSlot(setting, dark) {
        NavRow(
            title = title,
            dark = dark,
            value = value.takeIf { ready },
            subtitle = subtitle,
            isWarning = isWarning,
            leadingBadge = setting.badge?.let { badge -> { SquircleIconBadge(badge.icon(), badge.color) } },
            showChevron = showChevron,
            opensChoices = opensChoices,
            copyValue = copyValue,
            enabled = enabled && ready,
            onClick = setting.opens?.let { page -> { scope.open(page) } } ?: onClick,
        )
    }
}

/**
 * Lets search scroll straight to a row on a root tab or subpage, which then plays a 2-pulse Android Settings /
 * ColorOS highlight flash.
 */
@Composable
private fun HighlightSlot(
    key: String,
    state: LibrePodsUiState,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val pulseAlpha = remember { Animatable(0f) }
    val density = LocalDensity.current
    val extraBottomPx = with(density) { 48.dp.toPx() }
    var slotSize by remember { mutableStateOf(IntSize.Zero) }
    val active = state.highlightedRowKey == key
    val nonce = state.highlightNonce

    LaunchedEffect(active, nonce) {
        if (active) {
            delay(260L)
            val rect = if (slotSize.width > 0 && slotSize.height > 0) {
                Rect(0f, 0f, slotSize.width.toFloat(), slotSize.height.toFloat() + extraBottomPx)
            } else {
                null
            }
            bringIntoViewRequester.bringIntoView(rect)
            pulseAlpha.snapTo(0f)
            pulseAlpha.animateTo(1f, tween(240))
            pulseAlpha.animateTo(0.20f, tween(260))
            pulseAlpha.animateTo(0.95f, tween(240))
            pulseAlpha.animateTo(0f, tween(560))
            state.clearHighlight(key)
        }
    }

    val pageColors = CouiPageDefaults.themeColors(dark)
    val highlightColor = pageColors.accent.copy(alpha = pulseAlpha.value * (if (dark) 0.32f else 0.22f))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { slotSize = it }
            .bringIntoViewRequester(bringIntoViewRequester)
            .drawWithContent {
                drawContent()
                if (pulseAlpha.value > 0.005f) {
                    drawRect(color = highlightColor)
                }
            },
    ) {
        content()
    }
}
