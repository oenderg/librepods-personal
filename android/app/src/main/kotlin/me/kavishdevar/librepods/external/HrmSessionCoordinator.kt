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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.kavishdevar.librepods.core.data.apple.BuddyState
import me.kavishdevar.librepods.core.devices.SensorAccess
import me.kavishdevar.librepods.services.AirPodsPreferences
import me.kavishdevar.librepods.ui.HeartRateBackground

/**
 * The device the coordinator drives. Kept as a tiny interface so the session rules can be unit
 * tested without Bluetooth or Android.
 */
interface HrmTarget {
    /** Tells one device from another. */
    val id: Any
    val isConnected: Boolean
    val hrmState: BuddyState

    /** At least one AirPod is in an ear. */
    val isWorn: Boolean

    /** Whether they send values to this phone, or to another device. */
    val access: SensorAccess

    /** Another device plays something on them. */
    val isOtherPlaying: Boolean
    fun startHr(): Boolean
    fun stopHr(): Boolean

    /** Asks them to make this phone their owner. If they do, [access] changes. */
    fun claim(): Boolean
}

enum class ExternalHrmState {
    /** A compatible device is connected and heart rate monitoring is off. */
    INACTIVE,

    /** No connected device supports heart rate monitoring (or LibrePods has no device yet). */
    NO_DEVICE,

    /** Monitoring was requested on the device, no valid reading has arrived yet. */
    WAITING,

    /** Readings are arriving. */
    ACTIVE,
}

data class ExternalHrmSnapshot(
    val state: ExternalHrmState,
    /** True when LibrePods only measures because external apps asked for it, and will stop afterwards. */
    val externalSession: Boolean,
    /** Callers (by uid) that currently hold a request. */
    val owners: Set<String>,
)

/**
 * The only one that starts and stops heart rate monitoring. It runs while anyone wants it:
 *  - the heart rate page, while it is visible and an AirPod is in an ear;
 *  - "Always", while an AirPod is in an ear;
 *  - "Every 5 Minutes", for a short round at a time, also only with an AirPod in an ear;
 *  - external apps that hold a request, if the user allows it.
 *
 * Rules:
 *  - "Measure Heart Rate" is the general switch: nobody gets anything while it is off.
 *  - External apps' requests are refused while they aren't allowed. Taking the permission away drops them.
 *  - A caller that holds no request can never stop anything.
 *  - Requests made while no device is connected are remembered and applied on (re)connection. They
 *    also survive LibrePodsService restarting.
 *  - Each owner gets one deadline, set when it first asks. Asking again does not push it back.
 *  - Nothing is started while another device has the AirPods, since LibrePods gets no reading then. It starts right
 *    away once this phone has them again, with one round at most.
 *  - Only the heart rate page claims them, never anything in the background: once each time it's opened, and only after no
 *    other device played for [QUIET_MS]. If another device takes them back, it keeps them.
 *  - The page's button claims them as well, also from a device that plays. That counts as the page's claim.
 *  - If monitoring ends by itself (no reading came, or LibrePods reopened its channel), it is started
 *    again after a pause that grows with every failure. A round just waits for the next one.
 */
