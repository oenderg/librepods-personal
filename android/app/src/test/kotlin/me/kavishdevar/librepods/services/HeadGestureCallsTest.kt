package me.kavishdevar.librepods.services

import org.junit.Assert.assertEquals
import org.junit.Test

class HeadGestureCallsTest {
    private class AirPods(var headGestures: Boolean)

    private val events = mutableListOf<String>()
    private var gesture: (Boolean) -> Unit = {}

    private val calls = HeadGestureCalls<AirPods>(
        isEnabled = { it.headGestures },
        startDetection = { _, onGesture ->
            events += "start"
            gesture = onGesture
        },
        stopDetection = { events += "stop" },
        answer = { events += if (it) "accept" else "decline" }
    )

    @Test
    fun aNodAcceptsAndAShakeDeclines() {
        val airPods = AirPods(headGestures = true)
        calls.onRinging(airPods)
        gesture(true)
        calls.onRingingEnded()
        calls.onRinging(airPods)
        gesture(false)
        calls.onRingingEnded()
        assertEquals(listOf("start", "accept", "stop", "start", "decline", "stop"), events)
    }

    @Test
    fun offLeavesTheAirPodsAlone() {
        calls.onRinging(AirPods(headGestures = false))
        calls.onRingingEnded()
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun nothingHappensWithoutWornAirPods() {
        calls.onRinging(null)
        calls.onRingingEnded()
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun turningItOffWhileRingingStillCounts() {
        val airPods = AirPods(headGestures = true)
        calls.onRinging(airPods)
        airPods.headGestures = false
        gesture(true)
        calls.onRingingEnded()
        assertEquals(listOf("start", "stop"), events)
    }

    @Test
    fun aGestureAfterTheCallDoesNothing() {
        calls.onRinging(AirPods(headGestures = true))
        calls.onRingingEnded()
        gesture(true)
        calls.onRingingEnded()
        assertEquals(listOf("start", "stop"), events)
    }

    @Test
    fun ringingTwiceStartsOnce() {
        val airPods = AirPods(headGestures = true)
        calls.onRinging(airPods)
        calls.onRinging(airPods)
        assertEquals(listOf("start"), events)
    }
}
