package me.kavishdevar.librepods.services

/**
 * Nodding or shaking the head to answer or decline a ringing call. Only touches the AirPods if [isEnabled], and only
 * stops what it started.
 */
internal class HeadGestureCalls<Device : Any>(
    private val isEnabled: (Device) -> Boolean,
    private val startDetection: (Device, onGesture: (nod: Boolean) -> Unit) -> Unit,
    private val stopDetection: (Device) -> Unit,
    private val answer: (accept: Boolean) -> Unit
) {
    private var listening: Device? = null

    /** [worn] are the AirPods that someone is wearing, or null. */
    fun onRinging(worn: Device?) {
        if (worn == null || listening != null || !isEnabled(worn)) return
        listening = worn
        startDetection(worn) { nod ->
            // The call may be over, or the setting turned off, since it started ringing
            if (listening !== worn || !isEnabled(worn)) return@startDetection
            answer(nod)
            stop()
        }
    }

    /** The call was answered, declined or missed. */
    fun onRingingEnded() = stop()

    private fun stop() {
        val device = listening ?: return
        listening = null
        stopDetection(device)
    }
}
