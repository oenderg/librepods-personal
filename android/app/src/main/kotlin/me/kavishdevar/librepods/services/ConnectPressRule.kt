package me.kavishdevar.librepods.services

/**
 * What a press on Connect in LibrePods still asks for once the link is up: the user wants the AirPods and their sound
 * here, also while another device plays, and also if this phone plays nothing. So the phone takes them over, and again
 * if they're reported with the other device right after, twice at most: after that it yields as always, or both devices
 * would take them back and forth. Connecting by itself has no press. One per pair. Times are in milliseconds.
 */
internal class ConnectPressRule {
    enum class Reply {
        /** The press has nothing to say: as without one. */
        YIELD,

        /** Neither yield nor take over: the takeover is on its way, or still to be sent. */
        WAIT,

        /** Take them over again. */
        TAKE_OVER,

        /** Yield: both takeovers are used up, and the press is over. */
        GIVE_UP
    }

    private var pressedAt: Long? = null
    private var audioAt: Long? = null
    private var takenAt = NEVER
    private var takeovers = 0
    private var confirmed = false

    /** [takingOver] with the press itself, as Undo does: that's the first takeover. */
    @Synchronized
    fun pressed(now: Long, takingOver: Boolean = false) {
        pressedAt = now
        audioAt = null
        takenAt = NEVER
        takeovers = 0
        confirmed = false
        if (takingOver) taken(now)
    }

    /** A disconnect by the user, or another device asking for them: the press is over. */
    @Synchronized
    fun cancel() {
        pressedAt = null
    }

    /** The audio is connected. The first time since the press counts. */
    @Synchronized
    fun audioHere(now: Long) {
        if (audioAt == null) audioAt = now
    }

    private fun isFresh(now: Long): Boolean {
        val pressed = pressedAt ?: return false
        return now - pressed < MAX_MS && audioAt?.let { now - it >= AFTER_AUDIO_MS } != true
    }

    /**
     * With the link up and the other devices listed, [another] one among them: true once, for the takeover the press
     * asks for.
     */
    @Synchronized
    fun takesOver(now: Long, another: Boolean): Boolean {
        if (!another || takeovers > 0 || !isFresh(now)) return false
        taken(now)
        return true
    }

    private fun taken(now: Long) {
        takeovers++
        takenAt = now
    }

    /** The AirPods say this phone has them. True the first time after a takeover. */
    @Synchronized
    fun confirm(): Boolean {
        if (pressedAt == null || takeovers == 0 || confirmed) return false
        confirmed = true
        return true
    }

    /** The AirPods name another device as their source, or say this phone doesn't own them. */
    @Synchronized
    fun otherDevice(now: Long): Reply = when {
        pressedAt == null -> Reply.YIELD
        // Still the state from before the takeover, which the AirPods can report more than once
        now - takenAt < ANSWER_MS -> Reply.WAIT
        // A real takeover by that device from here on
        confirmed || !isFresh(now) -> Reply.YIELD
        // Named before they listed it: the takeover goes out with the list
        takeovers == 0 -> Reply.WAIT
        takeovers < MAX_TAKEOVERS -> Reply.TAKE_OVER.also { taken(now) }
        else -> Reply.GIVE_UP.also { pressedAt = null }
    }

    /** How many takeovers went out for a press that just ran out without a confirmation, and null otherwise. */
    @Synchronized
    fun ranOut(now: Long): Int? {
        if (pressedAt == null || isFresh(now)) return null
        pressedAt = null
        return takeovers.takeIf { !confirmed }
    }

    private companion object {
        /** A press is over after this, however far the connect got (11 s on 2026-12-31). */
        const val MAX_MS = 30_000L

        /** And this long after the audio got here. */
        const val AFTER_AUDIO_MS = 15_000L

        /** The other device named 0.3 s after the list on 2026-12-31. */
        const val ANSWER_MS = 1_000L
        const val MAX_TAKEOVERS = 2
        const val NEVER = Long.MIN_VALUE / 2
    }
}
