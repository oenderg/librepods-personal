package me.kavishdevar.librepods.services

/**
 * What a press on Connect in LibrePods still asks for once the link is up: the user wants the AirPods and their sound
 * here, also while another device plays, and also if this phone plays nothing. So the phone takes them over, and again
 * if they're reported with the other device right after, twice at most: after that it yields as always, or both devices
 * would take them back and forth. Connecting by itself has no press. One per pair. Times are in milliseconds.
 *
 * The AirPods saying that the phone has them isn't the end of it: the other device can claim them back a moment later.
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
    private var hereSince: Long? = null

    /** A report against the takeover came too soon to say anything, see [lookAgain]. */
    private var dropped = false

    /** [takingOver]: a takeover goes out with the press itself, which is the first one. */
    @Synchronized
    fun pressed(now: Long, takingOver: Boolean = false) {
        pressedAt = now
        audioAt = null
        takenAt = NEVER
        takeovers = 0
        hereSince = null
        dropped = false
        if (takingOver) taken(now)
    }

    /** A disconnect by the user, or another device asking for them: the press is over. */
    @Synchronized
    fun cancel() {
        pressedAt = null
    }

    /**
     * Nothing was heard from the AirPods since the press made at [at] ([heardAt]) and they aren't [linked] either, such
     * as in a closed case. Heard, they may only be slow. False for an older press: the newer one goes on.
     */
    @Synchronized
    fun isOutOfReach(at: Long, heardAt: Long, linked: Boolean) = pressedAt == at && heardAt <= at && !linked

    /**
     * LibrePods' own connect for the press made at [at] failed. True if that ends the press, as [isOutOfReach]: a lid
     * opened later isn't an answer to it.
     */
    @Synchronized
    fun failed(at: Long, heardAt: Long, linked: Boolean): Boolean {
        if (!isOutOfReach(at, heardAt, linked)) return false
        pressedAt = null
        return true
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
        hereSince = null
        dropped = false
    }

    /** The AirPods say this phone has them. True the first time after a takeover. */
    @Synchronized
    fun phoneHasThem(now: Long): Boolean {
        if (pressedAt == null || takeovers == 0 || hereSince != null) return false
        hereSince = now
        return true
    }

    /** When [isConfirmed] turns true if nothing is reported against the takeover. */
    val confirmsAt: Long?
        @Synchronized get() = hereSince?.takeIf { pressedAt != null }?.plus(HELD_MS)

    /** The phone has had them long enough to count the takeover as done. */
    @Synchronized
    fun isConfirmed(now: Long) = confirmsAt?.let { now >= it } == true

    /** The AirPods name another device as their source, or say this phone doesn't own them. */
    @Synchronized
    fun otherDevice(now: Long): Reply = when {
        pressedAt == null -> Reply.YIELD
        // Likely still the state from before the takeover, which the AirPods can report more than once
        now - takenAt < ANSWER_MS -> Reply.WAIT.also { dropped = true }
        // A real takeover by that device from here on
        isConfirmed(now) || !isFresh(now) -> Reply.YIELD
        // Named before they listed it: the takeover goes out with the list
        takeovers == 0 -> Reply.WAIT
        takeovers < MAX_TAKEOVERS -> Reply.TAKE_OVER.also { taken(now) }
        else -> Reply.GIVE_UP.also { pressedAt = null }
    }

    /** When to [lookAgain], null while there's no report to come back to. */
    val lookAgainAt: Long?
        @Synchronized get() = if (pressedAt != null && dropped) takenAt + ANSWER_MS else null

    /**
     * The AirPods only report changes, so a report dropped by [otherDevice] wouldn't come again. [elsewhere]: they're
     * still with the other device. WAIT for nothing to do.
     */
    @Synchronized
    fun lookAgain(now: Long, elsewhere: Boolean): Reply {
        if (lookAgainAt?.let { now >= it } != true) return Reply.WAIT
        dropped = false
        return if (elsewhere) otherDevice(now) else Reply.WAIT
    }

    /** How many takeovers went out for a press that just ran out without a confirmation, and null otherwise. */
    @Synchronized
    fun ranOut(now: Long): Int? {
        if (pressedAt == null || isFresh(now)) return null
        val unconfirmed = !isConfirmed(now)
        pressedAt = null
        return takeovers.takeIf { unconfirmed }
    }

    private companion object {
        /** A press is over after this, however far the connect got (11 s on 2026-12-31). */
        const val MAX_MS = 30_000L

        /** And this long after the audio got here. */
        const val AFTER_AUDIO_MS = 15_000L

        /** The other device named 0.3 s after the list on 2026-12-31. */
        const val ANSWER_MS = 1_000L

        /** The other device had them back 1.7 s after the AirPods said the phone has them (2026-12-31). */
        const val HELD_MS = 3_000L
        const val MAX_TAKEOVERS = 2
        const val NEVER = Long.MIN_VALUE / 2
    }
}
