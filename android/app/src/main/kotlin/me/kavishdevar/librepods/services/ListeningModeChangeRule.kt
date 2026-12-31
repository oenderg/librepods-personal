package me.kavishdevar.librepods.services

/**
 * Says which listening mode changes were made on the AirPods themselves, such as by a squeeze, and are worth an alert.
 * One per pair. Times are in milliseconds.
 *
 * The AirPods report every change and don't say who made it, so the ones with another cause are left out by when they
 * come: right after connecting (each connection first reports Off and then the real mode), after LibrePods sent a mode
 * or what changes the modes, or together with an AirPod going in or out, which changes the mode by itself.
 *
 * Conversational Awareness switches to Transparency and back. The AirPods say so themselves: [awareness] reports the
 * wearer talking before the first of the two changes, and the end after the second one.
 */
internal class ListeningModeChangeRule {
    private var mode: Byte? = null
    /** The first report of this connection. */
    private var firstAt = NEVER
    private var sentAt = NEVER
    private var budsAt = NEVER
    private var toldAt = NEVER
    private var talking = false
    private var talkEndingAt = NEVER

    /** The connection ended or a new one began: what was reported before doesn't count anymore. */
    fun startOver() {
        mode = null
        talking = false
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
     * The AirPods reported [value]. True if that's a change to tell, which [stillStands] confirms a moment later.
     * [elsewhere] while another device has the AirPods.
     */
    fun reported(value: Byte, now: Long, elsewhere: Boolean): Boolean {
        val before = mode
        mode = value
        if (before == null) firstAt = now
        val tell = before != null && before != value && !elsewhere && !talking(now) &&
            now - firstAt >= FIRST_MS && now - sentAt >= SENT_MS && now - budsAt >= BUDS_MS
        if (tell) toldAt = now
        return tell
    }

    /** False if an AirPod went in or out since the report at [reportedAt]. */
    fun stillStands(reportedAt: Long): Boolean = budsAt < reportedAt

    companion object {
        /** How long to wait before telling: the report of the AirPod is usually there first, or right after. */
        const val DELAY_MS = 150L

        /** The real mode comes up to some seconds after the first report, which says Off. */
        private const val FIRST_MS = 8_000L

        /** Answers to what LibrePods sent were seen after up to 3 s. */
        private const val SENT_MS = 4_000L
        private const val BUDS_MS = 3_000L

        /** The levels between talking and 9. The mode changes back up to 0.4 s after them. */
        private val TalkEnding = setOf(4, 6, 7, 8, 11)
        private const val TALK_END_MS = 3_000L
        private const val NEVER = Long.MIN_VALUE / 2
    }
}
