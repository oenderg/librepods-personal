package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.bluetooth.aacp.packet.SmartRoutingPayloads
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioCategoryRuleTest {
    @Test
    fun saysWhatThePhonePlays() {
        assertEquals(SmartRoutingPayloads.CATEGORY_MEDIA, audioCategory(gaveUp = false, inCall = false, playing = true))
        assertEquals(SmartRoutingPayloads.CATEGORY_NONE, audioCategory(gaveUp = false, inCall = false, playing = false))
        assertEquals(SmartRoutingPayloads.CATEGORY_CALL, audioCategory(gaveUp = false, inCall = true, playing = false))
    }

    @Test
    fun nothingOnceTheAirPodsAreGivenUp() {
        assertEquals(SmartRoutingPayloads.CATEGORY_NONE, audioCategory(gaveUp = true, inCall = true, playing = true))
    }
}
