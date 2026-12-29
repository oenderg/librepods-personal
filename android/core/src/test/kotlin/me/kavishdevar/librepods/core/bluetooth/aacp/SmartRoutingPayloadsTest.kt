package me.kavishdevar.librepods.core.bluetooth.aacp

import me.kavishdevar.librepods.core.bluetooth.aacp.packet.SmartRoutingPayloads
import org.junit.Assert.assertEquals
import org.junit.Test

private const val TARGET = "00:11:22:33:44:55"
private const val SELF = "AA:BB:CC:DD:EE:FF"

/** Reads a payload the way the receiving device has to, so a wrong length or a missing length byte fails. */
private fun decode(payload: ByteArray): Map<String, Any> {
    var at = 0
    fun byte() = payload[at++].toInt() and 0xFF

    assertEquals(TARGET, payload.copyOfRange(0, 6).reversed().joinToString(":") { "%02X".format(it) })
    at = 6
    assertEquals("length field", payload.size - 8, byte() or (byte() shl 8))
    assertEquals(0x01, byte())
    val header = byte()
    assertEquals("dictionary", 0xE0, header and 0xF0)

    val seen = mutableListOf<Any>()
    fun value(): Any {
        val tag = byte()
        val value: Any = when (tag) {
            0x01 -> return true
            in 0x08..0x2F -> return tag - 0x08
            0x30 -> byte().toByte().toInt()
            0x31 -> (byte() or (byte() shl 8)).toShort().toInt()
            in 0x40..0x60 -> String(payload, at, tag - 0x40).also { at += tag - 0x40 }
            in 0xA0..0xC0 -> return seen[tag - 0xA0]
            else -> throw AssertionError("unknown tag $tag at ${at - 1}")
        }
        if (value !in seen) seen.add(value)
        return value
    }

    val result = LinkedHashMap<String, Any>()
    repeat(header and 0x0F) { result[value() as String] = value() }
    assertEquals("nothing after the dictionary", payload.size, at)
    return result
}

class SmartRoutingPayloadsTest {
    private fun media(category: Int) = decode(SmartRoutingPayloads.mediaInformation(TARGET, SELF, category))

    @Test
    fun mediaInformationUsesApplesKeys() {
        assertEquals(
            mapOf(
                "playingApp" to "NA",
                "hostStreamingState" to "YES",
                "btAddress" to SELF,
                "btName" to "Android",
                "otherDeviceAudioCategory" to 301
            ),
            media(SmartRoutingPayloads.CATEGORY_MEDIA)
        )
    }

    @Test
    fun mediaInformationCarriesTheCategory() {
        assertEquals(100, media(SmartRoutingPayloads.CATEGORY_NONE)["otherDeviceAudioCategory"])
        assertEquals("NO", media(SmartRoutingPayloads.CATEGORY_NONE)["hostStreamingState"])
        assertEquals(501, media(SmartRoutingPayloads.CATEGORY_CALL)["otherDeviceAudioCategory"])
        assertEquals("YES", media(SmartRoutingPayloads.CATEGORY_CALL)["hostStreamingState"])
    }

    @Test
    fun showUiHasEveryScoreAndApplesReason() {
        assertEquals(134, SmartRoutingPayloads.showNearbyUi(TARGET).size)
        assertEquals(
            mapOf(
                "SmartRoutingKeyShowNearbyUI" to true,
                "localscore" to 301,
                "reason" to "Hijackv2",
                "audioRoutingScore" to 301,
                "audioRoutingSetOwnershipToFalse" to true,
                "remotescore" to 301
            ),
            decode(SmartRoutingPayloads.showNearbyUi(TARGET))
        )
    }

    @Test
    fun hijackRequest() {
        val payload = SmartRoutingPayloads.hijackRequest(TARGET)
        assertEquals(106, payload.size)
        assertEquals(
            mapOf(
                "localscore" to 100,
                "reason" to "Hijackv2",
                "audioRoutingScore" to 301,
                "audioRoutingSetOwnershipToFalse" to true,
                "remotescore" to 301
            ),
            decode(payload)
        )
    }

    @Test
    fun hijackReversed() {
        val payload = SmartRoutingPayloads.hijackReversed(TARGET)
        assertEquals(97, payload.size)
        assertEquals(
            mapOf(
                "audioRoutingSetOwnershipToFalse" to true,
                "audioRoutingShowReverseUI" to true,
                "reason" to "ReverseBannerTapped"
            ),
            decode(payload)
        )
    }

    @Test
    fun addTiPiDevice() {
        val payload = SmartRoutingPayloads.addTiPiDevice(TARGET, SELF)
        assertEquals(90, payload.size)
        assertEquals(
            mapOf(
                "idleTime" to 0,
                "newTipi" to true,
                "btAddress" to SELF,
                "btName" to "Android",
                "nearbyAudioScore" to 6
            ),
            decode(payload)
        )
    }
}
