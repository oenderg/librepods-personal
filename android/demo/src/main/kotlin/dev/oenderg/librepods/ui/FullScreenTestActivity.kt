package dev.oenderg.librepods.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.TextView

/** A page without status bar, upright or sideways, to see the alerts over it. A tap closes it. */
class FullScreenTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra(EXTRA_LANDSCAPE, false)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(
            TextView(this).apply {
                setText(R.string.full_screen_test_close)
                setTextColor(Color.GRAY)
                setBackgroundColor(Color.BLACK)
                gravity = Gravity.CENTER
                setOnClickListener { finish() }
            },
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || intent.getBooleanExtra(EXTRA_KEEP_BARS, false)) return
        window.insetsController?.run {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }

    companion object {
        const val EXTRA_LANDSCAPE = "landscape"

        /** Over adb only, to tell a sideways page from a full screen one. */
        const val EXTRA_KEEP_BARS = "bars"
    }
}
