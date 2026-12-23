/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.activities

//import dagger.hilt.android.AndroidEntryPoint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.flow.MutableStateFlow
import me.kavishdevar.librepods.BuildConfig
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.data.app.LibrePodsIntents
import me.kavishdevar.librepods.presentation.design.OldDesign
import me.kavishdevar.librepods.presentation.main.rememberNewDesign
import me.kavishdevar.librepods.presentation.navigation.NavigationRoot
import me.kavishdevar.librepods.repository.AppDataRepository
import me.kavishdevar.librepods.services.LibrePodsService
import me.kavishdevar.librepods.ui.LibrePodsMainScreen
import me.kavishdevar.librepods.utils.XposedState
import kotlin.time.Duration.Companion.hours

private lateinit var serviceConnection: ServiceConnection
private lateinit var connectionStatusReceiver: BroadcastReceiver
//lateinit var testReviewReceiver: BroadcastReceiver

class MainActivity: ComponentActivity() {
    companion object {
        init {
            if (XposedState.isAvailable && XposedState.bluetoothScopeEnabled) {
                System.loadLibrary("fluoride_hooks")
            }
        }

        private const val EXTRA_OPEN_AIRPODS = "me.kavishdevar.librepods.extra.OPEN_AIRPODS"

        /**
         * Opens the AirPods tab with [macAddress], or with the connected AirPods. Goes back to the main screen that is
         * already open instead of putting a second one on top.
         *
         * Otherwise the same as the app icon's intent. If another one had opened the app, Android would answer a tap on
         * the icon with a second main screen.
         */
        fun airPodsIntent(context: Context, macAddress: MacAddress? = null): Intent =
            Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                putExtra(EXTRA_OPEN_AIRPODS, true)
                macAddress?.let { putExtra(LibrePodsIntents.Extras.MAC_ADDRESS, it.value) }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
    }

    private val sharedUi by lazy { (application as LibrePodsApplication).sharedUi }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            sharedUi.state.start()
            // From the recent apps, the intent is the one from back then
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) open(intent)
        }

        setContent {
            val newDesign by rememberNewDesign()
            LaunchedEffect(newDesign) { window.isNavigationBarContrastEnforced = !newDesign }
            if (newDesign) {
                val devices = sharedUi.airPods.state.collectAsStateWithLifecycle()
                LibrePodsMainScreen(state = sharedUi.state, devices = devices::value, actions = sharedUi.airPods)
            } else {
                OldDesign { Main() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent) {
        if (!intent.getBooleanExtra(EXTRA_OPEN_AIRPODS, false)) return
        sharedUi.openAirPods(intent.getStringExtra(LibrePodsIntents.Extras.MAC_ADDRESS)?.let(::MacAddress))
    }

    override fun onDestroy() {
        if (::serviceConnection.isInitialized) try {
            unbindService(serviceConnection)
            Log.d("MainActivity", "Unbound service")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error while unbinding service: $e")
        }
        if (::connectionStatusReceiver.isInitialized) try {
            unregisterReceiver(connectionStatusReceiver)
            Log.d("MainActivity", "Unregistered receiver")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error while unregistering receiver: $e")
        }
        super.onDestroy()
    }
}

@Composable
fun Main() {
    val context = LocalContext.current
    val librepodsService = remember { mutableStateOf<LibrePodsService?>(null) }

    val appDataRepository: AppDataRepository = (LocalContext.current.applicationContext as LibrePodsApplication).appDataRepository
    val appState by appDataRepository.state.collectAsState()

    LaunchedEffect(Unit) {
        if (BuildConfig.PLAY_BUILD) {
            val now = System.currentTimeMillis()
            val firstConn = appState.firstSuccessfulConnectionTime?: 0L

            val alreadyPrompted = appState.reviewPrompted

            val oneDay = 24.hours.inWholeMilliseconds

            if (
                firstConn != 0L &&
                !alreadyPrompted &&
                (now - firstConn) > oneDay
            ) {
                triggerReviewFlow(context as? Activity ?: return@LaunchedEffect)

                appDataRepository.updateState {
                    it.copy(reviewPrompted = true)
                }
            }
        }
    }

    val onboardingComplete = appState.hasCompletedOnboarding

    val currentVersion = BuildConfig.VERSION_NAME.removeSuffix("-debug").removeSuffix("-play")
    val lastVersionShown = appState.lastVersionShown

    val releaseNotesShown = lastVersionShown == currentVersion

    val devicesState = remember(librepodsService.value) {
        librepodsService.value?.devices ?: MutableStateFlow(emptyMap())
    }.collectAsState()

    DisposableEffect(onboardingComplete) {
        if (!onboardingComplete) {
            onDispose { }
        } else {
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    val binder = service as LibrePodsService.LocalBinder
                    librepodsService.value = binder.getService()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    librepodsService.value = null
                }
            }

            LibrePodsService.start(context)

            context.bindService(
                Intent(context, LibrePodsService::class.java),
                connection,
                Context.BIND_AUTO_CREATE
            )

            onDispose {
                try {
                    context.unbindService(connection)
                } catch(e: Exception) {
                    Log.w("Main", "Error while unbinding service: $e")
                }
            }
        }
    }

    fun bindService() {
        LibrePodsService.start(context)
        serviceConnection = object: ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val binder = service as LibrePodsService.LocalBinder
                val service = binder.getService()
                librepodsService.value = service
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                librepodsService.value = null
            }
        }

        context.bindService(
            Intent(context, LibrePodsService::class.java),
            serviceConnection,
            Context.BIND_AUTO_CREATE
        )
    }

    NavigationRoot(
        showReleaseNotes = !releaseNotesShown,
        updatesShown = {
            appDataRepository.updateState {
                it.copy(lastVersionShown = currentVersion)
            }
        },
        showOnboarding = !onboardingComplete,
        onboardingComplete = {
            appDataRepository.updateState {
                it.copy(hasCompletedOnboarding = true)
            }
            bindService()
        },
        devicesState = devicesState
    )
}

private fun triggerReviewFlow(activity: Activity) {
    val manager = ReviewManagerFactory.create(activity)
    val request = manager.requestReviewFlow()
    request.addOnCompleteListener { task ->
        if (task.isSuccessful) {
            val reviewInfo = task.result
            manager.launchReviewFlow(activity, reviewInfo)
        }
    }
}
