package me.kavishdevar.librepods.ui.alerts

import me.kavishdevar.librepods.ui.BatteryCharge
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.ListeningModeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertQueueTest {
    private var canSee = true
    private val queue = AlertQueue { canSee }
    private val device = AlertDevice("one", "AirPods", pods = 0)

    private fun modes(mode: ListeningMode, offAllowed: Boolean = false) = ListeningModeState(mode, offAllowed)

    private fun request(alert: LiveAlert, form: AlertForm = AlertForm.Pill, stillTrue: () -> Boolean = { true }) =
        AlertRequest(ShapedAlert(alert, form), stillTrue)

    private val connected = LiveAlert.Connected(device, BatteryReading(90))
    private val moved = LiveAlert.Moved(device, "Mac")
    private fun changed(mode: ListeningMode, offAllowed: Boolean = false) = LiveAlert.ModeChanged(device, modes(mode, offAllowed))
    private fun low(part: LowPart, percent: Int) = LiveAlert.LowBattery(device, part, BatteryReading(percent))

    private val shown get() = queue.showing?.shaped?.alert

    @Test
    fun aNewerAlertReplacesTheShowingOne() {
        queue.offer(request(connected))
        val post = queue.offer(request(moved, AlertForm.Banner))!!
        assertFalse(post.inPlace)
        assertEquals(moved, shown)
    }

    @Test
    fun quickSqueezesUpdateOnePill() {
        assertFalse(queue.offer(request(changed(ListeningMode.Transparency)))!!.inPlace)
        assertTrue(queue.offer(request(changed(ListeningMode.Adaptive)))!!.inPlace)
        assertEquals(changed(ListeningMode.Adaptive), shown)
    }

    @Test
    fun anotherNumberOfButtonsNeedsANewAlert() {
        queue.offer(request(changed(ListeningMode.Transparency)))
        assertFalse(queue.offer(request(changed(ListeningMode.Adaptive, offAllowed = true)))!!.inPlace)
    }

    @Test
    fun aSqueezeMovesTheHighlightOfAnOpenBannerWithButtons() {
        val banner = connected.copy(modes = modes(ListeningMode.Transparency))
        queue.offer(request(banner, AlertForm.Banner))
        val post = queue.offer(request(changed(ListeningMode.Adaptive)))!!
        assertTrue(post.inPlace)
        assertEquals(banner.copy(modes = modes(ListeningMode.Adaptive)), shown)
        assertEquals(AlertForm.Banner, post.request.shaped.form)
    }

    @Test
    fun aSqueezeReplacesAPill() {
        // It might be closed, and then only the new mode's symbol shows that something changed
        queue.offer(request(connected.copy(modes = modes(ListeningMode.Transparency))))
        assertFalse(queue.offer(request(changed(ListeningMode.Adaptive)))!!.inPlace)
        assertEquals(changed(ListeningMode.Adaptive), shown)
    }

    @Test
    fun lowBatteryWaitsForItsTurn() {
        queue.offer(request(connected))
        assertNull(queue.offer(request(low(LowPart.AirPods, 15))))
        assertEquals(connected, shown)
        queue.finished()
        assertEquals(low(LowPart.AirPods, 15), shown)
    }

    @Test
    fun lowBatteryIsNotCutShortAndTheNewestOtherAlertFollowsIt() {
        queue.offer(request(low(LowPart.AirPods, 20)))
        assertNull(queue.offer(request(connected)))
        assertNull(queue.offer(request(moved)))
        assertEquals(low(LowPart.AirPods, 20), shown)
        queue.finished()
        assertEquals(moved, shown)
        assertNull(queue.finished())
        assertNull(shown)
    }

    @Test
    fun tenPercentTakesTheWaitingPlaceOfTwenty() {
        queue.offer(request(connected))
        queue.offer(request(low(LowPart.AirPods, 20)))
        queue.offer(request(low(LowPart.AirPods, 10)))
        queue.finished()
        assertEquals(low(LowPart.AirPods, 10), shown)
        assertNull(queue.finished())
    }

    @Test
    fun bothLowBatteriesShowOneAfterTheOther() {
        queue.offer(request(low(LowPart.AirPods, 20)))
        assertNull(queue.offer(request(low(LowPart.Case, 20))))
        queue.finished()
        assertEquals(low(LowPart.Case, 20), shown)
    }

    @Test
    fun whatIsNoLongerTrueIsDropped() {
        var isLow = true
        queue.offer(request(connected))
        queue.offer(request(low(LowPart.AirPods, 20), stillTrue = { isLow }))
        isLow = false
        assertNull(queue.finished())
    }

    @Test
    fun aWarningThatIsNotTrueAsItComesIsDropped() {
        assertNull(queue.offer(request(low(LowPart.Case, 20), stillTrue = { false })))
        assertNull(shown)
        canSee = false
        assertNull(queue.offer(request(low(LowPart.Case, 20), stillTrue = { false })))
        assertFalse(queue.isHolding)
    }

    @Test
    fun aMissingLevelDoesNotPartTheAirPods() {
        val charging = BatteryReading(90, BatteryCharge.Charging)
        assertFalse(open(90).copy(left = null, right = charging).isSplit)
        assertFalse(open(90).copy(left = charging, right = null).isSplit)
        assertTrue(open(90).copy(right = charging).isSplit)
    }

    @Test
    fun theAirPodsShareARingAsOnTheirPage() {
        fun inCase(percent: Int) = BatteryReading(percent, BatteryCharge.Charging)
        fun split(left: BatteryReading, right: BatteryReading) = open(90).copy(left = left, right = right).isSplit
        assertTrue(split(inCase(40), inCase(80)))
        assertFalse(split(inCase(80), inCase(84)))
        assertTrue(split(inCase(80), BatteryReading(84)))
    }

    @Test
    fun buttonsFollowTheMode() {
        queue.offer(request(connected.copy(modes = modes(ListeningMode.Transparency)), AlertForm.Banner))
        assertTrue(queue.follow(device.id, modes(ListeningMode.NoiseCancellation))!!.inPlace)
        assertNull(queue.follow("other", modes(ListeningMode.Adaptive)))
        assertEquals(connected.copy(modes = modes(ListeningMode.NoiseCancellation)), shown)
    }

    @Test
    fun aChangeOfTheDrawerDropsAllButLowBatteryWarnings() {
        queue.offer(request(connected))
        assertTrue(queue.dropAllButWarnings())
        queue.finished()

        queue.offer(request(low(LowPart.Case, 20)))
        // Waits behind the warning, and goes
        queue.offer(request(moved))
        queue.offer(request(low(LowPart.AirPods, 20)))
        assertFalse(queue.dropAllButWarnings())
        assertEquals(low(LowPart.Case, 20), shown)
        queue.finished()
        assertEquals(low(LowPart.AirPods, 20), shown)
        queue.finished()
        assertNull(shown)
    }

    private fun open(left: Int) = LiveAlert.CaseOpen(device, BatteryReading(left), BatteryReading(90), BatteryReading(80))

    @Test
    fun anAirPodLeavingOrReturningRedrawsTheCase() {
        queue.offer(request(open(90), AlertForm.Banner))
        val out = open(90).copy(left = BatteryReading(90, BatteryCharge.Charging))
        assertTrue(queue.updateCase(request(out, AlertForm.Banner))!!.inPlace)
        assertEquals(out, shown)
    }

    @Test
    fun aLevelThatAppearsRedrawsTheCaseButAPercentDoesNot() {
        val unknownCase = open(90).copy(case = null)
        queue.offer(request(unknownCase, AlertForm.Banner))
        assertNull(queue.updateCase(request(unknownCase.copy(left = BatteryReading(70)), AlertForm.Banner)))
        assertTrue(queue.updateCase(request(open(70), AlertForm.Banner))!!.inPlace)
        assertNull(queue.updateCase(request(open(60), AlertForm.Banner)))
    }

    @Test
    fun aLevelThatComesAndGoesRedrawsTheCaseOnlyOnce() {
        queue.offer(request(open(90).copy(case = null), AlertForm.Banner))
        assertTrue(queue.updateCase(request(open(90), AlertForm.Banner))!!.inPlace)
        repeat(2) {
            assertNull(queue.updateCase(request(open(90).copy(left = null, case = null), AlertForm.Banner)))
            assertNull(queue.updateCase(request(open(90), AlertForm.Banner)))
        }
    }

    @Test
    fun aLevelThatWentMissingStaysInTheNextRedraw() {
        queue.offer(request(open(90), AlertForm.Banner))
        val out = open(90).copy(left = BatteryReading(90, BatteryCharge.Charging), case = null)
        assertTrue(queue.updateCase(request(out, AlertForm.Banner))!!.inPlace)
        assertEquals(out.copy(case = BatteryReading(80)), shown)
    }

    @Test
    fun anUpdateOfTheCaseNeverOpensItsBannerAgain() {
        queue.offer(request(open(90), AlertForm.Banner))
        queue.offer(request(moved))
        val out = open(90).copy(left = BatteryReading(90, BatteryCharge.Charging))
        assertNull(queue.updateCase(request(out, AlertForm.Banner)))
        assertEquals(moved, shown)
    }

    @Test
    fun lowBatteryIsKeptUntilAPillCanBeSeen() {
        canSee = false
        assertNull(queue.offer(request(low(LowPart.AirPods, 20))))
        assertTrue(queue.isHolding)
        assertNull(queue.release())
        // The lower level takes its place
        assertNull(queue.offer(request(low(LowPart.AirPods, 10))))
        assertNull(queue.offer(request(low(LowPart.Case, 20))))
        canSee = true
        assertEquals(low(LowPart.AirPods, 10), queue.release()!!.request.shaped.alert)
        assertFalse(queue.isHolding)
        queue.finished()
        assertEquals(low(LowPart.Case, 20), shown)
    }

    @Test
    fun aKeptWarningThatIsNoLongerTrueIsDropped() {
        var isLow = true
        canSee = false
        queue.offer(request(low(LowPart.AirPods, 20), stillTrue = { isLow }))
        isLow = false
        canSee = true
        assertNull(queue.release())
        assertFalse(queue.isHolding)
    }

    @Test
    fun aWaitingWarningIsKeptIfItCannotBeSeenWhenItsTurnComes() {
        queue.offer(request(connected))
        queue.offer(request(low(LowPart.AirPods, 20)))
        canSee = false
        assertNull(queue.finished())
        assertTrue(queue.isHolding)
    }

    @Test
    fun aModeChangeCanBeTakenBack() {
        queue.offer(request(changed(ListeningMode.Adaptive)))
        assertFalse(queue.closeModeChange("other"))
        assertTrue(queue.closeModeChange(device.id))
        queue.offer(request(connected))
        assertFalse(queue.closeModeChange(device.id))
    }

    /** The earlier one updates in place, so it goes with the one taken back and no wrong mode stays. */
    @Test
    fun aChangeThatUpdatedAnEarlierOneIsTakenBackWithIt() {
        queue.offer(request(changed(ListeningMode.Adaptive)))
        assertTrue(queue.offer(request(changed(ListeningMode.Transparency)))!!.inPlace)
        assertTrue(queue.closeModeChange(device.id))
        assertNull(queue.finished())
    }

    @Test
    fun followingTheModeAlreadyShownDoesNothing() {
        queue.offer(request(changed(ListeningMode.Adaptive)))
        assertNull(queue.follow(device.id, modes(ListeningMode.Adaptive)))
    }

    @Test
    fun theOpenCaseSaysConnectedAndTheModeItself() {
        queue.offer(request(open(90), AlertForm.Banner))
        assertNull(queue.offer(request(connected)))
        assertNull(queue.offer(request(changed(ListeningMode.Adaptive))))
        assertTrue(shown is LiveAlert.CaseOpen)
        assertTrue(queue.hasCase(device.id))
    }

    @Test
    fun alsoWhileItWaitsForALowBatteryWarning() {
        queue.offer(request(low(LowPart.AirPods, 10), AlertForm.Pill))
        queue.offer(request(open(90), AlertForm.Banner))
        assertNull(queue.offer(request(connected)))
        assertTrue(queue.finished()!!.request.shaped.alert is LiveAlert.CaseOpen)
    }

    @Test
    fun aButtonComingOrGoingRedrawsTheCase() {
        queue.offer(request(open(90), AlertForm.Banner))
        fun update(alert: LiveAlert.CaseOpen) = queue.updateCase(request(alert, AlertForm.Banner))
        assertNotNull(update(open(90).copy(connect = CaseConnect.Offer)))
        assertNull(update(open(90).copy(connect = CaseConnect.Offer)))
        assertNotNull(update(open(90).copy(connect = CaseConnect.Connecting)))
        assertNotNull(update(open(90).copy(modes = modes(ListeningMode.Adaptive))))
        assertNotNull(update(open(90)))
    }

    @Test
    fun theCasesButtonsFollowTheMode() {
        queue.offer(request(open(90).copy(modes = modes(ListeningMode.Adaptive)), AlertForm.Banner))
        assertTrue(queue.follow(device.id, modes(ListeningMode.Transparency))!!.inPlace)
    }

    @Test
    fun closingTheCaseEndsOnlyItsBanner() {
        queue.offer(request(connected))
        assertFalse(queue.closeCase(device.id))
        queue.offer(request(open(90), AlertForm.Banner))
        assertFalse(queue.closeCase("other"))
        assertTrue(queue.closeCase(device.id))
    }

    @Test
    fun closingTheCaseDropsItsWaitingBanner() {
        queue.offer(request(low(LowPart.Case, 20)))
        queue.offer(request(open(90), AlertForm.Banner))
        assertFalse(queue.closeCase(device.id))
        assertNull(queue.finished())
    }

    @Test
    fun anAlertWithoutButtonsDoesNotFollow() {
        queue.offer(request(connected))
        assertNull(queue.follow(device.id, modes(ListeningMode.Adaptive)))
    }
}
