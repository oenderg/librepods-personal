package me.kavishdevar.librepods.core.bluetooth.att.types

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TransparencyBlockTest {
    private val leftFilter = List(8) { 10f + it }
    private val rightFilter = List(8) { 20f + it }

    private fun bytes(values: List<Float>, extra: ByteArray = byteArrayOf()): ByteArray {
        val buffer = ByteBuffer.allocate(values.size * 4 + extra.size).order(ByteOrder.LITTLE_ENDIAN)
        values.forEach(buffer::putFloat)
        return buffer.put(extra).array()
    }

    private fun floats(block: TransparencyBlock): List<Float> {
        val buffer = ByteBuffer.wrap(block.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return List(buffer.remaining()) { buffer.get(it) }
    }

    private fun values(left: Float = 0f, right: Float = 0f, ownVoice: Float? = 0.5f) =
        listOf(0f) + leftFilter + listOf(left, 0f, 0f, 0f) + rightFilter + listOf(right, 0f, 0f, 0f) + listOfNotNull(ownVoice)

    private fun block(left: Float = 0f, right: Float = 0f, ownVoice: Float? = 0.5f) =
        TransparencyBlock.parse(bytes(values(left, right, ownVoice)))!!

    /** The positions of the floats that differ. */
    private fun changed(before: TransparencyBlock, after: TransparencyBlock) =
        floats(before).zip(floats(after)).withIndex().filter { (_, pair) -> pair.first != pair.second }.map { it.index }

    @Test
    fun readsEveryValue() {
        val block = TransparencyBlock.parse(
            bytes(listOf(1f) + leftFilter + listOf(0.25f, -0.5f, 1f, 0.75f) + rightFilter + listOf(0.5f, -0.5f, 1f, 0.75f) + 0.125f),
        )!!
        assertTrue(block.isOn)
        assertEquals(0.25f, block.amplification)
        assertEquals(0.25f, block.balance)
        assertEquals(-0.5f, block.tone)
        assertTrue(block.conversationBoost)
        assertEquals(0.75f, block.ambientNoiseReduction)
        assertEquals(0.125f, block.ownVoice)
    }

    @Test
    fun aChangeOnlyTouchesItsOwnValue() {
        val before = block(left = 0.2f, right = 0.2f)
        assertEquals(listOf(0), changed(before, before.withOn(true)))
        assertEquals(listOf(9, 21), changed(before, before.withAmplification(0.5f)))
        assertEquals(listOf(21), changed(before, before.withBalance(0.5f)))
        assertEquals(listOf(9), changed(before, before.withBalance(-0.5f)))
        assertEquals(listOf(10, 22), changed(before, before.withTone(0.5f)))
        assertEquals(listOf(11, 23), changed(before, before.withConversationBoost(true)))
        assertEquals(listOf(12, 24), changed(before, before.withAmbientNoiseReduction(0.3f)))
        assertEquals(listOf(25), changed(before, before.withOwnVoice(0.9f)))
        assertEquals(before, before.withOn(true).withOn(false))
    }

    @Test
    fun amplificationAndBalanceDontMoveEachOther() {
        val block = block(left = 0.75f, right = 0.25f)
        assertEquals(-0.5f, block.balance)
        assertEquals(0.25f, block.amplification)
        val louder = block.withAmplification(1f)
        assertEquals(1f, louder.amplification)
        assertEquals(-0.5f, louder.balance)
        val right = louder.withBalance(1f)
        assertEquals(1f, right.amplification)
        assertEquals(1f, right.balance)
        // Like the iPad: the louder ear goes above 1
        assertEquals(2f, floats(right)[21])
        assertEquals(block.withBalance(0.5f).withAmplification(-1f), block.withAmplification(-1f).withBalance(0.5f))
    }

    @Test
    fun staysInTheRange() {
        val block = block()
        assertEquals(1f, block.withAmplification(7f).amplification)
        assertEquals(-1f, block.withAmplification(-7f).amplification)
        assertEquals(1f, block.withBalance(7f).balance)
        assertEquals(-1f, block.withTone(-7f).tone)
        assertEquals(1f, block.withAmbientNoiseReduction(7f).ambientNoiseReduction)
        assertEquals(0f, block.withAmbientNoiseReduction(-7f).ambientNoiseReduction)
        assertEquals(0f, block.withOwnVoice(-7f).ownVoice)
    }

    @Test
    fun withoutOwnVoice() {
        val block = block(ownVoice = null)
        assertEquals(100, block.toByteArray().size)
        assertNull(block.ownVoice)
        assertEquals(block, block.withOwnVoice(1f))
        assertEquals(100, block.withTone(1f).toByteArray().size)
    }

    @Test
    fun keepsWhatItDoesntKnow() {
        val unknown = byteArrayOf(1, 2, 3, 4, 5, 6)
        val bytes = bytes(values().dropLast(1) + 0.5f, unknown)
        val changed = TransparencyBlock.parse(bytes)!!.withOn(true).withTone(1f).withBalance(1f).withOwnVoice(1f)
        assertEquals(110, changed.toByteArray().size)
        assertArrayEquals(unknown, changed.toByteArray().takeLast(6).toByteArray())
        assertEquals(leftFilter, floats(changed).subList(1, 9))
        assertEquals(rightFilter, floats(changed).subList(13, 21))
    }

    @Test
    fun refusesWhatIsNotABlock() {
        assertNull(TransparencyBlock.parse(byteArrayOf()))
        assertNull(TransparencyBlock.parse(ByteArray(99)))
        assertNull(TransparencyBlock.parse(bytes(values(left = Float.NaN))))
        assertFalse(TransparencyBlock.parse(ByteArray(100))!!.isOn)
    }

    @Test
    fun doesntShareItsBytes() {
        val bytes = bytes(values())
        val block = TransparencyBlock.parse(bytes)!!
        bytes[3] = 1
        block.toByteArray()[3] = 1
        assertArrayEquals(bytes(values()), block.toByteArray())
    }
}
