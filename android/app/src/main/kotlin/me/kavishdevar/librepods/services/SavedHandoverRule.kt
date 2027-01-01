package me.kavishdevar.librepods.services

/** How long the AirPods get, after a start, to say who has them before a saved handover is ended. */
internal const val HANDOVER_CONFIRM_MS = 15_000L

/**
 * The pairs handed over to another device. Every change is [save]d, so that a restart of LibrePods doesn't lose them.
 */
internal class HandoverMarks<T>(private val save: (Set<T>) -> Unit) {
    private val marked = mutableSetOf<T>()

    @Synchronized
    operator fun contains(pair: T): Boolean = pair in marked

    @Synchronized
    fun isEmpty(): Boolean = marked.isEmpty()

    fun isNotEmpty(): Boolean = !isEmpty()

    @Synchronized
    fun add(pair: T): Boolean = marked.add(pair).also { if (it) save(marked.toSet()) }

    @Synchronized
    fun remove(pair: T): Boolean = marked.remove(pair).also { if (it) save(marked.toSet()) }

    @Synchronized
    fun clear() = takeUp(emptySet())

    /** At the start: marks the [pairs] taken up from the saved ones, and forgets the others. */
    @Synchronized
    fun takeUp(pairs: Set<T>) {
        marked.clear()
        marked.addAll(pairs)
        save(marked.toSet())
    }
}

/**
 * Which of the [saved] handovers LibrePods takes up again as it starts. After a reboot the speaker routing is gone, and
 * with Bluetooth off the speaker must not stay muted. [paired]: the pairs this phone knows.
 */
internal fun <T> handoversToTakeUp(saved: Set<T>, sameBoot: Boolean, bluetoothOn: Boolean, paired: Set<T>): Set<T> =
    if (sameBoot && bluetoothOn) saved intersect paired else emptySet()

/** What a handover taken up after a restart comes to. [ends]: why it ends, null where it doesn't. */
internal enum class RestoredHandover(val ends: String? = null) {
    /** The AirPods haven't said. */
    WAIT,
    /** They list another device. */
    KEEP,
    GONE("their audio isn't connected to this phone anymore"),
    OWNER("they say this phone owns them"),
    SOURCE("this phone is their audio source"),
    ALONE("no other device has them anymore"),
    NO_ANSWER("they didn't list their devices after the restart"),
}

/**
 * [audioConnected]: A2DP or HFP to the AirPods on this phone, null while Android can't say. [reportedOwner],
 * [sourceHere] and [peers] are the AirPods' reports since the start.
 */
internal fun restoredHandover(
    audioConnected: Boolean?,
    reportedOwner: Boolean?,
    sourceHere: Boolean,
    peers: List<String>,
    localMac: String?,
    sinceStartMs: Long,
): RestoredHandover = when {
    audioConnected == false -> RestoredHandover.GONE
    reportedOwner == true -> RestoredHandover.OWNER
    sourceHere -> RestoredHandover.SOURCE
    peers.isNotEmpty() ->
        if (isHandedOver(true, peers, localMac)) RestoredHandover.KEEP else RestoredHandover.ALONE
    sinceStartMs >= HANDOVER_CONFIRM_MS -> RestoredHandover.NO_ANSWER
    else -> RestoredHandover.WAIT
}
