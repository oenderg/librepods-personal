package me.kavishdevar.librepods.ui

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
                MainTab.AirPods, SubRoute.AudioAndRouting, SubRoute.Microphone, SubRoute.HearingHealth,
                SubRoute.ControlsAndGestures, SubRoute.PrivacyAndSensors,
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

    // Availability

    @Test
    fun demoOffersEverythingThatCanBeOpened() {
        val behindUnfinishedPage = SettingSpecs.all.filter { it.page == SettingSpecs.TransparencyCustomization.opens }.toSet()
        assertEquals(SettingSpecs.all.toSet() - behindUnfinishedPage - SettingSpecs.NewDesign, offered(demo, fullDevice))
    }

    @Test
    fun librepodsLeavesOutWhatIsOnItsOldPages() {
        assertEquals(
            setOf(
                "media_volume",
                "connect_to_this_phone", "phone_call_routing", "media_audio_routing", "only_connect_by_rules",
                "hi_res_mic", "hi_res_mic_bluetooth_apps",
                "hearing_assistance", "heart_rate",
                "ui_experiments", "show_hero_switcher", "always_custom_airpods_tab_icon", "tabler_airpods_solid_tips",
                "always_custom_devices_tab_icon", "show_volume_slider",
            ),
            keys(offered(demo, fullDevice) - offered(libRePods, fullDevice)),
        )
    }

    @Test
    fun whatIsNotReadyStaysListed() {
        val notReady = SettingSpecs.all.filterNot { it.isReady }
        assertEquals(
            setOf(
                "charging_case_sounds", "loud_sound_reduction", "transparency_customization", "press_hold_assistant",
                "camera_remote", "charging_notifications", "live_update_chip",
            ),
            keys(notReady.toSet()),
        )
        assertTrue(offered(libRePods, fullDevice).containsAll(notReady))
        assertTrue(offered(demo, fullDevice).containsAll(notReady))
        // AirPods that can't have them don't list them either
        val noStem = fullDevice.copy(
            info = fullDevice.info.copy(supportsLoudSoundReduction = false),
            settings = fullDevice.settings.copy(holdModes = null),
        )
        assertEquals(
            setOf("charging_notifications", "live_update_chip"),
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
        val noSensors = FakeHost()
        assertFalse(SettingSpecs.PrivacyAndSensors.isAvailable(noSensors, fullDevice))
        assertTrue(SettingSpecs.PrivacyAndSensors.isAvailable(libRePods, fullDevice))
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
                SettingSpecs.PhoneCallRouting,
                SettingSpecs.MediaAudioRouting,
                SettingSpecs.OnlyConnectByRules,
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
        // Without any AirPods, only what is read from them is missing
        assertEquals(
            setOf(SettingSpecs.SerialNumber, SettingSpecs.FirmwareVersion),
            offered(demo, fullDevice) - offered(demo, null),
        )
        val usableWhileAway = SettingSpecs.all.filter { !it.needsConnection && it.page.tab == MainTab.AirPods }
        assertEquals(listOf(SettingSpecs.SerialNumber, SettingSpecs.FirmwareVersion), usableWhileAway)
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
        assertEquals("AirPods › Audio & Routing › Microphone", paths[SettingSpecs.HiResMic])
        assertEquals("Settings › Appearance", paths[SettingSpecs.DarkStyle])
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

    // Texts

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
