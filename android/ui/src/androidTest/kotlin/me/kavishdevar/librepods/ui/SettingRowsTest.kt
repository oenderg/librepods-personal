package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import me.kavishdevar.librepods.ui.alerts.AlertPlatform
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
        // Like ColorOS, so rows that need Fluid Cloud are on the page in this test too
        override val alertPlatform = AlertPlatform(fluidCloud = true, sdk = 37)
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
                    loudSoundReduction = true,
                    customTransparency = CustomTransparency(
                        on = true,
                        levels = TransparencyLevel.entries.associateWith { it.middle ?: 0f },
                        conversationBoost = false,
                    ),
                    connectionRule = ConnectionRule.Automatically,
                    connectWhenFree = true,
                    incomingCalls = TakeoverChoice.WhenPlaying.rule,
                    media = TakeoverChoice.WhenIdle.rule,
                    heartRateAlert = true,
                    heartRateLimit = 150,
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
        override fun heartRate(deviceId: String) = flow<LiveHeartRate?> {
            measuring++
            try {
                live.collect { emit(it) }
            } finally {
                measuring--
            }
        }
        override fun measureHere(deviceId: String) {
            measuredHere++
        }
        override fun hearing(deviceId: String) = flow<Unit> {
            asking++
            try {
                awaitCancellation()
            } finally {
                asking--
            }
        }
        override fun resolve(notice: DeviceNotice) {
            resolved += notice
        }
    }

    private val common = SimulatedCommonSettings()
    private var changes = 0

    private val live = MutableStateFlow<LiveHeartRate>(LiveHeartRate.Value(72))

    /** How often the page collects the live value right now. */
    private var measuring = 0

    /** How often "Use Here" was tapped. */
    private var measuredHere = 0

    /** How many pages want the hearing settings right now. */
    private var asking = 0
    private var granted by mutableStateOf(true)
    private val asked = mutableListOf<AppPermission>()
    private val resolved = mutableListOf<DeviceNotice>()

    /** How many changes come back later than the ones after them were sent, like with real AirPods. */
    private var lag = 0
    private val late = ArrayDeque<SettingChange>()

    private fun change(change: SettingChange) {
        changes++
        late += change
        while (late.size > lag) apply(late.removeFirst())
    }

    private fun apply(change: SettingChange) {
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
                state = LibrePodsUiState(context.getSharedPreferences("SettingRowsTest", Context.MODE_PRIVATE), host, common = common)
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
            state.app.update { it.copy(tileTapAction = QsTileTapAction.CycleModes) }
            state.toggleAlwaysCustomAirPodsTabIcon(true)
        }
        val overlayCustomization = SettingSpecs.all.filter {
            it == SettingSpecs.CustomizeIsland || it == SettingSpecs.CustomizeCard ||
                it.page == SubRoute.AppCustomizeIsland || it.page == SubRoute.AppCustomizeCard
        }.toSet()
        // Either this one or the longest wait is shown, never both; overlay customization hides behind Style
        assertEquals(
            (setOf(SettingSpecs.HiResMicKeepOn) + overlayCustomization).map { it.key }.toSet(),
            SettingSpecs.all.filterNot { it.isShown(state, devices.activeDevice) }.map { it.key }.toSet(),
        )

        val liveReachable = SettingSpecs.all.filter { it != SettingSpecs.HiResMicKeepOn && it !in overlayCustomization }
        val missingLive = liveReachable.groupBy { it.page }.flatMap { (page, settings) ->
            open(page)
            settings.filterNot { if (it.opens == null || !it.isReady) lightsUp(it) else opens(it) }
        }
        assertEquals(emptyList<String>(), missingLive.map { it.key })

        compose.runOnUiThread { state.app.update { it.copy(overlayStyle = OverlayStyle.IslandAndCard) } }
        compose.waitForIdle()
        val islandReachable = overlayCustomization.filter { it != SettingSpecs.IslandAccessibilityService }
        val missingIsland = islandReachable.groupBy { it.page }.flatMap { (page, settings) ->
            open(page)
            settings.filterNot { if (it.opens == null || !it.isReady) lightsUp(it) else opens(it) }
        }
        assertEquals(emptyList<String>(), missingIsland.map { it.key })

        open(SubRoute.AppOverlays)
        assertEquals(0, rowsWith(R.string.lpui_alert_mode_buttons))

        changeMic { it.copy(waitForQuiet = false) }
        open(SubRoute.HiResMicrophone)
        assertTrue(lightsUp(SettingSpecs.HiResMicKeepOn))
        assertEquals(0, rowsWith(R.string.lpui_hi_res_mic_max_wait))
    }

    private fun changeMic(change: (HiResMicSettings) -> HiResMicSettings) {
        compose.runOnUiThread { common.update { it.copy(hiResMic = change(it.hiResMic)) } }
        compose.waitForIdle()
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
        assertEquals(3, notReady.size)
        for (setting in notReady) {
            open(setting.page)
            assertTrue(setting.key, hasRow(setting.title, R.string.lpui_not_available_yet))
            assertTrue("${setting.key} is where search leads", lightsUp(setting))
            assertFalse("${setting.key} opens nothing", opens(setting))
        }
    }

    private fun settings(change: (DeviceSettings) -> DeviceSettings) {
        compose.runOnUiThread {
            val device = devices.devices.single()
            devices = DevicesUiState(listOf(device.copy(settings = change(device.settings))))
        }
        compose.waitForIdle()
    }

    private fun actAsAppleDevice(on: Boolean) {
        compose.runOnUiThread { state.app.update { it.copy(actAsAppleDevice = on) } }
        compose.waitForIdle()
    }

    private val sliders = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    @Test
    fun loudSoundReductionIsUnknownUntilTheAirPodsWereAsked() {
        isDemo = false
        showPages()
        assertEquals("Not on the AirPods tab", 0, asking)
        open(SubRoute.HearingHealth)
        assertEquals(1, asking)
        assertEquals("On", 1, rowsWith(R.string.lpui_on))
        settings { it.copy(loudSoundReduction = false) }
        assertEquals("Off", 1, rowsWith(R.string.lpui_off))
        settings { it.copy(loudSoundReduction = null) }
        assertEquals("Neither", 0, rowsWith(R.string.lpui_on) + rowsWith(R.string.lpui_off))

        open(SubRoute.HearingProtection)
        assertEquals(1, asking)
        val reduction = switch(SettingSpecs.LoudSoundReduction)
        reduction.assertIsNotEnabled().assertIsOff()
        settings { it.copy(loudSoundReduction = true) }
        reduction.assertIsEnabled().assertIsOn()
        reduction.performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        reduction.assertIsOff()
        assertEquals(1, changes)

        // EN 352 includes it, whatever its own value is
        settings { it.copy(en352 = true) }
        assertEquals(0, compose.onAllNodes(isToggleable()).fetchSemanticsNodes().size)
        assertEquals(1, rowsWith(R.string.lpui_on))
        open(MainTab.AirPods)
        assertEquals(0, asking)
    }

    @Test
    fun transparencyRowsFollowTheirSwitch() {
        isDemo = false
        showPages()
        open(SubRoute.TransparencyCustomization)
        assertEquals(1, asking)
        val main = switch(SettingSpecs.CustomizeTransparency)
        val boost = switch(SettingSpecs.ConversationBoost)
        fun usable() = compose.onAllNodes(sliders and isEnabled()).fetchSemanticsNodes().size
        assertEquals(5, usable())
        boost.assertIsEnabled()

        compose.onAllNodes(sliders)[1].performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.waitForIdle()
        assertEquals(0.5f, devices.devices.single().settings.customTransparency?.levels?.get(TransparencyLevel.Balance))
        compose.onAllNodes(sliders)[1].performSemanticsAction(SemanticsActions.SetProgress) { it(0.02f) }
        compose.waitForIdle()
        assertEquals(0f, devices.devices.single().settings.customTransparency?.levels?.get(TransparencyLevel.Balance))

        val levels = devices.devices.single().settings.customTransparency?.levels
        main.performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        main.assertIsEnabled().assertIsOff()
        boost.assertIsNotEnabled()
        assertEquals(0, usable())
        assertEquals("Kept", levels, devices.devices.single().settings.customTransparency?.levels)

        settings { it.copy(customTransparency = null) }
        main.assertIsNotEnabled().assertIsOff()
        assertEquals("No made-up percentage", 0, compose.onAllNodes(hasText("%", substring = true)).fetchSemanticsNodes().size)
        assertEquals(5, compose.onAllNodes(sliders).fetchSemanticsNodes().size)
    }

    @Test
    fun transparencySlidersFollowTheFingerWhenTheAirPodsAreSlow() = followsTheFinger(
        route = SubRoute.TransparencyCustomization,
        index = 2,
        range = -1f..1f,
        known = { it.customTransparency?.levels?.get(TransparencyLevel.Tone) },
        fromElsewhere = SettingChange.Transparency(TransparencyLevel.Tone, -0.5f) to -0.5f,
    )

    @Test
    fun soundEffectsFollowTheFingerWhenTheAirPodsAreSlow() = followsTheFinger(
        route = SubRoute.Accessibility,
        index = 0,
        range = ToneVolumeRange,
        known = { it.toneVolume },
        fromElsewhere = SettingChange.ToneVolume(30f) to 30f,
    )

    /** [index] is which slider of the page it is. */
    private fun followsTheFinger(
        route: SubRoute,
        index: Int,
        range: ClosedFloatingPointRange<Float>,
        known: (DeviceSettings) -> Float?,
        fromElsewhere: Pair<SettingChange, Float>,
    ) {
        isDemo = false
        lag = 3
        showPages()
        open(route)
        val slider = compose.onAllNodes(sliders)[index]
        fun shown() = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        fun fraction() = (shown() - range.start) / (range.endInclusive - range.start)
        fun known() = known(devices.devices.single().settings)
        fun arrive() {
            compose.runOnUiThread { while (late.isNotEmpty()) apply(late.removeFirst()) }
            compose.waitForIdle()
        }
        slider.performScrollTo()
        slider.performTouchInput { down(Offset(width * 0.2f, centerY)) }
        for (step in 3..8) {
            slider.performTouchInput { moveTo(Offset(width * step / 10f, centerY)) }
            compose.waitForIdle()
        }
        val atFinger = fraction()
        assertTrue("Under the finger, not at $atFinger", atFinger in 0.75f..0.875f)
        arrive()
        slider.performTouchInput { moveTo(Offset(width * 0.9f, centerY)) }
        slider.performTouchInput { up() }
        compose.waitForIdle()
        arrive()
        assertTrue("Still follows after a value arrived", fraction() > atFinger)
        assertEquals(shown(), known())

        // Another device's value counts again once the finger is gone
        compose.mainClock.advanceTimeBy(2_000)
        val (change, value) = fromElsewhere
        compose.runOnUiThread { apply(change) }
        compose.waitForIdle()
        assertEquals(value, shown())

        // Like a change that couldn't be sent: the AirPods still have the old value
        lag = 100
        slider.performTouchInput { down(Offset(width * 0.5f, centerY)) }
        slider.performTouchInput { moveTo(Offset(width * 0.9f, centerY)) }
        slider.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        assertEquals("Goes back", value, shown())
    }

    @Test
    fun hearingSettingsSayThatTheyNeedAnAppleDevice() {
        showPages()
        val needs = R.string.lpui_needs_act_as_apple_device
        open(SubRoute.HearingHealth)
        assertEquals(0, rowsWith(needs))
        actAsAppleDevice(false)
        assertEquals("The AirPods wouldn't answer", 0, asking)
        assertTrue(hasRow(SettingSpecs.TransparencyCustomization.title, needs))
        assertFalse(opens(SettingSpecs.TransparencyCustomization))
        assertTrue("EN 352 is still there", opens(SettingSpecs.HearingProtection))
        open(SubRoute.HearingProtection)
        assertTrue(hasRow(SettingSpecs.LoudSoundReduction.title, needs))
        switch(SettingSpecs.LoudSoundReduction).assertIsNotEnabled().assertIsOff()
        open(SubRoute.TransparencyCustomization)
        assertEquals(0, compose.onAllNodes(sliders and isEnabled()).fetchSemanticsNodes().size)
        actAsAppleDevice(true)
        assertEquals(1, asking)
        assertEquals(0, rowsWith(needs))
    }

    @Test
    fun disconnectWhenNotWearingSaysWhatItNeeds() {
        showPages()
        open(SubRoute.AudioAndRouting)
        val title = R.string.lpui_disconnect_when_not_wearing
        val earDetection = R.string.lpui_disconnect_when_not_wearing_needs_ear_detection
        val rootModule = R.string.lpui_needs_root_module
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
        assertEquals(SimulatedCommonSettings().values, common.values)
    }

    private fun tap(text: Int) {
        compose.onNode(hasText(context.getString(text)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun setDevice(change: (DeviceUiState) -> DeviceUiState) {
        compose.runOnUiThread { devices = DevicesUiState(listOf(change(devices.devices.single()))) }
        compose.waitForIdle()
    }

    /** The rows on the page have the same texts as the sheet. */
    private fun inSheet(text: Int) = compose.onAllNodes(hasText(context.getString(text)) and hasAnyAncestor(isDialog()))

    private val isSheetOpen get() = compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()

    private fun openSheet(setting: SettingSpec) {
        compose.onNode(hasText(context.getString(setting.title)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil { isSheetOpen }
        compose.waitForIdle()
    }

    private fun pick(text: Int) {
        compose.onNode(hasText(context.getString(text)) and hasClickAction() and hasAnyAncestor(isDialog()))
            .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil { !isSheetOpen }
    }

    private val rules get() = devices.devices.single().settings.let { it.incomingCalls to it.media }

    @Test
    fun customStaysUntilAChoiceIsPicked() {
        val custom = TakeoverRule(whenFree = false, whenIdle = true, whenPlaying = false)
        showPages()
        open(SubRoute.AutomaticConnections)
        for (setting in listOf(SettingSpecs.IncomingCalls, SettingSpecs.MediaPlayback)) {
            setDevice { it.copy(settings = it.settings.copy(incomingCalls = custom, media = custom)) }
            changes = 0
            assertEquals("Both rows say so", 2, rowsWith(R.string.lpui_custom))
            openSheet(setting)
            assertEquals(1, inSheet(R.string.lpui_takeover_custom_idle).fetchSemanticsNodes().size)
            // It only says what is saved
            pick(R.string.lpui_custom)
            assertEquals(0, changes)
            assertEquals(custom to custom, rules)

            openSheet(setting)
            pick(R.string.lpui_takeover_when_idle)
            assertEquals(1, changes)
            val rule = TakeoverChoice.WhenIdle.rule
            assertEquals(if (setting == SettingSpecs.IncomingCalls) rule to custom else custom to rule, rules)

            openSheet(setting)
            assertEquals(0, inSheet(R.string.lpui_custom).fetchSemanticsNodes().size)
            // Picking it again sends nothing
            pick(R.string.lpui_takeover_when_idle)
            assertEquals(1, changes)
        }
    }

    @Test
    fun closingASheetWritesNothingAndKeepsThePage() {
        showPages()
        open(SubRoute.AutomaticConnections)
        val before = rules
        for (setting in listOf(SettingSpecs.IncomingCalls, SettingSpecs.MediaPlayback)) {
            openSheet(setting)
            tap(R.string.lpui_done)
            compose.waitUntil { !isSheetOpen }
            openSheet(setting)
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitUntil { !isSheetOpen }
            for (grip in listOf(setting.title, R.string.lpui_takeover_never)) {
                openSheet(setting)
                compose.onNode(hasText(context.getString(grip)) and hasAnyAncestor(isDialog())).performTouchInput {
                    down(center)
                    repeat(12) { moveBy(Offset(0f, 90f)) }
                    up()
                }
                compose.waitUntil { !isSheetOpen }
            }
        }
        assertEquals(before, rules)
        assertEquals(0, changes)
        assertEquals(1, rowsWith(R.string.lpui_connection_rules))
    }

    @Test
    fun aSheetClosesWhenItsPairIsGone() {
        showPages()
        open(SubRoute.AutomaticConnections)
        openSheet(SettingSpecs.MediaPlayback)
        val own = devices.devices.single()
        val other = own.copy(id = "other")
        // Away: still the same pair
        compose.runOnUiThread { devices = DevicesUiState(listOf(other, own.copy(connection = DeviceConnectionState.Offline)), "other") }
        compose.waitForIdle()
        assertTrue(isSheetOpen)
        // Unpaired
        compose.runOnUiThread { devices = DevicesUiState(listOf(other), "other") }
        compose.waitUntil { !isSheetOpen }
        assertEquals(0, changes)
    }

    /** Also worth running with a small screen and large text: `wm size 720x1280`, `wm density 320`, font_scale 2.0. */
    @Test
    fun everyChoiceCanBeReached() {
        val custom = TakeoverRule(whenFree = true, whenIdle = false, whenPlaying = true)
        granted = false
        showPages()
        setDevice { it.copy(settings = it.settings.copy(incomingCalls = custom, media = custom)) }
        open(SubRoute.AutomaticConnections)
        for (setting in listOf(SettingSpecs.IncomingCalls, SettingSpecs.MediaPlayback)) {
            openSheet(setting)
            val texts = TakeoverChoice.entries.map { it.label } + R.string.lpui_custom +
                if (setting == SettingSpecs.IncomingCalls) R.string.lpui_incoming_calls_footer else R.string.lpui_media_footer
            texts.forEach { inSheet(it)[0].performScrollTo().assertIsDisplayed() }
            pick(R.string.lpui_takeover_never)
        }
        assertEquals(TakeoverChoice.Never.rule to TakeoverChoice.Never.rule, rules)
    }

    @Test
    fun anUnknownConnectionRuleHasNoCheckmark() {
        showPages()
        setDevice { it.copy(settings = it.settings.copy(connectionRule = null)) }
        open(SubRoute.AutomaticConnections)
        fun checkmarks() = compose.onAllNodes(hasContentDescription(context.getString(R.string.lpui_selected)), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        assertEquals(0, checkmarks())
        tap(R.string.lpui_connect_when_last_connected)
        assertEquals(1, checkmarks())
        assertEquals(ConnectionRule.WhenLastConnected, devices.devices.single().settings.connectionRule)
    }

    @Test
    fun librePodsOwnSettingsWorkWhileTheAirPodsAreAway() {
        showPages()
        setDevice { it.copy(connection = DeviceConnectionState.Offline) }
        fun isUsable(text: Int) = compose.onAllNodes(hasText(context.getString(text)) and hasClickAction() and isEnabled())
            .fetchSemanticsNodes().isNotEmpty()

        open(MainTab.AirPods)
        assertTrue(opens(SettingSpecs.AudioAndRouting))
        assertFalse(opens(SettingSpecs.Accessibility))
        open(SubRoute.AudioAndRouting)
        assertTrue(opens(SettingSpecs.ConnectToThisPhone))
        assertTrue(opens(SettingSpecs.Microphone))
        assertFalse(opens(SettingSpecs.Equalizer))
        switch(SettingSpecs.PersonalizedVolume).assertIsNotEnabled()

        open(SubRoute.AutomaticConnections)
        ConnectionRule.entries.forEach { assertFalse(isUsable(it.label)) }
        switch(SettingSpecs.ConnectWhenFree).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        switch(SettingSpecs.RulesWhenBluetoothTurnsOn).assertIsEnabled()
        openSheet(SettingSpecs.IncomingCalls)
        pick(R.string.lpui_takeover_when_free)
        openSheet(SettingSpecs.MediaPlayback)
        pick(R.string.lpui_takeover_never)
        val settings = devices.devices.single().settings
        assertEquals(false, settings.connectWhenFree)
        assertEquals(TakeoverChoice.WhenFree.rule to TakeoverChoice.Never.rule, rules)

        open(SubRoute.Microphone)
        MicrophoneMode.entries.forEach { assertFalse(isUsable(it.label)) }
        assertTrue(opens(SettingSpecs.HiResMicrophone))
        open(SubRoute.HiResMicrophone)
        switch(SettingSpecs.HiResMicNoiseReduction).assertIsEnabled()
    }

    @Test
    fun hiResSwitchGreysOutTheRestAndKeepsIt() {
        showPages()
        open(SubRoute.HiResMicrophone)
        val others = listOf(
            SettingSpecs.HiResMicBluetoothApps, SettingSpecs.HiResMicAppCalls, SettingSpecs.HiResMicNoiseReduction,
            SettingSpecs.HiResMicSilentStart, SettingSpecs.HiResMicWaitForQuiet,
        )
        changeMic { HiResMicSettings(enabled = true, onlyBluetoothApps = false, appCalls = true) }
        others.forEach { switch(it).assertIsEnabled() }
        val before = common.values.hiResMic
        switch(SettingSpecs.HiResMic).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        others.forEach { switch(it).assertIsNotEnabled() }
        switch(SettingSpecs.HiResMicAppCalls).assertIsOn()
        assertEquals(before.copy(enabled = false), common.values.hiResMic)

        changeMic { it.copy(enabled = true, onlyBluetoothApps = true) }
        switch(SettingSpecs.HiResMicSilentStart).assertIsNotEnabled().assertIsOn()
        assertTrue(hasRow(R.string.lpui_hi_res_mic_silent_start, R.string.lpui_hi_res_mic_silent_start_unused))
    }

    private fun changeHeartRate(change: (HeartRateSettings) -> HeartRateSettings) {
        compose.runOnUiThread { common.update { it.copy(heartRate = change(it.heartRate)) } }
        compose.waitForIdle()
    }

    @Test
    fun heartRateMeasuresOnlyWhileItsPageIsOpenAndTheSwitchIsOn() {
        showPages()
        open(SubRoute.PrivacyAndSensors)
        assertEquals(0, measuring)
        switch(SettingSpecs.MeasureHeartRate).assertIsOff().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(1, measuring)
        assertEquals(1, rowsWith(context.getString(R.string.lpui_beats_per_minute, 72)))
        open(SubRoute.Battery)
        assertEquals(0, measuring)
        open(SubRoute.PrivacyAndSensors)
        assertEquals(1, measuring)
        setDevice { it.copy(connection = DeviceConnectionState.Offline) }
        assertEquals(0, measuring)
        assertEquals(1, rowsWith(R.string.lpui_heart_rate_not_connected))
        // LibrePods keeps it, so it still can be turned off
        switch(SettingSpecs.MeasureHeartRate).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertFalse(common.values.heartRate.measure)
    }

    @Test
    fun theHeartRateSwitchGreysOutTheRestAndKeepsIt() {
        showPages()
        open(SubRoute.PrivacyAndSensors)
        val others = listOf(SettingSpecs.HighHeartRateAlert, SettingSpecs.SaveToHealthConnect, SettingSpecs.AllowAppsToMeasure)
        changeHeartRate { HeartRateSettings(measure = true, background = HeartRateBackground.Every5Minutes, allowApps = true) }
        others.forEach { switch(it).assertIsEnabled().assertIsOn() }
        assertEquals(1, rowsWith(R.string.lpui_every_5_minutes))
        val before = common.values.heartRate
        switch(SettingSpecs.MeasureHeartRate).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        others.forEach { switch(it).assertIsNotEnabled().assertIsOn() }
        assertEquals(1, rowsWith(R.string.lpui_every_5_minutes))
        assertEquals(before.copy(measure = false), common.values.heartRate)
        assertEquals(0, changes)
    }

    @Test
    fun thePageSaysWhenAnotherDeviceHasTheAirPods() {
        live.value = LiveHeartRate.OtherDevice
        showPages()
        open(SubRoute.PrivacyAndSensors)
        changeHeartRate { it.copy(measure = true) }
        assertEquals(1, rowsWith(R.string.lpui_heart_rate_other_device))
        assertEquals(0, rowsWith(R.string.lpui_heart_rate_waiting))
        assertEquals("Only the button takes them", 0, measuredHere)
        compose.onNode(hasText(context.getString(R.string.lpui_heart_rate_use_here)) and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, measuredHere)
        live.value = LiveHeartRate.Waiting
        compose.waitForIdle()
        assertEquals(0, rowsWith(R.string.lpui_heart_rate_other_device))
        assertEquals(0, rowsWith(R.string.lpui_heart_rate_use_here))
        assertEquals(1, rowsWith(R.string.lpui_heart_rate_waiting))
    }

    @Test
    fun theAlertAsksForNotifications() {
        granted = false
        showPages()
        open(SubRoute.PrivacyAndSensors)
        changeHeartRate { it.copy(measure = true, background = HeartRateBackground.Always) }
        switch(SettingSpecs.HighHeartRateAlert).assertIsOff().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(AppPermission.Notifications), asked)
        assertEquals(1, rowsWith(R.string.lpui_needs_notifications))
        assertEquals(0, rowsWith(R.string.lpui_heart_rate_limit))
        compose.runOnUiThread { granted = true }
        compose.waitForIdle()
        switch(SettingSpecs.HighHeartRateAlert).assertIsOn()
        assertEquals(1, rowsWith(R.string.lpui_heart_rate_limit))
    }

    @Test
    fun theAlertSaysWhenItOnlyWorksOnThePage() {
        showPages()
        open(SubRoute.PrivacyAndSensors)
        val note = R.string.lpui_heart_rate_alert_page_only
        changeHeartRate { it.copy(measure = true) }
        assertEquals(1, rowsWith(note))
        changeHeartRate { it.copy(background = HeartRateBackground.Always) }
        assertEquals(0, rowsWith(note))
        assertEquals(1, rowsWith(R.string.lpui_heart_rate_limit))
        switch(SettingSpecs.HighHeartRateAlert).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(0, rowsWith(R.string.lpui_heart_rate_limit))
    }

    @Test
    fun hiResSaysWhatThePhoneIsMissing() {
        val none = PhoneAccess(audioRouting = true, bluetoothHook = false, systemHook = false)
        val values = CommonSettings(hiResMic = HiResMicSettings(enabled = true), access = none)
        var current by mutableStateOf(values)
        val fake = object : CommonSettingsStore {
            override val values get() = current
            override fun update(change: (CommonSettings) -> CommonSettings) {
                current = change(current)
            }
        }
        context = InstrumentationRegistry.getInstrumentation().targetContext
        state = LibrePodsUiState(context.getSharedPreferences("SettingRowsTest", Context.MODE_PRIVATE), host, common = fake)
        showPages()

        open(SubRoute.AutomaticConnections)
        switch(SettingSpecs.RulesWhenBluetoothTurnsOn).assertIsNotEnabled()
        assertTrue(hasRow(SettingSpecs.RulesWhenBluetoothTurnsOn.title, R.string.lpui_needs_bluetooth_hook))

        open(SubRoute.HiResMicrophone)
        switch(SettingSpecs.HiResMicAppCalls).assertIsNotEnabled()
        assertTrue(hasRow(SettingSpecs.HiResMicAppCalls.title, R.string.lpui_needs_system_hook))
        assertTrue(hasRow(SettingSpecs.HiResMicBluetoothApps.title, R.string.lpui_needs_bluetooth_hook))
        // On, it keeps every app from getting the mic. So it can still be turned off, but not on again.
        switch(SettingSpecs.HiResMicBluetoothApps).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        switch(SettingSpecs.HiResMicBluetoothApps).assertIsNotEnabled().assertIsOff()

        compose.runOnUiThread { current = values.copy(access = PhoneAccess(audioRouting = false)) }
        compose.waitForIdle()
        assertTrue(hasRow(SettingSpecs.HiResMic.title, R.string.lpui_needs_root_module))
        switch(SettingSpecs.HiResMicNoiseReduction).assertIsNotEnabled()
        switch(SettingSpecs.HiResMic).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        switch(SettingSpecs.HiResMic).assertIsNotEnabled().assertIsOff()
    }

    @Test
    fun incomingCallsAskForThePhonePermission() {
        granted = false
        showPages()
        open(SubRoute.AutomaticConnections)
        assertEquals(1, rowsWith(R.string.lpui_calls_need_phone))
        openSheet(SettingSpecs.IncomingCalls)
        tap(R.string.lpui_allow_phone_permission)
        assertEquals(listOf(AppPermission.Phone), asked)
        assertTrue(isSheetOpen)
        compose.runOnUiThread { granted = true }
        compose.waitForIdle()
        assertEquals(0, rowsWith(R.string.lpui_allow_phone_permission))
        tap(R.string.lpui_done)
        compose.waitUntil { !isSheetOpen }
        assertEquals(0, rowsWith(R.string.lpui_calls_need_phone))
        compose.runOnUiThread { granted = false }
        setDevice { it.copy(settings = it.settings.copy(incomingCalls = TakeoverChoice.Never.rule)) }
        assertEquals("Nothing to notice", 0, rowsWith(R.string.lpui_calls_need_phone))
    }

    @Test
    fun connectButtonSaysWhetherTheAirPodsAreNearby() {
        showPages()
        setDevice { it.copy(connection = DeviceConnectionState.Nearby) }
        open(MainTab.AirPods)
        assertEquals(0, rowsWith(R.string.lpui_try_to_connect))
        setDevice { it.copy(connection = DeviceConnectionState.Offline) }
        compose.onNode(hasText(context.getString(R.string.lpui_try_to_connect)) and hasClickAction()).assertIsEnabled()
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

    private fun rowsWith(text: Int) = rowsWith(context.getString(text))
    private fun rowsWith(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size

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
