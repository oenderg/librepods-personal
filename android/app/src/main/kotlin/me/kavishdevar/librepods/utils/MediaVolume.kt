package me.kavishdevar.librepods.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.util.Log

private const val TAG = "MediaVolume"
private const val STREAM = AudioManager.STREAM_MUSIC

/** An output whose media volume LibrePods changes. */
internal sealed interface MediaOutput {
    data object Speaker : MediaOutput
    data class AirPods(val address: String) : MediaOutput
}

// AudioPlaybackConfiguration.PLAYER_STATE_STARTED, hidden from the SDK like getPlayerState
private const val PLAYER_STARTED = 2

/**
 * The usages of the players that are started now, null if that can't be told. With `MODIFY_AUDIO_ROUTING` the list
 * also holds idle and paused players. `isActive()` isn't asked: it leaves muted players out, which is every media
 * player while the speaker is at 0.
 */
internal fun startedPlayerUsages(audioManager: AudioManager): List<Int>? = runCatching {
    val playerState = AudioPlaybackConfiguration::class.java.getMethod("getPlayerState")
    audioManager.activePlaybackConfigurations
        .filter { playerState.invoke(it) == PLAYER_STARTED }
        .map { it.audioAttributes.usage }
}.onFailure { Log.w(TAG, "getPlayerState failed", it) }.getOrNull()

/** [index] of a scale up to [from], on a scale up to [to]. */
internal fun rescaleVolume(index: Int, from: Int, to: Int): Int =
    if (from == to || from <= 0) index else (index * to + from / 2) / from

/**
 * The media volume of one output. ColorOS drops `AudioManager.setStreamVolume` from an app that is neither on screen
 * nor playing, without an error. Android 17's call for one device isn't checked there, and writes that device only,
 * whether the media is on it or not. (`setDeviceVolume`, the older call, does nothing for the device in use.)
 *
 * Volumes are on the system's scale. `AudioManager`'s may be another one (ColorOS rescales it for some apps), and it
 * only reaches the output the media is on: it is what's used without the per-device call (older Android).
 */
internal class MediaVolume(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val perDevice: PerDeviceVolume? = runCatching { PerDeviceVolume(context) }
        .onFailure { Log.i(TAG, "No per-device volume here: $it") }
        .getOrNull()

    /** Null when it can't be read: without the per-device call, while the media is elsewhere. */
    fun get(output: MediaOutput): Int? {
        perDevice?.let { api ->
            runCatching { return api.index(output) }.onFailure { Log.w(TAG, "getDeviceVolume failed", it) }
        }
        if (!isCurrent(output)) return null
        return rescaleVolume(audioManager.getStreamVolume(STREAM), audioManager.getStreamMaxVolume(STREAM), max(output))
    }

    fun max(output: MediaOutput): Int {
        perDevice?.let { api ->
            runCatching { return api.max(output) }.onFailure { Log.w(TAG, "getDeviceVolume failed", it) }
        }
        return audioManager.getStreamMaxVolume(STREAM)
    }

    /** Writes without checking: for the steps of a ramp. */
    fun write(output: MediaOutput, index: Int) {
        perDevice?.let { api ->
            runCatching { return api.set(output, index) }.onFailure { Log.w(TAG, "setVolumeForDevice failed", it) }
        }
        if (!isCurrent(output)) return
        runCatching {
            val systemIndex = rescaleVolume(index, max(output), audioManager.getStreamMaxVolume(STREAM))
            audioManager.setStreamVolume(STREAM, systemIndex, 0)
        }.onFailure { Log.w(TAG, "setStreamVolume failed", it) }
    }

    /** Writes, and says what [output] really has afterwards: the system can refuse without an error. */
    fun set(output: MediaOutput, index: Int): Int? {
        write(output, index)
        return get(output)
    }

    /** Whether the media is on [output] now. */
    fun isCurrent(output: MediaOutput): Boolean {
        val devices = mediaDevices()
        return when (output) {
            MediaOutput.Speaker ->
                devices.isNotEmpty() && devices.all { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            is MediaOutput.AirPods -> devices.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP && it.address.equals(output.address, ignoreCase = true)
            }
        }
    }

    /** Whether the media is on other Bluetooth headphones: they share the volume slot of [airPods]. */
    fun isOnOtherHeadphones(airPods: MediaOutput.AirPods): Boolean = mediaDevices().any {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP && !it.address.equals(airPods.address, ignoreCase = true)
    }

    private fun mediaDevices(): List<AudioDeviceInfo> = runCatching {
        val media = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        audioManager.getAudioDevicesForAttributes(media)
    }.onFailure { Log.w(TAG, "getAudioDevicesForAttributes failed", it) }.getOrDefault(emptyList())
}

/** `android.media.AudioDeviceVolumeManager`, hidden from the SDK. Throws where the per-device call isn't there. */
private class PerDeviceVolume(context: Context) {
    private val managerClass = Class.forName("android.media.AudioDeviceVolumeManager")
    private val infoClass = Class.forName("android.media.VolumeInfo")
    private val builderClass = Class.forName("android.media.VolumeInfo\$Builder")
    private val attributesClass = Class.forName("android.media.AudioDeviceAttributes")

    private val manager = managerClass.getConstructor(Context::class.java).newInstance(context)
    private val setVolume = managerClass.getMethod("setVolumeForDevice", infoClass, attributesClass)
    private val getVolume = managerClass.getMethod("getDeviceVolume", infoClass, attributesClass)
    private val newBuilder = builderClass.getConstructor(Int::class.javaPrimitiveType)
    private val setIndex = builderClass.getMethod("setVolumeIndex", Int::class.javaPrimitiveType)
    private val build = builderClass.getMethod("build")
    private val getIndex = infoClass.getMethod("getVolumeIndex")
    private val getMaxIndex = infoClass.getMethod("getMaxVolumeIndex")
    private val newAttributes = attributesClass.getConstructor(
        Int::class.javaPrimitiveType,
        Int::class.javaPrimitiveType,
        String::class.java
    )
    private val roleOutput = attributesClass.getField("ROLE_OUTPUT").getInt(null)

    fun set(output: MediaOutput, index: Int) {
        val builder = newBuilder.newInstance(STREAM)
        setIndex.invoke(builder, index)
        setVolume.invoke(manager, build.invoke(builder), attributes(output))
    }

    fun index(output: MediaOutput): Int = getIndex.invoke(read(output)) as Int

    fun max(output: MediaOutput): Int = getMaxIndex.invoke(read(output)) as Int

    private fun read(output: MediaOutput): Any =
        getVolume.invoke(manager, build.invoke(newBuilder.newInstance(STREAM)), attributes(output))!!

    private fun attributes(output: MediaOutput): Any = when (output) {
        MediaOutput.Speaker -> newAttributes.newInstance(roleOutput, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "")
        is MediaOutput.AirPods ->
            newAttributes.newInstance(roleOutput, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, output.address.uppercase())
    }
}
