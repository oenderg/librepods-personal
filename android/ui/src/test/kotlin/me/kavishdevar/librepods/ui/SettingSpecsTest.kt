package me.kavishdevar.librepods.ui

import me.kavishdevar.librepods.ui.alerts.AlertPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingSpecsTest {
    private val demo = FakeHost(demoTools)

    /** Like LibrePods, with a row for each area that is still on an old page. */
    private val libRePods = FakeHost(
        rows = { page ->
            when (page) {
                MainTab.AirPods, SubRoute.HearingHealth, SubRoute.ControlsAndGestures, SubRoute.Accessibility,
                -> listOf(HostRowGroup(null, listOf(HostRow(0) {})))
                else -> null
            }
        },
    )

    private fun offered(host: LibrePodsUiHost, device: DeviceUiState?) =
        SettingSpecs.all.filter { it.isAvailable(host, device) }.toSet()

    private fun keys(settings: Set<SettingSpec>) = settings.map { it.key }.toSet()

    private fun entries(translate: (String) -> String = { it }) = searchEntries(
        settings = SettingSpecs.all,
        text = { translate(englishStrings.getValue(it)) },
        englishText = { englishStrings.getValue(it) },
    )

    private fun List<SearchEntry>.find(query: String) = matching(query).map { it.setting }

    // Definitions

    @Test
    fun searchFindsIconPackOnAppearance() {
        val found = entries().find("icon pack").first()
        assertEquals(SettingSpecs.IconPack, found)
        assertEquals(SubRoute.AppAppearance, found.page)
    }

    @Test
    fun searchFindsTheGamesSwitchOnConnectToThisPhone() {
        val found = entries().matching("games").single()
        assertEquals(SettingSpecs.TakeoverNonMediaSession, found.setting)
        assertEquals("AirPods › Audio & Routing › Connect to This Phone", found.breadcrumb)
        assertFalse(found.setting.needsConnection)
    }

    @Test
    fun theSettingsPageOnlyHasRowsThatOpenAPage() {
        val rows = SettingSpecs.all.filter { it.page == MainTab.Settings }
        assertEquals(
            listOf(
                SettingSpecs.Appearance,
                SettingSpecs.Overlays,
                SettingSpecs.NotificationsAndQuickSettings,
                SettingSpecs.Advanced,
                SettingSpecs.About,
            ).toSet(),
            rows.toSet(),
        )
        assertTrue(rows.all { it.opens != null && it.badge != null })
    }

    @Test
    fun searchShowsThePathsOfTheMovedSettings() {
        val paths = entries().associate { it.setting to it.breadcrumb }
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.BatteryNotification])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.NotificationModeButtons])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.TileBatteryRing])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.TileRingSymbols])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.TileDisconnectedSymbols])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.TileSymbolSize])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.TileText])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.TileChargingIndicator])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.TapAction])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.DisconnectedAction])
        assertEquals("Settings › Notification & Quick Settings", paths[SettingSpecs.HoldAction])
        assertEquals("Settings › Advanced", paths[SettingSpecs.ActAsAppleDevice])
        assertEquals("Settings › Advanced", paths[SettingSpecs.BleScanning])
        assertEquals("Settings › Advanced › BLE Scanning Settings", paths[SettingSpecs.ScanMode])
        assertEquals("Settings › About LibrePods", paths[SettingSpecs.Licenses])
        assertTrue(SettingSpecs.TileBatteryRing in entries().find("quick settings tile"))
        assertTrue(SettingSpecs.TapAction in entries().find("quick settings tile"))
        assertTrue(SettingSpecs.DisconnectedAction in entries().find("quick settings tile"))
        assertTrue(SettingSpecs.HoldAction in entries().find("quick settings tile"))
    }

    @Test
    fun pagesSitUnderTheRowsThatOpenThem() {
        assertEquals(SubRoute.AppAdvanced, SubRoute.AppBleSettings.parent)
        assertEquals(SubRoute.AppAdvanced, SubRoute.AppUiExperiments.parent)
        assertEquals(SubRoute.AppAbout, SubRoute.AppLicenses.parent)
        // Saved while the page had only the tile's settings
        assertEquals(SubRoute.AppNotifications, decodeSubRoute("AppQuickSettingsTile", false))
    }

    @Test
    fun keysAreUnique() {
        val twice = SettingSpecs.all.groupBy { it.key }.filterValues { it.size > 1 }.keys
        assertEquals(emptySet<String>(), twice)
    }

    @Test
    fun everyPageCanBeOpened() {
        val routes = SettingSpecs.all.flatMap { it.page.path + listOfNotNull(it.opens) }.filterIsInstance<SubRoute>().toSet()
        routes.forEach { route ->
            val (key, flag) = route.encode()
            assertEquals(route, decodeSubRoute(key, flag))
            assertEquals("$route needs a row that opens it, on ${route.parent}", route.parent, SettingSpecs.opening(route)?.page)
        }
    }

    @Test
    fun everySubpageHasARowThatOpensIt() {
        val linked = SettingSpecs.all.mapNotNull { it.opens?.javaClass }.toSet()
        val pages = SubRoute::class.java.permittedSubclasses.orEmpty().toSet() - SubRoute.Search.javaClass
        assertTrue(pages.isNotEmpty())
        assertEquals(emptySet<Class<*>>(), pages - linked)
    }

    /** Whether each row really shows up on its page is checked on a device, in SettingRowsTest. */
    @Test
    fun everySettingHasARow() {
        val source = File("src/main/kotlin").walk().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        val rows = Regex("""(?:SettingSlot|\w+Row|\w+Slider)\(\s*(?:setting = )?SettingSpecs\.(\w+)""")
            .findAll(source).map { it.groupValues[1] }.toSet()
        val defined = SettingSpecs::class.java.declaredMethods
            .filter { it.returnType == SettingSpec::class.java && it.name.startsWith("get") }
            .map { it.name.removePrefix("get") }.toSet()
        assertEquals(SettingSpecs.all.size, defined.size)
        assertEquals(emptySet<String>(), defined - rows)
    }

    @Test
    fun hiddenSettingsLeadToOneThatIsShown() {
        SettingSpecs.all.forEach { setting ->
            val by = setting.reveal?.by?.invoke() ?: return@forEach
            assertNull("${by.key} is hidden itself", by.reveal)
            assertEquals("${setting.key} and ${by.key}", setting.demoOnly, by.demoOnly)
        }
    }

    @Test
    fun revealFollowsTheOtherSetting() {
        val state = LibrePodsUiState(fakePreferences(), demo)
        assertFalse(SettingSpecs.PaletteStyle.isShown(state, null))
        state.updateFollowMaterialColors(true)
        assertTrue(SettingSpecs.PaletteStyle.isShown(state, null))
        assertTrue(SettingSpecs.FollowMaterialColors.isShown(state, null))
    }

    @Test
    fun modesToCycleFollowsTapAction() {
        val state = LibrePodsUiState(fakePreferences(), FakeHost(), app = SimulatedAppSettings(fakePreferences()))
        for ((tap, showModes) in listOf(
            QsTileTapAction.OpenSheet to false,
            QsTileTapAction.OpenApp to false,
            QsTileTapAction.CycleModes to true,
            QsTileTapAction.ConnectOrDisconnect to false,
        )) {
            state.app.update { it.copy(tileTapAction = tap) }
            assertTrue(tap.name, SettingSpecs.DisconnectedAction.isShown(state, null))
            assertEquals(tap.name, showModes, SettingSpecs.ModesToCycle.isShown(state, null))
        }
    }

    @Test
    fun aRowOfTheOtherStyleLeadsToTheStyle() {
        val state = LibrePodsUiState(fakePreferences(), FakeHost(), app = SimulatedAppSettings(fakePreferences()))
        val liveOnly = listOf(SettingSpecs.AlertModeButtons, SettingSpecs.ModeChangeAlerts, SettingSpecs.PillSymbols)
        val islandOnly = listOf(
            SettingSpecs.CustomizeIsland, SettingSpecs.CustomizeCard,
            SettingSpecs.IslandKeepCompactVisible, SettingSpecs.IslandFontSize,
            SettingSpecs.IslandCompactTapAction, SettingSpecs.CardOpacity, SettingSpecs.CardBorderWidth,
        )
        fun shown(settings: List<SettingSpec>) = settings.map { it.isShown(state, null) }

        assertEquals(listOf(true, true, true), shown(liveOnly))
        assertEquals(islandOnly.map { false }, shown(islandOnly))
        state.app.update { it.copy(overlayStyle = OverlayStyle.IslandAndCard) }
        assertEquals(listOf(false, false, false), shown(liveOnly))
        assertEquals(islandOnly.map { true }, shown(islandOnly))
        (liveOnly + islandOnly).forEach { assertEquals(SettingSpecs.Style, it.reveal?.by?.invoke()) }
    }

    @Test
    fun accessibilityRowOnlyAppearsWithOverlayPreviewSupport() {
        assertFalse(SettingSpecs.IslandAccessibilityService.isAvailable(demo, fullDevice))
        assertFalse(SettingSpecs.IslandAccessibilityService.isAvailable(FakeHost(), fullDevice))
        val previewHost = object : LibrePodsUiHost by FakeHost() {
            override val supportsOverlayPreview = true
        }
        assertTrue(SettingSpecs.IslandAccessibilityService.isAvailable(previewHost, fullDevice))
    }

    @Test
    fun whatNeedsFluidCloudOrPillsIsLeftOutWithout() {
        fun missingOn(platform: AlertPlatform) =
            keys(offered(FakeHost(), fullDevice) - offered(FakeHost(alertPlatform = platform), fullDevice))

        assertEquals(setOf("alert_pill_symbols"), missingOn(AlertPlatform(fluidCloud = false, sdk = 36)))
        assertEquals(setOf("alert_pill_symbols", "mode_change_alerts"), missingOn(AlertPlatform(fluidCloud = false, sdk = 35)))
        assertEquals(emptySet<String>(), missingOn(AlertPlatform(fluidCloud = true, sdk = 35)))
    }

    // Availability

    @Test
    fun demoOffersEverythingThatCanBeOpened() {
        assertEquals(
            SettingSpecs.all.toSet() - SettingSpecs.NewDesign - SettingSpecs.IslandAccessibilityService,
            offered(demo, fullDevice),
        )
    }

    @Test
    fun librepodsLeavesOutWhatIsOnItsOldPages() {
        assertEquals(
            setOf(
                "media_volume",
                "hearing_assistance",
                "ui_experiments", "show_hero_switcher", "tabler_airpods_solid_tips",
                "show_volume_slider",
            ),
            keys(offered(demo, fullDevice) - offered(libRePods, fullDevice)),
        )
    }

    @Test
    fun whatIsNotReadyStaysListed() {
        val notReady = SettingSpecs.all.filterNot { it.isReady }
        assertEquals(
            setOf(
                "charging_case_sounds", "press_hold_assistant", "camera_remote",
            ),
            keys(notReady.toSet()),
        )
        assertTrue(offered(libRePods, fullDevice).containsAll(notReady))
        assertTrue(offered(demo, fullDevice).containsAll(notReady))
        // AirPods that can't have them don't list them either
        val noStem = fullDevice.copy(settings = fullDevice.settings.copy(holdModes = null))
        assertEquals(
            emptySet<String>(),
            keys(offered(libRePods, noStem).filterNot { it.isReady }.toSet()),
        )
    }

    @Test
    fun nothingUnfinishedOutsideTheDemo() {
        assertEquals(emptyList<SettingSpec>(), offered(FakeHost(), fullDevice).filter { it.demoOnly })
        assertFalse(SettingSpecs.HeroSwitcher in offered(FakeHost(), fullDevice))
    }

    @Test
    fun linkGoesAwayWhenItsPageWouldBeEmpty() {
        val simple = fullDevice.copy(settings = DeviceSettings())
        assertFalse(SettingSpecs.Accessibility.isAvailable(FakeHost(), simple))
        assertTrue(SettingSpecs.Accessibility.isAvailable(FakeHost(), fullDevice))
        // A row for an old page counts
        assertTrue(SettingSpecs.Accessibility.isAvailable(libRePods, simple))
    }

    @Test
    fun hearingSettingsNeedTheModelNotAValue() {
        val ofTransparency = SettingSpecs.all.filter { it.page == SubRoute.TransparencyCustomization }.toSet()
        assertEquals(7, ofTransparency.size)
        val all = ofTransparency + SettingSpecs.TransparencyCustomization + SettingSpecs.LoudSoundReduction
        assertTrue(offered(FakeHost(), fullDevice).containsAll(all))
        // Nobody has asked the AirPods yet
        val unknown = fullDevice.copy(settings = fullDevice.settings.copy(loudSoundReduction = null, customTransparency = null))
        assertEquals(offered(FakeHost(), fullDevice), offered(FakeHost(), unknown))
        val others = fullDevice.copy(info = fullDevice.info.copy(supportsLoudSoundReduction = false))
        assertEquals(emptySet<SettingSpec>(), offered(FakeHost(), others) intersect all)
    }

    @Test
    fun ownVoiceGoesAwayOnceTheAirPodsLeaveItOut() {
        val custom = fullDevice.settings.customTransparency!!
        val without = custom.copy(levels = custom.levels - TransparencyLevel.OwnVoice)
        val device = fullDevice.copy(settings = fullDevice.settings.copy(customTransparency = without))
        assertEquals(setOf(SettingSpecs.OwnVoiceAmplification), offered(FakeHost(), fullDevice) - offered(FakeHost(), device))
    }

    @Test
    fun heartRateNeedsTheSensor() {
        val ofHeartRate = SettingSpecs.all.filter { it.page == SubRoute.PrivacyAndSensors }.toSet()
        assertEquals(6, ofHeartRate.size)
        assertTrue(offered(FakeHost(), fullDevice).containsAll(ofHeartRate + SettingSpecs.PrivacyAndSensors))
        val noSensor = fullDevice.copy(info = fullDevice.info.copy(supportsHeartRate = false))
        assertEquals(emptySet<SettingSpec>(), offered(FakeHost(), noSensor) intersect (ofHeartRate + SettingSpecs.PrivacyAndSensors))
    }

    @Test
    fun missingFeaturesAreNotOffered() {
        val basic = DeviceUiState(
            id = "basic",
            info = fullDevice.info.copy(
                supportsHeartRate = false,
                supportsLoudSoundReduction = false,
                serialNumber = "",
                firmwareVersion = "",
            ),
            connection = DeviceConnectionState.Connected,
            lastConnectedLabel = "",
        )
        val offered = offered(demo, basic).filter { it.page.tab == MainTab.AirPods }.toSet()
        assertEquals(
            setOf(
                SettingSpecs.MediaVolume,
                SettingSpecs.AudioAndRouting,
                SettingSpecs.HearingHealth,
                SettingSpecs.Battery,
                SettingSpecs.DeviceName,
                SettingSpecs.ConnectToThisPhone,
                SettingSpecs.RulesWhenBluetoothTurnsOn,
                SettingSpecs.TakeoverNonMediaSession,
                SettingSpecs.HearingAssistance,
                SettingSpecs.ChargingNotifications,
            ),
            offered,
        )
        val noOffSetting = fullDevice.copy(listeningMode = fullDevice.listeningMode?.copy(offSettingSupported = false))
        assertEquals(setOf(SettingSpecs.OffListeningMode), offered(demo, fullDevice) - offered(demo, noOffSetting))
    }

    @Test
    fun awayAirPodsKeepTheirSettings() {
        val away = fullDevice.copy(connection = DeviceConnectionState.Offline)
        assertEquals(offered(demo, fullDevice), offered(demo, away))
        assertEquals(offered(demo, fullDevice), offered(demo, null))
    }

    @Test
    fun onlyWhatLibrePodsKeepsWorksWhileTheAirPodsAreAway() {
        val away = fullDevice.copy(connection = DeviceConnectionState.Nearby)
        val ofAirPods = SettingSpecs.all.filter { it.page.tab == MainTab.AirPods }
        assertEquals(
            setOf(
                "serial_number", "firmware_version", "audio_and_routing",
                "connect_to_this_phone", "incoming_calls", "media_playback", "takeover_non_mediasession", "connect_when_free", "rules_when_bluetooth_turns_on",
                "microphone", "hi_res_microphone", "hi_res_mic", "hi_res_mic_bluetooth_apps", "hi_res_mic_app_calls",
                "hi_res_mic_noise_reduction", "hi_res_mic_silent_start", "hi_res_mic_wait_for_quiet", "hi_res_mic_max_wait",
                "hi_res_mic_keep_on",
                "battery", "charging_notifications",
                "privacy_and_sensors", "measure_heart_rate", "heart_rate_in_background", "high_heart_rate_alert",
                "heart_rate_limit", "save_to_health_connect", "allow_apps_to_measure",
            ),
            keys(ofAirPods.filterNot { it.isBlocked(away) }.toSet()),
        )
        assertEquals("All need a pair", emptyList<SettingSpec>(), ofAirPods.filterNot { it.isBlocked(null) })
        assertEquals(emptyList<SettingSpec>(), ofAirPods.filter { it.isBlocked(fullDevice) })
        assertFalse(SettingSpecs.IconPack.isBlocked(null))
    }

    @Test
    fun everyPageOnTheWayIsUsableToo() {
        SettingSpecs.all.filter { !it.needsConnection }.forEach { setting ->
            setting.page.path.filterIsInstance<SubRoute>().forEach { page ->
                assertFalse("${setting.key} is behind $page", SettingSpecs.opening(page)!!.needsConnection)
            }
        }
    }

    // Search

    @Test
    fun everySettingIsFound() {
        val entries = entries()
        SettingSpecs.all.forEach { setting ->
            val words = listOf(setting.title) + listOfNotNull(setting.keywords, setting.section, setting.page.title)
            words.flatMap { englishStrings.getValue(it).split(", ") }.forEach { word ->
                assertTrue("${setting.key} by \"$word\"", setting in entries.find(word))
            }
        }
    }

    @Test
    fun pathComesFromThePage() {
        val paths = entries().associate { it.setting to it.breadcrumb }
        assertEquals("AirPods", paths[SettingSpecs.AudioAndRouting])
        assertEquals("AirPods › About", paths[SettingSpecs.DeviceName])
        assertEquals("AirPods › Audio & Routing › Microphone › Hi-Res Microphone", paths[SettingSpecs.HiResMic])
        assertEquals("Settings › Appearance", paths[SettingSpecs.DarkStyle])
        // Their choices are in a sheet, so search leads to the rows
        for (setting in listOf(SettingSpecs.IncomingCalls, SettingSpecs.MediaPlayback)) {
            assertEquals("AirPods › Audio & Routing › Connect to This Phone", paths[setting])
            assertNull(setting.opens)
        }
    }

    @Test
    fun titleMatchesComeFirst() {
        val found = entries().find("Volume")
        assertEquals(listOf(SettingSpecs.VolumeSwipe, SettingSpecs.MediaVolume), found.take(2))
        assertTrue(found.indexOf(SettingSpecs.PersonalizedVolume) < found.indexOf(SettingSpecs.ConversationAwareness))
        assertEquals(emptyList<SettingSpec>(), entries().find("zzz"))
    }

    @Test
    fun everyWordHasToMatch() {
        assertTrue(SettingSpecs.HeadGestures in entries().find("  nod   HEAD "))
        assertFalse(SettingSpecs.HeadGestures in entries().find("nod equalizer"))
    }

    @Test
    fun otherLanguagesFindTheirOwnWordsAndEnglishOnes() {
        val translated = mapOf("Equalizer" to "Égaliseur", "eq, bass, mid, treble, high, low, sound profile, custom eq" to "Bässe, Höhen")
        val entries = entries { translated[it] ?: "§" }
        assertEquals("Égaliseur", entries.single { it.setting == SettingSpecs.Equalizer }.title)
        listOf("égal", "egaliseur", "höhen", "HOHEN", "bässe", "treble", "equalizer").forEach {
            assertTrue(it, SettingSpecs.Equalizer in entries.find(it))
        }
        assertTrue(SettingSpecs.HeadGestures in entries.find("nod"))
        assertTrue(SettingSpecs.HeadGestures in entries.find("head gestures"))
    }

    @Test
    fun suggestionsExist() {
        SettingSpecs.suggested.forEach { assertNotNull(it) }
        assertTrue(SettingSpecs.all.containsAll(SettingSpecs.suggested))
    }

    @Test
    fun technicalAndEarlierNamesAreFound() {
        val entries = entries()
        assertTrue(SettingSpecs.RulesWhenBluetoothTurnsOn in entries.find("only connect by these rules"))
        for (word in listOf("aac-eld", "hfp", "aacp")) assertTrue(word, SettingSpecs.HiResMic in entries.find(word))
        for (word in listOf("sco", "voip")) assertTrue(word, SettingSpecs.HiResMicAppCalls in entries.find(word))
        assertTrue(SettingSpecs.HiResMicNoiseReduction in entries.find("deepfilternet"))
        assertTrue(SettingSpecs.HiResMicBluetoothApps in entries.find("only for apps that use the bluetooth mic"))
        assertTrue(SettingSpecs.HiResMicAppCalls in entries.find("system framework"))
        val jargon = Regex("""\b(AAC|HFP|SCO|AACP)""", RegexOption.IGNORE_CASE)
        val texts = SettingSpecs.all.flatMap { listOfNotNull(it.title, it.description) }.map(englishStrings::getValue)
        assertEquals(emptyList<String>(), texts.filter { jargon.containsMatchIn(it) })
    }

    // Texts

    /** One line on a phone has room for about 50 characters, two next to a switch for about 80. */
    @Test
    fun newerTextsStayShort() {
        val pages = setOf(
            SubRoute.AutomaticConnections,
            SubRoute.HiResMicrophone,
            SubRoute.HearingProtection,
            SubRoute.TransparencyCustomization,
        )
        val long = SettingSpecs.all.filter { it.page in pages }.mapNotNull { it.description }.map(englishStrings::getValue)
            .filter { it.length > 70 }
        assertEquals(emptyList<String>(), long)
    }

    /** A setting given to COUI's slider as it is stops the finger, see [rememberSliderDrag]. */
    @Test
    fun slidersStayUnderTheFinger() {
        val slider = Regex("""\bSlider\((?:(?!onValueChange)[\s\S])*?\bvalue = ([^\n]+),\n""")
        val values = File("src/main/kotlin").walk().filter { it.extension == "kt" && "import com.itos.coui.slider.Slider" in it.readText() }
            .flatMap { file -> slider.findAll(file.readText()).map { "${file.name}: ${it.groupValues[1]}" } }
            .toList()
        assertTrue("Only found $values", values.size >= 8)
        // A property of anything but the drag is the setting itself
        assertEquals(emptyList<String>(), values.filter { Regex(""": (?!drag\.)\w+\.\w+$""").containsMatchIn(it) })
    }

    @Test
    fun textsComeFromResources() {
        val hardcoded = Regex("""\b(?:title|text|subtitle|footer|value|message|label|contentDescription) = (?:if \(.*\) )?"[^"$]*[A-Z][^"]*"""")
        val found = File("src/main/kotlin").walk().filter { it.extension == "kt" }
            .flatMap { file -> file.readLines().filter { hardcoded.containsMatchIn(it) }.map { "${file.name}: ${it.trim()}" } }
            .filterNot { "label = \"[a-z]".toRegex().containsMatchIn(it) }
            .toList()
        assertEquals(emptyList<String>(), found)
    }
}
