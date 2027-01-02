package me.kavishdevar.librepods.presentation.activities

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.services.AirPodsQSService
import me.kavishdevar.librepods.services.LibrePodsService
import me.kavishdevar.librepods.services.connectByUser
import me.kavishdevar.librepods.services.disconnectByUser

/**
 * What holding LibrePods's Quick Settings tile opens: LibrePods as its icon would (with the page that was open),
 * [TileSheetActivity], or toggling the AirPods connection. SystemUI's intent would close every page above the main
 * screen if the filter was on [MainActivity].
 */
class TileHoldActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        when (prefs.getString(AirPodsQSService.PREF_QS_TILE_HOLD_BEHAVIOR, AirPodsQSService.BEHAVIOR_OPEN_APP)) {
            AirPodsQSService.BEHAVIOR_DIALOG -> {
                startActivity(
                    Intent(this, TileSheetActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                )
            }
            AirPodsQSService.BEHAVIOR_CONNECT_TOGGLE -> {
                val appleDevices = LibrePodsService.instance?.devices?.value?.values
                    ?.filterIsInstance<AppleDevice>()
                    .orEmpty()
                val device = appleDevices.firstOrNull { it.connectionState.value == ConnectionState.CONNECTED }
                    ?: appleDevices.firstOrNull()
                if (device == null) {
                    openMainActivity()
                } else {
                    when (device.connectionState.value) {
                        ConnectionState.CONNECTED -> CoroutineScope(Dispatchers.IO).launch { device.disconnectByUser() }
                        ConnectionState.CONNECTING -> Unit
                        else -> device.connectByUser()
                    }
                }
            }
            else -> openMainActivity()
        }
        finish()
    }

    private fun openMainActivity() {
        // The same as the app icon's intent, or Android would put a second main screen on top
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(this, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
    }
}
