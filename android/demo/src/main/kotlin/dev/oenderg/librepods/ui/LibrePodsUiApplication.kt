package dev.oenderg.librepods.ui

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import kotlinx.coroutines.MainScope
import me.kavishdevar.librepods.ui.AppPermission
import me.kavishdevar.librepods.ui.DemoTools
import me.kavishdevar.librepods.ui.DeviceUiState
import me.kavishdevar.librepods.ui.LibrePodsUiHost
import me.kavishdevar.librepods.ui.LibrePodsUiState
import me.kavishdevar.librepods.ui.OpenPage
import me.kavishdevar.librepods.ui.Page
import me.kavishdevar.librepods.ui.SubRoute
import me.kavishdevar.librepods.ui.aboutLinks

internal const val PREFS_NAME = "librepods_ui_rewrite_prefs"

class LibrePodsUiApplication : Application() {
    internal val fakeDevices by lazy { FakeDevices(MainScope()) }

    private val host by lazy { DemoHost() }

    internal val uiState by lazy {
        LibrePodsUiState(getSharedPreferences(PREFS_NAME, MODE_PRIVATE), host)
    }

    internal val alerts by lazy { DemoAlerts(this, fakeDevices) { uiState.app.values } }

    /** After coming back, such as from Android's settings. */
    fun refreshPermissions() = host.refresh()

    override fun onCreate() {
        super.onCreate()
        PredictiveBackUtils.applyFromPrefs(this)
    }

    private inner class DemoHost : LibrePodsUiHost {
        override val isSubPageInFront: Boolean
            get() = ActiveActivityTracker.get() is SubPageActivity

        override fun openSubPage(page: OpenPage) =
            SubPageActivity.open(ActiveActivityTracker.get() ?: this@LibrePodsUiApplication, page)

        override fun closeSubPage(): Boolean {
            val page = ActiveActivityTracker.get() as? SubPageActivity ?: return false
            page.finish()
            return true
        }

        private var liveAlertsAllowed by mutableStateOf(readLiveAlerts())

        // Simulated: the demo draws nothing over other apps, so it doesn't ask Android for it
        private var displayOverAppsAllowed by mutableStateOf(false)

        fun refresh() {
            liveAlertsAllowed = readLiveAlerts()
        }

        private fun readLiveAlerts(): Boolean {
            val notifications = getSystemService(NotificationManager::class.java)
            return notifications.areNotificationsEnabled() &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA || notifications.canPostPromotedNotifications())
        }

        override fun isGranted(permission: AppPermission) = when (permission) {
            AppPermission.LiveAlerts -> liveAlertsAllowed
            AppPermission.DisplayOverApps -> displayOverAppsAllowed
            else -> true
        }

        override fun request(permission: AppPermission) {
            if (permission == AppPermission.DisplayOverApps) displayOverAppsAllowed = true
            if (permission != AppPermission.LiveAlerts) return
            val activity = ActiveActivityTracker.get() ?: return
            val notifications = getSystemService(NotificationManager::class.java)
            if (!notifications.areNotificationsEnabled()) {
                activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                activity.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                )
            }
        }

        override fun applyPredictiveBack(context: Context, enabled: Boolean) =
            PredictiveBackUtils.applyImmediately(context, enabled)

        override val mediaListener =
            ComponentName(this@LibrePodsUiApplication, EqMediaListenerService::class.java)

        override val appVersion = "1.0-ui"

        override val alertPlatform get() = alerts.platform

        override fun hostRows(page: Page, device: DeviceUiState?) = if (page != SubRoute.AppAbout) null else aboutLinks { url ->
            val context = ActiveActivityTracker.get() ?: return@aboutLinks
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        }

        override val demoTools = DemoTools(
            onBatteryTap = fakeDevices::cycleBatteryPreview,
            experiments = { state, dark -> LiveAlertTestGroup(state = state, dark = dark) },
            settings = listOf(LiveAlertTest),
        )
    }
}
