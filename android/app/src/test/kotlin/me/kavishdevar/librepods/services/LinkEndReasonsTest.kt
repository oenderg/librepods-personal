package me.kavishdevar.librepods.services

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LinkEndReasonsTest {
    private val ends = LinkEndReasons<String>()

    @Test
    fun hasTheReasonReportedBeforeTheLinkWasSeenGone() = runTest {
        ends.ended("airpods", DISCONNECT_REASON_TIMEOUT, now = 100_000)
        assertEquals(DISCONNECT_REASON_TIMEOUT, ends.reason("airpods", seenGoneAt = 100_300))
        assertEquals(0L, currentTime)
    }

    @Test
    fun waitsForAReasonReportedAfter() = runTest {
        val reason = async { ends.reason("airpods", seenGoneAt = 100_000) }
        runCurrent()
        assertFalse(reason.isCompleted)
        ends.ended("speaker", DISCONNECT_REASON_LOCAL_REQUEST, now = 100_002)
        runCurrent()
        assertFalse(reason.isCompleted)
        ends.ended("airpods", DISCONNECT_REASON_TIMEOUT, now = 100_004)
        assertEquals(DISCONNECT_REASON_TIMEOUT, reason.await())
    }

    @Test
    fun ignoresTheReasonOfAnEarlierLink() = runTest {
        ends.ended("airpods", DISCONNECT_REASON_TIMEOUT, now = 100_000)
        assertNull(ends.reason("airpods", seenGoneAt = 100_001 + LINK_END_REASON_EARLY_MS))
        assertEquals(LINK_END_REASON_WAIT_MS, currentTime)
    }

    @Test
    fun hasNoneWhenAndroidReportsNone() = runTest {
        assertNull(ends.reason("airpods", seenGoneAt = 100_000))
    }

    @Test
    fun staysUnconnectedOnlyAfterATimeoutWithBothBudsOut() {
        assertTrue(restoresWithoutConnecting(budsOut = true, reason = DISCONNECT_REASON_TIMEOUT))
        assertFalse(restoresWithoutConnecting(budsOut = false, reason = DISCONNECT_REASON_TIMEOUT))
        assertFalse(restoresWithoutConnecting(budsOut = true, reason = DISCONNECT_REASON_REMOTE_REQUEST))
        assertFalse(restoresWithoutConnecting(budsOut = true, reason = DISCONNECT_REASON_LOCAL_REQUEST))
        assertFalse(restoresWithoutConnecting(budsOut = true, reason = null))
    }
}
