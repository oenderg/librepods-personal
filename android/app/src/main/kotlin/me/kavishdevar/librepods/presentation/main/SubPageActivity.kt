package me.kavishdevar.librepods.presentation.main

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.ui.LibrePodsSubPage
import me.kavishdevar.librepods.ui.OpenPage
import me.kavishdevar.librepods.ui.SubRoute
import me.kavishdevar.librepods.ui.decodeSubRoute
import me.kavishdevar.librepods.ui.encode

/** One page of the new design. In its own activity, so that Android draws the "System" page transition. */
class SubPageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = decodeSubRoute(intent.getStringExtra(EXTRA_ROUTE), intent.getBooleanExtra(EXTRA_FLAG, false))
        if (route == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        val fromOldDesign = intent.getBooleanExtra(EXTRA_FROM_OLD_DESIGN, false)
        val ui = (application as LibrePodsApplication).sharedUi
        setContent {
            // Switched off on this page: the previous design shows behind it
            val newDesign by rememberNewDesign()
            LaunchedEffect(newDesign) { if (!newDesign && !fromOldDesign) finish() }
            val devices = ui.airPods.state.collectAsStateWithLifecycle()
            LibrePodsSubPage(
                page = OpenPage(route, intent.getStringExtra(EXTRA_DEVICE)),
                state = ui.state,
                devices = devices::value,
                actions = ui.airPods,
            )
        }
    }

    internal companion object {
        private const val EXTRA_ROUTE = "route"
        private const val EXTRA_FLAG = "flag"
        private const val EXTRA_DEVICE = "device"
        private const val EXTRA_FROM_OLD_DESIGN = "from_old_design"

        /**
         * The new design's Overlays & Live Alerts for the old design, which has nothing of its own for who draws the
         * alerts and how.
         */
        fun overlaysFromOldDesign(context: Context) =
            intent(context, OpenPage(SubRoute.AppOverlays)).putExtra(EXTRA_FROM_OLD_DESIGN, true)

        fun intent(context: Context, page: OpenPage): Intent {
            val (key, flag) = page.route.encode()
            return Intent(context, SubPageActivity::class.java)
                .putExtra(EXTRA_ROUTE, key)
                .putExtra(EXTRA_FLAG, flag)
                .putExtra(EXTRA_DEVICE, page.deviceId)
        }
    }
}
