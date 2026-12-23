package me.kavishdevar.librepods.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
        val subContent by rememberUpdatedState<@Composable (OpenPage) -> Unit> { page ->
            PageOfOnePair(page = page, state = state, devices = devices, actions = actions, dark = dark)
        }
        val backStack: List<Any> = remember(state.inAppBackStack.toList()) {
            listOf<Any>("home") + state.inAppBackStack
        }
        val entries = rememberDecoratedNavEntries(
            backStack = backStack,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator<Any>()),
        ) { key ->
            NavEntry(key) {
                if (key == "home") homeContent() else subContent(key as OpenPage)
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
    page: OpenPage,
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
) {
    LibrePodsWindow(state, devices) { dark ->
        PageOfOnePair(page = page, state = state, devices = devices, actions = actions, dark = dark)
    }
}

/** Keeps a page on the pair it was opened for, whatever the AirPods tab shows meanwhile. */
@Composable
private fun PageOfOnePair(
    page: OpenPage,
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
    dark: Boolean,
) {
    val all by rememberUpdatedState(devices)
    val id = page.deviceId
    val own = remember(id) { derivedStateOf { if (id == null) all() else all().only(id) } }
    val scope = remember(state, own) { SettingScope(state) { own.value } }
    if (id != null) {
        // Unpaired. Right after a restart the list is still empty, so the pair has to have been there.
        val isPaired by remember(own) { derivedStateOf { own.value.devices.isNotEmpty() } }
        var wasPaired by remember { mutableStateOf(false) }
        LaunchedEffect(isPaired) {
            if (isPaired) wasPaired = true else if (wasPaired) state.closePagesOf(id)
        }
    }
    CompositionLocalProvider(LocalSettingScope provides scope) {
        SubRouteHost(route = page.route, state = state, devices = own::value, actions = actions, dark = dark)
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
