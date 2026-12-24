package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.heartrate.HeartRateSample
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Instant

class HeartRateAlertTest {
    private val alert = HeartRateAlert()
    private var second = 0L

    private fun values(vararg bpm: Int, isOn: Boolean = true, limit: Int = 150): List<Int> = bpm.toList().mapNotNull {
        alert.check(HeartRateSample(bpm = it, timestamp = Instant.fromEpochSeconds(second++)), isOn, limit)
    }

    private fun steady(bpm: Int, count: Int = 10, isOn: Boolean = true) = values(*IntArray(count) { bpm }, isOn = isOn)

    @Test
    fun onceEachTimeItGoesAboveTheLimit() {
        assertEquals(emptyList<Int>(), steady(150))
        assertEquals(listOf(151), steady(160, count = 30).map { it.coerceAtMost(151) })
        assertEquals(emptyList<Int>(), steady(140))
        assertEquals(1, steady(160).size)
    }

    @Test
    fun swingingAroundTheLimitIsOneTime() {
        assertEquals(1, steady(155).size)
        assertEquals(emptyList<Int>(), steady(148) + steady(155) + steady(149) + steady(153))
    }

    @Test
    fun aFewWrongValuesDontCount() {
        assertEquals(emptyList<Int>(), values(80, 80, 80, 200, 80, 80, 80, 80, 190, 80))
        assertEquals("Not enough values yet", emptyList<Int>(), HeartRateAlert().let { fresh ->
            (0L..3L).mapNotNull { fresh.check(HeartRateSample(bpm = 190, timestamp = Instant.fromEpochSeconds(it)), true, 150) }
        })
    }

    @Test
    fun offItSaysNothingAndStartsOver() {
        assertEquals(emptyList<Int>(), steady(190, isOn = false))
        assertEquals(1, steady(190).size)
        assertEquals(emptyList<Int>(), steady(190, isOn = false))
        assertEquals(1, steady(190).size)
    }

    @Test
    fun aRoundIsEnoughAndRoundsDontMix() {
        assertEquals(emptyList<Int>(), steady(170, count = 4))
        second += 300
        assertEquals(emptyList<Int>(), steady(170, count = 4))
        second += 300
        assertEquals(listOf(170), steady(170, count = 5))
        // Still high five minutes later
        second += 300
        assertEquals(emptyList<Int>(), steady(170, count = 5))
    }
}
