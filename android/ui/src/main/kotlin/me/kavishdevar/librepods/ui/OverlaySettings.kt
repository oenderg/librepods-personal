package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable

/** How battery level is drawn inside the Island overlay. */
enum class OverlayBatteryStyle(@param:StringRes val label: Int) {
    None(R.string.lpui_overlay_battery_none),
    Ring(R.string.lpui_overlay_battery_ring),
    Text(R.string.lpui_overlay_battery_text),
    Both(R.string.lpui_overlay_battery_both),
}

/**
 * Editable settings for the Island overlay. Dead and unexposed fields on the host's stored
 * record (`enableExpanded`, `expandedBackgroundColor`, `compactBackgroundColor`,
 * `compactBackgroundAlpha`) stay preserved by the host.
 */
@Immutable
data class IslandConfig(
    val keepCompactVisible: Boolean = false,
    val offsetX: Float = 0f,
    val offsetY: Float = 32f,
    val showListeningModeControl: Boolean = false,
    val expandedHeight: Float = 252f,
    val expandedWidth: Float = 1008f,
    val expandedBorderRadius: Float = 114f,
    val expandedBorderWidth: Float = 0f,
    val expandedBackgroundAlpha: Float = 1f,
    val expandedUseMonochrome: Boolean = false,
    val expandedOpenAppOnTap: Boolean = false,
    val expandedBatteryStyle: OverlayBatteryStyle = OverlayBatteryStyle.Both,
    val fontSize: Float = 17f,
    val compactHeight: Float = 85f,
    val compactWidth: Float = 300f,
    val compactBorderRadius: Float = 100f,
    val compactBorderWidth: Float = 1f,
    val compactUseMonochrome: Boolean = false,
    val compactOpenAppOnTap: Boolean = true,
    val compactBatteryStyle: OverlayBatteryStyle = OverlayBatteryStyle.Ring,
)

/**
 * Editable settings for the Proximity Card overlay. Dead and unexposed fields on the host's
 * stored record (`backgroundColor`, `batteryStyle`, `centerOnTablet`, `requireBothBudsInCase`)
 * stay preserved by the host.
 */
@Immutable
data class ProximityCardConfig(
    val width: Float = 1000f,
    val height: Float = 800f,
    val borderRadius: Float = 78f,
    val borderWidth: Float = 0f,
    val backgroundAlpha: Float = 0.95f,
    val showConnectButton: Boolean = true,
    val offsetY: Float = 0f,
    val useVideo: Boolean = false,
    val showCloseButton: Boolean = true,
)
