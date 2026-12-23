package me.kavishdevar.librepods.presentation.airpods

import androidx.annotation.StringRes
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.presentation.navigation.Screen
import me.kavishdevar.librepods.ui.MainTab
import me.kavishdevar.librepods.ui.Page
import me.kavishdevar.librepods.ui.SubRoute

/** LibrePods's old pages, for what the shared pages can't do with real AirPods yet. */
internal enum class OldPage(@param:StringRes val title: Int, @param:StringRes val subtitle: Int? = null) {
    Connections(R.string.prox_connect_settings),
    AutomaticConnection(R.string.automatically_connect, R.string.on_the_previous_airpods_page),
    HiResMicrophone(R.string.hi_res_microphone_options),
    HearingAid(R.string.hearing_aid),
    HeadGestureTest(R.string.test_head_gestures, R.string.test_head_gestures_description),
    HeartRate(R.string.heart_rate),
    Everything(R.string.previous_airpods_page, R.string.previous_airpods_page_description);

    fun screen(macAddress: MacAddress): Screen = when (this) {
        Connections -> Screen.ProxConnectSettings(macAddress)
        HiResMicrophone -> Screen.MicrophoneSettings(macAddress)
        HearingAid -> Screen.HearingAid(macAddress)
        HeadGestureTest -> Screen.HeadTracking(macAddress)
        HeartRate -> Screen.HeartRate(macAddress)
        AutomaticConnection, Everything -> Screen.AppleScreen(macAddress)
    }
}

internal data class OldPageGroup(@param:StringRes val title: Int?, val pages: List<OldPage>)

/** What a row of the shared page leads to: groups of old pages, or none if this model has nothing there. */
internal fun oldPagesFor(
    page: Page,
    capabilities: Set<BaseCapability>,
    hearingAidAvailable: Boolean,
): List<OldPageGroup> = when (page) {
    MainTab.AirPods -> listOf(OldPageGroup(null, listOf(OldPage.Everything)))
    SubRoute.AudioAndRouting ->
        listOf(OldPageGroup(null, listOf(OldPage.Connections, OldPage.AutomaticConnection)))
    SubRoute.Microphone -> listOf(OldPageGroup(null, listOf(OldPage.HiResMicrophone)))
    SubRoute.HearingHealth -> listOf(
        OldPageGroup(
            title = null,
            pages = if (BaseCapability.HEARING_AID in capabilities && hearingAidAvailable) {
                listOf(OldPage.HearingAid)
            } else {
                emptyList()
            },
        ),
    )
    SubRoute.ControlsAndGestures -> listOf(
        OldPageGroup(
            title = null,
            pages = if (BaseCapability.HEAD_GESTURES in capabilities) listOf(OldPage.HeadGestureTest) else emptyList(),
        ),
    )
    SubRoute.PrivacyAndSensors -> listOf(OldPageGroup(null, listOf(OldPage.HeartRate)))
    else -> emptyList()
}.filter { it.pages.isNotEmpty() }

/** The shared pages that work with real AirPods. Where there's only one old page, that one opens instead. */
internal val ConnectedPages = setOf(
    SubRoute.AudioAndRouting,
    SubRoute.Equalizer,
    SubRoute.Microphone,
    SubRoute.HearingHealth,
    SubRoute.HearingProtection,
    SubRoute.ControlsAndGestures,
    SubRoute.PressAndHold(isLeft = true),
    SubRoute.PressAndHold(isLeft = false),
    SubRoute.Accessibility,
    SubRoute.Battery,
)
