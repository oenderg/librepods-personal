package me.kavishdevar.librepods.services

/**
 * When to say "Connected": once an AirPod is in an ear and the sound is this phone's. One per pair. Times are in
 * milliseconds.
 */
internal class ConnectedAlertRule {
    /** Null until the first reading, which only says how things are as LibrePods starts. */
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
        if (before == null) return false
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
        const val NEVER = Long.MIN_VALUE / 2
    }
}
