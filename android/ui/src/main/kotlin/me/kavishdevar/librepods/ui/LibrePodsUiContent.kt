package me.kavishdevar.librepods.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.navigation3.CouiBackPreset
import com.itos.coui.navigation3.PredictiveBackNavDisplay
import com.itos.coui.topappbar.ProvideCouiTopAppBarBlur

/**
 * Whole content of the host's main activity: the three tabs, plus subpages when they open in-app.
 * [devices] is a function so that only the parts showing a device recompose when it changes.
 */
@Composable
fun LibrePodsMainScreen(
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
) {
    LibrePodsWindow(state, devices) { dark ->
        val pageColors = CouiPageDefaults.themeColors(dark)
        val homeContent by rememberUpdatedState<@Composable () -> Unit> {
            LibrePodsUiApp(state = state, devices = devices, actions = actions, dark = dark)
        }
        val subContent by rememberUpdatedState<@Composable (SubRoute) -> Unit> { route ->
            SubRouteHost(route = route, state = state, devices = devices, actions = actions, dark = dark)
        }
        val backStack: List<Any> = remember(state.inAppBackStack.toList()) {
            listOf<Any>("home") + state.inAppBackStack
        }
        val entries = rememberDecoratedNavEntries(
            backStack = backStack,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator<Any>()),
        ) { key ->
            NavEntry(key) {
                if (key == "home") homeContent() else subContent(key as SubRoute)
            }
        }
        val preset = when (state.pageTransitionStyle) {
            PageTransitionStyle.Horizontal -> CouiBackPreset.CHATGPT
            else -> CouiBackPreset.AOSP
        }
        PredictiveBackNavDisplay(
            entries = entries,
            preset = preset,
            backgroundColor = pageColors.background,
            contentColor = pageColors.title,
            onBack = { state.pop() },
        )
    }
}

/** The AirPods page on its own, for a host with its own navigation. Back calls [LibrePodsUiHost.closeSubPage]. */
@Composable
fun LibrePodsDevicePage(
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
) {
    LibrePodsWindow(state, devices) { dark ->
        DevicePage(state = state, devices = devices, actions = actions, dark = dark)
    }
}

/** Whole content of the activity that the host opens for [LibrePodsUiHost.openSubPage]. */
@Composable
fun LibrePodsSubPage(
    route: SubRoute,
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
) {
    LibrePodsWindow(state, devices) { dark ->
        SubRouteHost(route = route, state = state, devices = devices, actions = actions, dark = dark)
    }
}

@Composable
private fun LibrePodsWindow(
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    content: @Composable (dark: Boolean) -> Unit,
) {
    val currentDevices by rememberUpdatedState(devices)
    val settingScope = remember(state) { SettingScope(state) { currentDevices() } }
    LibrePodsAppTheme(state = state) { dark ->
        ProvideCouiTopAppBarBlur(useComposeBlur = false) {
            ProvideCouiMenuBackdrop(isolateContent = false) { windowSource ->
                CompositionLocalProvider(LocalSettingScope provides settingScope) {
                    Box(Modifier.fillMaxSize().then(windowSource)) {
                        content(dark)
                    }
                }
            }
        }
    }
}
