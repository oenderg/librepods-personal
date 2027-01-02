package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import me.kavishdevar.librepods.ui.alerts.AlertPlatform

/** What the app around the shared screens provides besides the devices. */
interface LibrePodsUiHost {
    /** True while an activity opened by [openSubPage] is in front. */
    val isSubPageInFront: Boolean

    /** Opens [page] in its own activity, which shows [LibrePodsSubPage]. */
    fun openSubPage(page: OpenPage)

    /** Opens something of the host's own in place of [page], or returns false to show the shared page. */
    fun openInstead(page: OpenPage): Boolean = false

    /** Closes the subpage activity in front, or returns false if there is none. */
    fun closeSubPage(): Boolean

    fun applyPredictiveBack(context: Context, enabled: Boolean)

    /** Notification listener whose access lets the Equalizer show the playing track. */
    val mediaListener: ComponentName

    /** Backed by Compose state, so that a switch turns on once its permission is granted. */
    fun isGranted(permission: AppPermission): Boolean = true

    /** Asks for [permission], or opens Android's settings for it if Android doesn't ask anymore. */
    fun request(permission: AppPermission) = Unit

    /** What the phone makes of a live update, which decides what the alerts offer. */
    val alertPlatform: AlertPlatform get() = AlertPlatform.current

    /** True if the host can show live Island and card overlays while customizing them. The demo can't. */
    val supportsOverlayPreview: Boolean get() = false

    /** Shows a live preview of the Island overlay. [expanded] chooses expanded vs. compact form. */
    fun showIslandPreview(expanded: Boolean) = Unit

    /** Ends any active Island preview and restores its prior state. */
    fun hideIslandPreview() = Unit

    /** Shows a live preview of the Proximity Card overlay with sample battery data. */
    fun showCardPreview() = Unit

    /** Closes any active Proximity Card preview. */
    fun hideCardPreview() = Unit

    /** True when the accessibility overlay service is active (lets the Island draw over the status bar). */
    val isAccessibilityOverlayEnabled: Boolean get() = false

    /** Opens Android's Accessibility settings screen. */
    fun openAccessibilitySettings() = Unit

    /** For the About page. */
    val appVersion: String

    /** True if [DeviceActions.forget] opens Android's Bluetooth settings instead of forgetting right away. */
    val forgetsInBluetoothSettings: Boolean get() = false

    /** True if this app still has an old design to go back to. */
    val hasOldDesign: Boolean get() = false

    /**
     * Developer-only controls for simulated devices. Null in an app with real ones, which also leaves out
     * everything that isn't connected to a device yet.
     */
    val demoTools: DemoTools? get() = null

    /**
     * Rows for the host's own pages, for what isn't on [page] yet. They come last there. [device] is null on the
     * pages of the app itself, or without any AirPods.
     */
    fun hostRows(page: Page, device: DeviceUiState?): List<HostRowGroup>? = null
}

@Immutable
data class HostRowGroup(@param:StringRes val title: Int?, val rows: List<HostRow>)

@Immutable
data class HostRow(
    @param:StringRes val title: Int,
    @param:StringRes val subtitle: Int? = null,
    @param:StringRes val value: Int? = null,
    /** It opens a web page in the browser, not a page in the app. */
    val opensWeb: Boolean = false,
    val onClick: () -> Unit,
)

/** Links about the app itself, for [LibrePodsUiHost.hostRows] on the About page. */
fun aboutLinks(open: (url: String) -> Unit): List<HostRowGroup> {
    fun link(@StringRes title: Int, @StringRes value: Int, url: String) =
        HostRow(title, value = value, opensWeb = true) { open(url) }
    return listOf(
        HostRowGroup(
            title = R.string.lpui_community,
            rows = listOf(
                link(R.string.lpui_github_repository, R.string.lpui_repository_name, "https://github.com/oenderg/librepods-personal"),
                link(R.string.lpui_report_issue, R.string.lpui_github, "https://github.com/oenderg/librepods-personal/issues/new/choose"),
                link(R.string.lpui_support_librepods, R.string.lpui_github_sponsors, "https://github.com/sponsors/oenderg"),
            ),
        ),
        HostRowGroup(
            title = R.string.lpui_original_librepods,
            rows = listOf(
                link(R.string.lpui_original_project, R.string.lpui_original_repository_name, "https://github.com/librepods-org/librepods"),
            ),
        ),
    )
}

class DemoTools(
    /** Tapping a battery on the AirPods tab; used to preview other battery states. */
    val onBatteryTap: (deviceId: String, part: BatteryPart) -> Unit,
    /** Extra groups at the end of the UI Experiments page. */
    val experiments: @Composable (state: LibrePodsUiState, dark: Boolean) -> Unit = { _, _ -> },
    /** What search can find in [experiments] and [overlays]. */
    val settings: List<SettingSpec>,
    /** Extra groups at the end of the Overlays & Live Alerts page. */
    val overlays: @Composable (state: LibrePodsUiState, dark: Boolean) -> Unit = { _, _ -> },
)
