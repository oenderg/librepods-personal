package me.kavishdevar.librepods.ui

sealed interface SubRoute {
    // AirPods subpages (matching iPad iOS 27 reference screenshots)
    data object AudioAndRouting : SubRoute
    data object Equalizer : SubRoute
    data object AutomaticConnections : SubRoute
    data object Microphone : SubRoute
    data object HearingHealth : SubRoute
    data object HearingProtection : SubRoute
    data object HearingAssistance : SubRoute
    data object TransparencyCustomization : SubRoute
    data object ControlsAndGestures : SubRoute
    data class PressAndHold(val isLeft: Boolean) : SubRoute
    data object Accessibility : SubRoute
    data object Battery : SubRoute
    data object PrivacyAndSensors : SubRoute

    // App Settings subpages
    data object AppAppearance : SubRoute
    data object AppOverlays : SubRoute
    data object AppQuickSettingsTile : SubRoute
    data object AppBleSettings : SubRoute
    data object AppUiExperiments : SubRoute
    data object AppAbout : SubRoute
    data object AppLicenses : SubRoute
    data object Search : SubRoute
}

/** Key and flag for an Intent; [decodeSubRoute] reads them back. */
fun SubRoute.encode(): Pair<String, Boolean> = when (this) {
    SubRoute.AudioAndRouting -> "AudioAndRouting" to false
    SubRoute.Equalizer -> "Equalizer" to false
    SubRoute.AutomaticConnections -> "AutomaticConnections" to false
    SubRoute.Microphone -> "Microphone" to false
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
    SubRoute.AppQuickSettingsTile -> "AppQuickSettingsTile" to false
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
    "AppQuickSettingsTile" -> SubRoute.AppQuickSettingsTile
    "AppBleSettings" -> SubRoute.AppBleSettings
    "AppUiExperiments" -> SubRoute.AppUiExperiments
    "AppAbout" -> SubRoute.AppAbout
    "AppLicenses" -> SubRoute.AppLicenses
    "Search" -> SubRoute.Search
    else -> null
}
