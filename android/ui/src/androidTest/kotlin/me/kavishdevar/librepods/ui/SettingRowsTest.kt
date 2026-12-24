package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** False for a host with real AirPods, like LibrePods. */
    private var isDemo = true

    private val host = object : LibrePodsUiHost {
        override val isSubPageInFront = true
        override fun openSubPage(page: OpenPage) {
            opened += page.route
        }
        override fun closeSubPage() = true
        override val appVersion = "1.0"
        override val hasOldDesign = true
        override fun isGranted(permission: AppPermission) = granted
        override fun request(permission: AppPermission) {
            asked += permission
        }
        override fun applyPredictiveBack(context: Context, enabled: Boolean) = Unit
        override val mediaListener = ComponentName("none", "none")
        private val tools = DemoTools(onBatteryTap = { _, _ -> }, experiments = { _, _ -> }, settings = emptyList())
        override val demoTools get() = tools.takeIf { isDemo }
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
        override fun resolve(notice: DeviceNotice) {
            resolved += notice
        }
    }

    private var changes = 0
    private var granted by mutableStateOf(true)
    private val asked = mutableListOf<AppPermission>()
    private val resolved = mutableListOf<DeviceNotice>()

    private fun change(change: SettingChange) {
        changes++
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
                is MainTab -> LibrePodsMainScreen(state, { devices }, actions)
                is SubRoute -> LibrePodsSubPage(OpenPage(current, "test"), state, { devices }, actions)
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
            state.app.update { it.copy(tileBehavior = QsTileBehavior.CycleSelected) }
            state.toggleAlwaysCustomAirPodsTabIcon(true)
        }
        assertEquals(emptyList<String>(), SettingSpecs.all.filterNot { it.isShown(state, devices.activeDevice) }.map { it.key })

        // Its page can't be opened until it's ready
        val reachable = SettingSpecs.all.filter { it.page != SettingSpecs.TransparencyCustomization.opens }
        val missing = reachable.groupBy { it.page }.flatMap { (page, settings) ->
            open(page)
            settings.filterNot { if (it.opens == null || !it.isReady) lightsUp(it) else opens(it) }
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

    private fun hasRow(text: Int, note: Int) =
        compose.onAllNodes(hasText(context.getString(text)) and hasText(context.getString(note)) and isNotEnabled())
            .fetchSemanticsNodes().isNotEmpty() ||
            // A row without a click is not one node
            compose.onAllNodes(hasText(context.getString(text))).fetchSemanticsNodes().isNotEmpty() &&
            compose.onAllNodes(hasText(context.getString(note))).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun outsideTheDemoUnfinishedSettingsAreGreyedOut() {
        isDemo = false
        showPages()
        val notReady = SettingSpecs.all.filterNot { it.isReady }
        assertEquals(7, notReady.size)
        for (setting in notReady) {
            open(setting.page)
            assertTrue(setting.key, hasRow(setting.title, R.string.lpui_not_available_yet))
            assertTrue("${setting.key} is where search leads", lightsUp(setting))
            assertFalse("${setting.key} opens nothing", opens(setting))
        }
    }

    @Test
    fun en352DoesNotClaimLoudSoundReductionOutsideTheDemo() {
        isDemo = false
        showPages()
        compose.runOnUiThread { change(SettingChange.En352(true)) }
        open(SubRoute.HearingProtection)
        assertEquals(0, compose.onAllNodes(hasText(context.getString(R.string.lpui_on))).fetchSemanticsNodes().size)
        assertTrue(hasRow(R.string.lpui_loud_sound_reduction, R.string.lpui_not_available_yet))
    }

    @Test
    fun disconnectWhenNotWearingSaysWhatItNeeds() {
        showPages()
        open(SubRoute.AudioAndRouting)
        val title = R.string.lpui_disconnect_when_not_wearing
        val earDetection = R.string.lpui_disconnect_when_not_wearing_needs_ear_detection
        val rootModule = R.string.lpui_disconnect_when_not_wearing_needs_root_module
        assertFalse(hasRow(title, earDetection) || hasRow(title, rootModule))
        compose.runOnUiThread { change(SettingChange.EarDetection(false)) }
        compose.waitForIdle()
        assertTrue(hasRow(title, earDetection))
        val device = devices.devices.single()
        compose.runOnUiThread {
            devices = DevicesUiState(listOf(device.copy(settings = device.settings.copy(earDetection = true, canDisconnectAudio = false))))
        }
        compose.waitForIdle()
        assertTrue(hasRow(title, rootModule))
    }

    @Test
    fun bothSidesShareTheirListeningModes() {
        showPages()
        for (isLeft in listOf(true, false)) {
            open(SubRoute.PressAndHold(isLeft))
            compose.onAllNodes(hasText(context.getString(ListeningMode.Adaptive.label)) and hasClickAction())[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            val expected = setOf(ListeningMode.Transparency, ListeningMode.NoiseCancellation)
            assertEquals(if (isLeft) expected + ListeningMode.Adaptive else expected, devices.devices.single().settings.holdModes)
        }
    }

    @Test
    fun openingAPageChangesNothing() {
        showPages()
        val before = devices
        SettingSpecs.all.map { it.page }.distinct().forEach { open(it) }
        assertEquals(before, devices)
        assertEquals(0, changes)
    }

    private fun switch(setting: SettingSpec) =
        compose.onNode(hasText(context.getString(setting.title)) and isToggleable())

    @Test
    fun aPageStaysWithItsPairAndIsGreyedOutWhileThatIsAway() {
        showPages()
        open(SubRoute.Battery)
        val limit = switch(SettingSpecs.OptimizedChargeLimit)
        limit.assertIsEnabled().assertIsOn()
        val own = devices.devices.single()
        val other = own.copy(id = "other", settings = own.settings.copy(optimizedChargeLimit = false))
        compose.runOnUiThread {
            devices = DevicesUiState(listOf(other, own.copy(connection = DeviceConnectionState.Offline)), selectedDeviceId = "other")
        }
        compose.waitForIdle()
        limit.assertIsNotEnabled().assertIsOn()
        compose.runOnUiThread { devices = DevicesUiState(listOf(other, own), selectedDeviceId = "other") }
        compose.waitForIdle()
        limit.assertIsEnabled().assertIsOn()
        // The other pair's page is its own
        open(SubRoute.AudioAndRouting)
        compose.runOnUiThread { devices = DevicesUiState(listOf(own.copy(connection = DeviceConnectionState.Offline))) }
        compose.waitForIdle()
        for (page in listOf(SubRoute.ControlsAndGestures, SubRoute.Accessibility, SubRoute.HearingProtection, SubRoute.PressAndHold(true))) {
            open(page)
            val usable = compose.onAllNodes(hasClickAction() and isEnabled()).fetchSemanticsNodes()
            assertEquals("$page only has its back button", 1, usable.size)
        }
    }

    @Test
    fun aSwitchWaitsForItsPermission() {
        showPages()
        open(SubRoute.ControlsAndGestures)
        val gestures = switch(SettingSpecs.HeadGestures)
        gestures.assertIsOn()
        compose.runOnUiThread { granted = false }
        compose.waitForIdle()
        gestures.assertIsOff()
        assertTrue(hasRow(R.string.lpui_head_gestures, R.string.lpui_needs_phone) || rowsWith(R.string.lpui_needs_phone) == 1)
        gestures.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(AppPermission.Phone), asked)
        assertEquals("The setting itself stays on", 0, changes)
        compose.runOnUiThread { granted = true }
        compose.waitForIdle()
        gestures.assertIsOn()
    }

    private fun rowsWith(text: Int) = compose.onAllNodes(hasText(context.getString(text))).fetchSemanticsNodes().size

    @Test
    fun noticesAreOnBothTabsAndHaveTheirButton() {
        showPages()
        for (notice in DeviceNotice.entries) {
            compose.runOnUiThread { devices = DevicesUiState(notice = notice) }
            open(MainTab.Settings)
            compose.waitForIdle()
            // All three tabs are laid out, and both others show it
            assertEquals(notice.name, 2, rowsWith(notice.text))
            assertEquals("Nothing else asks for AirPods", 0, rowsWith(R.string.lpui_no_airpods_connected))
            resolved.clear()
            compose.onAllNodes(hasText(context.getString(notice.action)) and hasClickAction())[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            assertEquals(listOf(notice), resolved)
        }
    }
}
