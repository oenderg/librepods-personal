package me.kavishdevar.librepods.ui

import me.kavishdevar.librepods.ui.alerts.AlertStyle
import android.content.ContextWrapper
import com.materialkolor.PaletteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ResetTest {
    private val context = ContextWrapper(null)
    private val saved = mutableMapOf<String, Any?>()
    private val state = LibrePodsUiState(fakePreferences(saved), FakeHost())

    /** Reads every value of the state that is saved. */
    private fun values(state: LibrePodsUiState): Map<String, Any?> = state.javaClass.methods
        .filter { it.parameterCount == 0 && (it.name.startsWith("get") || it.name.startsWith("is")) }
        .filter { it.returnType.isPrimitive || it.returnType.isEnum }
        .associate { it.name to it.invoke(state) }

    private fun changeEverything() = with(state) {
        selectDarkThemeStyle(DarkThemeStyle.Gentle)
        updateFollowMaterialColors(true)
        updateDynamicColor(false)
        selectSeedColor(0xFF795548.toInt())
        selectPaletteStyle(PaletteStyle.Vibrant)
        updatePageScale(0.9f)
        updateColorfulBadges(false)
        selectBadgeStyle(BadgeStyle.Android)
        selectHeroConcept(2)
        updateShowHeroSwitcher(true)
        updateShowHeroCard(true)
        updateSpringOverscroll(true)
        updateShowVolumeSlider(false)
        updateContourGlow(false)
        updateShowDeviceTileCard(true)
        updateUsePodBatteryIcons(false)
        selectSearchPlacement(SearchPlacement.TopRight)
        selectIconPack(IconPack.Tabler)
        toggleIconPackFilled(false)
        toggleTablerAirPodsSolidTips(true)
        selectAirPodsTabIconPose(AirPodsTabIconPose.Case)
        selectAirPodsMaxTabIconStyle(AirPodsMaxTabIconStyle.M4)
        selectAirPodsCaseTabIconStyle(AirPodsCaseTabIconStyle.C2)
        toggleAlwaysCustomAirPodsTabIcon(false)
        toggleAlwaysCustomDevicesTabIcon(false)
        toggleHideNavBarTitles(true)
        selectPageTransitionStyle(PageTransitionStyle.Horizontal)
        updatePredictiveBack(false, context)
        selectThemeColorMode(ThemeColorMode.Dark)
    }

    @Test
    fun everythingSavedGoesBackToItsDefault() {
        val fresh = LibrePodsUiState(fakePreferences(), FakeHost())
        changeEverything()
        val changed = saved.keys.toSet()
        state.reset(context)
        assertEquals(values(fresh), values(state))
        // Also after a restart
        assertEquals(values(fresh), values(LibrePodsUiState(fakePreferences(saved), FakeHost())))
        // A setting added later has to be added to this test and to the reset. The last tab isn't a setting.
        val source = java.io.File("src/main/kotlin/me/kavishdevar/librepods/ui/UiState.kt").readText()
        val keys = Regex("""put\w+\("(\w+)"""").findAll(source).map { it.groupValues[1] }.toSet()
        assertEquals(keys - "last_main_tab" - "use_native_selectors" + "theme_color_mode", changed)
    }

    @Test
    fun resetKeepsTheDesignAndActAsAppleDevice() {
        state.app.update {
            it.copy(
                actAsAppleDevice = true,
                newDesign = false,
                connectedAlert = AlertStyle.Off,
                modeChangeAlerts = false,
                island = IslandConfig(offsetY = 99f, compactOpenAppOnTap = false),
                card = ProximityCardConfig(width = 720f, useVideo = true),
            )
        }
        assertNotEquals(AppSettings(), state.app.values)
        state.reset(context)
        assertEquals(AppSettings(actAsAppleDevice = true, newDesign = false), state.app.values)
    }

    @Test
    fun resetKeepsTheTab() {
        state.selectTab(MainTab.Devices)
        state.reset(context)
        assertEquals(MainTab.Devices, state.lastMainTab)
    }
}
