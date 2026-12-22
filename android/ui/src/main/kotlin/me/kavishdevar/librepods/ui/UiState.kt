package me.kavishdevar.librepods.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.materialkolor.PaletteStyle

enum class MainTab(val index: Int, val label: String) {
    Devices(0, "Devices"),
    AirPods(1, "AirPods"),
    Settings(2, "Settings"),
}

enum class PressHoldAction(val label: String) {
    ListeningMode("Listening Mode"),
    Assistant("Voice Assistant"),
}

enum class PressGesture(val label: String) {
    PressOnce("Press Once"),
    PressTwice("Press Twice"),
}

enum class CameraRemoteAction(val label: String) {
    Off("Off"),
    PressOnce("Press Once"),
    PressAndHold("Press and Hold"),
}

enum class MicrophoneMode(val label: String, val shortLabel: String) {
    Automatic("Automatically Switch AirPods", "Automatic"),
    AlwaysLeft("Always Left AirPod", "Always Left"),
    AlwaysRight("Always Right AirPod", "Always Right"),
}

enum class PressSpeed(val label: String) { Default("Default"), Slower("Slower"), Slowest("Slowest") }
enum class PressDuration(val label: String) { Default("Default"), Shorter("Shorter"), Shortest("Shortest") }
enum class SwipeWait(val label: String) { Default("Default"), Longer("Longer"), Longest("Longest") }

enum class BleScanMode(val label: String, val description: String) {
    LowPower("Low Power", "Lowest battery impact; slower case-open detection"),
    Balanced("Balanced", "Good balance of battery usage and detection speed"),
    LowLatency("Low Latency", "Fastest detection at slightly higher battery use"),
}

enum class QsTileBehavior(val label: String, val shortLabel: String) {
    Dialog("Show listening mode dialog", "Mode dialog"),
    CycleAll("Cycle all modes", "Cycle all"),
    CycleSelected("Cycle selected modes", "Cycle selected"),
}

enum class DarkPillStyle(val key: String, val label: String) {
    White("white", "1 · White"),
    Blue("blue", "2 · Blue"),
    Gray("gray", "3 · Gray");

    companion object {
        fun fromKey(key: String?): DarkPillStyle = entries.firstOrNull { it.key == key } ?: Blue
    }
}

enum class IconPack(
    val key: String,
    val label: String,
    val description: String,
    val supportsOutlineFill: Boolean = false,
) {
    MaterialSymbols("material_symbols", "Material Symbols", "Rounded Material Symbols"),
    Keyline("keyline", "Keyline", "Keyline rounded 24×24 stroke & fill", supportsOutlineFill = true),
    Phosphor("phosphor", "Phosphor", "Phosphor regular & fill", supportsOutlineFill = true),
    Remix("remix", "Remix Icon", "Remix line & fill", supportsOutlineFill = true),
    MingCute("mingcute", "MingCute", "MingCute soft line & fill", supportsOutlineFill = true),
    IonIcons("ionicons", "IonIcons", "IonIcons iOS-aligned outline & fill", supportsOutlineFill = true),
    Tabler("tabler", "Tabler", "Tabler crisp outline & filled", supportsOutlineFill = true);

    companion object {
        fun fromKey(key: String?): IconPack = when (key) {
            "material", "material_symbols" -> MaterialSymbols
            else -> entries.firstOrNull { it.key == key } ?: MaterialSymbols
        }
    }
}

enum class AirPodsTabIconPose(val key: String, val label: String) {
    Pair("pair", "Pair"),
    Left("left", "Left"),
    Right("right", "Right"),
    Max("max", "Max"),
    Case("case", "Case");

    companion object {
        fun fromKey(key: String?): AirPodsTabIconPose =
            entries.firstOrNull { it.key == key } ?: Pair
    }
}

