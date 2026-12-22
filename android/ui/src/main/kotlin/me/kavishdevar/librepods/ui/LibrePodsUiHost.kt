package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

/** What the app around the shared screens provides besides the devices. */
interface LibrePodsUiHost {
    /** True while an activity opened by [openSubPage] is in front. */
    val isSubPageInFront: Boolean

    /** Opens [route] in its own activity, which shows [LibrePodsSubPage]. */
    fun openSubPage(route: SubRoute)

    /** Closes the subpage activity in front, or returns false if there is none. */
    fun closeSubPage(): Boolean

    fun applyPredictiveBack(context: Context, enabled: Boolean)

    /** Notification listener whose access lets the Equalizer show the playing track. */
    val mediaListener: ComponentName

    /**
     * Developer-only controls for simulated devices. Null in an app with real ones, which also leaves out
     * everything that isn't connected to a device yet.
     */
    val demoTools: DemoTools? get() = null

    /** False in a host that shows only the AirPods page. Search then leaves out the app's settings. */
    val hasSettingsTab: Boolean get() = true

    /**
     * Rows for the host's own pages, shown in place of the parts of [route]'s page that aren't connected yet.
     * They come last on the AirPods page itself ([route] is null). Null means the host relies on the shared
     * pages alone; an empty list hides the row that opens [route].
     */
    fun hostRows(route: SubRoute?, device: DeviceUiState): List<HostRowGroup>? = null
}

@Immutable
data class HostRowGroup(@param:StringRes val title: Int?, val rows: List<HostRow>)

@Immutable
data class HostRow(@param:StringRes val title: Int, @param:StringRes val subtitle: Int? = null, val onClick: () -> Unit)

class DemoTools(
    /** Tapping a battery on the AirPods tab; used to preview other battery states. */
    val onBatteryTap: (deviceId: String, part: BatteryPart) -> Unit,
    /** Extra groups at the end of the UI Experiments page. */
    val experiments: @Composable (state: LibrePodsUiState, dark: Boolean) -> Unit,
    /** What search can find in [experiments]. */
    val settings: List<SettingSpec>,
)
