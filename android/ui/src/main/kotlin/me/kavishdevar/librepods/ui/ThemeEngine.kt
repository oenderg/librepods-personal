package me.kavishdevar.librepods.ui

import android.app.Activity
import android.os.Build
import android.util.LruCache
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import com.itos.coui.material3.enhanceHctColor
import com.itos.coui.theme.CouiColorScheme
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.theme.CouiPresets
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.CouiTypography
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.material3.dynamicColorScheme

internal const val PageScaleMin = 0.8f
internal const val PageScaleMax = 1.1f

/** Fallback seed when Dynamic Color is off and no preset swatch is chosen. */
internal val DefaultThemeSeedColor = Color(0xFF0A84FF)

/** 15 curated seed swatches (matching LuckyTool's palette picker). */
internal val ThemeSeedColorOptions = listOf(
    0xFFF44336.toInt(),
    0xFFE91E63.toInt(),
    0xFF9C27B0.toInt(),
    0xFF673AB7.toInt(),
    0xFF3F51B5.toInt(),
    0xFF2196F3.toInt(),
    0xFF00BCD4.toInt(),
    0xFF009688.toInt(),
    0xFF4FAF50.toInt(),
    0xFFFFEB3B.toInt(),
    0xFFFFC107.toInt(),
    0xFFFF9800.toInt(),
    0xFF795548.toInt(),
    0xFF607D8F.toInt(),
    0xFFFF9CA8.toInt(),
)

enum class ThemeColorMode(val key: String, @param:StringRes val label: Int) {
    System("system", R.string.lpui_theme_system),
    Light("light", R.string.lpui_theme_light),
    Dark("dark", R.string.lpui_theme_dark);

    @Composable
    fun resolveDark(): Boolean = when (this) {
        System -> isSystemInDarkTheme()
        Light -> false
        Dark -> true
    }

    companion object {
        fun fromKey(key: String?): ThemeColorMode = when (key) {
            "dark_amoled" -> Dark
            else -> entries.firstOrNull { it.key == key } ?: System
        }
    }
}

enum class DarkThemeStyle(val key: String, @param:StringRes val label: Int) {
    Gentle("gentle", R.string.lpui_dark_style_gentle),
    Medium("medium", R.string.lpui_dark_style_medium),
    Amoled("amoled", R.string.lpui_amoled);

    companion object {
        fun fromKey(key: String?): DarkThemeStyle = when (key) {
            "default", "medium" -> Medium
            else -> entries.firstOrNull { it.key == key } ?: Amoled
        }
    }
}

/** The styles offered in Appearance; saved by name. */
internal val PaletteStyles: List<PaletteStyle> = listOf(
    PaletteStyle.TonalSpot,
    PaletteStyle.Neutral,
    PaletteStyle.Vibrant,
    PaletteStyle.Expressive,
    PaletteStyle.Rainbow,
    PaletteStyle.FruitSalad,
    PaletteStyle.Monochrome,
    PaletteStyle.Fidelity,
    PaletteStyle.Content,
)

@get:StringRes
internal val PaletteStyle.label: Int
    get() = when (this) {
        PaletteStyle.TonalSpot -> R.string.lpui_palette_tonal_spot
        PaletteStyle.Neutral -> R.string.lpui_palette_neutral
        PaletteStyle.Vibrant -> R.string.lpui_palette_vibrant
        PaletteStyle.Expressive -> R.string.lpui_palette_expressive
        PaletteStyle.Rainbow -> R.string.lpui_palette_rainbow
        PaletteStyle.FruitSalad -> R.string.lpui_palette_fruit_salad
        PaletteStyle.Monochrome -> R.string.lpui_palette_monochrome
        PaletteStyle.Fidelity -> R.string.lpui_palette_fidelity
        PaletteStyle.Content -> R.string.lpui_palette_content
        else -> error("$name is not offered")
    }

private val PaletteStyle.supportsSpec2025: Boolean
    get() = this == PaletteStyle.TonalSpot ||
        this == PaletteStyle.Neutral ||
        this == PaletteStyle.Vibrant ||
        this == PaletteStyle.Expressive