enum class AirPodsCaseTabIconStyle(
    val key: String,
    val label: String,
    val description: String,
) {
    C1("c1", "C1 · Pro 3", "No LED dot (Pro 3 / AirPods 4)"),
    C2("c2", "C2 · Pro 1/2", "With LED dot (Pro 1/2 / AirPods 3)");

    companion object {
        fun fromKey(key: String?): AirPodsCaseTabIconStyle =
            entries.firstOrNull { it.key == key } ?: C1
    }
}

enum class AirPodsMaxTabIconStyle(
    val key: String,
    val label: String,
    val description: String,
) {
    M4("m4", "M4 · Clean", "2px band + separated cushions (no canopy)"),
    M6("m6", "M6 · Canopy", "2px band + thick 2px canopy + separated cushions");

    companion object {
        fun fromKey(key: String?): AirPodsMaxTabIconStyle =
            entries.firstOrNull { it.key == key } ?: M6
    }
}

enum class SearchPlacement(val key: String, val label: String, val description: String) {
    BottomOrb("bottom_orb", "Navbar Orb", "Floating glass orb on the Settings tab"),
    TopRight("top_right", "Top Bar", "Fixed glass button in the top-right corner");

    companion object {
        fun fromKey(key: String?): SearchPlacement = when (key) {
            "top_right", "top_bar" -> TopRight
            else -> BottomOrb
        }
    }
}

enum class PageTransitionStyle(val key: String, val label: String) {
    System("system", "System"),
    Aosp("aosp", "AOSP"),
    Horizontal("horizontal", "Horizontal");

    companion object {
        fun fromKey(key: String?): PageTransitionStyle =
            entries.firstOrNull { it.key == key } ?: System
    }
}

enum class BadgeStyle(val key: String, val label: String) {
    Android("android", "Android"),
    CouiKit("coui_kit", "COUI-Kit"),
    Round("round", "Round"),
    None("none", "None");

    companion object {
        fun fromKey(key: String?): BadgeStyle =
            entries.firstOrNull { it.key == key } ?: CouiKit
    }
}

/**
 * Appearance settings, navigation and the feature settings that aren't connected to anything yet.
 * Devices are not in here: see [DevicesUiState].
 */
