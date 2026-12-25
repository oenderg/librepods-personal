package me.kavishdevar.librepods.external

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnceKnownTest {
    @Test
    fun aValueThatIsOnlyThereLaterIsFoundAndKept() {
        var address: String? = null
        var reads = 0
        val known = OnceKnown {
            reads++
            address
        }
        assertNull("Bluetooth is off", known.get())
        address = "00:00:00:00:00:01"
        assertEquals("00:00:00:00:00:01", known.get())
        address = null
        assertEquals("00:00:00:00:00:01", known.get())
        assertEquals(2, reads)
    }
}
