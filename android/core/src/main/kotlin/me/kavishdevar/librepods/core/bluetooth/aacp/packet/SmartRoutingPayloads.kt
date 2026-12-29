package me.kavishdevar.librepods.core.bluetooth.aacp.packet

/**
 * What one device sends the others on the AirPods, which they pass on (AACP 0x10): the target's address reversed, the
 * length of the rest, 0x01, and a dictionary in Apple's OPACK encoding. Key names are the ones macOS uses.
 */
object SmartRoutingPayloads {
    /*
     * What a device says it plays. Another one takes the AirPods over only for the same or more, so a value left
     * too high keeps the Mac from playing its own sound.
     */
    const val CATEGORY_NONE = 100
    const val CATEGORY_MEDIA = 301
    const val CATEGORY_CALL = 501

    /** What this phone plays; also how it introduces itself to a device that just joined. */
    fun mediaInformation(target: String, self: String, category: Int) = payload(
        target,
        "playingApp" to "NA",
        "hostStreamingState" to if (category == CATEGORY_NONE) "NO" else "YES",
        "btAddress" to self,
        // Anything else as long as "iPad" makes the Mac's banner say iPhone
        "btName" to "Android",
        "otherDeviceAudioCategory" to category
    )

    fun hijackRequest(target: String) = payload(
        target,
        "localscore" to CATEGORY_NONE,
        "reason" to "Hijackv2",
        "audioRoutingScore" to CATEGORY_MEDIA,
        "audioRoutingSetOwnershipToFalse" to true,
        "remotescore" to CATEGORY_MEDIA
    )

    /** Makes the other device show "Moved to iPhone". */
    fun showNearbyUi(target: String) = payload(
        target,
        "SmartRoutingKeyShowNearbyUI" to true,
        "localscore" to CATEGORY_MEDIA,
        "reason" to "Hijackv2",
        "audioRoutingScore" to CATEGORY_MEDIA,
        "audioRoutingSetOwnershipToFalse" to true,
        "remotescore" to CATEGORY_MEDIA
    )

    fun hijackReversed(target: String) = payload(
        target,
        "audioRoutingSetOwnershipToFalse" to true,
        "audioRoutingShowReverseUI" to true,
        "reason" to "ReverseBannerTapped"
    )

    fun addTiPiDevice(target: String, self: String) = payload(
        target,
        "idleTime" to 0,
        "newTipi" to true,
        "btAddress" to self,
        "btName" to "Android",
        "nearbyAudioScore" to 6
    )

    private fun payload(target: String, vararg entries: Pair<String, Any>): ByteArray {
        // Values encoded in more than one byte are numbered, and a repeat only names the number
        val seen = mutableListOf<Any>()
        fun encode(value: Any): ByteArray {
            val index = seen.indexOf(value)
            if (index >= 0) return byteArrayOf((0xA0 + index).toByte())
            val bytes = when (value) {
                true -> byteArrayOf(0x01)
                is String -> value.toByteArray().let {
                    require(it.size <= 32) { "string too long" }
                    byteArrayOf((0x40 + it.size).toByte()) + it
                }
                is Int -> when (value) {
                    in 0..39 -> byteArrayOf((0x08 + value).toByte())
                    in -128..127 -> byteArrayOf(0x30, value.toByte())
                    else -> byteArrayOf(0x31, value.toByte(), (value shr 8).toByte())
                }
                else -> error("unsupported value $value")
            }
            if (bytes.size > 1) seen.add(value)
            return bytes
        }

        var body = byteArrayOf(0x01, (0xE0 + entries.size).toByte())
        for ((key, value) in entries) {
            body += encode(key)
            body += encode(value)
        }
        val address = target.split(":").map { it.toInt(16).toByte() }.toByteArray().reversedArray()
        return address + byteArrayOf(body.size.toByte(), (body.size shr 8).toByte()) + body
    }
}
