package me.kavishdevar.librepods.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread

class QuietConnectsTest {
    private val quiet = QuietConnects<String>()

    @Test
    fun coversOnlyThatDeviceForAsLongAsTheCallLasts() {
        assertFalse(quiet.covers("airpods"))
        val result = quiet.during("airpods") {
            assertTrue(quiet.covers("airpods"))
            assertFalse(quiet.covers("speaker"))
            assertFalse(quiet.covers(null))
            "saved"
        }
        assertEquals("saved", result)
        // A menu tap or the AirPods connecting right after
        assertFalse(quiet.covers("airpods"))
    }

    @Test
    fun coversNothingOnAnotherThread() {
        quiet.during("airpods") {
            var covered = true
            thread { covered = quiet.covers("airpods") }.join()
            assertFalse(covered)
        }
    }

    @Test
    fun lastsNoLongerThanACallThatThrows() {
        assertThrows(IllegalStateException::class.java) { quiet.during("airpods") { error("save failed") } }
        assertFalse(quiet.covers("airpods"))
    }

    @Test
    fun asksOnlyWithLibrePodsOwnTaggedAllow() {
        assertTrue(asksForNoConnect(ATTRIBUTION_NO_RECONNECT, 100, 10123, 10123))
        // Its ordinary restore, a release, another app using the same tag, or LibrePods not found
        assertFalse(asksForNoConnect(null, 100, 10123, 10123))
        assertFalse(asksForNoConnect(ATTRIBUTION_NO_RECONNECT, 0, 10123, 10123))
        assertFalse(asksForNoConnect(ATTRIBUTION_NO_RECONNECT, 100, 10456, 10123))
        assertFalse(asksForNoConnect(ATTRIBUTION_NO_RECONNECT, 100, 10123, null))
    }
}
