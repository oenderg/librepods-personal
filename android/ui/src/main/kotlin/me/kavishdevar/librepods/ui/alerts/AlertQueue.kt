package me.kavishdevar.librepods.ui.alerts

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
 * turn and isn't cut short, so that it's never lost behind another one.
 */
class AlertQueue {
    var showing: AlertRequest? = null
        private set

    /** The newest other alert that came while a low battery warning was showing. */
    private var next: AlertRequest? = null
    private val lows = mutableListOf<AlertRequest>()

    /** What to show now, or null if [request] has to wait. */
    fun offer(request: AlertRequest): AlertPost? {
        val current = showing?.shaped ?: return start(request)
        val new = request.shaped.alert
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
        // AirPods going in and out of the open case
        val caseChanged = new is LiveAlert.CaseOpen && old is LiveAlert.CaseOpen
        return if (sameDevice && (moreSqueezes || caseChanged)) update(request) else start(request)
    }

    /** The listening mode of [deviceId] changed: the buttons of the alert that is showing follow, if it has any. */
    fun follow(deviceId: String, modes: ListeningModeState): AlertPost? {
        val request = showing ?: return null
        val alert = request.shaped.alert
        if (alert.device.id != deviceId || alert.modeState == null) return null
        return update(request.with(alert.withModes(modes)))
    }

    /** The case of [deviceId] closed. Drops a banner that waits, and returns true if the showing one is it. */
    fun closeCase(deviceId: String): Boolean {
        fun AlertRequest?.isItsCase() = this?.shaped?.alert.let { it is LiveAlert.CaseOpen && it.device.id == deviceId }
        if (next.isItsCase()) next = null
        return showing.isItsCase()
    }

    /** The showing alert is over. Returns the next one that is still true. */
    fun finished(): AlertPost? {
        showing = null
        val other = next
        next = null
        if (other != null && other.stillTrue()) return start(other)
        while (lows.isNotEmpty()) {
            val low = lows.removeAt(0)
            if (low.stillTrue()) return start(low)
        }
        return null
    }

    fun clear() {
        showing = null
        next = null
        lows.clear()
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