private fun PaletteStyle.effectiveColorSpec(): ColorSpec.SpecVersion =
    if (supportsSpec2025) ColorSpec.SpecVersion.SPEC_2025 else ColorSpec.SpecVersion.SPEC_2021

internal fun ColorScheme.withAmoledBackground(amoled: Boolean): ColorScheme =
    if (!amoled) {
        this
    } else {
        copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainer = Color.Black,
            surfaceContainerHigh = Color.Black,
            surfaceContainerHighest = Color.Black,
        )
    }

@Composable
internal fun rememberMaterialSeedColor(
    dynamicColor: Boolean,
    seedColorArgb: Int,
): Color {
    val dynamicAvailable = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return remember(dynamicAvailable, seedColorArgb) {
        when {
            dynamicAvailable -> Color.Unspecified
            seedColorArgb != 0 -> Color(seedColorArgb)
            else -> DefaultThemeSeedColor
        }
    }
}

@Composable
internal fun rememberGeneratedMaterialScheme(
    seedColor: Color,
    isDark: Boolean,
    isAmoled: Boolean,
    style: PaletteStyle,
): ColorScheme {
    val context = LocalContext.current
    val resolvedSeed = if (seedColor == Color.Unspecified && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
    } else if (seedColor == Color.Unspecified) {
        DefaultThemeSeedColor
    } else {
        seedColor
    }
    return remember(resolvedSeed, isDark, isAmoled, style) {
        generatedMaterialScheme(GeneratedSchemeKey(resolvedSeed, isDark, isAmoled, style))
    }
}

private data class GeneratedSchemeKey(
    val seedColor: Color,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val style: PaletteStyle,
)

/** Enough for the seed colors of a few themes. */
private val generatedSchemes = LruCache<GeneratedSchemeKey, ColorScheme>(64)

/** Kept, because a scheme takes long to calculate and every page needs one, plus one for each seed color on show. */
private fun generatedMaterialScheme(key: GeneratedSchemeKey): ColorScheme =
    generatedSchemes[key] ?: dynamicColorScheme(
        seedColor = key.seedColor,
        isDark = key.isDark,
        isAmoled = key.isAmoled,
        style = key.style,
        specVersion = key.style.effectiveColorSpec(),
    ).withAmoledBackground(key.isAmoled).also { generatedSchemes.put(key, it) }

@Composable
private fun ColorScheme.animateAsState(): ColorScheme {
    @Composable
    fun anim(color: Color): Color = animateColorAsState(
        targetValue = color,
        animationSpec = spring(),
        label = "themeColorAnim",
    ).value

    return copy(
        primary = anim(primary),
        onPrimary = anim(onPrimary),
        primaryContainer = anim(primaryContainer),
        onPrimaryContainer = anim(onPrimaryContainer),
        inversePrimary = anim(inversePrimary),
        secondary = anim(secondary),
        onSecondary = anim(onSecondary),
        secondaryContainer = anim(secondaryContainer),
        onSecondaryContainer = anim(onSecondaryContainer),
        tertiary = anim(tertiary),
        onTertiary = anim(onTertiary),
        tertiaryContainer = anim(tertiaryContainer),
        onTertiaryContainer = anim(onTertiaryContainer),
        background = anim(background),
        onBackground = anim(onBackground),
        surface = anim(surface),
        onSurface = anim(onSurface),
        surfaceVariant = anim(surfaceVariant),
        onSurfaceVariant = anim(onSurfaceVariant),
        outline = anim(outline),
        outlineVariant = anim(outlineVariant),
        surfaceBright = anim(surfaceBright),
        surfaceDim = anim(surfaceDim),
        surfaceContainerLowest = anim(surfaceContainerLowest),
        surfaceContainerLow = anim(surfaceContainerLow),
        surfaceContainer = anim(surfaceContainer),
        surfaceContainerHigh = anim(surfaceContainerHigh),
        surfaceContainerHighest = anim(surfaceContainerHighest),
    )
}

