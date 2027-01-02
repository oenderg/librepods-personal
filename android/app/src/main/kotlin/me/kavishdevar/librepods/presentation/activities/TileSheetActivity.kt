package me.kavishdevar.librepods.presentation.activities

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.services.LibrePodsService
import me.kavishdevar.librepods.ui.TilePopup

/**
 * Translucent host for [TilePopup] when holding the Quick Settings tile. Using an Activity instead of
 * [android.service.quicksettings.TileService.showDialog] is required because `ACTION_QS_TILE_PREFERENCES` already
 * collapses the shade and launches an Activity.
 */
class TileSheetActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        disableTransition()
        if (LibrePodsService.instance == null) {
            openAppAndFinish()
            return
        }

        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        val blurs = getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
        val blurRadius = (BlurDp * resources.displayMetrics.density).toInt()
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        }
        if (blurs) window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)

        val ui = (application as LibrePodsApplication).sharedUi
        setContent {
            val devices by ui.airPods.state.collectAsStateWithLifecycle()
            val current = devices.devices.firstOrNull { it.connected }
                ?: devices.activeDevice
                ?: devices.devices.firstOrNull()
            var seen by remember { mutableStateOf(false) }
            if (current == null) {
                if (seen) {
                    LaunchedEffect(Unit) { finish() }
                } else {
                    // Never hang as an invisible overlay if the service has no device to show
                    LaunchedEffect(Unit) {
                        delay(DEVICE_WAIT_MS)
                        if (!isFinishing) openAppAndFinish()
                    }
                }
                return@setContent
            }
            SideEffect { seen = true }
            TilePopup(
                state = ui.state,
                device = current,
                actions = ui.airPods,
                onOpenApp = ::openAppAndFinish,
                onDismissed = ::finish,
                onShownChange = { shown ->
                    if (blurs) window.attributes = window.attributes.apply { blurBehindRadius = (blurRadius * shown).toInt() }
                },
                isConnecting = devices.connectingDeviceId == current.id,
            )
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations) finish()
        super.onStop()
    }

    private fun openAppAndFinish() {
        startActivity(MainActivity.airPodsIntent(this))
        finish()
    }

    private fun disableTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private companion object {
        const val BlurDp = 24f
        const val DEVICE_WAIT_MS = 500L
    }
}
