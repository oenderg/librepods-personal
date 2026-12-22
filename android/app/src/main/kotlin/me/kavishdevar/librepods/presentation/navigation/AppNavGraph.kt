package me.kavishdevar.librepods.presentation.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.Device
import me.kavishdevar.librepods.presentation.airpods.rememberAirPodsUiState
import me.kavishdevar.librepods.presentation.airpods.rememberNewAirPodsPage

@Composable
fun AppNavGraph(
    backStack: NavBackStack<Screen>,
    devicesState: State<Map<MacAddress, Device<*, *, *>>>,
    showReleaseNotes: Boolean = false,
    updatesShown: () -> Unit = {},
    onboardingComplete: () -> Unit = {},
) {
    val backRequests = remember { Channel<CompletableDeferred<Unit>>(Channel.BUFFERED) }

    val devices by devicesState
    val context = LocalContext.current

    val appDataRepository by lazy { (context.applicationContext as LibrePodsApplication).appDataRepository }
    val recordingRepository by lazy { (context.applicationContext as LibrePodsApplication).recordingRepository }
    val heartRateRepository by lazy { (context.applicationContext as LibrePodsApplication).heartRateRepository }

    val currentDevice: Device<*, *, *>? = devices[backStack.lastOrNull()?.let { (it as? DeviceScreen)?.macAddress }]

    val newAirPodsPage by rememberNewAirPodsPage()
    val airPodsUi = if (newAirPodsPage) rememberAirPodsUiState(backStack, backRequests, devicesState) else null

    LaunchedEffect(currentDevice) {
        val device = currentDevice as? AppleDevice ?: return@LaunchedEffect

        var wasConnected = false

        device.connectionState.collect { state ->
            when (state) {
                ConnectionState.CONNECTED -> {
                    wasConnected = true
                }

                ConnectionState.DISCONNECTED -> {
                    if (!wasConnected) return@collect

                    while (
                        backStack.size > 1 &&
                        backStack.lastOrNull() is DeviceScreen &&
                        // The new page stays open: it has its own Connect button
                        !(newAirPodsPage && backStack.lastOrNull() is Screen.AppleScreen)
                    ) {
                        val completed = CompletableDeferred<Unit>()
                        backRequests.send(completed)
                        completed.await()
                    }
                }

                else -> Unit
            }
        }
    }

    val appSettings by appDataRepository.settings.collectAsState()

    val sceneStrategy = remember(appSettings.swipeAnywhereForBack) {
        SwipeBackSceneStrategy<Screen>(
            enabled = appSettings.swipeAnywhereForBack,
            backRequests = backRequests,
            onDismiss = {
                if (backStack.size > 1) {
                    backStack.removeAt(backStack.lastIndex)
                }
            }
        )
    }

    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
        ) {
            NavDisplay(
                sharedTransitionScope = this,
                backStack = backStack,
                sceneStrategies = listOf(sceneStrategy),
                onBack = {
                    if (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                },
                entryProvider = { screen ->
                    NavEntry(screen) {
                        RenderScreenContent(
                            screen = screen,
                            backStack = backStack,
                            backRequests = backRequests,
                            devices = devices,
                            appDataRepository = appDataRepository,
                            recordingRepository = recordingRepository,
                            heartRateRepository = heartRateRepository,
                            showReleaseNotes = showReleaseNotes,
                            updatesShown = updatesShown,
                            onboardingComplete = onboardingComplete,
                            airPodsUi = airPodsUi
                        )
                    }
                },
                transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                popTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                predictivePopTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None }
            )
        }
    }
}
