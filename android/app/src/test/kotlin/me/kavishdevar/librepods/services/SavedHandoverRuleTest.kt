package me.kavishdevar.librepods.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedHandoverRuleTest {
    private val phone = "AA:BB:CC:00:00:01"
    private val mac = "AA:BB:CC:00:00:02"
    private val pair = "AA:BB:CC:00:00:03"
    private val saves = mutableListOf<Set<String>>()
    private val marks = HandoverMarks<String> { saves.add(it) }

    private fun decide(
        audioConnected: Boolean? = true,
        reportedOwner: Boolean? = null,
        sourceHere: Boolean = false,
        peers: List<String> = emptyList(),
        sinceStartMs: Long = 2_000,
    ) = restoredHandover(audioConnected, reportedOwner, sourceHere, peers, phone, sinceStartMs)

    @Test
    fun everyChangeIsSaved() {
        marks.add(pair)
        marks.add(pair)
        marks.remove(mac)
        marks.remove(pair)
        marks.add(pair)
        marks.clear()
        assertEquals(listOf(setOf(pair), emptySet(), setOf(pair), emptySet()), saves)
        assertTrue(marks.isEmpty())
    }

    @Test
    fun takingUpForgetsTheRest() {
        marks.takeUp(setOf(pair))
        assertTrue(pair in marks)
        marks.takeUp(emptySet())
        assertFalse(pair in marks)
        assertEquals(listOf(setOf(pair), emptySet()), saves)
    }

    @Test
    fun aSavedHandoverIsTakenUp() {
        assertEquals(setOf(pair), handoversToTakeUp(setOf(pair), true, true, setOf(pair, mac)))
    }

    @Test
    fun nothingSaved() {
        assertEquals(emptySet<String>(), handoversToTakeUp(emptySet(), true, true, setOf(pair)))
    }

    @Test
    fun notAfterARebootWithBluetoothOffOrForAnotherPair() {
        assertEquals(emptySet<String>(), handoversToTakeUp(setOf(pair), false, true, setOf(pair)))
        assertEquals(emptySet<String>(), handoversToTakeUp(setOf(pair), true, false, setOf(pair)))
        assertEquals(emptySet<String>(), handoversToTakeUp(setOf(pair), true, true, setOf(mac)))
    }

    @Test
    fun anotherDeviceListedKeepsIt() {
        assertEquals(RestoredHandover.KEEP, decide(peers = listOf(phone, mac)))
        assertEquals(RestoredHandover.KEEP, decide(peers = listOf(phone, mac), sinceStartMs = HANDOVER_CONFIRM_MS))
        assertEquals(RestoredHandover.KEEP, decide(reportedOwner = false, peers = listOf(mac)))
    }

    @Test
    fun goneAudioEndsIt() {
        assertEquals(RestoredHandover.GONE, decide(audioConnected = false, peers = listOf(phone, mac)))
    }

    @Test
    fun audioNotKnownYetEndsNothing() {
        assertEquals(RestoredHandover.WAIT, decide(audioConnected = null))
        assertEquals(RestoredHandover.KEEP, decide(audioConnected = null, peers = listOf(phone, mac)))
    }

    @Test
    fun thisPhoneAsOwnerOrSourceEndsIt() {
        assertEquals(RestoredHandover.OWNER, decide(reportedOwner = true, peers = listOf(phone, mac)))
        assertEquals(RestoredHandover.SOURCE, decide(sourceHere = true, peers = listOf(phone, mac)))
    }

    @Test
    fun beingAloneEndsIt() {
        assertEquals(RestoredHandover.ALONE, decide(peers = listOf(phone.lowercase())))
    }

    @Test
    fun noListEndsItInTime() {
        assertEquals(RestoredHandover.WAIT, decide(reportedOwner = false, sinceStartMs = HANDOVER_CONFIRM_MS - 1))
        assertEquals(RestoredHandover.NO_ANSWER, decide(reportedOwner = false, sinceStartMs = HANDOVER_CONFIRM_MS))
        assertNotNull(RestoredHandover.NO_ANSWER.ends)
    }
}
