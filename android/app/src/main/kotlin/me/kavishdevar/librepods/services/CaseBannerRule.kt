package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.ui.alerts.CaseConnect

/** What the banner of the open case has besides the case: at most one of a Connect button and the listening modes. */
internal data class CaseBanner(val connect: CaseConnect? = null, val modes: Boolean = false)

/**
 * Whether the banner of the open case is there, and what it offers. One per pair. Times are in milliseconds.
 *
 * It stays for as long as the lid is open. Only an AirPod in the case knows about the lid, so with both out nothing
 * says whether it's still open: the banner then closes by itself, and comes back once both are in again. Not with one,
 * as the first to go back reads like the case just being opened. Both out for [EMPTY_CLOSED_MS] counts as the case
 * closed, which nothing hears then: a swipe from before no longer keeps the banner away.
 */
internal class CaseBannerRule {
    private var showing = false
    private var lidOpen = false

    /** Both AirPods were out of the case since the lid was last seen closing. */
    private var wasEmpty = false

    /** Swiped away since the case was last closed. */
    private var swiped = false
    private var emptySince: Long? = null
    private var earSince: Long? = null
    private var connectingSince: Long? = null
    private var connectFailed = false
    private var audio = false
    private var audioAt = NEVER
    private var keepUntil = NEVER

    /** When [update] is to be asked again, though nothing changed. */
    var wakeAt: Long? = null
        private set

    /** Whether [update] needs to know about the phone's audio. */
    fun asksAboutAudio(lidOpen: Boolean, inCase: Int?) = showing || (lidOpen && inCase == BOTH)

    /** The case was opened with an AirPod in it. True if that begins a banner. */
    fun opened(): Boolean {
        // After both were out this can be the first one going back, see update
        if (showing || wasEmpty || swiped) return false
        show()
        return true
    }

    /** The user swiped the banner away, or the screen went off or was locked. */
    fun swiped() {
        showing = false
        swiped = true
        wakeAt = null
    }

    /** The Connect button. */
    fun connect(now: Long) {
        if (showing) connectingSince = now
    }

    /**
     * The banner as it is now, null while there is none. [lid] as the AirPods in the case last saw it, [inCase] how
     * many are in it, null while that isn't known. [audioHere] with the phone having the AirPods, [putInBringsAudio]
     * while a bud going into an ear would bring them by itself. [modeKnown] once the AirPods said which listening mode
     * they're in, [modeButtons] while the banner is to have buttons for them at all.
     */
    fun update(
        lid: Boolean,
        inCase: Int?,
        inEar: Boolean,
        audioHere: Boolean,
        putInBringsAudio: Boolean,
        modeKnown: Boolean,
        modeButtons: Boolean,
        now: Long,
    ): CaseBanner? {
        if (lidOpen && !lid) {
            showing = false
            wasEmpty = false
            swiped = false
        }
        lidOpen = lid
        // Before the time starts over with one going back
        if (emptySince?.let { now - it >= EMPTY_CLOSED_MS } == true) swiped = false
        if (inCase == 0) {
            wasEmpty = true
            emptySince = emptySince ?: now
        } else if (inCase != null) {
            emptySince = null
        }
        earSince = if (inEar) earSince ?: now else null
        if (wasEmpty && inCase == BOTH && lid) {
            wasEmpty = false
            if (!swiped && !showing) show()
        }

        wakeAt = null
        if (!showing) return null

        if (audioHere && !audio) {
            audioAt = now
            keepUntil = now + AFTER_CONNECT_MS
        }
        audio = audioHere
        if (audioHere || inCase == BOTH) connectFailed = false
        if (inCase == BOTH) connectingSince = null
        if (audioHere) {
            // "Connecting…" stays until the buttons can take its place, so that the banner keeps its height
            if (!(modeButtons && inEar) || modeKnown || now - audioAt >= MODE_WAIT_MS) connectingSince = null
        } else if (connectingSince?.let { now - it >= CONNECT_MS } == true) {
            connectingSince = null
            connectFailed = true
        }

        val away = !audioHere && inCase != null && inCase < BOTH
        val worn = earSince?.let { now - it >= IN_EAR_MS } == true
        val connect = when {
            connectingSince != null && (away || audioHere) -> CaseConnect.Connecting
            !away -> null
            !putInBringsAudio || connectFailed || worn -> CaseConnect.Offer
            else -> null
        }
        val closeAt = emptySince?.let { maxOf(it + if (connect == null) EMPTY_MS else EMPTY_CONNECT_MS, keepUntil) }
        if (closeAt != null && now >= closeAt) {
            showing = false
            return null
        }
        wakeAt = listOfNotNull(
            earSince?.plus(IN_EAR_MS).takeIf { away },
            connectingSince?.let { if (audioHere) audioAt + MODE_WAIT_MS else it + CONNECT_MS },
            closeAt,
        ).filter { it > now }.minOrNull()
        return CaseBanner(connect, modes = audioHere && inEar && modeKnown)
    }

    private fun show() {
        showing = true
        connectingSince = null
        connectFailed = false
        audio = false
        audioAt = NEVER
        keepUntil = NEVER
    }

    companion object {
        /** Both AirPods, as a count of those in the case. */
        const val BOTH = 2

        /** An AirPod in an ear this long without the phone getting the audio won't bring it anymore. */
        private const val IN_EAR_MS = 3_000L

        /** A connect that takes longer than this is offered again. */
        private const val CONNECT_MS = 10_000L

        /** How long "Connecting…" waits for the listening mode once the audio is here. */
        private const val MODE_WAIT_MS = 3_000L

        /** How long the banner stays with both AirPods out, the longer one while there is something to press. */
        private const val EMPTY_MS = 5_000L
        private const val EMPTY_CONNECT_MS = 10_000L

        /** With both AirPods out this long, the case counts as closed since. */
        private const val EMPTY_CLOSED_MS = 30_000L

        /** Time to use the listening modes once connected. */
        private const val AFTER_CONNECT_MS = 5_000L
        private const val NEVER = Long.MIN_VALUE / 2
    }
}
