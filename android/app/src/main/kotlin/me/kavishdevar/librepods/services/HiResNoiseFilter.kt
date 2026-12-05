package me.kavishdevar.librepods.services

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.rikorose.deepfilternet.NativeDeepFilterNet
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * DeepFilterNet3 noise suppression for the hi-res mic: 48 kHz mono PCM16 in, the same out, in 10 ms frames.
 *
 * Picked over RNNoise, Apple's AUSoundIsolation and DPDFNet in listening tests on AirPods hi-res recordings
 * (steady noise, a room with people, keyboard typing): it removed the most noise while keeping consonants;
 * DPDFNet cut the "sh" out of words like "she".
 *
 * The model loads in the background; until then audio passes through unfiltered. Not thread-safe: call
 * [process] and [release] from the decode thread only.
 */
internal class HiResNoiseFilter(context: Context) {
    private companion object {
        const val TAG = "HiResMic"
        // 100 dB is effectively no limit: full strength sounded best (a lower limit leaves the noise audible).
        const val ATTENUATION_LIMIT_DB = 100f
    }

    private val df = NativeDeepFilterNet(context.applicationContext, ATTENUATION_LIMIT_DB)
    private val createdAt = SystemClock.elapsedRealtime()
    @Volatile private var frameBytes = 0
    @Volatile private var ready = false
    private var frame: ByteBuffer? = null
    private var carry = ByteArray(0)
    private val out = ByteArrayOutputStream()

    // Stats since the last report()
    private var frames = 0
    private var totalNs = 0L
    private var maxNs = 0L
    private var snrSum = 0.0
    private var errors = 0

    init {
        df.onModelLoaded { loaded ->
            frameBytes = loaded.frameLength.toInt()
            ready = frameBytes > 0
            Log.i(TAG, "noise filter: model loaded after ${SystemClock.elapsedRealtime() - createdAt} ms, " +
                "frame $frameBytes bytes")
        }
    }

    /** Returns the filtered audio: whole frames only, so its length can differ from the input's. */
    fun process(pcm: ByteArray): ByteArray {
        if (!ready) return pcm
        val size = frameBytes
        val buf = frame ?: ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN).also { frame = it }
        val data = if (carry.isEmpty()) pcm else carry + pcm
        var pos = 0
        out.reset()
        while (data.size - pos >= size) {
            buf.clear()
            buf.put(data, pos, size)
            val t0 = System.nanoTime()
            val snr = df.processFrame(buf)
            val ns = System.nanoTime() - t0
            if (snr <= -10f && snr == snr.toInt().toFloat() && snr.toInt() % 10 == 0) {
                // Error codes from the native side (-10 … -70): pass this frame through unfiltered.
                if (errors++ == 0) Log.w(TAG, "noise filter: native error $snr; passing audio through")
                out.write(data, pos, size)
            } else {
                buf.rewind()
                val filtered = ByteArray(size)
                buf.get(filtered)
                out.write(filtered)
                snrSum += snr
            }
            frames++
            totalNs += ns
            if (ns > maxNs) maxNs = ns
            pos += size
        }
        carry = if (pos < data.size) data.copyOfRange(pos, data.size) else ByteArray(0)
        return out.toByteArray()
    }

    /** One line for the per-second level log, then resets the stats. */
    fun report(): String {
        if (!ready) return "nr=loading"
        if (frames == 0) return "nr=idle"
        val s = "nr: ${frames}fr avg=${"%.2f".format(totalNs / frames / 1e6)}ms max=${"%.2f".format(maxNs / 1e6)}ms " +
            "snr=${"%.0f".format(snrSum / frames)}dB" + if (errors > 0) " errors=$errors" else ""
        frames = 0; totalNs = 0; maxNs = 0; snrSum = 0.0; errors = 0
        return s
    }

    fun release() {
        ready = false
        runCatching { df.release() }
    }
}
