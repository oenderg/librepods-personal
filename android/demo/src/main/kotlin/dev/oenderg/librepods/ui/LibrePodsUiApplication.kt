package dev.oenderg.librepods.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import kotlinx.coroutines.MainScope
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

    internal val uiState by lazy {
        LibrePodsUiState(getSharedPreferences(PREFS_NAME, MODE_PRIVATE), DemoHost())
    }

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

        override fun applyPredictiveBack(context: Context, enabled: Boolean) =
            PredictiveBackUtils.applyImmediately(context, enabled)

        override val mediaListener =
            ComponentName(this@LibrePodsUiApplication, EqMediaListenerService::class.java)

        override val appVersion = "1.0-ui"

        override fun hostRows(page: Page, device: DeviceUiState?) = if (page != SubRoute.AppAbout) null else aboutLinks { url ->
            val context = ActiveActivityTracker.get() ?: return@aboutLinks
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        }

        override val demoTools = DemoTools(
            onBatteryTap = fakeDevices::cycleBatteryPreview,
            experiments = { state, dark -> FluidCloudTestGroup(state = state, dark = dark) },
            settings = listOf(FluidCloudTest),
        )
    }
}
