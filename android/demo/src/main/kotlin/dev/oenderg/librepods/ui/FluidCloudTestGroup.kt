package dev.oenderg.librepods.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import me.kavishdevar.librepods.ui.ActionRow
import me.kavishdevar.librepods.ui.DropdownRow
import me.kavishdevar.librepods.ui.LibrePodsUiState
import me.kavishdevar.librepods.ui.NavRow
import me.kavishdevar.librepods.ui.SettingSlot
import me.kavishdevar.librepods.ui.SettingSpec
import me.kavishdevar.librepods.ui.SubRoute
import me.kavishdevar.librepods.ui.SwitchRow

internal val FluidCloudTest = SettingSpec(
    key = "fluid_cloud_test",
    title = R.string.fluid_cloud_test,
    page = SubRoute.AppUiExperiments,
    keywords = R.string.fluid_cloud_test_keywords,
)

/** Sends the simulated alerts from [FluidCloudPrototype]. */
@Composable
internal fun FluidCloudTestGroup(
    state: LibrePodsUiState,
    dark: Boolean,
) {
    val context = LocalContext.current
    var briefAutoDismiss by remember { mutableStateOf(FluidCloudPrototype.autoDismissBrief) }
    var remindLevel by remember { mutableStateOf(FluidCloudPrototype.remindLevel) }
    var capsuleIconStyle by remember { mutableStateOf(FluidCloudPrototype.capsuleIconStyle) }
    var capsuleIconSize by remember { mutableStateOf(FluidCloudPrototype.capsuleIconSize) }
    var proximityState by remember { mutableStateOf(FluidCloudPrototype.proximityState) }
    var statusText by remember { mutableStateOf(FluidCloudPrototype.lastStatus) }
    val notifPermGranted = remember(statusText) { FluidCloudPrototype.hasPostPermission(context) }
    val promotedAllowed = remember(statusText) { FluidCloudPrototype.canPostPromoted(context) }

    Group(
        title = "Fluid Cloud Prototype (Option 2)",
        footer = "POST_NOTIFICATIONS=${if (notifPermGranted) "granted" else "denied"} · Promoted=${if (promotedAllowed) "allowed" else "blocked"}\n$statusText",
    ) {
        SettingSlot(FluidCloudTest, dark) {
            SwitchRow(
                title = "Brief Popup Auto-Dismiss",
                subtitle = "Cancel alert after 4.2s so it vanishes back into the punch hole",
                checked = briefAutoDismiss,
                onCheckedChange = {
                    briefAutoDismiss = it
                    FluidCloudPrototype.autoDismissBrief = it
                },
                dark = dark,
            )
        }
        Divider()
        DropdownRow(
            title = "Remind Level",
            selected = remindLevel,
            options = FluidRemindLevel.entries,
            labelFor = { it.label },
            dark = dark,
            onSelect = {
                remindLevel = it
                FluidCloudPrototype.remindLevel = it
            },
        )
        Divider()
        DropdownRow(
            title = "Capsule Icon",
            selected = capsuleIconStyle,
            options = FluidCapsuleIconStyle.entries,
            labelFor = { it.label },
            dark = dark,
            onSelect = {
                capsuleIconStyle = it
                FluidCloudPrototype.capsuleIconStyle = it
            },
        )
        Divider()
        SwitchRow(
            title = "Large Capsule Icons (A vs B)",
            subtitle = if (capsuleIconSize == FluidCapsuleIconSize.LARGE) "Large (A) · 100% left / 98% ring" else "Balanced (B) · 86% left / 92% ring",
            checked = capsuleIconSize == FluidCapsuleIconSize.LARGE,
            onCheckedChange = { large ->
                capsuleIconSize = if (large) FluidCapsuleIconSize.LARGE else FluidCapsuleIconSize.BALANCED
                FluidCloudPrototype.capsuleIconSize = capsuleIconSize
            },
            dark = dark,
        )
        Divider()
        DropdownRow(
            title = "Proximity State",
            selected = proximityState,
            options = FluidProximityState.entries,
            labelFor = { it.label },
            dark = dark,
            onSelect = {
                proximityState = it
                FluidCloudPrototype.proximityState = it
                val active = FluidCloudPrototype.lastVariant
                if (active == FluidCloudVariant.OPLUS_PROXIMITY_CARD || active == FluidCloudVariant.STOCK_PROXIMITY_CARD) {
                    FluidCloudPrototype.post(
                        context = context,
                        variant = active,
                        briefAutoDismiss = briefAutoDismiss,
                        remind = remindLevel,
                        inPlaceUpdate = true,
                    )
                }
            },
        )
        FluidCloudVariant.entries.forEach { variant ->
            Divider()
            NavRow(
                title = variant.label,
                subtitle = variant.subtitle,
                dark = dark,
                onClick = {
                    FluidCloudPrototype.post(
                        context = context,
                        variant = variant,
                        briefAutoDismiss = briefAutoDismiss,
                        remind = remindLevel,
                    )
                    statusText = FluidCloudPrototype.lastStatus
                },
            )
        }
        Divider()
        ActionRow(
            title = "Dismiss Active Alert",
            color = Color(0xFFFF3B30),
            dark = dark,
            onClick = {
                FluidCloudPrototype.cancel(context)
                statusText = FluidCloudPrototype.lastStatus
            },
        )
    }
}
