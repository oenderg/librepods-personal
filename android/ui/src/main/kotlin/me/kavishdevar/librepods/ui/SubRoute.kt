package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable

/** A tab, or a page behind one. */
sealed interface Page {
    /** Heading of the page, and its part of the path shown in search. */
    @get:StringRes
    val title: Int

    /** The page this one is opened from. Null for tabs. */
    val parent: Page?
}

enum class MainTab(val index: Int, @param:StringRes override val title: Int) : Page {
    Devices(0, R.string.lpui_devices),
    AirPods(1, R.string.lpui_airpods),
    Settings(2, R.string.lpui_settings);

    override val parent: Page? get() = null
}

sealed class SubRoute(@param:StringRes override val title: Int, override val parent: Page) : Page {
    // AirPods subpages (matching iPad iOS 27 reference screenshots)
    data object AudioAndRouting : SubRoute(R.string.lpui_audio_and_routing, MainTab.AirPods)
    data object Equalizer : SubRoute(R.string.lpui_equalizer, AudioAndRouting)
    data object AutomaticConnections : SubRoute(R.string.lpui_connect_to_this_phone, AudioAndRouting)
    data object Microphone : SubRoute(R.string.lpui_microphone, AudioAndRouting)
    data object HiResMicrophone : SubRoute(R.string.lpui_hi_res_microphone, Microphone)
    data object HearingHealth : SubRoute(R.string.lpui_hearing_health, MainTab.AirPods)
    data object HearingProtection : SubRoute(R.string.lpui_hearing_protection, HearingHealth)
    data object HearingAssistance : SubRoute(R.string.lpui_hearing_assistance, HearingHealth)
    data object TransparencyCustomization : SubRoute(R.string.lpui_transparency_page, HearingHealth)
    data object ControlsAndGestures : SubRoute(R.string.lpui_controls_and_gestures, MainTab.AirPods)
    data class PressAndHold(val isLeft: Boolean) :
        SubRoute(if (isLeft) R.string.lpui_left else R.string.lpui_right, ControlsAndGestures)
    data object Accessibility : SubRoute(R.string.lpui_accessibility, MainTab.AirPods)
    data object Battery : SubRoute(R.string.lpui_battery, MainTab.AirPods)
    data object PrivacyAndSensors : SubRoute(R.string.lpui_privacy_and_sensors, MainTab.AirPods)

    // App Settings subpages
    data object AppAppearance : SubRoute(R.string.lpui_appearance, MainTab.Settings)
    data object AppOverlays : SubRoute(R.string.lpui_overlays, MainTab.Settings)
    data object AppCustomizeIsland : SubRoute(R.string.lpui_customize_island, AppOverlays)
    data object AppCustomizeCard : SubRoute(R.string.lpui_customize_card, AppOverlays)
    data object AppNotifications : SubRoute(R.string.lpui_notification_and_quick_settings, MainTab.Settings)
    data object AppAdvanced : SubRoute(R.string.lpui_advanced, MainTab.Settings)
    data object AppBleSettings : SubRoute(R.string.lpui_ble_scanning, AppAdvanced)
    data object AppUiExperiments : SubRoute(R.string.lpui_ui_experiments, AppAdvanced)
    data object AppAbout : SubRoute(R.string.lpui_about_librepods, MainTab.Settings)
    data object AppLicenses : SubRoute(R.string.lpui_licenses, AppAbout)
    data object Search : SubRoute(R.string.lpui_search_settings, MainTab.Settings)
}

/** An open page. Those behind the AirPods tab belong to the pair they were opened for, [deviceId]. */
@Immutable
data class OpenPage(val route: SubRoute, val deviceId: String? = null)

/** The tab first, this page last. */
internal val Page.path: List<Page> get() = generateSequence(this) { it.parent }.toList().asReversed()

internal val Page.tab: Page get() = path.first()

/** Key and flag for an Intent; [decodeSubRoute] reads them back. */
fun SubRoute.encode(): Pair<String, Boolean> = when (this) {
    SubRoute.AudioAndRouting -> "AudioAndRouting" to false
    SubRoute.Equalizer -> "Equalizer" to false
    SubRoute.AutomaticConnections -> "AutomaticConnections" to false
    SubRoute.Microphone -> "Microphone" to false
    SubRoute.HiResMicrophone -> "HiResMicrophone" to false
    SubRoute.HearingHealth -> "HearingHealth" to false
    SubRoute.HearingProtection -> "HearingProtection" to false
    SubRoute.HearingAssistance -> "HearingAssistance" to false
    SubRoute.TransparencyCustomization -> "TransparencyCustomization" to false
    SubRoute.ControlsAndGestures -> "ControlsAndGestures" to false
    is SubRoute.PressAndHold -> "PressAndHold" to isLeft
    SubRoute.Accessibility -> "Accessibility" to false
    SubRoute.Battery -> "Battery" to false
    SubRoute.PrivacyAndSensors -> "PrivacyAndSensors" to false
    SubRoute.AppAppearance -> "AppAppearance" to false
    SubRoute.AppOverlays -> "AppOverlays" to false
    SubRoute.AppCustomizeIsland -> "AppCustomizeIsland" to false
    SubRoute.AppCustomizeCard -> "AppCustomizeCard" to false
    // The page had only the tile's settings when its key was first saved
    SubRoute.AppNotifications -> "AppQuickSettingsTile" to false
    SubRoute.AppAdvanced -> "AppAdvanced" to false
    SubRoute.AppBleSettings -> "AppBleSettings" to false
    SubRoute.AppUiExperiments -> "AppUiExperiments" to false
    SubRoute.AppAbout -> "AppAbout" to false
    SubRoute.AppLicenses -> "AppLicenses" to false
    SubRoute.Search -> "Search" to false
}

fun decodeSubRoute(key: String?, flag: Boolean): SubRoute? = when (key) {
    "AudioAndRouting" -> SubRoute.AudioAndRouting
    "Equalizer" -> SubRoute.Equalizer
    "AutomaticConnections" -> SubRoute.AutomaticConnections
    "Microphone" -> SubRoute.Microphone
    "HiResMicrophone" -> SubRoute.HiResMicrophone
    "HearingHealth" -> SubRoute.HearingHealth
    "HearingProtection" -> SubRoute.HearingProtection
    "HearingAssistance" -> SubRoute.HearingAssistance
    "TransparencyCustomization" -> SubRoute.TransparencyCustomization
    "ControlsAndGestures" -> SubRoute.ControlsAndGestures
    "PressAndHold" -> SubRoute.PressAndHold(flag)
    "Accessibility" -> SubRoute.Accessibility
    "Battery" -> SubRoute.Battery
    "PrivacyAndSensors" -> SubRoute.PrivacyAndSensors
    "AppAppearance" -> SubRoute.AppAppearance
    "AppOverlays" -> SubRoute.AppOverlays
    "AppCustomizeIsland" -> SubRoute.AppCustomizeIsland
    "AppCustomizeCard" -> SubRoute.AppCustomizeCard
    "AppQuickSettingsTile" -> SubRoute.AppNotifications
    "AppAdvanced" -> SubRoute.AppAdvanced
    "AppBleSettings" -> SubRoute.AppBleSettings
    "AppUiExperiments" -> SubRoute.AppUiExperiments
    "AppAbout" -> SubRoute.AppAbout
    "AppLicenses" -> SubRoute.AppLicenses
    "Search" -> SubRoute.Search
    else -> null
}
