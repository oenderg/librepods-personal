package me.kavishdevar.librepods.ui.alerts

import android.os.Build

/**
 * What the phone makes of a live update, which decides how the alerts are written. On ColorOS it's drawn as the Fluid
 * Cloud, mostly from extras of our own, and nothing else in the notification is changed there.
 */
data class AlertPlatform(val fluidCloud: Boolean, val sdk: Int) {
    /** Whether a pill can be seen. Without Fluid Cloud that takes the status bar chip, which came with Android 16. */
    val hasPills get() = fluidCloud || sdk >= Build.VERSION_CODES.BAKLAVA

    companion object {
        /** The one place that tells whether the phone draws Fluid Cloud. */
        val current by lazy { AlertPlatform(fluidCloud = hasOplusFramework(), sdk = Build.VERSION.SDK_INT) }

        /**
         * ColorOS, OxygenOS and realme UI, which draw Fluid Cloud, have their own framework on the boot class path.
         * That needs no permission, and no app can bring the class along.
         */
        private fun hasOplusFramework() = try {
            Class.forName("com.oplus.os.OplusBuild", false, null)
            true
        } catch (_: ClassNotFoundException) {
            false
        }
    }
}
