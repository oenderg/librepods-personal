package me.kavishdevar.librepods.presentation.design

import android.app.Activity
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.data.app.Design
import me.kavishdevar.librepods.data.app.NightTheme
import me.kavishdevar.librepods.presentation.utils.LocalDebugMode

/** The look of the old pages, as set in their appearance settings. */
@Composable
internal fun OldDesign(content: @Composable () -> Unit) {
    val appDataRepository = (LocalContext.current.applicationContext as LibrePodsApplication).appDataRepository
    val settings by appDataRepository.settings.collectAsState()

    val systemDarkTheme = isSystemInDarkTheme()

    val darkTheme = when (settings.nightMode) {
        NightTheme.Dark -> true
        NightTheme.Light -> false
        NightTheme.System -> systemDarkTheme
    }

    val view = LocalView.current
    val window = (view.context as Activity).window

    LaunchedEffect(darkTheme) {
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
    }

    LaunchedEffect(settings.swipeAnywhereForBack) {
        if (settings.useHighestRefreshRate) {
            val display = view.context.getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY)

            val highest = display.supportedModes
                .maxByOrNull { it.refreshRate }

            highest?.let {
                window.attributes = window.attributes.apply {
                    preferredRefreshRate = it.refreshRate
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalDebugMode provides settings.debugMode
    ) {
        LibrePodsTheme(
            design = Design(
                system = settings.designSystem,
                iconStyle = settings.iconStyle,
                blurTopBarInMaterial = settings.blurTopBarInMaterial,
                progressiveBlurEnabled = settings.progressiveBlurTopBar,
                hazePerformanceMode = settings.hazePerformanceMode,
                hazeBlurStyle = settings.hazeBlurStyle,
                colorStyle = settings.colorStyle,
                paletteStyle = settings.paletteStyle,
                overrideMaterialColor = settings.overrideMaterialColor,
                contrastLevel = settings.contrastLevel,
                amoledMode = settings.amoledMode
            ),
            accessibilitySettings = settings.accessibilitySettings,
            fontSettings = settings.fontSettings,
            darkTheme = darkTheme
        ) {
            content()
        }
    }
}
