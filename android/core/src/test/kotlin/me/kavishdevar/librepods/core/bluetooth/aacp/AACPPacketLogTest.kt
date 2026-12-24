package me.kavishdevar.librepods.core.bluetooth.aacp

import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacketLog
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.ControlCommandPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommand
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.bluetooth.aacp.types.MessageOpcode
import me.kavishdevar.librepods.core.devices.PacketDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AACPPacketLogTest {
    private fun other(): AACPPacket = AACPPacket.createUnknownPacket(MessageOpcode.INFORMATION, byteArrayOf())

    private fun mode(value: Int) =
        ControlCommandPacket(ControlCommand(ControlCommandIdentifier.LISTENING_MODE, byteArrayOf(value.toByte())), PacketDestination.HOST)

    private fun AACPPacketLog.with(count: Int) = (1..count).fold(this) { log, _ -> log + other() }

    @Test
    fun onlyTheNewestAreKept() {
        val log = AACPPacketLog().with(1_200)
        assertEquals(AACPPacketLog.MAX_PACKETS, log.packets.size)
        assertEquals(1_200, log.end)
        val last = other()
        assertSame(last, (log + last).packets.last())
    }

    @Test
    fun readingOnGivesEachMessageOnce() {
        var log = AACPPacketLog()
        var read = 0L
        val seen = mutableListOf<AACPPacket>()
        val sent = List(1_300) { if (it % 7 == 0) mode(it % 4 + 1) else other() }
        sent.forEachIndexed { index, packet ->
            log += packet
            if (index % 90 == 0 || index == sent.lastIndex) {
                seen += log.since(read)
                read = log.end
            }
        }
        assertEquals(sent.size, seen.size)
        assertTrue(sent.zip(seen).all { (a, b) -> a === b })
        assertEquals(emptyList<AACPPacket>(), log.since(log.end))
    }

    @Test
    fun theFirstAndLastOfEachCommandOutliveTheLimit() {
        val modes = listOf(mode(1), mode(2), mode(3), mode(4))
        val log = modes.fold(AACPPacketLog()) { log, packet -> log + packet }.with(AACPPacketLog.MAX_PACKETS + 50)
        assertEquals(listOf(modes.first(), modes.last()), log.since(0).filterIsInstance<ControlCommandPacket>())
        // Who has read the first two only gets what came later
        assertEquals(listOf(modes.last()), log.since(2).filterIsInstance<ControlCommandPacket>())
    }

    @Test
    fun aNewLogDoesNotContinueTheOldOne() {
        val log = AACPPacketLog()
        assertTrue(log.with(600).continues(log))
        assertFalse(AACPPacketLog().continues(log))
    }
}
