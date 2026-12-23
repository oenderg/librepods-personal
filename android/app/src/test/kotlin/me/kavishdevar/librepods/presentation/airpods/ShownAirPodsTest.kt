package me.kavishdevar.librepods.presentation.airpods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ShownAirPodsTest {
    private val shown = ShownAirPods(last = "a", wait = 5.seconds)

    private fun away(id: String) = ShownAirPods.Pair(id)
    private fun near(id: String) = ShownAirPods.Pair(id, nearby = true)
    private fun on(id: String) = ShownAirPods.Pair(id, connected = true)
    private fun connecting(id: String) = ShownAirPods.Pair(id, connecting = true, nearby = true)

    private var lookAgainIn: Duration? = null

    private fun at(seconds: Int, vararg pairs: ShownAirPods.Pair): String? {
        lookAgainIn = shown.update(pairs.toList(), seconds.seconds)
        return shown.id
    }

    @Test
    fun startsWithTheLastOne() {
        assertNull(at(0))
        assertEquals("a", at(0, away("b"), away("a")))
        assertEquals("a", at(0, near("b"), away("a")))
    }

    @Test
    fun aListThatIsStillFillingUpDoesNotChangeTheLastOne() {
        assertEquals("b", at(0, away("b")))
        assertEquals("a", at(0, away("b"), away("a")))
    }

    @Test
    fun theConnectedOneIsShown() {
        assertEquals("b", at(0, away("a"), on("b")))
        assertEquals("b", shown.last)
        assertNull(lookAgainIn)
    }

    @Test
    fun aShortDropDoesNotSwitch() {
        at(0, on("a"), on("b"))
        assertEquals("a", at(10, near("a"), on("b")))
        assertEquals(5.seconds, lookAgainIn)
        assertEquals("a", at(12, near("a"), on("b")))
        assertEquals(3.seconds, lookAgainIn)
        assertEquals("a", at(13, on("a"), on("b")))
        // A later drop starts over
        assertEquals("a", at(17, near("a"), on("b")))
        assertEquals(5.seconds, lookAgainIn)
    }

    @Test
    fun stayingAwaySwitches() {
        at(0, on("a"), on("b"))
        at(10, near("a"), on("b"))
        assertEquals("b", at(15, near("a"), on("b")))
        // and it doesn't jump back
        assertEquals("b", at(16, on("a"), on("b")))
    }

    @Test
    fun anotherOneConnectingRightAfterADropWaitsForTheRest() {
        at(0, on("a"), near("b"))
        assertEquals("a", at(10, near("a"), near("b")))
        assertNull(lookAgainIn)
        assertEquals("a", at(12, near("a"), on("b")))
        assertEquals(3.seconds, lookAgainIn)
        assertEquals("b", at(15, near("a"), on("b")))
    }

    @Test
    fun longAfterADropItSwitchesAtOnce() {
        at(0, on("a"), near("b"))
        at(10, near("a"), near("b"))
        assertEquals("a", at(100, near("a"), near("b")))
        assertEquals("b", at(101, near("a"), on("b")))
    }

    @Test
    fun withoutAnotherOneItStays() {
        at(0, on("a"), near("b"))
        assertEquals("a", at(10, away("a"), near("b")))
        assertEquals("a", at(1000, away("a"), near("b")))
    }

    @Test
    fun aPickSwitchesAtOnce() {
        at(0, on("a"), on("b"))
        shown.pick("b")
        assertEquals("b", at(0, on("a"), on("b")))
    }

    @Test
    fun connectingAnotherOneShowsItUntilThatFails() {
        at(0, on("a"), near("b"))
        shown.expect("b", 1.seconds)
        assertEquals("b", at(1, on("a"), near("b")))
        assertEquals("b", at(2, on("a"), connecting("b")))
        assertEquals("b", at(9, on("a"), connecting("b")))
        assertEquals("a", at(10, on("a"), near("b")))
    }

    @Test
    fun connectingAnotherOneKeepsItOnceConnected() {
        at(0, on("a"), near("b"))
        shown.expect("b", 1.seconds)
        at(1, on("a"), connecting("b"))
        assertEquals("b", at(3, on("a"), on("b")))
        assertEquals("b", at(30, on("a"), on("b")))
    }

    @Test
    fun nothingToWaitForAfterBeingAway() {
        at(0, on("a"), near("b"))
        shown.resume()
        assertEquals("b", at(1, near("a"), on("b")))
    }

    @Test
    fun anUnpairedOneMakesRoom() {
        at(0, on("a"), near("b"))
        assertEquals("b", at(1, near("b")))
        assertNull(at(2))
    }
}
