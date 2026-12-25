/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.external

import me.kavishdevar.librepods.core.data.apple.BuddyState
import me.kavishdevar.librepods.core.devices.SensorAccess
import me.kavishdevar.librepods.services.AirPodsPreferences
import me.kavishdevar.librepods.ui.HeartRateBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTarget(
    override var isConnected: Boolean = true,
    override var hrmState: BuddyState = BuddyState.INACTIVE,
    override var isWorn: Boolean = true,
    override var access: SensorAccess = SensorAccess.Yes,
    override var isOtherPlaying: Boolean = false,
) : HrmTarget {
    override val id: Any get() = this
    var starts = 0
    var stops = 0
    var startSucceeds = true
    var stopSucceeds = true
    var claims = 0

    override fun startHr(): Boolean {
        starts++
        if (startSucceeds) hrmState = BuddyState.WAITING
        return startSucceeds
    }

    override fun stopHr(): Boolean {
        stops++
        if (stopSucceeds) hrmState = BuddyState.INACTIVE
        return stopSucceeds
    }

    override fun claim(): Boolean {
        claims++
        return true
    }
}

class HrmSessionCoordinatorTest {
    private val gymmane = "uid:10001"
    private val other = "uid:10002"
    private val HOUR = 60L * 60 * 1000

    private var now = 0L

    /** Only apps want something, like when the PR's rules were written. */
    private var preferences = AirPodsPreferences(measureHeartRate = true, allowAppsToMeasure = true)

    private fun coordinator(target: FakeTarget?) =
        HrmSessionCoordinator(targetProvider = { target }, preferences = { preferences }, clockMs = { now }, maxSessionMs = HOUR * 8)

    private fun HrmSessionCoordinator.change(change: AirPodsPreferences.() -> AirPodsPreferences) {
        preferences = preferences.change()
        onPreferencesChanged()
    }

    @Test
    fun requestStartsMonitoringOnceAndReleaseStopsIt() {
        val t = FakeTarget()
        val c = coordinator(t)

        val snap = c.request(gymmane)
        assertEquals(1, t.starts)
        assertTrue(snap.externalSession)
        assertEquals(ExternalHrmState.WAITING, snap.state)

        c.release(gymmane)
        assertEquals(1, t.stops)
        assertEquals(BuddyState.INACTIVE, t.hrmState)
        assertFalse(c.snapshot().externalSession)
    }

