package me.kavishdevar.librepods.ui.alerts

import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.ListeningModeState
import me.kavishdevar.librepods.ui.colorOs
import me.kavishdevar.librepods.ui.isLow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlainAlertsTest {
    private val android17 = AlertPlatform(fluidCloud = false, sdk = 37)
    private val android16 = AlertPlatform(fluidCloud = false, sdk = 36)

    private val device = AlertDevice("one", "AirPods", pods = 0, case = 1)
    private val modes = ListeningModeState(ListeningMode.Adaptive, offAllowed = false)
    private val connected = LiveAlert.Connected(device, BatteryReading(90), modes)

    private fun shaped(alert: LiveAlert, platform: AlertPlatform) = AppSettings().shapeOf(alert, platform)!!

    private fun actions(state: ListeningModeState, platform: AlertPlatform) =
        shaped(connected.copy(modes = state), platform).actionModes(platform)

    @Test
    fun android17AndFluidCloudOfferEveryMode() {
        for (platform in listOf(colorOs, android17)) {
            assertEquals(
                listOf(ListeningMode.Transparency, ListeningMode.Adaptive, ListeningMode.NoiseCancellation),
                actions(modes, platform),
            )
            // Off is the one of four that is left out
            assertEquals(ListeningMode.entries - ListeningMode.Off, actions(modes.copy(offAllowed = true), platform))
        }
    }

    @Test
    fun android16OffersTheOtherModesWhichMakesRoomForOff() {
        assertEquals(listOf(ListeningMode.Transparency, ListeningMode.NoiseCancellation), actions(modes, android16))
        assertEquals(
            ListeningMode.entries - ListeningMode.Adaptive,
            actions(modes.copy(offAllowed = true), android16),
        )
    }

    @Test
    fun theTextNamesTheModeOnlyWithoutFluidCloudAndWithButtons() {
        assertNull(shaped(connected, colorOs).modeForText(colorOs))
        assertEquals(ListeningMode.Adaptive, shaped(connected, android17).modeForText(android17))
        assertEquals(ListeningMode.Adaptive, shaped(connected, android16).modeForText(android16))
        assertNull(shaped(connected.copy(modes = null), android16).modeForText(android16))
        // A mode change has the mode as its title
        val changed = ShapedAlert(LiveAlert.ModeChanged(device, modes), AlertForm.Banner)
        assertNull(changed.modeForText(android16))
        assertEquals(true, android16.mustNameMode())
        assertEquals(false, android17.mustNameMode())
    }

    @Test
    fun aLevelIsLowFrom20PercentWhileItIsCurrent() {
        assertEquals(true, BatteryReading(20).isLow)
        assertEquals(false, BatteryReading(21).isLow)
        assertEquals(false, BatteryReading(5, stale = true).isLow)
    }

    @Test
    fun textIsStyledOnlyWithoutFluidCloudAndInALiveUpdate() {
        assertEquals(false, colorOs.stylesText)
        assertEquals(true, android17.stylesText)
        assertEquals(true, android16.stylesText)
        assertEquals(false, AlertPlatform(fluidCloud = false, sdk = 35).stylesText)
    }

    private fun case(left: Int?, right: Int?, case: Int?, on: AlertDevice = device) = LiveAlert.CaseOpen(
        on,
        left?.let(::BatteryReading),
        right?.let(::BatteryReading),
        case?.let(::BatteryReading),
    ).levels().map { (part, reading) -> part to reading?.percent }

    @Test
    fun theCaseHasTheAirPodsAsOneUnlessTheyAreApart() {
        assertEquals(listOf(CasePart.AirPods to 94, CasePart.Case to 80), case(94, 96, 80))
        assertEquals(listOf(CasePart.Left to 60, CasePart.Right to 96, CasePart.Case to 80), case(60, 96, 80))
    }

    @Test
    fun anUnknownLevelIsMarkedAndNothingStandsInForACaseThatIsMissing() {
        assertEquals(listOf(CasePart.AirPods to 96, CasePart.Case to null), case(null, 96, null))
        assertEquals(listOf(CasePart.AirPods to null, CasePart.Case to 80), case(null, null, 80))
        assertEquals(listOf(CasePart.AirPods to 50), case(50, null, null, device.copy(case = null)))
    }
}
