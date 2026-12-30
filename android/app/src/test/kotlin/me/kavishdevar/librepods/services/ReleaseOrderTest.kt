package me.kavishdevar.librepods.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val PODS = "pods"
private const val ON = 100
private const val OFF = 0

class ReleaseOrderTest {
    private val released = Collections.synchronizedSet(mutableSetOf<String>())
    private val order = ReleaseOrder(released)

    private var a2dp = ON
    private var hfp = ON

    // As the service's restore: only what is off goes back on
    private val restore = {
        if (a2dp == OFF) a2dp = ON
        if (hfp == OFF) hfp = ON
    }

    private fun release(between: () -> Unit = {}, wanted: Boolean = true) = order.release(PODS, { wanted }) {
        a2dp = OFF
        between()
        hfp = OFF
    }

    /** Runs [then] on another thread while a release is between its two writes, and lets the release finish after. */
    private fun duringARelease(then: () -> Unit) {
        val halfway = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val releasing = thread { release(between = { halfway.countDown(); finish.await(5, TimeUnit.SECONDS) }) }
        assertTrue(halfway.await(5, TimeUnit.SECONDS))
        val other = thread(block = then)
        other.join(200)
        assertTrue("it has to wait for the release", other.isAlive)
        finish.countDown()
        releasing.join(5_000)
        other.join(5_000)
        assertFalse(other.isAlive)
    }

    @Test
    fun aDropAfterAReleaseFindsBothOffAndTurnsThemOn() {
        release()
        assertEquals(listOf(OFF, OFF), listOf(a2dp, hfp))
        assertTrue(order.end(PODS, restore))
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
    }

    @Test
    fun aDropDuringAReleaseComesAfterItsLastWrite() {
        duringARelease { order.end(PODS, restore) }
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
        assertFalse(PODS in released)
    }

    @Test
    fun aBudGoingBackInDuringAReleaseComesAfterItsLastWrite() {
        duringARelease { order.allow(PODS) { a2dp = ON; hfp = ON } }
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
        assertFalse(PODS in released)
    }

    @Test
    fun aReleaseAfterTheDropChangesNothing() {
        assertFalse(release(wanted = false))
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
        assertFalse(PODS in released)
    }

    @Test
    fun theMarkIsThereBeforeTheFirstWrite() {
        var markedBeforeWriting = false
        order.release(PODS, { true }) { markedBeforeWriting = PODS in released }
        assertTrue(markedBeforeWriting)
    }

    @Test
    fun theSameDropEndsAReleaseOnce() {
        release()
        assertTrue(order.end(PODS, restore))
        assertFalse(order.end(PODS, restore))
    }

    @Test
    fun aLateWriteFromACallbackIsUndoneOnceTheReleaseIsOver() {
        val callbacks = mutableListOf<() -> Unit>()
        order.release(PODS, { true }) { callbacks += { a2dp = OFF; hfp = OFF } }
        // The drop finds nothing off yet, and the writes land after it
        order.end(PODS, restore)
        callbacks.forEach { it() }
        assertEquals(listOf(OFF, OFF), listOf(a2dp, hfp))
        order.undoIfOver(PODS, restore)
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
    }

    // Released, then a bud in while another device has them, which leaves the mark and the policies off
    private val connectedByAndroid = mutableListOf<Boolean>()
    private fun linkEnds() = order.end(PODS) {
        connectedByAndroid += !restoresQuietly(linkEnded = true, bothOut = false)
        restore()
    }

    @Test
    fun aLinkEndingWithABudInIsRestoredQuietlyByTheDropHandlerFirst() {
        release()
        linkEnds()      // onDeviceDisconnected
        linkEnds()      // the connection observer, which finds no mark
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
        assertEquals(listOf(false), connectedByAndroid)
    }

    @Test
    fun aLinkEndingWithABudInIsRestoredQuietlyByTheObserverFirst() {
        release()
        order.end(PODS) {
            connectedByAndroid += !restoresQuietly(linkEnded = true, bothOut = false)
            restore()
        }
        linkEnds()      // onDeviceDisconnected, which finds no mark
        assertEquals(listOf(ON, ON), listOf(a2dp, hfp))
        assertEquals(listOf(false), connectedByAndroid)
    }

    @Test
    fun onlyWithTheLinkUpAndABudInDoesARestoreConnect() {
        assertFalse(restoresQuietly(linkEnded = false, bothOut = false))
        assertTrue(restoresQuietly(linkEnded = false, bothOut = true))
        assertTrue(restoresQuietly(linkEnded = true, bothOut = false))
        assertTrue(restoresQuietly(linkEnded = true, bothOut = true))
    }

    @Test
    fun aReleaseThatStillHoldsIsNotUndone() {
        release()
        order.undoIfOver(PODS, restore)
        assertEquals(listOf(OFF, OFF), listOf(a2dp, hfp))
    }
}
