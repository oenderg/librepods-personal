package dev.oenderg.librepods.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import me.kavishdevar.librepods.ui.LibrePodsMainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ActiveActivityTracker.set(this)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        val app = application as LibrePodsUiApplication
        setContent {
            LibrePodsMainScreen(state = app.uiState, devices = app.fakeDevices::state, actions = app.fakeDevices)
        }
    }

    override fun onResume() {
        super.onResume()
        ActiveActivityTracker.set(this)
        (application as LibrePodsUiApplication).refreshPermissions()
        if (PredictiveBackUtils.mainNeedsRecreate) {
            PredictiveBackUtils.mainNeedsRecreate = false
            recreate()
        }
    }
}
