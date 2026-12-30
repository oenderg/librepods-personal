package dev.oenderg.librepods.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import java.lang.ref.WeakReference
import me.kavishdevar.librepods.ui.LibrePodsSubPage
import me.kavishdevar.librepods.ui.OpenPage
import me.kavishdevar.librepods.ui.decodeSubRoute
import me.kavishdevar.librepods.ui.encode

internal object ActiveActivityTracker {
    private var ref: WeakReference<Activity>? = null

    fun set(activity: Activity) {
        ref = WeakReference(activity)
    }

    fun get(): Activity? = ref?.get()?.takeUnless { it.isFinishing || it.isDestroyed }
}

/**
 * Dedicated subpage host Activity (matching LuckyTool's PageActivity pattern).
 * Opening a subpage pushes a new Activity onto the task stack, and back simply calls finish(),
 * letting Android 17 / ColorOS 17 handle all page transitions and predictive back natively.
 */
class SubPageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ActiveActivityTracker.set(this)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false

        val route = decodeSubRoute(
            key = intent.getStringExtra(EXTRA_ROUTE_KEY),
            flag = intent.getBooleanExtra(EXTRA_ROUTE_FLAG, false),
        ) ?: run {
            finish()
            return
        }

        val app = application as LibrePodsUiApplication
        setContent {
            LibrePodsSubPage(
                page = OpenPage(route, intent.getStringExtra(EXTRA_DEVICE)),
                state = app.uiState,
                devices = app.fakeDevices::state,
                actions = app.fakeDevices,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        ActiveActivityTracker.set(this)
        (application as LibrePodsUiApplication).refreshPermissions()
    }

    companion object {
        private const val EXTRA_ROUTE_KEY = "route_key"
        private const val EXTRA_ROUTE_FLAG = "route_flag"
        private const val EXTRA_DEVICE = "device"

        fun open(context: Context, page: OpenPage) {
            val (key, flag) = page.route.encode()
            val intent = Intent(context, SubPageActivity::class.java).apply {
                putExtra(EXTRA_ROUTE_KEY, key)
                putExtra(EXTRA_ROUTE_FLAG, flag)
                putExtra(EXTRA_DEVICE, page.deviceId)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        }
    }
}
