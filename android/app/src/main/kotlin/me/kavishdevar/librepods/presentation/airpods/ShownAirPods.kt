package me.kavishdevar.librepods.presentation.airpods

import me.kavishdevar.librepods.presentation.navigation.ReconnectWait
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Which pair the AirPods tab shows. That's the connected one. If the shown pair drops while another one is connected,
 * it gets [wait] to come back before the tab switches. Without another one it stays, shown as disconnected.
 */
internal class ShownAirPods(last: String?, private val wait: Duration = ReconnectWait) {
    class Pair(val id: String, val connected: Boolean = false, val connecting: Boolean = false, val nearby: Boolean = false)

    /** The pair to come back to after a restart. */
    var last: String? = last
        private set

    /** Null while there are no AirPods. */
    var id: String? = null
        private set

    private var wasConnected = false
    private var waitingSince: Duration? = null

    /** Picked by the user, so without waiting. */
    fun pick(id: String) {
        last = id
        wasConnected = false
        waitingSince = null
    }

    /** The user is connecting it. Shown right away, and given up if nothing comes of it. */
    fun expect(id: String, now: Duration) {
        pick(id)
        waitingSince = now
    }

    /** Nobody was looking, so there's nothing to wait for. */
    fun resume() {
        wasConnected = false
        waitingSince = null
    }

    /** Sets [id]. Returns how long until this has to be called again even if nothing changes. */
    fun update(pairs: List<Pair>, now: Duration): Duration? {
        val shown = pairs.firstOrNull { it.id == last }
        val connected = pairs.firstOrNull { it.connected }
        if (shown != null && shown.connected) {
            wasConnected = true
            waitingSince = null
        } else if (wasConnected) {
            wasConnected = false
            waitingSince = now
        }
        if (shown == null || !shown.connected && !shown.connecting && connected != null) {
            val left = waitingSince?.let { it + wait - now } ?: 0.milliseconds
            if (shown != null && left > Duration.ZERO) {
                id = shown.id
                return left
            }
            if (connected != null) {
                last = connected.id
                wasConnected = true
                waitingSince = null
            }
        }
        // The list can still be filling up after a start, so this doesn't change the last one
        id = pairs.firstOrNull { it.id == last }?.id ?: (pairs.firstOrNull { it.nearby } ?: pairs.firstOrNull())?.id
        return null
    }
}
