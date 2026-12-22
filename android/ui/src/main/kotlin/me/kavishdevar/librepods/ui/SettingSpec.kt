package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * A setting, or a row that opens a page. Its row takes the texts from here, and search finds it by them, shows where
 * it is and scrolls to its row. All of them are in [SettingSpecs].
 */
class SettingSpec(
    val key: String,
    @param:StringRes val title: Int,
    /** The page with its row. */
    val page: Page,
    @param:StringRes val description: Int? = null,
    /** More words to find it by, separated by commas. */
    @param:StringRes val keywords: Int? = null,
    /** Heading above its row, if search should show that as part of the path. */
    @param:StringRes val section: Int? = null,
    val badge: SettingBadge? = null,
    /** The page its row opens. Search goes straight there. */
    val opens: SubRoute? = null,
    /** False if it can be used while the AirPods are away. */
    val needsConnection: Boolean = page.tab == MainTab.AirPods,
    /** True until it does something outside the demo. */
    val demoOnly: Boolean = false,
    /** Set if its row only appears once another setting is changed. */
    val reveal: Reveal? = null,
    /** Whether these AirPods have it. */
    val supportedBy: (DeviceUiState) -> Boolean = { true },
) {
    /** While [shown] is false, search leads to the setting [by] which it appears. */
    class Reveal(val by: () -> SettingSpec, val shown: (LibrePodsUiState) -> Boolean)

    internal fun isShown(state: LibrePodsUiState): Boolean = reveal?.shown?.invoke(state) ?: true
}

class SettingBadge(val color: Color, val icon: @Composable () -> ImageVector)

/**
 * Whether the app and the AirPods have this setting. Decides both about its row and about search. A setting that only
 * needs connected AirPods counts as available, and so does one that another setting has to reveal.
 */
internal fun SettingSpec.isAvailable(host: LibrePodsUiHost, device: DeviceUiState?): Boolean {
    if (demoOnly && host.demoTools == null) return false
    when (page) {
        is MainTab -> if (page == MainTab.Settings && !host.hasSettingsTab) return false
        is SubRoute -> {
            if (host.replaces(page, device)) return false
            if (SettingSpecs.opening(page)?.isAvailable(host, device) != true) return false
        }
    }
    // Without any AirPods the model is unknown: search lists the setting, but asks to connect them
    if (device == null) return needsConnection || page.tab != MainTab.AirPods
    return supportedBy(device) && (opens == null || host.hostRows(opens, device)?.isEmpty() != true)
}

/** Whether the host shows its own rows on [page] instead of the shared ones. Audio & Routing shows both. */
internal fun LibrePodsUiHost.replaces(page: SubRoute, device: DeviceUiState?): Boolean =
    device != null && page != SubRoute.AudioAndRouting && hostRows(page, device) != null
