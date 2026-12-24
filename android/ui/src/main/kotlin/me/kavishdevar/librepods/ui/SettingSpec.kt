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
    /** True until it works with real AirPods. It's listed, but greyed out with "Not available yet". */
    val notReady: Boolean = false,
    /** The switch only shows on with it. */
    val permission: AppPermission? = null,
    /** Set if its row only appears once another setting is changed. */
    val reveal: Reveal? = null,
    /** Whether this app has it. */
    val offeredBy: (LibrePodsUiHost) -> Boolean = { true },
    /** Whether these AirPods have it. */
    val supportedBy: (DeviceUiState) -> Boolean = { true },
) {
    /** While [shown] is false, search leads to the setting [by] which it appears. */
    class Reveal(val by: () -> SettingSpec, val shown: (LibrePodsUiState, DeviceUiState?) -> Boolean)

    internal fun isShown(state: LibrePodsUiState, device: DeviceUiState?): Boolean =
        reveal?.shown?.invoke(state, device) ?: true

    /** False if it's only listed as not available yet. */
    internal val isReady: Boolean get() = !notReady
}

class SettingBadge(val color: Color, val icon: @Composable () -> ImageVector)

/**
 * Whether the app and the AirPods have this setting. Decides both about its row and about search. A setting that only
 * needs connected AirPods counts as available, and so do one that another setting has to reveal and one that isn't ready.
 */
internal fun SettingSpec.isAvailable(host: LibrePodsUiHost, device: DeviceUiState?): Boolean {
    if (page is SubRoute) {
        val link = SettingSpecs.opening(page) ?: return false
        if (!link.isReady || !link.isAvailable(host, device)) return false
    }
    return isOffered(host, device)
}

/** Like [isAvailable], without checking the way to its page. */
private fun SettingSpec.isOffered(host: LibrePodsUiHost, device: DeviceUiState?): Boolean {
    if (demoOnly && host.demoTools == null || !offeredBy(host)) return false
    // Without any AirPods the model is unknown: search lists the setting, but asks to connect them
    if (device == null) return true
    return supportedBy(device) && (opens == null || !isReady || host.hasContent(opens, device))
}

/** True if AirPods have to be connected first. A setting that works while they are away still needs a pair. */
internal fun SettingSpec.isBlocked(device: DeviceUiState?): Boolean =
    if (device == null) page.tab == MainTab.AirPods else needsConnection && !device.connected

/** False if the page would be empty with this device. */
private fun LibrePodsUiHost.hasContent(page: SubRoute, device: DeviceUiState?): Boolean {
    val settings = SettingSpecs.all.filter { it.page == page }
    return settings.isEmpty() || settings.any { it.isOffered(this, device) } || !hostRows(page, device).isNullOrEmpty()
}
