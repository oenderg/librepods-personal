package me.kavishdevar.librepods.services

import me.kavishdevar.librepods.core.data.heartrate.HeartRateSample
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

/** Says when to notify about a high heart rate: once each time the average of a few values goes above the limit. */
internal class HeartRateAlert {
    private val recent = ArrayDeque<HeartRateSample>()
    private var isAbove = false

    /** Call this for every value. Returns the average if it's time to notify. */
    fun check(sample: HeartRateSample, isOn: Boolean, limit: Int): Int? {
        if (!isOn) {
            recent.clear()
            isAbove = false
            return null
        }
        recent.removeAll { sample.timestamp - it.timestamp > MaxAge }
        recent += sample
        if (recent.size > VALUES) recent.removeFirst()
        if (recent.size < VALUES) return null
        val average = recent.map { it.bpm }.average()
        if (isAbove) {
            // A bit below, or it would notify again and again right at the limit
            if (average <= limit - MARGIN) isAbove = false
            return null
        }
        if (average <= limit) return null
        isAbove = true
        return average.roundToInt()
    }

    companion object {
        /** As many as a round of "Every 5 Minutes" takes. */
        const val VALUES = 5
        const val MARGIN = 5

        /** The values of one round belong together, even if it stalled in between. */
        private val MaxAge = 45.seconds
    }
}
