package me.kavishdevar.librepods.ui.alerts

import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningModeState

/**
 * An alert that wants to show. [stillTrue] is asked when it had to wait for its turn, [onShown] called once it's
 * actually shown.
 */
class AlertRequest(
    val shaped: ShapedAlert,
    val stillTrue: () -> Boolean = { true },
    val onShown: () -> Unit = {},
) {
    internal fun with(alert: LiveAlert) = AlertRequest(shaped.copy(alert = alert), stillTrue, onShown)
}

/** What to show now. [inPlace] changes the alert that is showing, otherwise it's replaced by a new one. */
class AlertPost(val request: AlertRequest, val inPlace: Boolean)

/**
 * One alert shows at a time, and a newer one replaces it. A low battery warning is the exception: it waits for its
 * turn and isn't cut short, so that it's never lost behind another one. It's also kept back while its pill couldn't be
 * seen, see [canSee] and [release]. One that isn't true when it comes is dropped: levels also arrive from a closed case
 * that isn't connected. The banner of the open case says what "Connected" and a mode change would, so they're dropped
 * while it's there, see [hasCase].
 */
class AlertQueue(private val canSee: () -> Boolean = { true }) {
    var showing: AlertRequest? = null
        private set

    /** The newest other alert that came while a low battery warning was showing. */
    private var next: AlertRequest? = null
    private val lows = mutableListOf<AlertRequest>()

    /** Warnings for when a pill can be seen again. */
    private val unseen = mutableListOf<AlertRequest>()

    val isHolding get() = unseen.isNotEmpty()

    /** What to show now, or null if [request] has to wait. */
    fun offer(request: AlertRequest): AlertPost? {
        val new = request.shaped.alert
        if ((new is LiveAlert.Connected || new is LiveAlert.ModeChanged) && hasCase(new.device.id)) return null
        if (new is LiveAlert.LowBattery) {
            if (!request.stillTrue()) return null
            unseen.removeAll { new.isSameWarning(it.shaped.alert) }
            if (!canSee()) {
                lows.removeAll { new.isSameWarning(it.shaped.alert) }
                unseen += request
                return null
            }
        }
        val current = showing?.shaped ?: return start(request)
        val old = current.alert
        if (new is LiveAlert.LowBattery) {
            if (new.isSameWarning(old)) return update(request)
            // A newer warning for the same part, such as 10% for 20%, takes the older one's place in the line
            lows.removeAll { new.isSameWarning(it.shaped.alert) }
            lows += request
            return null
        }
        if (old is LiveAlert.LowBattery) {
            next = request
            return null
        }
        val sameDevice = old.device.id == new.device.id
        // A squeeze while a banner with buttons is open moves its highlight
        if (sameDevice && new is LiveAlert.ModeChanged && old is LiveAlert.Connected &&
            current.form == AlertForm.Banner && old.modes != null
        ) {
            return update(showing!!.with(old.withModes(new.modes)))
        }
        // Quick squeezes update one pill. A different number of buttons needs a new alert.
        val moreSqueezes = new is LiveAlert.ModeChanged && old is LiveAlert.ModeChanged &&
            current.form == request.shaped.form && current.buttons == request.shaped.buttons
        return if (sameDevice && moreSqueezes) update(request) else start(request)
    }

    /** Warnings that were kept back, once a pill can be seen again. Those that are no longer true are dropped. */
    fun release(): AlertPost? {
        if (!canSee()) return null
        val due = unseen.filter { it.stillTrue() }
        unseen.clear()
        // The first may start right away, the others line up behind it
        return due.mapNotNull(::offer).firstOrNull()
    }

    /** Whether the banner of the open case of [deviceId] is showing or waits for its turn. */
    fun hasCase(deviceId: String) = showing.isCaseOf(deviceId) || next.isCaseOf(deviceId)

    /**
     * The open case changed. Only its showing or waiting banner follows, nothing new is started: it may have been
     * replaced. A redraw opens a folded card again, so only an AirPod leaving or returning redraws it, a button
     * coming or going, or a level that was missing. Percentages and charging wait for the next redraw. A level that
     * goes missing stays on the banner, so that it appears only once per opening.
     */
    fun updateCase(request: AlertRequest): AlertPost? {
        val new = request.shaped.alert as LiveAlert.CaseOpen
        if (next.isCaseOf(new.device.id)) next = request
        val old = showing?.shaped?.alert
        if (old !is LiveAlert.CaseOpen || old.device.id != new.device.id) return null
        val kept = new.copy(
            left = new.left.known() ?: old.left,
            right = new.right.known() ?: old.right,
            case = new.case.known() ?: old.case,
        )
        return if (kept.needsRedraw(old)) update(request.with(kept)) else null
    }

    private fun LiveAlert.CaseOpen.needsRedraw(old: LiveAlert.CaseOpen) =
        modes != old.modes || connect != old.connect ||
            left?.charging != old.left?.charging || right?.charging != old.right?.charging ||
            appears(old.left, left) || appears(old.right, right) || appears(old.case, case)

    private fun appears(old: BatteryReading?, new: BatteryReading?) = old.known() == null && new.known() != null

    private fun AlertRequest?.isCaseOf(deviceId: String) =
        this?.shaped?.alert.let { it is LiveAlert.CaseOpen && it.device.id == deviceId }

    /** The listening mode of [deviceId] changed: the buttons of the alert that is showing follow, if it has any. */
    fun follow(deviceId: String, modes: ListeningModeState): AlertPost? {
        val request = showing ?: return null
        val alert = request.shaped.alert
        if (alert.device.id != deviceId || alert.modeState == null) return null
        val changed = alert.withModes(modes)
        // The alert of the change itself has the new mode already
        return if (changed == alert) null else update(request.with(changed))
    }

    /** The case of [deviceId] closed. Drops a banner that waits, and returns true if the showing one is it. */
    fun closeCase(deviceId: String): Boolean {
        if (next.isCaseOf(deviceId)) next = null
        return showing.isCaseOf(deviceId)
    }

    /**
     * A listening mode change of [deviceId] turns out not to be one to tell. Drops it, and returns true if it's the
     * showing alert.
     */
    fun closeModeChange(deviceId: String): Boolean {
        fun AlertRequest?.isIts() = this?.shaped?.alert.let { it is LiveAlert.ModeChanged && it.device.id == deviceId }
        if (next.isIts()) next = null
        return showing.isIts()
    }

    /** The showing alert is over. Returns the next one that is still true. */
    fun finished(): AlertPost? {
        showing = null
        val other = next
        next = null
        if (other != null && other.stillTrue()) return start(other)
        while (lows.isNotEmpty()) {
            val low = lows.removeAt(0)
            if (!low.stillTrue()) continue
            if (canSee()) return start(low)
            unseen += low
        }
        return null
    }

    /**
     * Drops everything but the low battery warnings, which are shown the same way whatever the settings say. True if the
     * showing alert is one of the dropped.
     */
    fun dropAllButWarnings(): Boolean {
        next = null
        val shown = showing?.shaped?.alert
        return shown != null && shown !is LiveAlert.LowBattery
    }

    fun clear() {
        showing = null
        next = null
        lows.clear()
        unseen.clear()
    }

    private fun start(request: AlertRequest): AlertPost {
        showing = request
        return AlertPost(request, inPlace = false)
    }

    private fun update(request: AlertRequest): AlertPost {
        showing = request
        return AlertPost(request, inPlace = true)
    }

    private fun LiveAlert.LowBattery.isSameWarning(other: LiveAlert) =
        other is LiveAlert.LowBattery && other.part == part && other.device.id == device.id
}
