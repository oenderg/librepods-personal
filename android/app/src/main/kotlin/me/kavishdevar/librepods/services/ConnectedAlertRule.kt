package me.kavishdevar.librepods.services

/**
 * When to say "Connected": once an AirPod is in an ear and the sound is this phone's, each time they are put in again,
 * like Apple does. Not after a short gap in the connection while they stay in. One per pair. Times are in milliseconds.
 */
internal class ConnectedAlertRule(
    /** When LibrePods started: AirPods found worn right after weren't just put in. */
    private val startedAt: Long,
) {
    /** Null until the first reading. */
    private var on: Boolean? = null
    private var offSince = NEVER
    private var outSince: Long? = null
    /** Put in since the last time it was on. */
    private var putIn = false

    /**
     * [worn] with an AirPod in an ear, [audioHere] with the AirPods' audio connected to this phone, [handedOver] while
     * another device uses them. True when the alert is due.
     */
    fun update(worn: Boolean, audioHere: Boolean, handedOver: Boolean, now: Long): Boolean {
        val before = on
        val isOn = worn && audioHere && !handedOver
        on = isOn
        val out = outSince
        if (!worn) {
            if (out == null) outSince = now
        } else if (out != null) {
            if (now - out >= OUT_MS) putIn = true
            outSince = null
        }
        val again = putIn
        if (isOn) putIn = false
        if (before == null) return isOn && now - startedAt > START_MS
        if (!isOn) {
            if (before) offSince = now
            return false
        }
        return !before && (again || now - offSince > GAP_MS)
    }

    /** The alert for taking the AirPods over from another device said it. */
    fun takenOver() {
        on = true
        putIn = false
    }

    private companion object {
        /** By then the AirPods that were connected all along have been found. */
        const val START_MS = 15_000L

        /** An AirPod that is being moved can look like it's out for a moment. */
        const val OUT_MS = 1_000L

        /** Shorter gaps in the connection aren't worth telling. */
        const val GAP_MS = 15_000L
        const val NEVER = Long.MIN_VALUE / 2
    }
}
