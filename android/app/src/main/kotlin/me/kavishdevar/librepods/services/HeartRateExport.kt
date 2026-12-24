package me.kavishdevar.librepods.services

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.kavishdevar.librepods.core.data.heartrate.HeartRateSample
import kotlin.time.Duration.Companion.seconds

/** The values of one minute for one record. A record with the same [id] and a higher [version] replaces it. */
internal class HeartRateMinute(val samples: List<HeartRateSample>) {
    val id: String get() = "librepods-heart-rate-${samples.first().timestamp.toEpochMilliseconds()}"
    val version: Long get() = samples.size.toLong()
}

/**
 * Collects heart rate values and writes them once a minute, or every few seconds while an app that reads them there
 * measures. What couldn't be written is kept and tried again along with the next minute.
 */
internal class HeartRateExport(
    /** False if it should be tried again later. */
    private val write: suspend (List<HeartRateMinute>) -> Boolean,
) {
    private val mutex = Mutex()
    private var open = mutableListOf<HeartRateSample>()
    private var written = 0

    /** Where the next write for apps starts to count, also after a refused one. */
    private var tried = 0
    private val refused = ArrayDeque<HeartRateMinute>()

    suspend fun add(sample: HeartRateSample, forApps: Boolean) = mutex.withLock {
        if (open.isNotEmpty() && sample.minute != open.first().minute) close()
        open += sample
        if (forApps && sample.timestamp - open[tried].timestamp >= ForAppsInterval) {
            tried = open.lastIndex
            if (write(listOf(HeartRateMinute(open.toList())))) written = open.size
        }
    }

    /** Measuring stopped. Returns false if something is left for [retry]. */
    suspend fun finish(): Boolean = mutex.withLock {
        close()
        refused.isEmpty()
    }

    suspend fun retry(): Boolean = mutex.withLock {
        writeRefused()
        refused.isEmpty()
    }

    private suspend fun close() {
        if (open.size > written) refused += HeartRateMinute(open)
        open = mutableListOf()
        written = 0
        tried = 0
        while (refused.size > MAX_REFUSED) refused.removeFirst()
        writeRefused()
    }

    private suspend fun writeRefused() {
        if (refused.isNotEmpty() && write(refused.toList())) refused.clear()
    }

    private val HeartRateSample.minute get() = timestamp.epochSeconds / 60

    companion object {
        /** A working day. */
        const val MAX_REFUSED = 8 * 60
        val ForAppsInterval = 12.seconds
    }
}
