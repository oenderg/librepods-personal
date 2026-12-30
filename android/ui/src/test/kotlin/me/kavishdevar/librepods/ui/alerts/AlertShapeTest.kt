package me.kavishdevar.librepods.ui.alerts

import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.ListeningModeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
        assertEquals(ShapedAlert(connected, AlertForm.Pill), settings.shapeOf(connected))
        assertEquals(ShapedAlert(moved, AlertForm.Banner), settings.shapeOf(moved))
        assertEquals(ShapedAlert(changed, AlertForm.Pill), settings.shapeOf(changed))
        assertEquals(ShapedAlert(low, AlertForm.Pill), settings.shapeOf(low))
    }

    @Test
    fun everythingOffStillWarnsAboutTheBattery() {
        val settings = AppSettings(connectedAlert = AlertStyle.Off, movedAlert = AlertStyle.Off, modeChangeAlerts = false)
        assertNull(settings.shapeOf(connected))
        assertNull(settings.shapeOf(connected.copy(takenOver = true)))
        assertNull(settings.shapeOf(moved))
        assertNull(settings.shapeOf(changed))
        assertEquals(ShapedAlert(low, AlertForm.Pill), settings.shapeOf(low))
    }

    @Test
    fun withoutListeningModeButtonsOnlyTheModeChangeHasThem() {
        val settings = AppSettings(listeningModeButtons = false)
        assertEquals(emptyList<ListeningMode>(), settings.shapeOf(connected)!!.buttons)
        assertEquals(3, settings.shapeOf(changed)!!.buttons.size)
    }

    @Test
    fun symbolsInThePillsAreASetting() {
        assertEquals(false, AppSettings().shapeOf(low)!!.symbols)
        val symbols = AppSettings(pillSymbols = true)
        listOf(connected, moved, changed, low).forEach { assertEquals(true, symbols.shapeOf(it)!!.symbols) }
    }

    @Test
    fun fourButtonsWhenOffIsAllowed() {
        val four = changed.copy(modes = modes.copy(offAllowed = true))
        assertEquals(ListeningMode.entries, AppSettings().shapeOf(four)!!.buttons)
    }
}