internal class HrmSessionCoordinator(
    private val targetProvider: () -> HrmTarget?,
    private val preferences: () -> AirPodsPreferences,
    /** Has to count while the phone sleeps. */
    private val clockMs: () -> Long,
    private val maxSessionMs: Long = DEFAULT_MAX_SESSION_MS,
    private val log: (String) -> Unit = {},
) {
    private enum class Wish { Page, OldPage, Always, Round, Apps }

    private class Round(val startedAt: Long) {
        var values = 0
    }

    /** When [update] wants to be called again, if nothing happens before that. */
    data class Next(val inMs: Long, val wakesPhone: Boolean)

    private val owners = linkedSetOf<String>()
    private val deadlines = HashMap<String, Long>()
    private var isPageVisible = false
    private var isStartedOnOldPage = false

    private var measuredTarget: Any? = null
    private var wasWorn = false
    private var couldStart = false
    private var isRunning = false
    private var startedAt = 0L
    private var hasValue = false
    private var failures = 0
    private var retryAt = 0L
    private var wishes = emptySet<Wish>()

    private var round: Round? = null
    private var nextRoundAt = 0L

    private var lastAccess: SensorAccess? = null

    /** Since when another device has them without playing, as far as the AirPods said. */
    private var quietSince: Long? = null
    private var claimedAt: Long? = null

    private val _canClaim = MutableStateFlow(false)

    /** This phone doesn't have the AirPods, but the page gets them by itself, or just asked for them. */
    val canClaim: StateFlow<Boolean> = _canClaim.asStateFlow()

    /** Called (while holding the lock, so it must not block) when requests were dropped because apps aren't allowed anymore. */
    @Volatile
    var onAppsRefused: (() -> Unit)? = null

    /** Called (while holding the lock, so it must not block) after anything that can change when [update] is due. */
    @Volatile
    var onChange: (() -> Unit)? = null

    val acceptsApps: Boolean get() = preferences().let { it.measureHeartRate && it.allowAppsToMeasure }

    val isMeasuringForApps: Boolean @Synchronized get() = isRunning && Wish.Apps in wishes

    @Synchronized
    fun request(owner: String): ExternalHrmSnapshot {
        if (!acceptsApps) return snapshot()
        if (owners.add(owner)) deadlines[owner] = clockMs() + maxSessionMs
        return changed()
    }

    @Synchronized
    fun release(owner: String): ExternalHrmSnapshot {
        if (!owners.remove(owner)) return snapshot()
        deadlines.remove(owner)
        return changed()
    }

    @Synchronized
    fun releaseAll(): ExternalHrmSnapshot {
        owners.clear()
        deadlines.clear()
        return changed()
    }

    /** Drops the owners whose deadline has passed and returns them, so they can be told. */
    @Synchronized
    fun expireDue(): Set<String> {
        val now = clockMs()
        val due = owners.filter { (deadlines[it] ?: Long.MAX_VALUE) <= now }.toSet()
        if (due.isEmpty()) return due
        owners.removeAll(due)
        due.forEach { deadlines.remove(it) }
        changed()
        return due
    }

    /** Milliseconds until the next owner expires, or null when nobody holds a request. */
    @Synchronized
    fun msUntilNextDeadline(): Long? =
        deadlines.values.minOrNull()?.let { (it - clockMs()).coerceAtLeast(0L) }

    @Synchronized
    fun setPageVisible(isVisible: Boolean) {
        isPageVisible = isVisible
        if (!isVisible) claimedAt = null
        changed()
    }

    /** The user wants to measure here, even if another device plays. */
    @Synchronized
    fun takeOver() {
        val target = targetProvider()?.takeIf { it.isConnected } ?: return
        if (isPageVisible && target.isAway && preferences().measureHeartRate) claim(target, "asked by the user")
        changed()
    }

    private fun claim(target: HrmTarget, reason: String) {
        claimedAt = clockMs()
        log("claiming the AirPods, $reason, sent: ${target.claim()}")
    }

    private val HrmTarget.isAway get() = access == SensorAccess.No || access == SensorAccess.Unlikely

    /** The old Heart Rate page has a button instead: it measures until it's stopped or the AirPods disconnect. */
    @Synchronized
    fun setStartedOnOldPage(isStarted: Boolean) {
        isStartedOnOldPage = isStarted
        changed()
    }

    @Synchronized
    fun onPreferencesChanged() {
        if (owners.isNotEmpty() && !acceptsApps) {
            owners.clear()
            deadlines.clear()
            onAppsRefused?.invoke()
        }
        changed()
    }

    /** A valid reading arrived. */
    @Synchronized
    fun onHeartRate() {
        if (isRunning && !hasValue) {
            hasValue = true
            log("first value after ${clockMs() - startedAt} ms")
        }
        val current = round
        if (current == null) {
            // Measured anyway, so the next round can wait
            nextRoundAt = clockMs() + ROUND_INTERVAL_MS
            return
        }
        current.values++
        if (current.values >= ROUND_VALUES) changed()
    }

    private fun changed(): ExternalHrmSnapshot {
        update()
        onChange?.invoke()
        return snapshot()
    }

    /** Starts or stops whatever is due. Call it when the device or one of its states changed, and when [Next] is over. */
    @Synchronized
    fun update(): Next? {
        val now = clockMs()
        val target = targetProvider()?.takeIf { it.isConnected }
        if (target == null || target.id != measuredTarget) {
            measuredTarget = target?.id
            isRunning = false
            failures = 0
            retryAt = 0
            round = null
            wishes = emptySet()
            lastAccess = null
            quietSince = null
            claimedAt = null
            if (target == null) isStartedOnOldPage = false
        }
        if (target == null) {
            _canClaim.value = false
            return null
        }

        val state = target.hrmState
        val hasEnded = isRunning && state == BuddyState.INACTIVE
        if (hasEnded) {
            isRunning = false
            fail(now)
            log("ended by itself, $failures in a row")
        }
        if (state != BuddyState.INACTIVE) isRunning = true
        if (state == BuddyState.ACTIVE) failures = 0

        val preferences = preferences()
        val others = wishesWithoutRound(target, preferences)
        val canStart = target.access == SensorAccess.Yes
        val isTaken = target.access == SensorAccess.No
        val hasRounds = preferences.measureHeartRate &&
            preferences.heartRateBackground == HeartRateBackground.Every5Minutes && target.isWorn
        updateRound(now, hasEnded, others, canRun = hasRounds && !isTaken, canStart)
        val current = if (round != null) others + Wish.Round else others
        val isPutIn = target.isWorn && !wasWorn
        wasWorn = target.isWorn
        val isBack = canStart && !couldStart
        if (couldStart && (isTaken || target.access == SensorAccess.Unlikely)) log("another device has the AirPods")
        couldStart = canStart
        if (isPutIn || isBack || (current - wishes).isNotEmpty()) {
            // An earlier failure says nothing about now
            failures = 0
            retryAt = 0
        }
        wishes = current

        if (wishes.isEmpty() || isTaken) {
            if (isRunning && target.stopHr()) {
                isRunning = false
                log("stopped after ${clockMs() - startedAt} ms")
            }
        } else if (!isRunning && canStart && now >= retryAt) {
            if (target.startHr()) {
                isRunning = true
                startedAt = now
                hasValue = false
                log("started for ${wishes.joinToString()}")
            } else {
                fail(now)
            }
        }
        val claim = updateClaim(now, target)
        return next(now, hasRounds, canStart, isTaken) ?: claim
    }

    /** Claims the AirPods when it's time to, and returns when to look again. */
    private fun updateClaim(now: Long, target: HrmTarget): Next? {
        val access = target.access
        val isAway = target.isAway
        if (!isAway || target.isOtherPlaying) {
            quietSince = null
        } else if (quietSince == null || access != lastAccess) {
            // A device that takes them starts playing a moment later
            quietSince = now
        }
        lastAccess = access

        val quietSince = quietSince
        // What still runs may bring values
        if (quietSince != null && claimedAt == null && Wish.Page in wishes && !isRunning && now - quietSince >= QUIET_MS) {
            claim(target, "nobody else plays")
        }
        val answerIn = claimedAt?.let { it + ANSWER_MS - now }
        val isAsking = isAway && answerIn != null && answerIn > 0
        val claimsLater = quietSince != null && claimedAt == null
        _canClaim.value = isAsking || claimsLater
        return when {
            isRunning -> null
            isAsking -> Next(answerIn, wakesPhone = false)
            claimsLater && Wish.Page in wishes -> Next(quietSince + QUIET_MS - now, wakesPhone = false)
            else -> null
        }
    }

    private fun fail(now: Long) {
        retryAt = now + RETRIES_MS[failures.coerceAtMost(RETRIES_MS.lastIndex)]
        failures++
    }

    private fun wishesWithoutRound(target: HrmTarget, preferences: AirPodsPreferences): Set<Wish> {
        if (!preferences.measureHeartRate) return emptySet()
        return buildSet {
            if (isPageVisible && target.isWorn) add(Wish.Page)
            if (isStartedOnOldPage) add(Wish.OldPage)
            if (preferences.heartRateBackground == HeartRateBackground.Always && target.isWorn) add(Wish.Always)
            if (owners.isNotEmpty() && acceptsApps) add(Wish.Apps)
        }
    }

    private fun updateRound(now: Long, hasEnded: Boolean, others: Set<Wish>, canRun: Boolean, canStart: Boolean) {
        val current = round
        if (!canRun) {
            round = null
        } else if (current == null) {
            if (canStart && now >= nextRoundAt && others.isEmpty()) round = Round(now)
        } else if (current.values >= ROUND_VALUES || hasEnded || now - current.startedAt >= ROUND_LIMIT_MS) {
            log("round over with ${current.values} values after ${now - current.startedAt} ms")
            round = null
            nextRoundAt = current.startedAt + ROUND_INTERVAL_MS
        }
    }

    private fun next(now: Long, hasRounds: Boolean, canStart: Boolean, isTaken: Boolean): Next? {
        val current = round
        return when {
            (wishes.isEmpty() || isTaken) && isRunning -> Next(STOP_RETRY_MS, wakesPhone = false)
            // A change of the device ends the wait
            !isRunning && !canStart -> null
            wishes.isNotEmpty() && !isRunning -> Next((retryAt - now).coerceAtLeast(0L), wakesPhone = false)
            current != null -> Next((current.startedAt + ROUND_LIMIT_MS - now).coerceAtLeast(0L), wakesPhone = false)
            hasRounds && wishes.isEmpty() -> Next((nextRoundAt - now).coerceAtLeast(0L), wakesPhone = true)
            else -> null
        }
    }

    @Synchronized
    fun snapshot(): ExternalHrmSnapshot {
        val target = targetProvider()
        val state = when {
            target == null || !target.isConnected -> ExternalHrmState.NO_DEVICE
            else -> when (target.hrmState) {
                BuddyState.INACTIVE -> ExternalHrmState.INACTIVE
                BuddyState.WAITING -> ExternalHrmState.WAITING
                BuddyState.ACTIVE -> ExternalHrmState.ACTIVE
            }
        }
        val isExternal = target?.isConnected == true && isRunning && (wishes - Wish.Apps).isEmpty()
        return ExternalHrmSnapshot(state, isExternal, owners.toSet())
    }

    companion object {
        /** Safety net: an external request never lasts longer than this, even if the client stays bound. */
        const val DEFAULT_MAX_SESSION_MS = 8L * 60 * 60 * 1000

        const val ROUND_INTERVAL_MS = 5L * 60 * 1000

        /** Enough for an average that one wrong value doesn't decide. */
        const val ROUND_VALUES = 5

        /** HeartRateSession tries twice, 12 s each. A round took 14 s in a test with AirPods Pro 3. */
        const val ROUND_LIMIT_MS = 60_000L

        val RETRIES_MS = listOf(5_000L, 15_000L, 60_000L, 300_000L)
        const val STOP_RETRY_MS = 5_000L

        /**
         * Longer than the gap between two songs. After connecting, a device that was already playing is reported within
         * 2.3 s, so no report at all in this time counts as nobody playing.
         */
        const val QUIET_MS = 10_000L

        /** The AirPods usually answer a claim within 0.3 s. */
        const val ANSWER_MS = 3_000L
    }
}
