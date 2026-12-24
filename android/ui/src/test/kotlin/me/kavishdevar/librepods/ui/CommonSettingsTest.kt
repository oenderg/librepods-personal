package me.kavishdevar.librepods.ui

import android.content.ContextWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonSettingsTest {
    private val store = SimulatedCommonSettings()
    private val state = LibrePodsUiState(fakePreferences(), FakeHost(), common = store)

    @Test
    fun sliderKeepsTheStepsOfTheOldPage() {
        assertEquals(listOf(0, 5, 10, 15, 20, 30, 45, 60), KeepOnSteps)
        assertEquals(listOf(5, 10, 15, 20, 30, 45, 60), MaxWaitSteps)
        for (steps in listOf(KeepOnSteps, MaxWaitSteps)) {
            steps.forEachIndexed { i, seconds -> assertEquals(i.toFloat(), sliderPosition(seconds, steps)) }
        }
    }

    @Test
    fun aValueBetweenTwoStepsIsShownBetweenThem() {
        assertEquals(1.4f, sliderPosition(7, KeepOnSteps), 0.001f)
        assertEquals(4.5f, sliderPosition(25, KeepOnSteps), 0.001f)
        assertEquals(0f, sliderPosition(3, MaxWaitSteps))
        assertEquals(6f, sliderPosition(90, MaxWaitSteps))
    }

    @Test
    fun onlyTheTimeThatCountsIsShown() {
        for (wait in listOf(true, false)) {
            store.update { it.copy(hiResMic = it.hiResMic.copy(waitForQuiet = wait)) }
            assertEquals(wait, SettingSpecs.HiResMicMaxWait.isShown(state, null))
            assertEquals(!wait, SettingSpecs.HiResMicKeepOn.isShown(state, null))
        }
    }

    @Test
    fun hiResNeedsTheRootModule() {
        assertTrue(CommonSettings(hiResMic = HiResMicSettings(enabled = true)).isHiResMicOn)
        assertFalse(CommonSettings().isHiResMicOn)
        assertFalse(
            CommonSettings(hiResMic = HiResMicSettings(enabled = true), access = PhoneAccess(audioRouting = false)).isHiResMicOn,
        )
    }

    @Test
    fun resetAppSettingsLeavesThemAlone() {
        val changed = CommonSettings(
            rulesWhenBluetoothTurnsOn = false,
            hiResMic = HiResMicSettings(true, false, true, true, false, false, 45, 7),
        )
        store.update { changed }
        state.reset(ContextWrapper(null))
        assertEquals(changed, store.values)
    }
}
