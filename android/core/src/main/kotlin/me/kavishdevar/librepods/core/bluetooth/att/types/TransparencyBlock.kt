package me.kavishdevar.librepods.core.bluetooth.att.types

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * How the AirPods change what Transparency lets through. They only take it as a whole, so a change keeps every other
 * byte, also those that nobody has explained yet.
 *
 * Little endian floats: on, then for the left and the right ear 8 filter values, amplification, tone, Conversation Boost
 * and ambient noise reduction, then own voice. Ranges and meaning are measured on AirPods Pro 3 with an iPad.
 */
class TransparencyBlock private constructor(private val bytes: ByteArray) {
    fun toByteArray(): ByteArray = bytes.copyOf()

    val isOn: Boolean get() = this[ON] > 0.5f

    /** From -1 to 1. This is what both ears have in common, [balance] adds to one of them. */
    val amplification: Float get() = min(this[LEFT + AMPLIFICATION], this[RIGHT + AMPLIFICATION])

    /** From -1 for more on the left to 1 for more on the right. */
    val balance: Float get() = this[RIGHT + AMPLIFICATION] - this[LEFT + AMPLIFICATION]

    /** From -1 for darker to 1 for brighter. */
    val tone: Float get() = this[LEFT + TONE]
    val conversationBoost: Boolean get() = this[LEFT + CONVERSATION_BOOST] > 0.5f

    /** From 0 to 1. */
    val ambientNoiseReduction: Float get() = this[LEFT + AMBIENT_NOISE_REDUCTION]

    /** From 0 to 1, or null if these AirPods don't have it. */
    val ownVoice: Float? get() = if (bytes.size >= (OWN_VOICE + 1) * Float.SIZE_BYTES) this[OWN_VOICE] else null

    fun withOn(on: Boolean) = with(ON to if (on) 1f else 0f)
    fun withAmplification(level: Float) = withAmplification(level, balance)
    fun withBalance(balance: Float) = withAmplification(amplification, balance)
    fun withTone(tone: Float) = withBothEars(TONE, tone.coerceIn(-1f, 1f))
    fun withConversationBoost(on: Boolean) = withBothEars(CONVERSATION_BOOST, if (on) 1f else 0f)
    fun withAmbientNoiseReduction(level: Float) = withBothEars(AMBIENT_NOISE_REDUCTION, level.coerceIn(0f, 1f))

    /** Changes nothing if these AirPods don't have it. */
    fun withOwnVoice(level: Float) = if (ownVoice == null) this else with(OWN_VOICE to level.coerceIn(0f, 1f))

    private fun withAmplification(level: Float, balance: Float): TransparencyBlock {
        val both = level.coerceIn(-1f, 1f)
        val more = balance.coerceIn(-1f, 1f)
        return with(LEFT + AMPLIFICATION to both + max(-more, 0f), RIGHT + AMPLIFICATION to both + max(more, 0f))
    }

    private fun withBothEars(value: Int, level: Float) = with(LEFT + value to level, RIGHT + value to level)

    private fun with(vararg changes: Pair<Int, Float>): TransparencyBlock {
        val changed = bytes.copyOf()
        changes.forEach { (index, value) -> changed.floats().putFloat(index * Float.SIZE_BYTES, value) }
        return TransparencyBlock(changed)
    }

    private operator fun get(index: Int) = bytes.floats().getFloat(index * Float.SIZE_BYTES)

    override fun equals(other: Any?) = other is TransparencyBlock && bytes.contentEquals(other.bytes)
    override fun hashCode() = bytes.contentHashCode()

    companion object {
        private const val ON = 0
        private const val LEFT = 1
        private const val RIGHT = 13
        private const val OWN_VOICE = 25

        // From the start of an ear
        private const val AMPLIFICATION = 8
        private const val TONE = 9
        private const val CONVERSATION_BOOST = 10
        private const val AMBIENT_NOISE_REDUCTION = 11

        private const val MIN_SIZE = OWN_VOICE * Float.SIZE_BYTES

        private fun ByteArray.floats() = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)

        /** Null if it can't be such a block. */
        fun parse(bytes: ByteArray): TransparencyBlock? {
            if (bytes.size < MIN_SIZE) return null
            val floats = bytes.floats()
            val known = min(bytes.size / Float.SIZE_BYTES, OWN_VOICE + 1)
            if ((0 until known).any { !floats.getFloat(it * Float.SIZE_BYTES).isFinite() }) return null
            return TransparencyBlock(bytes.copyOf())
        }
    }
}
