package me.kavishdevar.librepods.services

/**
 * When to say "Connected": once an AirPod is in an ear and the sound is this phone's. One per pair. Times are in
 * milliseconds.
 */
internal class ConnectedAlertRule(
    /** When LibrePods started: AirPods found worn right after weren't just put in. */
    private val startedAt: Long,
) {
    /** Null until the first reading. */
    private var on: Boolean? = null
    private var offSince = NEVER

    /**
     * [worn] with an AirPod in an ear, [audioHere] with the AirPods' audio connected to this phone, [handedOver] while
     * another device uses them. True when the alert is due.
     */
    fun update(worn: Boolean, audioHere: Boolean, handedOver: Boolean, now: Long): Boolean {
        val before = on
        val isOn = worn && audioHere && !handedOver
        on = isOn
        if (before == null) return isOn && now - startedAt > START_MS
        if (!isOn) {
            if (before) offSince = now
            return false
        }
        // Not again after a short break, the same that playback resumes after
        return !before && now - offSince > RESUME_WITHIN_MS
    }

    /** The alert for taking the AirPods over from another device said it. */
    fun takenOver() {
        on = true
    }

    private companion object {
        /** By then the AirPods that were connected all along have been found. */
        const val START_MS = 15_000L
        const val NEVER = Long.MIN_VALUE / 2
    }
}
