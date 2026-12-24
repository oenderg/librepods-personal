package me.kavishdevar.librepods.core.bluetooth.aacp.packet

/**
 * The newest messages of a connection, at most [MAX_PACKETS]. Older ones are dropped, except for the first and the last
 * of each control command and of the equalizer, so that someone who starts reading late still learns those.
 */
class AACPPacketLog private constructor(
    private val start: Any,
    private val early: List<Numbered>,
    val packets: List<AACPPacket>,
    private val dropped: Long,
) {
    constructor() : this(start = Any(), early = emptyList(), packets = emptyList(), dropped = 0)

    private class Numbered(val number: Long, val packet: AACPPacket)

    /** How many messages there have been, with those dropped since. */
    val end: Long get() = dropped + packets.size

    /** False if this one started over, such as with a new connection. */
    fun continues(other: AACPPacketLog): Boolean = start === other.start

    operator fun plus(packet: AACPPacket): AACPPacketLog {
        if (packets.size < MAX_PACKETS) return AACPPacketLog(start, early, packets + packet, dropped)
        return AACPPacketLog(
            start = start,
            early = early.keeping(Numbered(dropped, packets.first())),
            packets = packets.subList(1, packets.size) + packet,
            dropped = dropped + 1,
        )
    }

    /** What came after the first [read] messages, oldest first. */
    fun since(read: Long): List<AACPPacket> {
        if (read >= dropped) return packets.drop((read - dropped).toInt())
        return early.filter { it.number >= read }.map { it.packet } + packets
    }

    private fun List<Numbered>.keeping(old: Numbered): List<Numbered> {
        val kind = old.packet.kind ?: return this
        val same = filter { it.packet.kind == kind }
        return (if (same.size < 2) this else this - same.last()) + old
    }

    private val AACPPacket.kind: Any?
        get() = when (this) {
            is ControlCommandPacket -> controlCommand.identifier to destination
            is CustomEqPacket -> CustomEqPacket::class to destination
            else -> null
        }

    companion object {
        const val MAX_PACKETS = 500
    }
}