/**
 * Native COUI preset color scheme:
 * - Light: soft gray page background + crisp white cards
 * - Dark Gentle: softer elevated dark gray (`#242426`) + elevated cards (`#313134`)
 * - Dark Default: standard dark gray (`#1E1E1E`) + translucent cards
 * - Dark AMOLED: pure `#000000` background + translucent cards
 */
internal fun couiPresetColorScheme(
    dark: Boolean,
    darkStyle: DarkThemeStyle,
): CouiColorScheme = when {
    !dark -> CouiPresets.Light
    darkStyle == DarkThemeStyle.Amoled -> CouiPresets.Dark
    darkStyle == DarkThemeStyle.Gentle -> {
        val card = Color(0xFF313134)
        CouiPresets.Dark.copy(
            background = Color(0xFF242426),
            surface = card,
            container = card,
            card = card,
            menuSurface = Color(0xFF3B3B3F),
        )
    }
    else -> CouiPresets.Dark.copy(background = CouiPresets.Dark.surface)
}

/**
 * Maps an M3 [ColorScheme] onto [CouiColorScheme] using distinct container tiers so grouped
 * cards remain cleanly separated from the page background (avoiding CouiMaterial3Style's flat
 * background == card issue), plus HCT tone-normalized [controlAccent] so solid controls with
 * white text/icons (primary buttons, switches, sliders, dark mode pill) always remain readable
 * even on yellow or pastel Material You wallpapers.
 */
internal fun couiColorSchemeFromMaterial(
    colors: ColorScheme,
    dark: Boolean,
    darkStyle: DarkThemeStyle,
): CouiColorScheme {
    val accent = colors.primary
    val controlAccent = enhanceHctColor(accent, tone = if (dark) 49.0 else 45.0)
    val amoled = dark && darkStyle == DarkThemeStyle.Amoled
    val gentle = dark && darkStyle == DarkThemeStyle.Gentle
    val card = when {
        amoled -> Color.White.copy(alpha = 0.10f)
        gentle -> colors.surfaceContainerHighest
        dark -> colors.surfaceContainerHigh
        else -> colors.surfaceContainerLow
    }
    val checkboxAccent = if (dark) colors.inversePrimary else controlAccent
    return CouiColorScheme(
        accent = accent,
        onAccent = colors.onPrimary,
        surface = card,
        container = card,
        onSurface = colors.onSurface,
        onSurfaceVariant = colors.onSurfaceVariant,
        outlineVariant = colors.outlineVariant,
        accentOnSurface = accent,
        menuSurface = when {
            amoled -> Color.White.copy(alpha = 0.14f)
            gentle -> lerp(colors.surfaceContainerHighest, Color.White, 0.06f)
            dark -> colors.surfaceContainerHighest
            else -> colors.surfaceContainerHigh
        },
        checkboxAccent = checkboxAccent,
        menuCheckboxAccent = checkboxAccent,
        background = when {
            amoled -> Color.Black
            gentle -> colors.surfaceContainer
            dark -> colors.surfaceContainerLow
            else -> colors.surfaceContainer
        },
        card = card,
        controlAccentOverride = controlAccent,
    )
}

internal fun couiToMaterialColorScheme(colors: CouiColorScheme, dark: Boolean): ColorScheme {
    val accentContainer = lerp(colors.surface, colors.accent, if (dark) 0.24f else 0.12f)
    val onAccentContainer = if (dark) colors.onSurface else colors.accent
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        inversePrimary = colors.accentOnSurface,
        secondary = colors.accent,
        onSecondary = colors.onAccent,
        secondaryContainer = accentContainer,
        onSecondaryContainer = onAccentContainer,
        background = colors.background,
        onBackground = colors.onSurface,
        surface = colors.card,
        onSurface = colors.onSurface,
        surfaceVariant = colors.container,
        onSurfaceVariant = colors.onSurfaceVariant,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = colors.background,
        surfaceContainerLow = colors.card,
        surfaceContainer = colors.card,
        surfaceContainerHigh = colors.menuSurface,
        surfaceContainerHighest = colors.menuSurface,
        surfaceBright = colors.card,
        surfaceDim = colors.background,
        outline = colors.onSurfaceVariant,
        outlineVariant = colors.outlineVariant,
    )
}

