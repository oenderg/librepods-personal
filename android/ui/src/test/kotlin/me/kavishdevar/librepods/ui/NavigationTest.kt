package me.kavishdevar.librepods.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {
    private val host = FakeHost()
    private val state = LibrePodsUiState(emptyPreferences(), host)

    @Test
    fun onlyAirPodsPagesBelongToAPair() {
        state.push(SubRoute.Battery, "one")
        state.push(SubRoute.AppAppearance, "one")
        assertEquals(listOf(OpenPage(SubRoute.Battery, "one"), OpenPage(SubRoute.AppAppearance)), host.opened)
    }

    @Test
    fun samePageOfAnotherPairIsAnotherPage() {
        state.selectPageTransitionStyle(PageTransitionStyle.Aosp)
        state.push(SubRoute.Battery, "one")
        state.push(SubRoute.Battery, "one")
        state.push(SubRoute.Battery, "two")
        assertEquals(listOf(OpenPage(SubRoute.Battery, "one"), OpenPage(SubRoute.Battery, "two")), state.inAppBackStack.toList())
        state.closePagesOf("two")
        assertEquals(listOf(OpenPage(SubRoute.Battery, "one")), state.inAppBackStack.toList())
    }

    @Test
    fun aNewStartGoesToTheLastMainTab() {
        state.selectPageTransitionStyle(PageTransitionStyle.Horizontal)
        state.selectTab(MainTab.Devices)
        state.selectTab(MainTab.Settings)
        state.push(SubRoute.AppAbout, null)
        state.start()
        assertEquals(MainTab.Devices, state.currentTab)
        assertEquals(emptyList<OpenPage>(), state.inAppBackStack.toList())
        state.start(MainTab.AirPods)
        assertEquals(MainTab.AirPods, state.currentTab)
    }
}
