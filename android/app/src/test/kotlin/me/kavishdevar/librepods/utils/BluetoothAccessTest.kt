package me.kavishdevar.librepods.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothAccessTest {
    @Test
    fun theServiceNeedsConnectingAndScanning() {
        assertTrue(canUseBluetooth { true })
        assertFalse(canUseBluetooth { false })
        BluetoothPermissions.forEach { missing -> assertFalse(missing, canUseBluetooth { it != missing }) }
    }

    @Test
    fun reloadingOnlyAddsWhatIsMissing() {
        val paired = listOf("a" to 1, "b" to 2, "c" to 3)
        assertEquals(paired, paired.notIn(emptySet()) { it.first })
        assertEquals(listOf("b" to 2), paired.notIn(setOf("a", "c")) { it.first })
        assertEquals(emptyList<Pair<String, Int>>(), paired.notIn(setOf("a", "b", "c", "gone")) { it.first })
    }
}