class LibrePodsUiState(
    private val prefs: SharedPreferences,
    internal val host: LibrePodsUiHost,
) {
    // Startup tab remembers last open between Devices (0) and AirPods (1)
    private val initialMainTab = when (prefs.getInt("last_main_tab", MainTab.AirPods.index)) {
        MainTab.Devices.index -> MainTab.Devices
        else -> MainTab.AirPods
    }

    var lastMainTab by mutableStateOf(initialMainTab)
        private set

    var currentTab by mutableStateOf(initialMainTab)
        private set

    fun selectTab(tab: MainTab) {
        currentTab = tab
        if (tab == MainTab.Devices || tab == MainTab.AirPods) {
            lastMainTab = tab
            prefs.edit().putInt("last_main_tab", tab.index).apply()
        }
    }

    // In-app Nav3 back stack used when pageTransitionStyle is AOSP or Horizontal (PredictiveBackNavDisplay)
    val inAppBackStack = mutableStateListOf<SubRoute>()

    var pageTransitionStyle by mutableStateOf(
        PageTransitionStyle.fromKey(prefs.getString("page_transition_style", null)),
    )
        private set

    fun selectPageTransitionStyle(style: PageTransitionStyle) {
        pageTransitionStyle = style
        prefs.edit().putString("page_transition_style", style.key).apply()
    }

    var contourGlow by mutableStateOf(prefs.getBoolean("contour_glow", true))
        private set

    fun updateContourGlow(enabled: Boolean) {
        contourGlow = enabled
        prefs.edit().putBoolean("contour_glow", enabled).apply()
    }

    var predictiveBack by mutableStateOf(prefs.getBoolean("predictive_back", true))
        private set

    fun updatePredictiveBack(enabled: Boolean, context: Context) {
        predictiveBack = enabled
        prefs.edit().putBoolean("predictive_back", enabled).apply()
        host.applyPredictiveBack(context, enabled)
    }

    var showDeviceTileCard by mutableStateOf(prefs.getBoolean("show_device_tile_card", true))
        private set

    fun updateShowDeviceTileCard(enabled: Boolean) {
        showDeviceTileCard = enabled
        prefs.edit().putBoolean("show_device_tile_card", enabled).apply()
    }

    var usePodBatteryIcons by mutableStateOf(prefs.getBoolean("use_pod_battery_icons", true))
        private set

    fun updateUsePodBatteryIcons(enabled: Boolean) {
        usePodBatteryIcons = enabled
        prefs.edit().putBoolean("use_pod_battery_icons", enabled).apply()
    }

    // Subpage navigation: System uses the host's subpage activity; AOSP / Horizontal use COUI-Kit PredictiveBackNavDisplay
    fun push(route: SubRoute) {
        if (pageTransitionStyle == PageTransitionStyle.System || host.isSubPageInFront) {
            host.openSubPage(route)
        } else if (inAppBackStack.lastOrNull() != route) {
            inAppBackStack.add(route)
        }
    }

    fun pop(): Boolean {
        if (host.closeSubPage()) return true
        if (inAppBackStack.isNotEmpty()) {
            inAppBackStack.removeAt(inAppBackStack.lastIndex)
            return true
        }
        return false
    }

    // Theme & prototype controls
    private val savedThemeKey: String? = prefs.getString("theme_color_mode", null)

    private val initialColorMode: ThemeColorMode = when {
        savedThemeKey != null -> ThemeColorMode.fromKey(savedThemeKey)
        prefs.contains("dark_mode") ->
            if (prefs.getBoolean("dark_mode", true)) ThemeColorMode.Dark else ThemeColorMode.Light
        else -> ThemeColorMode.System
    }

    private val initialDarkStyle: DarkThemeStyle = run {
        val savedStyle = prefs.getString("dark_theme_style", null)
        when {
            savedStyle != null -> DarkThemeStyle.fromKey(savedStyle)
            else -> DarkThemeStyle.Amoled
        }
    }

    var themeColorMode by mutableStateOf(initialColorMode)
        private set

    fun selectThemeColorMode(mode: ThemeColorMode) {
        themeColorMode = mode
        prefs.edit().putString("theme_color_mode", mode.key).apply()
    }

    var darkThemeStyle by mutableStateOf(initialDarkStyle)
        private set

    fun selectDarkThemeStyle(style: DarkThemeStyle) {
        darkThemeStyle = style
        prefs.edit().putString("dark_theme_style", style.key).apply()
    }

    fun toggleQuickDarkLight(currentlyDark: Boolean) {
        selectThemeColorMode(if (currentlyDark) ThemeColorMode.Light else ThemeColorMode.Dark)
    }

    var followMaterialColors by mutableStateOf(prefs.getBoolean("follow_material_colors", false))
        private set

    fun updateFollowMaterialColors(enabled: Boolean) {
        followMaterialColors = enabled
        prefs.edit().putBoolean("follow_material_colors", enabled).apply()
    }

    var dynamicColor by mutableStateOf(prefs.getBoolean("dynamic_color", true))
        private set

    fun updateDynamicColor(enabled: Boolean) {
        dynamicColor = enabled
        if (enabled) {
            seedColorArgb = 0
            prefs.edit().putInt("seed_color_argb", 0).apply()
        }
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
    }

    var seedColorArgb by mutableIntStateOf(prefs.getInt("seed_color_argb", 0))
        private set

    fun selectSeedColor(argb: Int) {
        seedColorArgb = argb
        dynamicColor = false
        prefs.edit()
            .putInt("seed_color_argb", argb)
            .putBoolean("dynamic_color", false)
            .apply()
    }

    var paletteStyle: PaletteStyle by mutableStateOf(
        PaletteStyles.firstOrNull {
            it.name == prefs.getString("palette_style", PaletteStyle.TonalSpot.name)
        } ?: PaletteStyle.TonalSpot,
    )
        private set

    fun selectPaletteStyle(style: PaletteStyle) {
        paletteStyle = style
        prefs.edit().putString("palette_style", style.name).apply()
    }

    var pageScale by mutableFloatStateOf(
        prefs.getFloat("page_scale", 1.0f).coerceIn(PageScaleMin, PageScaleMax),
    )
        private set

    fun updatePageScale(scale: Float) {
        val clamped = scale.coerceIn(PageScaleMin, PageScaleMax)
        pageScale = clamped
        prefs.edit().putFloat("page_scale", clamped).apply()
    }

    var colorfulBadges by mutableStateOf(prefs.getBoolean("colorful_badges", true))
        private set

    fun updateColorfulBadges(enabled: Boolean) {
        colorfulBadges = enabled
        prefs.edit().putBoolean("colorful_badges", enabled).apply()
    }

    var badgeStyle by mutableStateOf(BadgeStyle.fromKey(prefs.getString("badge_style", null)))
        private set

    fun selectBadgeStyle(style: BadgeStyle) {
        badgeStyle = style
        prefs.edit().putString("badge_style", style.key).apply()
    }

    fun resetThemeSettings() {
        selectThemeColorMode(ThemeColorMode.System)
        selectDarkThemeStyle(DarkThemeStyle.Amoled)
        updateFollowMaterialColors(false)
        updateDynamicColor(true)
        selectPaletteStyle(PaletteStyle.TonalSpot)
        updatePageScale(1.0f)
        updateColorfulBadges(true)
        selectBadgeStyle(BadgeStyle.CouiKit)
    }

    var selectedHeroConcept by mutableIntStateOf(prefs.getInt("hero_concept", 0))
        private set

    fun selectHeroConcept(index: Int) {
        selectedHeroConcept = index
        prefs.edit().putInt("hero_concept", index).apply()
    }

    var showHeroSwitcher by mutableStateOf(prefs.getBoolean("show_hero_switcher", false))
        private set

    fun updateShowHeroSwitcher(enabled: Boolean) {
        showHeroSwitcher = enabled
        prefs.edit().putBoolean("show_hero_switcher", enabled).apply()
    }

    var showHeroCard by mutableStateOf(prefs.getBoolean("show_hero_card", false))
        private set

    fun updateShowHeroCard(enabled: Boolean) {
        showHeroCard = enabled
        prefs.edit().putBoolean("show_hero_card", enabled).apply()
    }

    var springOverscroll by mutableStateOf(prefs.getBoolean("spring_overscroll", false))
        private set

    fun updateSpringOverscroll(enabled: Boolean) {
        springOverscroll = enabled
        prefs.edit().putBoolean("spring_overscroll", enabled).apply()
    }

    var useNativeSelectors by mutableStateOf(true)
        private set

    fun setNativeSelectors(enabled: Boolean) {
        useNativeSelectors = enabled
        prefs.edit().putBoolean("use_native_selectors", enabled).apply()
    }

    var showVolumeSlider by mutableStateOf(prefs.getBoolean("show_volume_slider", true))
        private set

    fun updateShowVolumeSlider(enabled: Boolean) {
        showVolumeSlider = enabled
        prefs.edit().putBoolean("show_volume_slider", enabled).apply()
    }

    val darkPillStyle: DarkPillStyle = DarkPillStyle.Blue

    var searchPlacement by mutableStateOf(SearchPlacement.fromKey(prefs.getString("search_placement", null)))
        private set

    fun selectSearchPlacement(placement: SearchPlacement) {
        searchPlacement = placement
        prefs.edit().putString("search_placement", placement.key).apply()
    }

    // App-wide search target highlight state (scrolls to & pulses the target row on arrival)
    var highlightedRowKey by mutableStateOf<String?>(null)
        private set
    var highlightNonce by mutableIntStateOf(0)
        private set

    fun requestHighlight(key: String?) {
        highlightedRowKey = key
        if (key != null) highlightNonce++
    }

    fun clearHighlight(key: String) {
        if (highlightedRowKey == key) {
            highlightedRowKey = null
        }
    }

    var iconPack by mutableStateOf(
        prefs.getString("icon_pack", null)?.let(IconPack::fromKey) ?: IconPack.MaterialSymbols,
    )
        private set

    fun selectIconPack(pack: IconPack) {
        iconPack = pack
        prefs.edit().putString("icon_pack", pack.key).apply()
    }

    var iconPackFilled by mutableStateOf(prefs.getBoolean("icon_pack_filled", true))
        private set

    fun toggleIconPackFilled(filled: Boolean) {
        iconPackFilled = filled
        prefs.edit().putBoolean("icon_pack_filled", filled).apply()
    }

    var tablerAirPodsSolidTips by mutableStateOf(prefs.getBoolean("tabler_airpods_solid_tips", false))
        private set

    fun toggleTablerAirPodsSolidTips(solid: Boolean) {
        tablerAirPodsSolidTips = solid
        prefs.edit().putBoolean("tabler_airpods_solid_tips", solid).apply()
    }

    var airPodsTabIconPose by mutableStateOf(
        AirPodsTabIconPose.fromKey(prefs.getString("airpods_tab_icon_pose", null)),
    )
        private set

    fun selectAirPodsTabIconPose(pose: AirPodsTabIconPose) {
        airPodsTabIconPose = pose
        prefs.edit().putString("airpods_tab_icon_pose", pose.key).apply()
    }

    var airPodsMaxTabIconStyle by mutableStateOf(
        AirPodsMaxTabIconStyle.fromKey(prefs.getString("airpods_max_tab_icon_style", null)),
    )
        private set

    fun selectAirPodsMaxTabIconStyle(style: AirPodsMaxTabIconStyle) {
        airPodsMaxTabIconStyle = style
        prefs.edit().putString("airpods_max_tab_icon_style", style.key).apply()
    }

    var airPodsCaseTabIconStyle by mutableStateOf(
        AirPodsCaseTabIconStyle.fromKey(prefs.getString("airpods_case_tab_icon_style", null)),
    )
        private set

    fun selectAirPodsCaseTabIconStyle(style: AirPodsCaseTabIconStyle) {
        airPodsCaseTabIconStyle = style
        prefs.edit().putString("airpods_case_tab_icon_style", style.key).apply()
    }

    var alwaysCustomAirPodsTabIcon by mutableStateOf(
        prefs.getBoolean("always_custom_airpods_tab_icon", false),
    )
        private set

    fun toggleAlwaysCustomAirPodsTabIcon(enabled: Boolean) {
        alwaysCustomAirPodsTabIcon = enabled
        prefs.edit().putBoolean("always_custom_airpods_tab_icon", enabled).apply()
    }

    var alwaysCustomDevicesTabIcon by mutableStateOf(
        prefs.getBoolean("always_custom_devices_tab_icon", true),
    )
        private set

    fun toggleAlwaysCustomDevicesTabIcon(enabled: Boolean) {
        alwaysCustomDevicesTabIcon = enabled
        prefs.edit().putBoolean("always_custom_devices_tab_icon", enabled).apply()
    }

    var hideNavBarTitles by mutableStateOf(
        prefs.getBoolean("hide_nav_bar_titles", false),
    )
        private set

    fun toggleHideNavBarTitles(hidden: Boolean) {
        hideNavBarTitles = hidden
        prefs.edit().putBoolean("hide_nav_bar_titles", hidden).apply()
    }

    // Not connected to anything yet: the values below are placeholders and are lost on restart
    var mediaVolume by mutableFloatStateOf(0.58f)

    // Audio & Routing (IMG_0334)
    var personalizedVolume by mutableStateOf(false)
    var conversationAwareness by mutableStateOf(true)
    var automaticEarDetection by mutableStateOf(true)
    var smartRoutingMode by mutableStateOf("Automatically")
    var smartRoutingHoldBootReconnect by mutableStateOf(true)
    var smartRoutingPhoneCalls by mutableStateOf(true)
    var smartRoutingMediaAudio by mutableStateOf(true)
    var microphoneMode by mutableStateOf(MicrophoneMode.Automatic)
    var hiResMicEnabled by mutableStateOf(true)
    var hiResMicOnlyBtApps by mutableStateOf(true)
    var pauseWhenFallingAsleep by mutableStateOf(true)
    var chargingCaseSounds by mutableStateOf(true)

    // Equalizer (IMG_0338)
    var eqCustomEnabled by mutableStateOf(false)
    var eqLow by mutableFloatStateOf(0.5f)
    var eqMid by mutableFloatStateOf(0.5f)
    var eqHigh by mutableFloatStateOf(0.5f)

    // Hearing Health (IMG_0335–0337, IMG_0358–0359)
    var loudSoundReduction by mutableStateOf(true)
    var en352ProtectionEnabled by mutableStateOf(false)
    var hearingAssistanceEnabled by mutableStateOf(false)
    var transparencyAmplification by mutableFloatStateOf(0.45f)
    var transparencyBalance by mutableFloatStateOf(0.5f)
    var transparencyTone by mutableFloatStateOf(0.5f)
    var transparencyAmbientReduction by mutableFloatStateOf(0.3f)

    // Controls & Gestures (IMG_0340–0344)
    var leftPressHoldAction by mutableStateOf(PressHoldAction.ListeningMode)
    var rightPressHoldAction by mutableStateOf(PressHoldAction.ListeningMode)
    val leftCycleModes = mutableStateListOf(ListeningMode.Adaptive, ListeningMode.NoiseCancellation)
    val rightCycleModes = mutableStateListOf(ListeningMode.Transparency, ListeningMode.Adaptive, ListeningMode.NoiseCancellation)
    var muteUnmuteGesture by mutableStateOf(PressGesture.PressOnce)
    var endCallGesture by mutableStateOf(PressGesture.PressTwice)
    var headGesturesEnabled by mutableStateOf(false)
    var cameraRemoteAction by mutableStateOf(CameraRemoteAction.PressOnce)

    // Accessibility (IMG_0345–0346)
    var pressSpeed by mutableStateOf(PressSpeed.Default)
    var pressDuration by mutableStateOf(PressDuration.Default)
    var oneAirPodAnc by mutableStateOf(true)
    var toneVolume by mutableFloatStateOf(0.38f)
    var volumeSwipeEnabled by mutableStateOf(true)
    var volumeSwipeWait by mutableStateOf(SwipeWait.Longer)

    // Battery & Privacy (IMG_0347, IMG_0349)
    var optimizedChargeLimit by mutableStateOf(true)
    var chargingNotifications by mutableStateOf(true)
    var heartRateSensorEnabled by mutableStateOf(true)

    // App Settings (Tab 3)
    var notificationModeButtons by mutableStateOf(true)
    var takeoverNonMediaSession by mutableStateOf(false)
    var qsTileBehavior by mutableStateOf(QsTileBehavior.Dialog)
    val qsTileCycleModes = mutableStateListOf(ListeningMode.Transparency, ListeningMode.Adaptive, ListeningMode.NoiseCancellation)
    var dynamicIslandEnabled by mutableStateOf(false)
    var liveUpdateChipEnabled by mutableStateOf(true)
    var proximityCardEnabled by mutableStateOf(true)
    var actAsAppleDevice by mutableStateOf(true)
    var debugMode by mutableStateOf(false)
    var bleScanMode by mutableStateOf(BleScanMode.Balanced)
    var bleReportDelayMs by mutableIntStateOf(250)
}
