package me.kavishdevar.librepods.services

/**
 * Whether profiles released with the buds out go back on without Android connecting them: whenever the link has
 * ended, since the phone doesn't come back by itself after being pushed out or disconnected by hand, and with both
 * buds out.
 */
internal fun restoresQuietly(linkEnded: Boolean, bothOut: Boolean) = linkEnded || bothOut

/**
 * The order of LibrePods' changes to the AirPods' audio profiles: turning them off (both buds out, or a hold) and
 * whatever turns them back on (a bud going in, the link ending) run one at a time, each to its end. Written from
 * proxy callbacks, a "0" could land after the restore that should have undone it, and nothing turned the profiles on
 * again. [released] holds the AirPods whose profiles LibrePods turned off.
 *
 * A release that ends with a bud lying out can go over into a block (see LyingOutRule): the profiles stay off, under
 * a mark of its own that says nothing about whether this phone had the AirPods.
 */
internal class ReleaseOrder<K>(private val released: MutableSet<K>) {
    val lock = Any()
    private val blocked = mutableSetOf<K>()

    fun isBlocked(key: K): Boolean = synchronized(lock) { key in blocked }

    /** Keeps the profiles of [key] off. The caller has turned them off, and has ended the release or hold. */
    fun block(key: K) {
        synchronized(lock) { blocked.add(key) }
    }

    /** Ends a block, if there is one: the mark off and [turnOn]. */
    fun endBlock(key: K, turnOn: () -> Unit): Boolean = synchronized(lock) {
        blocked.remove(key).also { if (it) turnOn() }
    }

    /**
     * Marks [key] and runs [turnOff], unless that isn't [wanted] anymore. The mark goes first: the disconnect this
     * causes isn't the user's.
     */
    fun release(key: K, wanted: () -> Boolean, turnOff: () -> Unit): Boolean = synchronized(lock) {
        wanted().also {
            if (it) {
                blocked.remove(key)
                released.add(key)
                turnOff()
            }
        }
    }

    /** Ends a release, if there is one: the mark off and [turnOn]. */
    fun end(key: K, turnOn: () -> Unit): Boolean = synchronized(lock) {
        released.remove(key).also { if (it) turnOn() }
    }

    /** The phone is to use them: any mark off and [turnOn]. */
    fun allow(key: K, turnOn: () -> Unit) = synchronized(lock) {
        blocked.remove(key)
        released.remove(key)
        turnOn()
    }

    /** After a "0" written from a callback, which can land late: [turnOn] if the release it belongs to is over. */
    fun undoIfOver(key: K, turnOn: () -> Unit) = synchronized(lock) {
        if (key !in released && key !in blocked) turnOn()
    }
}