    @Test
    fun duplicateRequestsNeverStartASecondSession() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.request(gymmane)
        c.request(gymmane)
        c.request(gymmane)
        assertEquals(1, t.starts)
    }

    @Test
    fun aPackageThatHoldsNoRequestCannotStopAnything() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.request(gymmane)
        c.release(other)
        assertEquals(0, t.stops)
        assertEquals(BuddyState.WAITING, t.hrmState)
    }

    @Test
    fun monitoringStopsOnlyWhenTheLastOwnerReleases() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.request(gymmane)
        c.request(other)
        assertEquals(1, t.starts)

        c.release(gymmane)
        assertEquals(0, t.stops)
        c.release(other)
        assertEquals(1, t.stops)
    }

    @Test
    fun requestWithoutDeviceIsAppliedWhenTheDeviceConnects() {
        val t = FakeTarget(isConnected = false)
        val c = coordinator(t)

        val snap = c.request(gymmane)
        assertEquals(0, t.starts)
        assertEquals(ExternalHrmState.NO_DEVICE, snap.state)

        t.isConnected = true
        c.update()
        assertEquals(1, t.starts)
        assertTrue(c.snapshot().externalSession)
    }

    @Test
    fun reconnectRestartsMonitoringForAnActiveRequest() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.request(gymmane)

        // Bluetooth drops: the device resets its state.
        t.isConnected = false
        t.hrmState = BuddyState.INACTIVE
        c.update()
        t.isConnected = true
        c.update()

        assertEquals(2, t.starts)
        assertEquals(BuddyState.WAITING, t.hrmState)
    }

    @Test
    fun reconnectWithoutOwnersDoesNothing() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.request(gymmane)
        c.release(gymmane)
        c.update()
        assertEquals(1, t.starts)
    }

    @Test
    fun releaseWhileDisconnectedDoesNotTryToStopAndClearsOwnership() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.request(gymmane)
        t.isConnected = false
        c.release(gymmane)
        assertEquals(0, t.stops)
        assertFalse(c.snapshot().externalSession)
    }

    @Test
    fun failedStartIsNotRecordedAsAnExternalSession() {
        val t = FakeTarget().apply { startSucceeds = false }
        val c = coordinator(t)
        assertFalse(c.request(gymmane).externalSession)
        c.release(gymmane)
        assertEquals(0, t.stops)
    }

    @Test
    fun noTargetMeansNoDeviceAndNoCrash() {
        val c = coordinator(null)
        assertEquals(ExternalHrmState.NO_DEVICE, c.request(gymmane).state)
        assertEquals(setOf(gymmane), c.snapshot().owners)
        assertNull(c.releaseAll().owners.firstOrNull())
    }

    @Test
    fun askingAgainDoesNotPushTheDeadlineBack() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.request(gymmane)
        now = 7 * HOUR
        c.request(gymmane)
        assertEquals(HOUR, c.msUntilNextDeadline())

        now = 8 * HOUR
        assertEquals(setOf(gymmane), c.expireDue())
        assertEquals(1, t.stops)
        assertNull(c.msUntilNextDeadline())
    }

    @Test
    fun eachOwnerHasItsOwnDeadline() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.request(gymmane)
        now = 3 * HOUR
        c.request(other)

        now = 8 * HOUR
        assertEquals(setOf(gymmane), c.expireDue())
        assertEquals(0, t.stops)
        assertEquals(3 * HOUR, c.msUntilNextDeadline())

        now = 11 * HOUR
        assertEquals(setOf(other), c.expireDue())
        assertEquals(1, t.stops)
    }

    @Test
    fun nothingExpiresEarly() {
        val c = coordinator(FakeTarget())
        c.request(gymmane)
        now = 8 * HOUR - 1
        assertTrue(c.expireDue().isEmpty())
    }

    @Test
    fun requestsSurviveTheTargetDisappearingAndComingBack() {
        var target: FakeTarget? = FakeTarget()
        val c = HrmSessionCoordinator(targetProvider = { target }, preferences = { preferences }, clockMs = { now })
        c.request(gymmane)

        target = null
        assertEquals(setOf(gymmane), c.snapshot().owners)

        val back = FakeTarget()
        target = back
        c.update()
        assertEquals(1, back.starts)
        assertTrue(c.snapshot().externalSession)
    }

    // One owner for the page, the background and apps

    private val HOLDS_NOTHING = AirPodsPreferences(measureHeartRate = true)

    @Test
    fun itRunsWhileAnyoneWantsItInEveryCombination() {
        for (bits in 0 until 128) {
            fun has(bit: Int) = bits and (1 shl bit) != 0
            val isOn = has(0)
            val isPageVisible = has(1)
            val isAlways = has(2)
            val hasApp = has(3)
            val allowsApps = has(4)
            val isWorn = has(5)
            val isStartedOnOldPage = has(6)
            // The app asked while it was still allowed to
            preferences = AirPodsPreferences(measureHeartRate = true, allowAppsToMeasure = true)
            val t = FakeTarget(isWorn = isWorn)
            val c = coordinator(t)
            if (hasApp) c.request(gymmane)
            c.setPageVisible(isPageVisible)
            c.setStartedOnOldPage(isStartedOnOldPage)
            c.change {
                AirPodsPreferences(
                    measureHeartRate = isOn,
                    allowAppsToMeasure = allowsApps,
                    heartRateBackground = if (isAlways) HeartRateBackground.Always else HeartRateBackground.Off,
                )
            }
            val expected = isOn && ((isPageVisible || isAlways) && isWorn || hasApp && allowsApps || isStartedOnOldPage)
            assertEquals("combination $bits", expected, t.hrmState != BuddyState.INACTIVE)
            c.change { copy(measureHeartRate = false) }
            assertEquals("combination $bits, off", BuddyState.INACTIVE, t.hrmState)
        }
    }

    @Test
    fun whoeverLeavesDoesNotStopTheOthers() {
        val t = FakeTarget()
        val c = coordinator(t)
        c.setPageVisible(true)
        assertFalse("The page wants it too", c.request(gymmane).externalSession)
        c.setPageVisible(false)
        assertTrue(c.snapshot().externalSession)
        c.change { copy(heartRateBackground = HeartRateBackground.Always) }
        c.release(gymmane)
        assertEquals(1, t.starts)
        assertEquals(0, t.stops)
        c.change { copy(heartRateBackground = HeartRateBackground.Off) }
        assertEquals(1, t.stops)
    }

    @Test
    fun appsAreRefusedUntilTheyAreAllowed() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget()
        val c = coordinator(t)
        assertTrue(c.request(gymmane).owners.isEmpty())
        assertFalse(c.acceptsApps)
        // The general switch has to be on as well
        preferences = AirPodsPreferences(measureHeartRate = false, allowAppsToMeasure = true)
        assertTrue(c.request(gymmane).owners.isEmpty())
        assertEquals(0, t.starts)
    }

    @Test
    fun takingThePermissionAwayEndsRequestsAndTellsTheService() {
        for (off in listOf<AirPodsPreferences.() -> AirPodsPreferences>(
            { copy(allowAppsToMeasure = false) },
            { copy(measureHeartRate = false) },
        )) {
            preferences = AirPodsPreferences(measureHeartRate = true, allowAppsToMeasure = true)
            val t = FakeTarget()
            val c = coordinator(t)
            var told = 0
            c.onAppsRefused = { told++ }
            c.onPreferencesChanged()
            assertEquals("Nobody to tell", 0, told)
            c.request(gymmane)
            c.change { copy(chargingNotifications = true) }
            assertEquals(0, told)
            c.change(off)
            assertEquals(1, told)
            assertEquals(1, t.stops)
            assertNull(c.msUntilNextDeadline())
            // It doesn't come back by itself
            c.change { AirPodsPreferences(measureHeartRate = true, allowAppsToMeasure = true) }
            assertEquals(1, t.starts)
        }
    }

    @Test
    fun alwaysPausesWithoutAnAirPodInAnEar() {
        preferences = HOLDS_NOTHING.copy(heartRateBackground = HeartRateBackground.Always)
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        t.isWorn = false
        c.update()
        assertEquals(BuddyState.INACTIVE, t.hrmState)
        t.isWorn = true
        c.update()
        assertEquals(2, t.starts)
    }

    @Test
    fun itStartsAgainWithGrowingPausesWhenItEndsByItself() {
        preferences = HOLDS_NOTHING.copy(heartRateBackground = HeartRateBackground.Always)
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        val pauses = List(6) {
            // LibrePods reopened its channel, or no value came
            t.hrmState = BuddyState.INACTIVE
            val pause = c.update()!!.inMs
            val starts = t.starts
            now += pause - 1
            c.update()
            assertEquals(starts, t.starts)
            now += 1
            c.update()
            assertEquals(starts + 1, t.starts)
            pause
        }
        assertEquals(listOf(5_000L, 15_000L, 60_000L, 300_000L, 300_000L, 300_000L), pauses)
        // A value ends the series
        t.hrmState = BuddyState.ACTIVE
        c.update()
        t.hrmState = BuddyState.INACTIVE
        assertEquals(5_000L, c.update()!!.inMs)
        // Putting an AirPod in doesn't wait
        t.isWorn = false
        c.update()
        t.isWorn = true
        val starts = t.starts
        c.update()
        assertEquals(starts + 1, t.starts)
    }

    @Test
    fun aFailedStopIsTriedAgain() {
        val t = FakeTarget().apply { stopSucceeds = false }
        val c = coordinator(t)
        c.request(gymmane)
        c.release(gymmane)
        assertEquals(1, t.stops)
        now += c.update()!!.inMs
        t.stopSucceeds = true
        c.update()
        assertEquals(BuddyState.INACTIVE, t.hrmState)
        assertNull(c.update())
    }

    // Every 5 Minutes

    private val SECOND = 1_000L
    private val MINUTE = 60_000L

    private fun rounds() {
        preferences = HOLDS_NOTHING.copy(heartRateBackground = HeartRateBackground.Every5Minutes)
    }

    private fun HrmSessionCoordinator.values(t: FakeTarget, count: Int) = repeat(count) {
        t.hrmState = BuddyState.ACTIVE
        now += 1_000
        onHeartRate()
    }

    @Test
    fun aRoundTakesFiveValuesAndTheNextOneStartsFiveMinutesLater() {
        rounds()
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        assertEquals(1, t.starts)
        now += 6_000
        c.values(t, 4)
        assertEquals(0, t.stops)
        c.values(t, 1)
        assertEquals(1, t.stops)
        val next = c.update()!!
        assertTrue(next.wakesPhone)
        assertEquals(5 * MINUTE, now + next.inMs)
        now = 5 * MINUTE - 1
        c.update()
        assertEquals(1, t.starts)
        now = 5 * MINUTE
        c.update()
        assertEquals(2, t.starts)
    }

    @Test
    fun aRoundThatStallsStillFinishes() {
        rounds()
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        c.values(t, 2)
        // HeartRateSession starts the stream again by itself after 12 s
        t.hrmState = BuddyState.WAITING
        now += 18_000
        c.update()
        c.values(t, 3)
        assertEquals(1, t.starts)
        assertEquals(1, t.stops)
        assertEquals(5 * MINUTE, now + c.update()!!.inMs)
    }

    @Test
    fun aRoundWithoutValuesGivesUpAndWaitsForTheNext() {
        rounds()
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        now += 27_000
        t.hrmState = BuddyState.INACTIVE
        assertEquals(5 * MINUTE, now + c.update()!!.inMs)
        now = 5 * MINUTE
        c.update()
        assertEquals("No pause on top", 2, t.starts)
        // Neither values nor an end
        assertEquals(HrmSessionCoordinator.ROUND_LIMIT_MS, c.update()!!.inMs)
        now += HrmSessionCoordinator.ROUND_LIMIT_MS
        c.update()
        assertEquals(1, t.stops)
        assertEquals(10 * MINUTE, now + c.update()!!.inMs)
    }

    @Test
    fun roundsNeedAnAirPodInAnEar() {
        rounds()
        val t = FakeTarget(isWorn = false)
        val c = coordinator(t)
        assertNull(c.update())
        now += 20 * MINUTE
        t.isWorn = true
        c.update()
        assertEquals(1, t.starts)
        c.values(t, 1)
        t.isWorn = false
        assertNull(c.update())
        assertEquals(1, t.stops)
    }

    @Test
    fun aRoundWaitsAfterOthersHaveMeasured() {
        rounds()
        val t = FakeTarget()
        val c = coordinator(t)
        c.setPageVisible(true)
        now += 3 * MINUTE
        c.values(t, 10)
        c.setPageVisible(false)
        assertEquals("No round right after", 1, t.stops)
        assertEquals(5 * MINUTE, c.update()!!.inMs)
        // A page that opens during a round takes over
        now += 5 * MINUTE
        c.update()
        c.setPageVisible(true)
        c.values(t, 8)
        assertEquals(2, t.starts)
        assertEquals(1, t.stops)
    }

    @Test
    fun aLateAlarmStartsOneRound() {
        rounds()
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        c.values(t, 5)
        now += 42 * MINUTE
        c.update()
        val started = now
        c.values(t, 5)
        assertEquals(2, t.starts)
        assertEquals(started + 5 * MINUTE, now + c.update()!!.inMs)
    }

    // Another device has the AirPods

    @Test
    fun nothingStartsWhileAnotherDeviceHasThem() {
        for (access in listOf(SensorAccess.No, SensorAccess.Unlikely, SensorAccess.NotYet)) {
            val wishes = listOf<Pair<AirPodsPreferences, (HrmSessionCoordinator) -> Unit>>(
                HOLDS_NOTHING.copy(heartRateBackground = HeartRateBackground.Always) to { it.update() },
                HOLDS_NOTHING.copy(heartRateBackground = HeartRateBackground.Every5Minutes) to { it.update() },
                HOLDS_NOTHING.copy(allowAppsToMeasure = true) to { it.request(gymmane) },
            )
            wishes.forEachIndexed { index, (saved, wish) ->
                preferences = saved
                val t = FakeTarget(access = access)
                val c = coordinator(t)
                wish(c)
                now += 20 * MINUTE
                assertNull("$access $index: nothing to wake up for", c.update())
                assertEquals("$access $index", 0, t.starts)
                assertEquals("$access $index: only the page claims", 0, t.claims)
                t.access = SensorAccess.Yes
                c.update()
                assertEquals("$access $index: right away", 1, t.starts)
            }
        }
    }

    @Test
    fun aRequestIsKeptWhileAnotherDeviceHasThem() {
        val t = FakeTarget(access = SensorAccess.No)
        val c = coordinator(t)
        val snap = c.request(gymmane)
        assertEquals(setOf(gymmane), snap.owners)
        assertEquals(ExternalHrmState.INACTIVE, snap.state)
        assertFalse(snap.externalSession)
    }

    @Test
    fun measuringStopsWhenAnotherDeviceTakesThem() {
        preferences = HOLDS_NOTHING.copy(heartRateBackground = HeartRateBackground.Always)
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        c.values(t, 3)
        t.access = SensorAccess.No
        assertNull(c.update())
        assertEquals(1, t.stops)
        // Taking them back doesn't wait for an earlier failure
        t.access = SensorAccess.Yes
        c.update()
        assertEquals(2, t.starts)
    }

    @Test
    fun whatStillRunsIsLeftAloneUntilItEnds() {
        preferences = HOLDS_NOTHING.copy(heartRateBackground = HeartRateBackground.Always)
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        c.values(t, 3)
        // Another device connected, but nobody said that it owns the AirPods
        t.access = SensorAccess.Unlikely
        c.update()
        c.values(t, 3)
        assertEquals(0, t.stops)
        t.hrmState = BuddyState.INACTIVE
        assertNull(c.update())
        now += 20 * MINUTE
        c.update()
        assertEquals(1, t.starts)
    }

    @Test
    fun oneRoundWhenThePhoneGetsThemBack() {
        rounds()
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        c.values(t, 5)
        t.access = SensorAccess.No
        assertNull(c.update())
        // Four rounds would have been due
        now += 21 * MINUTE
        assertNull(c.update())
        t.access = SensorAccess.Yes
        c.update()
        val started = now
        c.values(t, 5)
        assertEquals(2, t.starts)
        assertEquals(started + 5 * MINUTE, now + c.update()!!.inMs)

        // Not due yet: nothing right away
        t.access = SensorAccess.No
        c.update()
        t.access = SensorAccess.Yes
        assertEquals(started + 5 * MINUTE, now + c.update()!!.inMs)
        assertEquals(2, t.starts)
    }

    @Test
    fun aRoundThatWasInterruptedIsMadeUpOnce() {
        rounds()
        val t = FakeTarget()
        val c = coordinator(t)
        c.update()
        c.values(t, 2)
        t.access = SensorAccess.No
        c.update()
        assertEquals(1, t.stops)
        now += MINUTE
        t.access = SensorAccess.Yes
        c.update()
        c.values(t, 5)
        assertEquals(2, t.starts)
        assertEquals(2, t.stops)
        now += MINUTE
        c.update()
        assertEquals(2, t.starts)
    }

    // The page claims the AirPods

    @Test
    fun theOpenPageClaimsThemOnceNobodyPlayed() {
        preferences = HOLDS_NOTHING
        for (access in listOf(SensorAccess.Unlikely, SensorAccess.No)) {
            val t = FakeTarget(access = access)
            val c = coordinator(t)
            c.setPageVisible(true)
            assertTrue(c.canClaim.value)
            assertEquals(10 * SECOND, c.update()!!.inMs)
            now += 9 * SECOND
            c.update()
            assertEquals("$access", 0, t.claims)
            now += SECOND
            c.update()
            assertEquals("$access", 1, t.claims)
            assertEquals("Not before they answered", 0, t.starts)
            assertTrue(c.canClaim.value)
            t.access = SensorAccess.Yes
            c.update()
            assertEquals(1, t.starts)
        }
    }

    @Test
    fun aPageThatOpensLaterDoesNotWait() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget(access = SensorAccess.No)
        val c = coordinator(t)
        assertNull("Nothing to wake up for without the page", c.update())
        now += MINUTE
        c.setPageVisible(true)
        assertEquals(1, t.claims)
    }

    @Test
    fun anotherDeviceThatPlaysKeepsThem() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget(access = SensorAccess.No, isOtherPlaying = true)
        val c = coordinator(t)
        c.setPageVisible(true)
        assertFalse(c.canClaim.value)
        now += 20 * MINUTE
        assertNull(c.update())
        // Between two songs
        t.isOtherPlaying = false
        c.update()
        now += 5 * SECOND
        t.isOtherPlaying = true
        c.update()
        now += 5 * SECOND
        t.isOtherPlaying = false
        c.update()
        now += 9 * SECOND
        c.update()
        assertEquals(0, t.claims)
        now += SECOND
        c.update()
        assertEquals(1, t.claims)
    }

    @Test
    fun nothingIsClaimedWithoutAReasonToMeasure() {
        val cases = listOf<Pair<AirPodsPreferences, (FakeTarget) -> Unit>>(
            HOLDS_NOTHING.copy(measureHeartRate = false) to {},
            HOLDS_NOTHING to { it.isWorn = false },
            HOLDS_NOTHING to { it.access = SensorAccess.NotYet },
            HOLDS_NOTHING to { it.access = SensorAccess.Yes },
            HOLDS_NOTHING to { it.isConnected = false },
        )
        cases.forEachIndexed { index, (saved, change) ->
            preferences = saved
            val t = FakeTarget(access = SensorAccess.Unlikely).also(change)
            val c = coordinator(t)
            c.setPageVisible(true)
            now += 20 * MINUTE
            c.update()
            now += 20 * MINUTE
            c.update()
            assertEquals("$index", 0, t.claims)
        }
    }

    @Test
    fun claimingIsTriedOnceForEachVisit() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget(access = SensorAccess.Unlikely)
        val c = coordinator(t)
        c.update()
        now += MINUTE
        c.setPageVisible(true)
        assertEquals(3 * SECOND, c.update()!!.inMs)
        now += 3 * SECOND
        assertNull("No answer", c.update())
        assertFalse(c.canClaim.value)
        now += 20 * MINUTE
        c.update()
        assertEquals(1, t.claims)
        c.setPageVisible(false)
        c.setPageVisible(true)
        assertEquals(2, t.claims)
    }

    @Test
    fun aDeviceThatTakesThemBackKeepsThem() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget(access = SensorAccess.Unlikely)
        val c = coordinator(t)
        c.update()
        now += MINUTE
        c.setPageVisible(true)
        t.access = SensorAccess.Yes
        c.update()
        c.values(t, 3)
        t.access = SensorAccess.No
        c.update()
        assertEquals(1, t.stops)
        assertFalse(c.canClaim.value)
        now += 20 * MINUTE
        c.update()
        assertEquals(1, t.claims)
    }

    @Test
    fun aDeviceThatTakesThemGetsTheTimeToStartPlaying() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget()
        val c = coordinator(t)
        c.setPageVisible(true)
        c.values(t, 3)
        now += 20 * MINUTE
        // The AirPods say who plays up to four seconds later
        t.access = SensorAccess.No
        c.update()
        now += 4 * SECOND
        c.update()
        t.isOtherPlaying = true
        c.update()
        now += 20 * MINUTE
        c.update()
        assertEquals(0, t.claims)
    }

    @Test
    fun whatStillRunsNeedsNoClaim() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget()
        val c = coordinator(t)
        c.setPageVisible(true)
        c.values(t, 3)
        t.access = SensorAccess.Unlikely
        c.update()
        now += MINUTE
        c.values(t, 3)
        c.update()
        assertEquals(0, t.claims)
        t.hrmState = BuddyState.INACTIVE
        c.update()
        assertEquals(1, t.claims)
    }

    @Test
    fun theButtonTakesThemFromADeviceThatPlays() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget(access = SensorAccess.No, isOtherPlaying = true)
        val c = coordinator(t)
        c.setPageVisible(true)
        c.takeOver()
        assertEquals(1, t.claims)
        assertTrue("Waits for the answer", c.canClaim.value)
        assertEquals(3 * SECOND, c.update()!!.inMs)
        t.access = SensorAccess.Yes
        c.update()
        assertEquals(1, t.starts)
        // The other device takes them back and stops playing
        t.access = SensorAccess.No
        c.update()
        t.isOtherPlaying = false
        now += 20 * MINUTE
        c.update()
        assertEquals("It keeps them", 1, t.claims)
        c.takeOver()
        assertEquals("Unless the user asks again", 2, t.claims)
    }

    @Test
    fun theButtonComesBackWithoutAnAnswer() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget(access = SensorAccess.No, isOtherPlaying = true)
        val c = coordinator(t)
        c.setPageVisible(true)
        c.takeOver()
        now += 3 * SECOND
        assertNull(c.update())
        assertFalse(c.canClaim.value)
        assertEquals(1, t.claims)
    }

    @Test
    fun theButtonOnlyWorksOnTheOpenPage() {
        preferences = HOLDS_NOTHING
        val t = FakeTarget(access = SensorAccess.No, isOtherPlaying = true)
        val c = coordinator(t)
        c.takeOver()
        c.setPageVisible(true)
        t.access = SensorAccess.Yes
        c.takeOver()
        assertEquals("It has them already", 0, t.claims)
        t.access = SensorAccess.No
        preferences = AirPodsPreferences()
        c.takeOver()
        assertEquals("Measuring is off", 0, t.claims)
    }
}
