package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable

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

    /** Developer-only controls for simulated devices. Null in an app with real ones. */
    val demoTools: DemoTools? get() = null
}

class DemoTools(
    /** Tapping a battery on the AirPods tab; used to preview other battery states. */
    val onBatteryTap: (deviceId: String, part: BatteryPart) -> Unit,
    /** Extra groups at the end of the UI Experiments page. */
    val experiments: @Composable (state: LibrePodsUiState, dark: Boolean) -> Unit,
    val searchEntries: List<SearchEntry>,
)
