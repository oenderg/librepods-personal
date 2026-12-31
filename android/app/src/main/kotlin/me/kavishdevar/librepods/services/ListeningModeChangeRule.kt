package me.kavishdevar.librepods.services

/**
 * Says which listening mode changes were made on the AirPods themselves, such as by a squeeze, and are worth an alert.
 * One per pair. Times are in milliseconds.
 *
 * The AirPods report every change and don't say who made it, so the ones with another cause are left out by when they
 * come: right after connecting (each connection first reports Off and then the real mode), after LibrePods sent a mode
 * or what changes the modes, or together with an AirPod going in or out, which changes the mode by itself. The report
 * of the AirPod can come just after the one of the mode: a change is told at once and taken back then, see
 * [budsChanged].
 *
 * Conversational Awareness switches to Transparency and back. The AirPods say so themselves: [awareness] reports the
 * wearer talking before the first of the two changes, and the end after the second one. They say it only to the device
 * that owns them, so while that's another one nothing tells talking from a squeeze, and no change is told.
 */
internal class ListeningModeChangeRule {
    private var mode: Byte? = null
    /** The first report of this connection. */
    private var firstAt = NEVER
    private var sentAt = NEVER
    private var budsAt = NEVER
    private var toldAt = NEVER
    private var talking = false
    /** The AirPods last said that this phone doesn't own them. */
    private var notOwner = false
    private var ownerAgainAt = NEVER
    private var talkEndingAt = NEVER

    /** The connection ended or a new one began: what was reported before doesn't count anymore. */
    fun startOver() {
        mode = null
        talking = false
        notOwner = false
    }

    /**
     * The AirPods reported [level] of Conversational Awareness. A squeeze sends 8 and 9 around its change as well, but
     * never one of the levels for talking.
     */
    fun awareness(level: Int, now: Long) {
        when (level) {
            1, 2, 3 -> {
                talking = true
                talkEndingAt = NEVER
            }
            9 -> talking = false
            // 9 can be missing, so the first sign of the end counts too
            else -> if (talking && level in TalkEnding && talkEndingAt == NEVER) talkEndingAt = now
        }
    }

    private fun talking(now: Long) = talking && (talkEndingAt == NEVER || now - talkEndingAt < TALK_END_MS)

    /** The AirPods said whether this phone [owns] them. [shared]: another device is connected to them too. */
    fun owner(owns: Boolean, shared: Boolean, now: Long) {
        if (owns && notOwner && shared) ownerAgainAt = now
        notOwner = !owns
    }

    /** What the AirPods said about the owner no longer holds. */
    fun ownerUnknown() {
        notOwner = false
    }

    /** LibrePods sent a listening mode, the Off option or the list of modes. */
    fun sent(now: Long) {
        sentAt = now
    }

    /** An AirPod went in or out. True if a change that was just told has to be taken back. */
    fun budsChanged(now: Long): Boolean {
        budsAt = now
        val takeBack = now - toldAt < BUDS_MS
        toldAt = NEVER
        return takeBack
    }

    /**
     * The AirPods reported [value]. True if that's a change to tell. [elsewhere] while another device has the
     * AirPods, [shared] while another one is connected to them.
     */
    fun reported(value: Byte, now: Long, elsewhere: Boolean, shared: Boolean = false): Boolean {
        val before = mode
        mode = value
        if (before == null) firstAt = now
        val tell = before != null && before != value && !elsewhere && !(notOwner && shared) && !talking(now) &&
            now - ownerAgainAt >= OWNER_MS && now - firstAt >= FIRST_MS && now - sentAt >= SENT_MS && now - budsAt >= BUDS_MS
        if (tell) toldAt = now
        return tell
    }

    companion object {
        /** The real mode comes up to some seconds after the first report, which says Off. */
        private const val FIRST_MS = 8_000L

        /** Answers to what LibrePods sent were seen after up to 3 s. */
        private const val SENT_MS = 4_000L
        private const val BUDS_MS = 3_000L

        /** The first reports after this phone owns them again can still come from talking on the other device. */
        private const val OWNER_MS = 3_000L

        /** The levels between talking and 9. The mode changes back up to 0.4 s after them. */
        private val TalkEnding = setOf(4, 6, 7, 8, 11)
        private const val TALK_END_MS = 3_000L
        private const val NEVER = Long.MIN_VALUE / 2
    }
}
