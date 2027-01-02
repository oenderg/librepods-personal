package me.kavishdevar.librepods.presentation.activities

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle

/**
 * What holding LibrePods's Quick Settings tile opens: LibrePods as its icon would, with the page that was open.
 * SystemUI's intent would close every page above the main screen if the filter was on [MainActivity].
 */
class TileHoldActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The same as the app icon's intent, or Android would put a second main screen on top
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(this, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
        finish()
    }
}
