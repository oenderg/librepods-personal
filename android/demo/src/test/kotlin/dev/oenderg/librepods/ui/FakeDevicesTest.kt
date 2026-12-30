package dev.oenderg.librepods.ui

import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import me.kavishdevar.librepods.ui.BatteryPart
import me.kavishdevar.librepods.ui.DeviceConnectionState
import me.kavishdevar.librepods.ui.EqualizerBand
import me.kavishdevar.librepods.ui.EqualizerState
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.SettingChange
import me.kavishdevar.librepods.ui.TransparencyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FakeDevicesTest {
    private val fake = FakeDevices(CoroutineScope(Dispatchers.Unconfined), connectTime = Duration.ZERO)

    @Test
    fun connectingMovesTheDeviceToTheFrontAndDropsTheOther() {
        fake.connect("apmax")
        assertEquals(listOf("apmax", "app3", "app2"), fake.state.devices.map { it.id })
        assertEquals("apmax", fake.state.activeDevice?.id)
        assertEquals(DeviceConnectionState.Nearby, fake.state.device("app3")?.connection)
        assertNull(fake.state.connectingDeviceId)
    }

    @Test
    fun modesBelongToOneDevice() {
        fake.setListeningMode("app3", ListeningMode.Transparency)
        fake.setAdaptiveLevel("app3", 0.2f)
        assertEquals(ListeningMode.Transparency, fake.state.device("app3")?.listeningMode?.mode)
        assertEquals(0.2f, fake.state.device("app3")?.listeningMode?.adaptiveLevel)
        assertEquals(ListeningMode.Adaptive, fake.state.device("app2")?.listeningMode?.mode)
    }

    @Test
    fun equalizerBandsSurviveTurningItOff() {
        fake.setCustomEqualizer("app3", true)
        fake.setEqualizerBand("app3", EqualizerBand.Mid, 0.8f)
        fake.setCustomEqualizer("app3", false)
        assertEquals(EqualizerState(custom = false, mid = 0.8f), fake.state.device("app3")?.equalizer)
        assertEquals(EqualizerState(), fake.state.device("app2")?.equalizer)
    }

    @Test
    fun settingsBelongToOneDevice() {
        val before = fake.state.device("app2")!!.settings
        fake.change("app3", SettingChange.PersonalizedVolume(true))
        fake.change("app3", SettingChange.ToneVolume(80f))
        assertEquals(true, fake.state.device("app3")?.settings?.personalizedVolume)
        assertEquals(80f, fake.state.device("app3")?.settings?.toneVolume)
        assertEquals(before, fake.state.device("app2")?.settings)
    }

    @Test
    fun hearingSettingsAreKeptPerDevice() {
        val before = fake.state.device("app2")!!.settings
        fake.change("app3", SettingChange.LoudSoundReduction(false))
        fake.change("app3", SettingChange.Transparency(TransparencyLevel.Balance, 0.3f))
        val changed = fake.state.device("app3")!!.settings
        assertEquals(false, changed.loudSoundReduction)
        assertEquals(0.3f, changed.customTransparency?.levels?.get(TransparencyLevel.Balance))
        assertEquals(before, fake.state.device("app2")?.settings)
        assertEquals(setOf("app3", "app2"), fake.state.devices.filter { TransparencyLevel.OwnVoice in it.settings.customTransparency!!.levels }.map { it.id }.toSet())
    }

    @Test
    fun hidingOffLeavesOffMode() {
        fake.setOffModeAllowed("app3", true)
        fake.setListeningMode("app3", ListeningMode.Off)
        fake.setOffModeAllowed("app3", false)
        assertEquals(ListeningMode.Adaptive, fake.state.device("app3")?.listeningMode?.mode)
    }

    @Test
    fun batteryPreviewChangesOnlyTheTappedPart() {
        val before = fake.state.device("app3")!!.battery
        fake.cycleBatteryPreview("app3", BatteryPart.Left)
        val after = fake.state.device("app3")!!.battery
        assertNotEquals(before.left, after.left)
        assertEquals(before.copy(left = after.left), after)
    }

    @Test
    fun anOfflinePairShowsItsLevelsInGray() {
        assertEquals(true, fake.state.device("apmax")?.battery?.headset?.stale)
        fake.connect("apmax")
        assertEquals(false, fake.state.device("apmax")?.battery?.headset?.stale)
        fake.forget("app3")
        fake.forget("app2")
        fake.forget("apmax")
        assertEquals(true, fake.state.device("apmax")?.battery?.headset?.stale)
    }

    @Test
    fun theLastDeviceIsNotForgotten() {
        fake.forget("app3")
        fake.forget("app2")
        fake.forget("apmax")
        assertEquals(listOf("apmax"), fake.state.devices.map { it.id })
        assertEquals("apmax", fake.state.activeDevice?.id)
    }
}