internal val LocalFollowMaterialColors = staticCompositionLocalOf { false }
internal val LocalColorfulBadges = staticCompositionLocalOf { true }
internal val LocalBadgeStyle = staticCompositionLocalOf { BadgeStyle.Round }
internal val LocalSpringOverscroll = staticCompositionLocalOf { false }

private val DefaultShapes = Shapes()
private val DefaultTypography = Typography()

/**
 * Unified root theme wrapper shared by [LibrePodsMainScreen] and [LibrePodsSubPage].
 * - Resolves System / Light / Dark / Dark AMOLED
 * - Applies optional Material You / seed-color theming mapped onto COUI-Kit
 * - Applies Page Scale (`0.8f..1.1f`) via [LocalDensity] while leaving system `fontScale` intact
 * - Syncs status/navigation bar icon appearance cleanly
 */
@Composable
internal fun LibrePodsAppTheme(
    state: LibrePodsUiState,
    content: @Composable (dark: Boolean) -> Unit,
) {
    val dark = state.themeColorMode.resolveDark()
    val darkStyle = state.darkThemeStyle
    val amoled = dark && darkStyle == DarkThemeStyle.Amoled
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    val couiColors = if (state.followMaterialColors) {
        val seed = rememberMaterialSeedColor(
            dynamicColor = state.dynamicColor,
            seedColorArgb = state.seedColorArgb,
        )
        val materialColors = rememberGeneratedMaterialScheme(
            seedColor = seed,
            isDark = dark,
            isAmoled = amoled,
            style = state.paletteStyle,
        ).animateAsState()
        couiColorSchemeFromMaterial(materialColors, dark = dark, darkStyle = darkStyle)
    } else {
        couiPresetColorScheme(dark = dark, darkStyle = darkStyle)
    }

    val materialScheme = remember(couiColors, dark) {
        couiToMaterialColorScheme(couiColors, dark)
    }

    val systemDensity = LocalDensity.current
    val scaledDensity = remember(systemDensity, state.pageScale) {
        Density(
            density = systemDensity.density * state.pageScale,
            fontScale = systemDensity.fontScale,
        )
    }

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalIconPack provides state.iconPack,
        LocalIconPackFilled provides state.iconPackFilled,
        LocalTablerAirPodsSolidTips provides state.tablerAirPodsSolidTips,
        LocalAirPodsTabIconPose provides state.airPodsTabIconPose,
        LocalAirPodsMaxTabIconStyle provides state.airPodsMaxTabIconStyle,
        LocalAirPodsCaseTabIconStyle provides state.airPodsCaseTabIconStyle,
        LocalAlwaysCustomAirPodsTabIcon provides state.alwaysCustomAirPodsTabIcon,
        LocalAlwaysCustomDevicesTabIcon provides state.alwaysCustomDevicesTabIcon,
        LocalFollowMaterialColors provides state.followMaterialColors,
        LocalColorfulBadges provides state.colorfulBadges,
        LocalBadgeStyle provides state.badgeStyle,
        LocalSpringOverscroll provides state.springOverscroll,
        LocalCouiContourGlowEnabled provides state.contourGlow,
    ) {
        // Explicit, or fonts and shapes would come from the theme of the app around this one
        MaterialTheme(colorScheme = materialScheme, shapes = DefaultShapes, typography = DefaultTypography) {
            CouiTheme(
                darkTheme = dark,
                colorScheme = couiColors,
                typography = CouiTypography(),
                materialTint = if (state.followMaterialColors) couiColors.card else Color.Transparent,
            ) {
                CompositionLocalProvider(
                    LocalContentColor provides couiColors.onSurface,
                ) {
                    content(dark)
                }
            }
        }
    }
}
