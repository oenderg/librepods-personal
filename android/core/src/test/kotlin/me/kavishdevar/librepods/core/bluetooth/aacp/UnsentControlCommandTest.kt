package me.kavishdevar.librepods.core.bluetooth.aacp

import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommand
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier.CHIME_VOLUME
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier.MIC_MODE
import me.kavishdevar.librepods.core.bluetooth.aacp.types.withoutUnsent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class UnsentControlCommandTest {
    private val before = byteArrayOf(1)
    private val unsent = ControlCommand(MIC_MODE, byteArrayOf(2))
    private val other = CHIME_VOLUME to byteArrayOf(80, 0x50)

    @Test
    fun theValueFromBeforeComesBack() {
        val states = mapOf(other, MIC_MODE to unsent.value).withoutUnsent(unsent, before)
        assertEquals(mapOf(other, MIC_MODE to before), states)
    }

    @Test
    fun anUnknownValueIsUnknownAgain() {
        assertEquals(mapOf(other), mapOf(other, MIC_MODE to unsent.value).withoutUnsent(unsent, null))
    }

    @Test
    fun aNewerValueStays() {
        // The AirPods reported the same value in the meantime
        val states = mapOf(MIC_MODE to byteArrayOf(2))
        assertSame(states, states.withoutUnsent(unsent, before))
        assertEquals(emptyMap<Any, Any>(), emptyMap<ControlCommandIdentifier, ByteArray>().withoutUnsent(unsent, before))
    }
}
