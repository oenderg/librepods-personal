package me.kavishdevar.librepods.ui.alerts

import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.ListeningModeState
import me.kavishdevar.librepods.ui.OverlayStyle
import me.kavishdevar.librepods.ui.colorOs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

class AlertShapeTest {
    private val device = AlertDevice("one", "AirPods", pods = 0)
    private val modes = ListeningModeState(ListeningMode.Adaptive, offAllowed = false)
    private val connected = LiveAlert.Connected(device, BatteryReading(90), modes)
    private val moved = LiveAlert.Moved(device, "Mac")
    private val changed = LiveAlert.ModeChanged(device, modes)
    private val low = LiveAlert.LowBattery(device, LowPart.Case, BatteryReading(20))

    @Test
    fun theDefaults() {
        val settings = AppSettings()
        assertEquals(ShapedAlert(connected, AlertForm.Pill), settings.shapeOf(connected, colorOs))
        assertEquals(ShapedAlert(moved, AlertForm.Banner), settings.shapeOf(moved, colorOs))
        assertEquals(ShapedAlert(changed, AlertForm.Pill), settings.shapeOf(changed, colorOs))
        assertEquals(ShapedAlert(low, AlertForm.Pill), settings.shapeOf(low, colorOs))
    }

    @Test
    fun everythingOffStillWarnsAboutTheBattery() {
        val settings = AppSettings(connectedAlert = AlertStyle.Off, movedAlert = AlertStyle.Off, modeChangeAlerts = false)
        assertNull(settings.shapeOf(connected, colorOs))
        assertNull(settings.shapeOf(connected.copy(takenOver = true), colorOs))
        assertNull(settings.shapeOf(moved, colorOs))
        assertNull(settings.shapeOf(changed, colorOs))
        assertEquals(ShapedAlert(low, AlertForm.Pill), settings.shapeOf(low, colorOs))
    }

    @Test
    fun withoutListeningModeButtonsOnlyTheModeChangeHasThem() {
        val settings = AppSettings(listeningModeButtons = false)
        assertEquals(emptyList<ListeningMode>(), settings.shapeOf(connected, colorOs)!!.buttons)
        assertEquals(3, settings.shapeOf(changed, colorOs)!!.buttons.size)
    }

    @Test
    fun symbolsInThePillsAreASetting() {
        assertEquals(false, AppSettings().shapeOf(low, colorOs)!!.symbols)
        val symbols = AppSettings(pillSymbols = true)
        listOf(connected, moved, changed, low).forEach { assertEquals(true, symbols.shapeOf(it, colorOs)!!.symbols) }
    }

    private val android16 = AlertPlatform(fluidCloud = false, sdk = 36)
    private val android15 = AlertPlatform(fluidCloud = false, sdk = 35)
    private val case = LiveAlert.CaseOpen(device, BatteryReading(90), BatteryReading(90), BatteryReading(80), modes)

    @Test
    fun withoutFluidCloudALowBatteryPopsUp() {
        assertEquals(AlertForm.Pill, AppSettings().shapeOf(low, colorOs)!!.form)
        assertEquals(AlertForm.Banner, AppSettings().shapeOf(low, android16)!!.form)
        assertEquals(AlertForm.Banner, AppSettings().shapeOf(low, android15)!!.form)
        // Android 16 has the chip for the others
        assertEquals(AlertForm.Pill, AppSettings().shapeOf(connected, android16)!!.form)
        assertEquals(AlertForm.Pill, AppSettings().shapeOf(changed, android16)!!.form)
    }

    @Test
    fun beforeAndroid16APillActsAsABannerAndModeChangesArentTold() {
        val pills = AppSettings(connectedAlert = AlertStyle.Pill, movedAlert = AlertStyle.Pill)
        assertEquals(AlertForm.Banner, pills.shapeOf(connected, android15)!!.form)
        assertEquals(AlertForm.Banner, pills.shapeOf(moved, android15)!!.form)
        assertNull(pills.shapeOf(changed, android15))
        assertNull(AppSettings(connectedAlert = AlertStyle.Off).shapeOf(connected, android15))
        // Fluid Cloud has its pills on any Android
        assertEquals(AlertForm.Pill, pills.shapeOf(connected, AlertPlatform(fluidCloud = true, sdk = 35))!!.form)
    }

    @Test
    fun theIslandAndTheCardDrawAllButTheLowBattery() {
        val settings = AppSettings(overlayStyle = OverlayStyle.IslandAndCard)
        for (platform in listOf(colorOs, android16, android15)) {
            assertEquals(AlertWindow.Island to AlertForm.Pill, settings.shapeOf(connected, platform)!!.let { it.window to it.form })
            assertEquals(AlertWindow.Island to AlertForm.Banner, settings.shapeOf(moved, platform)!!.let { it.window to it.form })
            assertEquals(AlertWindow.Card, settings.shapeOf(case, platform)!!.window)
            assertNull(settings.shapeOf(changed, platform))
            assertNull(settings.shapeOf(low, platform)!!.window)
        }
    }

    @Test
    fun theSameChoicesTurnTheWindowsOff() {
        val off = AppSettings(
            overlayStyle = OverlayStyle.IslandAndCard,
            connectedAlert = AlertStyle.Off,
            movedAlert = AlertStyle.Off,
            caseAlert = CaseAlert.Off,
        )
        listOf(connected, moved, case).forEach { assertNull(off.shapeOf(it, colorOs)) }
    }

    @Test
    fun theCardHasNoModeButtonsAndTheIslandKeepsItsOwnTime() {
        val settings = AppSettings(overlayStyle = OverlayStyle.IslandAndCard)
        assertEquals(emptyList<ListeningMode>(), settings.shapeOf(case, colorOs)!!.buttons)
        assertEquals(4500.milliseconds, settings.shapeOf(connected, colorOs)!!.duration)
        assertEquals(4500.milliseconds, settings.shapeOf(moved, colorOs)!!.duration)
    }

    @Test
    fun fourButtonsWhenOffIsAllowed() {
        val four = changed.copy(modes = modes.copy(offAllowed = true))
        assertEquals(ListeningMode.entries, AppSettings().shapeOf(four, colorOs)!!.buttons)
    }
}
