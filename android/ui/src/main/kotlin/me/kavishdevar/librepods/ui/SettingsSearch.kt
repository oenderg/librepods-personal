package me.kavishdevar.librepods.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Scaffold
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.TopAppBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class SearchEntry(
    val key: String,
    val title: String,
    val breadcrumb: String,
    val keywords: List<String> = emptyList(),
    val targetTab: MainTab? = null,
    val targetRoute: SubRoute? = null,
    val highlightRowKey: String? = key,
    val requiresConnection: Boolean = false,
)

private val AppSearchIndex: List<SearchEntry> = listOf(
    // AirPods root controls
    SearchEntry(
        key = "listening_mode",
        title = "Listening Mode",
        breadcrumb = "AirPods",
        keywords = listOf("anc", "noise cancellation", "transparency", "adaptive", "off"),
        targetTab = MainTab.AirPods,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "conversation_awareness",
        title = "Conversation Awareness",
        breadcrumb = "AirPods",
        keywords = listOf("convo", "speech", "voice", "talk", "speaking", "lower volume"),
        targetTab = MainTab.AirPods,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "media_volume",
        title = "Media Volume",
        breadcrumb = "AirPods",
        keywords = listOf("volume", "slider", "loudness"),
        targetTab = MainTab.AirPods,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "device_name",
        title = "Name",
        breadcrumb = "AirPods › About",
        keywords = listOf("rename", "device name", "airpods name"),
        targetTab = MainTab.AirPods,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "serial_number",
        title = "Serial Number",
        breadcrumb = "AirPods › About",
        keywords = listOf("sn", "serial", "model", "copy", "about"),
        targetTab = MainTab.AirPods,
    ),
    SearchEntry(
        key = "firmware_version",
        title = "Version",
        breadcrumb = "AirPods › About",
        keywords = listOf("firmware", "case firmware", "aacp", "l2cap", "model number"),
        targetTab = MainTab.AirPods,
    ),

    // Audio & Routing
    SearchEntry(
        key = "audio_and_routing",
        title = "Audio & Routing",
        breadcrumb = "AirPods",
        keywords = listOf("sound", "routing", "adaptive audio"),
        targetRoute = SubRoute.AudioAndRouting,
        highlightRowKey = null,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "personalized_volume",
        title = "Personalized Volume",
        breadcrumb = "AirPods › Audio & Routing",
        keywords = listOf("adaptive volume", "environment", "auto volume"),
        targetRoute = SubRoute.AudioAndRouting,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "automatic_ear_detection",
        title = "Automatic Ear Detection",
        breadcrumb = "AirPods › Audio & Routing",
        keywords = listOf("in ear", "ear sensor", "auto pause", "wear detection"),
        targetRoute = SubRoute.AudioAndRouting,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "connect_to_this_phone",
        title = "Connect to This Phone",
        breadcrumb = "AirPods › Audio & Routing",
        keywords = listOf("smart routing", "proxconnect", "auto switch", "multipoint", "handover"),
        targetRoute = SubRoute.AutomaticConnections,
        highlightRowKey = null,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "equalizer",
        title = "Equalizer",
        breadcrumb = "AirPods › Audio & Routing",
        keywords = listOf("eq", "bass", "mid", "treble", "high", "low", "sound profile", "custom eq"),
        targetRoute = SubRoute.Equalizer,
        highlightRowKey = null,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "microphone",
        title = "Microphone",
        breadcrumb = "AirPods › Audio & Routing",
        keywords = listOf("mic", "always left", "always right", "automatic mic"),
        targetRoute = SubRoute.Microphone,
        highlightRowKey = null,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "hi_res_mic",
        title = "Hi-Res AAC-ELD Microphone",
        breadcrumb = "AirPods › Audio & Routing › Microphone",
        keywords = listOf("hires", "aac-eld", "48khz", "hfp", "bluetooth mic", "voice quality"),
        targetRoute = SubRoute.Microphone,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "pause_falling_asleep",
        title = "Pause Media When Falling Asleep",
        breadcrumb = "AirPods › Audio & Routing",
        keywords = listOf("sleep", "sleep detection", "bedtime"),
        targetRoute = SubRoute.AudioAndRouting,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "charging_case_sounds",
        title = "Enable Charging Case Sounds",
        breadcrumb = "AirPods › Audio & Routing",
        keywords = listOf("case tone", "chime", "beep", "case speaker"),
        targetRoute = SubRoute.AudioAndRouting,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "off_listening_mode",
        title = "Off Listening Mode",
        breadcrumb = "AirPods › Audio & Routing",
        keywords = listOf("allow off", "anc off", "disable noise control"),
        targetRoute = SubRoute.AudioAndRouting,
        requiresConnection = true,
    ),

    // Hearing Health
    SearchEntry(
        key = "hearing_protection",
        title = "Hearing Protection",
        breadcrumb = "AirPods › Hearing Health",
        keywords = listOf("loud sound", "en 352", "en352", "ppe", "workplace", "82 dba"),
        targetRoute = SubRoute.HearingProtection,
        highlightRowKey = null,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "loud_sound_reduction",
        title = "Loud Sound Reduction",
        breadcrumb = "AirPods › Hearing Health › Hearing Protection",
        keywords = listOf("environmental noise", "loud", "protection"),
        targetRoute = SubRoute.HearingProtection,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "en352_protection",
        title = "EN 352 Protection",
        breadcrumb = "AirPods › Hearing Health › Hearing Protection",
        keywords = listOf("ppe", "workplace", "82 dba", "limit"),
        targetRoute = SubRoute.HearingProtection,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "hearing_assistance",
        title = "Hearing Assistance",
        breadcrumb = "AirPods › Hearing Health",
        keywords = listOf("hearing aid", "audiogram", "media assist", "hearing test"),
        targetRoute = SubRoute.HearingAssistance,
        highlightRowKey = null,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "transparency_customization",
        title = "Transparency Customization",
        breadcrumb = "AirPods › Hearing Health",
        keywords = listOf("amplification", "balance", "tone", "ambient noise reduction"),
        targetRoute = SubRoute.TransparencyCustomization,
        highlightRowKey = null,
        requiresConnection = true,
    ),

    // Controls & Gestures
    SearchEntry(
        key = "press_hold_left",
        title = "Press and Hold Left",
        breadcrumb = "AirPods › Controls & Gestures",
        keywords = listOf("stem", "long press", "left airpod", "cycle modes", "assistant"),
        targetRoute = SubRoute.PressAndHold(isLeft = true),
        highlightRowKey = null,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "press_hold_right",
        title = "Press and Hold Right",
        breadcrumb = "AirPods › Controls & Gestures",
        keywords = listOf("stem", "long press", "right airpod", "cycle modes", "assistant"),
        targetRoute = SubRoute.PressAndHold(isLeft = false),
        highlightRowKey = null,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "call_controls",
        title = "Mute & Unmute / End Call",
        breadcrumb = "AirPods › Controls & Gestures",
        keywords = listOf("call", "answer", "hang up", "press once", "press twice"),
        targetRoute = SubRoute.ControlsAndGestures,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "head_gestures",
        title = "Head Gestures",
        breadcrumb = "AirPods › Controls & Gestures",
        keywords = listOf("nod", "shake", "yes", "no", "accept call", "decline call"),
        targetRoute = SubRoute.ControlsAndGestures,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "camera_remote",
        title = "Camera Remote",
        breadcrumb = "AirPods › Controls & Gestures",
        keywords = listOf("shutter", "photo", "video", "record", "camera"),
        targetRoute = SubRoute.ControlsAndGestures,
        requiresConnection = true,
    ),

    // Accessibility (AirPods)
    SearchEntry(
        key = "press_speed",
        title = "Press Speed",
        breadcrumb = "AirPods › Accessibility",
        keywords = listOf("double click", "triple click", "slower", "slowest"),
        targetRoute = SubRoute.Accessibility,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "one_airpod_anc",
        title = "Noise Cancellation with One AirPod",
        breadcrumb = "AirPods › Accessibility",
        keywords = listOf("single bud", "one bud", "anc"),
        targetRoute = SubRoute.Accessibility,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "tone_volume",
        title = "Tone Volume",
        breadcrumb = "AirPods › Accessibility",
        keywords = listOf("sound effects", "chime", "beeps", "tones"),
        targetRoute = SubRoute.Accessibility,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "volume_swipe",
        title = "Volume Swipe",
        breadcrumb = "AirPods › Accessibility",
        keywords = listOf("touch control", "swipe wait", "stem swipe", "volume control"),
        targetRoute = SubRoute.Accessibility,
        requiresConnection = true,
    ),

    // Battery & Sensors
    SearchEntry(
        key = "optimized_charge_limit",
        title = "Optimized Charge Limit",
        breadcrumb = "AirPods › Battery",
        keywords = listOf("charging", "battery health", "80%", "divided ring"),
        targetRoute = SubRoute.Battery,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "charging_notifications",
        title = "Charging Notifications",
        breadcrumb = "AirPods › Battery",
        keywords = listOf("low battery", "fully charged", "alert"),
        targetRoute = SubRoute.Battery,
        requiresConnection = true,
    ),
    SearchEntry(
        key = "heart_rate",
        title = "Heart Rate",
        breadcrumb = "AirPods › Privacy & Sensors",
        keywords = listOf("bpm", "ppg", "sensor", "optical", "pulse", "privacy"),
        targetRoute = SubRoute.PrivacyAndSensors,
        requiresConnection = true,
    ),

    // App Settings
    SearchEntry(
        key = "appearance",
        title = "Appearance",
        breadcrumb = "Settings",
        keywords = listOf("theme", "dark mode", "amoled", "colors"),
        targetRoute = SubRoute.AppAppearance,
        highlightRowKey = null,
    ),
    SearchEntry(
        key = "theme_color_mode",
        title = "Theme Mode",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("dark", "light", "system", "night"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "dark_theme_style",
        title = "Dark Style",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("gentle", "medium", "amoled", "pure black", "dark mode", "contrast"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "follow_material_colors",
        title = "Follow Material Colors",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("material you", "monet", "accent", "seed color", "swatch", "theme color"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "dynamic_color",
        title = "Dynamic Color",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("wallpaper", "monet", "material you", "system color"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "palette_style",
        title = "Palette Style",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("tonal spot", "vibrant", "expressive", "neutral", "monochrome", "rainbow", "color"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "page_scale",
        title = "Page Scale",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("density", "dpi", "zoom", "size", "compact", "ui scale"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "show_hero_card",
        title = "Hero Card",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("hero", "card", "framed", "frameless", "background", "header"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "show_device_tile_card",
        title = "Device Tile Card",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("devices", "tile", "thumbnail", "card", "naked", "background"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "use_pod_battery_icons",
        title = "Pod Battery Icons",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("devices", "battery", "pod", "left", "right", "circle", "airpods", "icon"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "spring_overscroll",
        title = "Spring Overscroll",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("bounce", "scroll", "overscroll", "elastic", "rubber band", "physics"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "contour_glow",
        title = "Contour Glow",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("glow", "contour", "border", "specular", "edge", "glass", "coui"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "predictive_back",
        title = "Predictive Back Gesture",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("predictive", "back", "gesture", "preview", "swipe", "callback"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "page_transition",
        title = "Page Transition",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("aosp", "animation", "back", "predictive", "slide", "horizontal", "navigation"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "show_volume_slider",
        title = "Show Volume Slider",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("hide volume", "hero volume", "media volume"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "search_placement",
        title = "Search Button",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("search", "top bar", "navbar orb", "floating button"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "hide_nav_bar_titles",
        title = "Hide Navbar Titles",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("navbar", "bottom bar", "labels", "titles", "icons only", "navigation"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "colorful_badges",
        title = "Colorful Badges",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("badge", "icon", "monochrome", "colors", "category"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "badge_style",
        title = "Badge Style",
        breadcrumb = "Settings › Appearance",
        keywords = listOf("badge", "squircle", "rounding", "round", "circle", "coui", "android", "none"),
        targetRoute = SubRoute.AppAppearance,
    ),
    SearchEntry(
        key = "icon_pack",
        title = "Icon Pack",
        breadcrumb = "Settings",
        keywords = listOf("material symbols", "tabler", "keyline", "phosphor", "remix", "mingcute", "ionicons", "fill"),
        targetTab = MainTab.Settings,
    ),
    SearchEntry(
        key = "live_update_chip",
        title = "Android 16+ Live Update Chip",
        breadcrumb = "Settings › Overlays & Live Alerts",
        keywords = listOf("fluid cloud", "live alerts", "status bar", "pill", "chip"),
        targetRoute = SubRoute.AppOverlays,
    ),
    SearchEntry(
        key = "dynamic_island",
        title = "Dynamic Island Overlay",
        breadcrumb = "Settings › Overlays & Live Alerts",
        keywords = listOf("island", "popup", "overlay"),
        targetRoute = SubRoute.AppOverlays,
    ),
    SearchEntry(
        key = "proximity_card",
        title = "Proximity Card",
        breadcrumb = "Settings › Overlays & Live Alerts",
        keywords = listOf("case popup", "bottom sheet", "connect card"),
        targetRoute = SubRoute.AppOverlays,
    ),
    SearchEntry(
        key = "notification_mode_buttons",
        title = "Notification Mode Buttons",
        breadcrumb = "Settings",
        keywords = listOf("persistent notification", "shade", "quick toggles"),
        targetTab = MainTab.Settings,
    ),
    SearchEntry(
        key = "takeover_non_mediasession",
        title = "Takeover Non-MediaSession Audio",
        breadcrumb = "Settings",
        keywords = listOf("games", "audio claim", "focus"),
        targetTab = MainTab.Settings,
    ),
    SearchEntry(
        key = "quick_settings_tile",
        title = "Quick Settings Tile",
        breadcrumb = "Settings",
        keywords = listOf("qs tile", "cycle modes", "tile behavior"),
        targetRoute = SubRoute.AppQuickSettingsTile,
        highlightRowKey = null,
    ),
    SearchEntry(
        key = "act_as_apple_device",
        title = "Act as an Apple Device",
        breadcrumb = "Settings",
        keywords = listOf("xposed", "lsposed", "vendor id", "bluetooth scope"),
        targetTab = MainTab.Settings,
    ),
    SearchEntry(
        key = "debug_mode",
        title = "Debug Mode",
        breadcrumb = "Settings",
        keywords = listOf("diagnostics", "aacp", "logs", "experimental"),
        targetTab = MainTab.Settings,
    ),
    SearchEntry(
        key = "ble_scanning",
        title = "BLE Scanning Settings",
        breadcrumb = "Settings",
        keywords = listOf("bluetooth", "scan mode", "report delay", "low power", "low latency"),
        targetRoute = SubRoute.AppBleSettings,
        highlightRowKey = null,
    ),
    SearchEntry(
        key = "ui_experiments",
        title = "UI Experiments",
        breadcrumb = "Settings",
        keywords = listOf("prototype", "test", "design"),
        targetRoute = SubRoute.AppUiExperiments,
        highlightRowKey = null,
    ),
    SearchEntry(
        key = "show_hero_switcher",
        title = "Hero Style Switcher",
        breadcrumb = "Settings › UI Experiments",
        keywords = listOf("hero", "ios 26", "kase", "studio", "header style", "selector"),
        targetRoute = SubRoute.AppUiExperiments,
    ),
    SearchEntry(
        key = "always_custom_airpods_tab_icon",
        title = "Always Use Custom Pods Icon",
        breadcrumb = "Settings › UI Experiments",
        keywords = listOf("airpods tab icon", "navbar", "pair", "left", "right", "max", "case", "solid ear tips"),
        targetRoute = SubRoute.AppUiExperiments,
    ),
    SearchEntry(
        key = "always_custom_devices_tab_icon",
        title = "Always Use Custom Devices Icon",
        breadcrumb = "Settings › UI Experiments",
        keywords = listOf("devices tab icon", "navbar", "max", "case"),
        targetRoute = SubRoute.AppUiExperiments,
    ),
)

private val SuggestedSearchKeys = listOf(
    "equalizer",
    "conversation_awareness",
    "hi_res_mic",
    "en352_protection",
    "volume_swipe",
    "quick_settings_tile",
)

/**
 * Wraps any row on a root tab or subpage so jumping from Settings Search smoothly scrolls
 * straight to it and plays a 2-pulse Android Settings / ColorOS highlight flash.
 */
@Composable
fun HighlightSlot(
    key: String,
    state: LibrePodsUiState,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val pulseAlpha = remember { Animatable(0f) }
    val density = LocalDensity.current
    val extraBottomPx = with(density) { 48.dp.toPx() }
    var slotSize by remember { mutableStateOf(IntSize.Zero) }
    val active = state.highlightedRowKey == key
    val nonce = state.highlightNonce

    LaunchedEffect(active, nonce) {
        if (active) {
            delay(260L)
            val rect = if (slotSize.width > 0 && slotSize.height > 0) {
                Rect(0f, 0f, slotSize.width.toFloat(), slotSize.height.toFloat() + extraBottomPx)
            } else {
                null
            }
            bringIntoViewRequester.bringIntoView(rect)
            pulseAlpha.snapTo(0f)
            pulseAlpha.animateTo(1f, tween(240))
            pulseAlpha.animateTo(0.20f, tween(260))
            pulseAlpha.animateTo(0.95f, tween(240))
            pulseAlpha.animateTo(0f, tween(560))
            state.clearHighlight(key)
        }
    }

    val pageColors = CouiPageDefaults.themeColors(dark)
    val highlightColor = pageColors.accent.copy(alpha = pulseAlpha.value * (if (dark) 0.32f else 0.22f))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { slotSize = it }
            .bringIntoViewRequester(bringIntoViewRequester)
            .drawWithContent {
                drawContent()
                if (pulseAlpha.value > 0.005f) {
                    drawRect(color = highlightColor)
                }
            },
    ) {
        content()
    }
}

@Composable
internal fun SearchSubPage(
    state: LibrePodsUiState,
    device: DeviceUiState?,
    dark: Boolean,
) {
    val isConnected = device?.connected == true
    val searchIndex = remember { AppSearchIndex + state.host.demoTools?.searchEntries.orEmpty() }
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        delay(80L)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val trimmed = query.trim()
    val results = remember(trimmed) {
        if (trimmed.isEmpty()) {
            SuggestedSearchKeys.mapNotNull { k -> searchIndex.firstOrNull { it.key == k } }
        } else {
            val tokens = trimmed.lowercase().split(" ").filter { it.isNotBlank() }
            searchIndex
                .mapNotNull { entry ->
                    val titleLow = entry.title.lowercase()
                    val crumbLow = entry.breadcrumb.lowercase()
                    val kwLow = entry.keywords.joinToString(" ").lowercase()
                    val allMatched = tokens.all { t ->
                        titleLow.contains(t) || crumbLow.contains(t) || kwLow.contains(t)
                    }
                    if (!allMatched) {
                        null
                    } else {
                        val score = when {
                            titleLow.startsWith(trimmed.lowercase()) -> 0
                            titleLow.contains(trimmed.lowercase()) -> 1
                            kwLow.contains(trimmed.lowercase()) -> 2
                            else -> 3
                        }
                        score to entry
                    }
                }
                .sortedWith(compareBy<Pair<Int, SearchEntry>> { it.first }.thenBy { it.second.title })
                .map { it.second }
        }
    }

    val scope = rememberCoroutineScope()
    var flashingKey by remember { mutableStateOf<String?>(null) }

    fun openResult(entry: SearchEntry, tick: Boolean = true) {
        if (tick) view.couiTick()
        keyboardController?.hide()
        state.requestHighlight(entry.highlightRowKey)
        if (entry.targetRoute != null) {
            state.pop()
            state.push(entry.targetRoute)
        } else if (entry.targetTab != null) {
            state.selectTab(entry.targetTab)
            state.pop()
        }
    }

    fun submitFirstResult() {
        if (flashingKey != null) return
        val first = results.firstOrNull { !(it.requiresConnection && !isConnected) } ?: return
        scope.launch {
            flashingKey = first.key
            view.couiTick()
            delay(110L)
            flashingKey = null
            openResult(first, tick = false)
        }
    }

    val imeBottomDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val fieldBg = subtleSurfaceColor(dark)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = pageColors.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(fieldBg)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.search(),
                            contentDescription = null,
                            tint = pageColors.summary,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Search settings",
                                    fontSize = 15.sp,
                                    color = pageColors.summary.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 15.sp,
                                    color = pageColors.title,
                                ),
                                cursorBrush = SolidColor(pageColors.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { submitFirstResult() },
                                    onDone = { submitFirstResult() },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onPreviewKeyEvent { keyEvent ->
                                        if (keyEvent.type == KeyEventType.KeyUp &&
                                            (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                        ) {
                                            submitFirstResult()
                                            true
                                        } else {
                                            false
                                        }
                                    },
                            )
                        }
                        if (query.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(pageColors.summary.copy(alpha = 0.22f))
                                    .clickable {
                                        view.couiTick()
                                        query = ""
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = pageColors.title,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                },
                dark = dark,
                colors = CouiTopAppBarDefaults.colors(
                    titleColor = pageColors.title,
                    dark = dark,
                ),
                navigationIcon = {
                    TopBarButton(
                        onClick = {
                            view.couiTick()
                            keyboardController?.hide()
                            state.pop()
                        },
                        dark = dark,
                    ) {
                        Icon(
                            imageVector = AppIcons.back(),
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            start = innerPadding.calculateStartPadding(layoutDirection),
            top = innerPadding.calculateTopPadding() + 4.dp,
            end = innerPadding.calculateEndPadding(layoutDirection),
            bottom = innerPadding.calculateBottomPadding() + imeBottomDp + 24.dp,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .appVerticalScroll(scrollState)
                .padding(contentPadding),
        ) {
            if (results.isEmpty()) {
                Group {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.search(),
                            contentDescription = null,
                            tint = pageColors.summary.copy(alpha = 0.55f),
                            modifier = Modifier.size(28.dp),
                        )
                        CouiText(
                            text = "No results for \"$trimmed\"",
                            kind = CouiTextKind.ItemTitle,
                            color = pageColors.title,
                        )
                        CouiText(
                            text = "Try searching for Equalizer, Mic, Swipe, EN 352, or Tile.",
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    }
                }
            } else {
                Group(title = if (trimmed.isEmpty()) "Suggested" else "Results (${results.size})") {
                    results.forEachIndexed { idx, entry ->
                        if (idx > 0) Divider()
                        val blocked = entry.requiresConnection && !isConnected
                        val flashAlpha by animateFloatAsState(
                            targetValue = if (flashingKey == entry.key) (if (dark) 0.24f else 0.16f) else 0f,
                            animationSpec = tween(durationMillis = 70),
                            label = "searchEnterFlash",
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(pageColors.accent.copy(alpha = flashAlpha)),
                        ) {
                            NavRow(
                                title = entry.title,
                                subtitle = if (blocked) "${entry.breadcrumb} · Connect AirPods" else entry.breadcrumb,
                                dark = dark,
                                enabled = !blocked,
                                onClick = { openResult(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}
