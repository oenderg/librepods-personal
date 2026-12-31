package me.kavishdevar.librepods.utils

/** The media volume while the wearer talks: how low it goes, and what it comes back to. */
internal class TalkingVolume {
    /** The volume from before the talking. Null while nobody talks. */
    var original: Int? = null
        private set
    private var returningTo: Int? = null

    /**
     * [current] is the volume now. Talking again while the volume is still on its way back keeps the earlier
     * original: [current] is then half way.
     */
    fun start(current: Int) {
        if (original == null) original = returningTo ?: current
        returningTo = null
    }

    /** [percent] of [max], never above the original. Null while nobody talks. */
    fun ducked(percent: Int, max: Int): Int? = original?.let { minOf(max * percent / 100, it) }

    /** The talking ended: what to ramp back to, null if nobody talked. */
    fun stop(): Int? = original?.also {
        returningTo = it
        original = null
    }

    /** The ramp back arrived. */
    fun returned() {
        returningTo = null
    }

    /** Ends it at once: what still has to be restored, if anything. */
    fun end(): Int? = (original ?: returningTo).also {
        original = null
        returningTo = null
    }
}
