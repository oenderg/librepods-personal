package me.kavishdevar.librepods.utils

/**
 * Attribution tag, declared in the app's manifest, of the one profile change LibrePods wants no connect from. It
 * travels to the Bluetooth app inside that call, so nothing has to arrive first and nothing is remembered there.
 */
const val ATTRIBUTION_NO_RECONNECT = "no_reconnect"

/** CONNECTION_POLICY_ALLOWED (hidden constant). */
private const val POLICY_ALLOWED = 100

/** Whether a `setConnectionPolicy` call is LibrePods asking for the profile back without a connect. */
internal fun asksForNoConnect(tag: String?, policy: Int?, callerUid: Int, librePodsUid: Int?) =
    tag == ATTRIBUTION_NO_RECONNECT && policy == POLICY_ALLOWED && callerUid == librePodsUid

/**
 * The connect a profile makes while it saves a connection policy runs on the same thread: this marks it, for that
 * device only and for as long as that call lasts.
 */
internal class QuietConnects<D : Any> {
    private val quiet = ThreadLocal<D?>()

    /** Runs [block]; with a [device], its connect counts as quiet until the block ends. */
    fun <R> during(device: D?, block: () -> R): R {
        if (device == null) return block()
        quiet.set(device)
        try {
            return block()
        } finally {
            quiet.remove()
        }
    }

    fun covers(device: D?) = device != null && quiet.get() == device
}
