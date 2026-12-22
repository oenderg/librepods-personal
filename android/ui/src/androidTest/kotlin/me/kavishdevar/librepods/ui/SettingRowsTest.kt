package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Opens every page and checks that search can lead to each of its settings: a setting has to have a row there that
 * lights up, and a link one that opens its page. Needs a device or emulator.
 */
class SettingRowsTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var state: LibrePodsUiState
    private var page by mutableStateOf<Page>(MainTab.AirPods)
    private val opened = mutableListOf<SubRoute>()

    private val host = object : LibrePodsUiHost {
        override val isSubPageInFront = true
        override fun openSubPage(route: SubRoute) {
            opened += route
        }
        override fun closeSubPage() = true
        override fun applyPredictiveBack(context: Context, enabled: Boolean) = Unit
        override val mediaListener = ComponentName("none", "none")
        override val demoTools = DemoTools(onBatteryTap = { _, _ -> }, experiments = { _, _ -> }, settings = emptyList())
    }

    private var devices by mutableStateOf(DevicesUiState(
        listOf(
            DeviceUiState(
                id = "test",
                info = DeviceInfo(
                    name = "Test AirPods",
                    modelName = "Model",
                    modelNumber = "A0000",
                    firmwareVersion = "9A000",
                    serialNumber = "DEMO00000001",
                    images = DeviceImages(R.drawable.lpui_ic_adaptive),
                    supportsHeartRate = true,
                    supportsLoudSoundReduction = true,
                ),
                connection = DeviceConnectionState.Connected,
                lastConnectedLabel = "",
                listeningMode = ListeningModeState(ListeningMode.Adaptive),
                conversationAwareness = true,
                equalizer = EqualizerState(),
                settings = DeviceSettings(
                    earDetection = true,
                    disconnectWhenNotWearing = true,
                    personalizedVolume = true,
                    pauseWhenAsleep = true,
                    microphone = MicrophoneMode.Automatic,
                    holdModes = setOf(ListeningMode.Transparency, ListeningMode.NoiseCancellation),
                    muteGesture = PressGesture.PressOnce,
                    headGestures = true,
                    pressSpeed = PressSpeed.Default,
                    pressDuration = PressDuration.Default,
                    oneAirPodAnc = true,
                    toneVolume = 50f,
                    volumeSwipe = true,
                    swipeWait = SwipeWait.Default,
                    optimizedChargeLimit = true,
                    en352 = false,
                ),
            ),
        ),
    ))

    private val actions = object : DeviceActions {
        override fun select(deviceId: String) = Unit
        override fun connect(deviceId: String) = Unit
        override fun disconnect(deviceId: String) = Unit
        override fun forget(deviceId: String) = Unit
        override fun rename(deviceId: String, name: String) = Unit
        override fun setListeningMode(deviceId: String, mode: ListeningMode) = Unit
        override fun setAdaptiveLevel(deviceId: String, level: Float) = Unit
        override fun setOffModeAllowed(deviceId: String, allowed: Boolean) = Unit
        override fun setConversationAwareness(deviceId: String, enabled: Boolean) = Unit
        override fun setCustomEqualizer(deviceId: String, custom: Boolean) = Unit
        override fun setEqualizerBand(deviceId: String, band: EqualizerBand, level: Float) = Unit
        override fun change(deviceId: String, change: SettingChange) = this@SettingRowsTest.change(change)
    }

    private fun change(change: SettingChange) {
        val device = devices.devices.single()
        devices = DevicesUiState(listOf(device.copy(settings = device.settings.with(change))))
    }

    private lateinit var context: Context

    private fun showPages() {
        // Effects run on this thread, and COUI's press animation can only be cancelled on one with a looper
        if (Looper.myLooper() == null) Looper.prepare()
        compose.setContent {
            context = LocalContext.current
            if (!::state.isInitialized) {
                state = LibrePodsUiState(context.getSharedPreferences("SettingRowsTest", Context.MODE_PRIVATE), host)
            }
            when (val current = page) {
                MainTab.AirPods -> LibrePodsDevicePage(state, { devices }, actions)
                is MainTab -> LibrePodsMainScreen(state, { devices }, actions)
                is SubRoute -> LibrePodsSubPage(current, state, { devices }, actions)
            }
        }
        compose.waitForIdle()
    }

    private fun open(next: Page) {
        page = next
        if (next is MainTab) state.selectTab(next)
        compose.waitForIdle()
    }

    /** True if a row took the request and finished its flash. */
    private fun lightsUp(setting: SettingSpec): Boolean {
        state.requestHighlight(setting.key)
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        return (state.highlightedRowKey != setting.key).also { if (!it) state.requestHighlight(null) }
    }

    private fun opens(setting: SettingSpec): Boolean {
        val route = setting.opens ?: return false
        opened.clear()
        val row = hasText(context.getString(setting.title)) or hasText(context.getString(route.title))
        val rows = compose.onAllNodes(row and hasClickAction())
        repeat(rows.fetchSemanticsNodes().size) { rows[it].performSemanticsAction(SemanticsActions.OnClick) }
        return route in opened
    }

    @Test
    fun everySettingHasItsRowOnItsPage() {
        showPages()
        // Uncover the settings that depend on another one
        compose.runOnUiThread {
            state.selectThemeColorMode(ThemeColorMode.Dark)
            state.updateFollowMaterialColors(true)
            state.updateShowVolumeSlider(true)
            state.qsTileBehavior = QsTileBehavior.CycleSelected
            state.toggleAlwaysCustomAirPodsTabIcon(true)
        }
        assertEquals(emptyList<String>(), SettingSpecs.all.filterNot { it.isShown(state, devices.activeDevice) }.map { it.key })

        val missing = SettingSpecs.all.groupBy { it.page }.flatMap { (page, settings) ->
            open(page)
            settings.filterNot { if (it.opens == null) lightsUp(it) else opens(it) }
        }
        assertEquals(emptyList<String>(), missing.map { it.key })
    }

    @Test
    fun hearingProtectionRowsStayWhenEn352IsOn() {
        showPages()
        compose.runOnUiThread { change(SettingChange.En352(true)) }
        open(SubRoute.HearingProtection)
        assertTrue(lightsUp(SettingSpecs.LoudSoundReduction))
        assertTrue(lightsUp(SettingSpecs.En352Protection))
    }
}
