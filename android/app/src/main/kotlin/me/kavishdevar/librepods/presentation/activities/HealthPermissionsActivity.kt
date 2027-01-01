package me.kavishdevar.librepods.presentation.activities

import android.app.Activity
import android.os.Bundle
import me.kavishdevar.librepods.LibrePodsApplication

/**
 * What Health Connect opens to show why LibrePods asks for the heart rate permission. Android only gives the permission
 * to an app that answers this, and takes it back on an update that doesn't, so the intent filters in the manifest have
 * to stay. Opens the heart rate settings.
 */
class HealthPermissionsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity((application as LibrePodsApplication).sharedUi.heartRateSettings())
        finish()
    }
}
