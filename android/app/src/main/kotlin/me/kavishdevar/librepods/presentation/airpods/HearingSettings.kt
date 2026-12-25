package me.kavishdevar.librepods.presentation.airpods

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.core.bluetooth.att.ATTException
import me.kavishdevar.librepods.core.bluetooth.att.types.TransparencyBlock
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.ui.CustomTransparency
import me.kavishdevar.librepods.ui.SettingChange
import me.kavishdevar.librepods.ui.TransparencyLevel
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val TAG = "HearingSettings"

/** The AirPods' second channel while it's open. All of it fails with an [ATTException]. */
internal interface HearingChannel {
    /** Null if the answer makes no sense. */
    suspend fun readLoudSoundReduction(): Boolean?
    suspend fun writeLoudSoundReduction(on: Boolean)

    /** Null if the answer makes no sense. */
    suspend fun readTransparency(): TransparencyBlock?
    suspend fun writeTransparency(block: TransparencyBlock)
}

/** Null is unknown. */
internal data class HearingValues(val loudSoundReduction: Boolean? = null, val transparency: TransparencyBlock? = null) {
    fun with(change: SettingChange) = when (change) {
        is SettingChange.LoudSoundReduction -> copy(loudSoundReduction = loudSoundReduction?.let { change.on })
        else -> copy(transparency = transparency?.with(change))
    }
}

/**
 * Loud Sound Reduction and customized Transparency. The AirPods keep them and don't tell when another device changes
 * them. So they are read when a page with them opens, and forgotten after it closes: an old value is never shown.
 *
 * Runs on the single thread of [scope], except for what happens inside of the channel.
 */
internal class HearingSettings(private val link: AirPodsLink, private val scope: CoroutineScope) {
    private val known = MutableStateFlow(HearingValues())

    /** What the user changed and the AirPods don't have yet, only the last change of each value. */
    private val pending = MutableStateFlow<Map<Any, SettingChange>>(emptyMap())
    private var writer: Job? = null
    private var pages = 0
    private var forgetting: Job? = null

    val values: Flow<HearingValues> = combine(known, pending) { known, pending -> pending.values.fold(known, HearingValues::with) }

    /** Keeps [values] known while it's collected, which is while a page is visible. */
    fun watch(): Flow<Unit> = flow {
        pages++
        forgetting?.cancel()
        try {
            link.connectionState.map { it == ConnectionState.CONNECTED }.distinctUntilChanged().collectLatest { isConnected ->
                if (isConnected) read() else known.value = HearingValues()
            }
        } finally {
            pages--
            if (pages == 0) {
                forgetting = scope.launch {
                    delay(PageChange)
                    known.value = HearingValues()
                }
            }
        }
    }

    private suspend fun read() {
        repeat(ReadTries) { attempt ->
            if (attempt > 0) delay(RetryPause)
            try {
                link.openHearing {
                    // Set in here, so that a write that comes next isn't undone
                    known.value = HearingValues(
                        loudSoundReduction = ifOffered { readLoudSoundReduction() },
                        transparency = ifOffered { readTransparency() },
                    )
                }
                return
            } catch (e: ATTException) {
                Log.w(TAG, "couldn't read: ${e.message}")
            }
        }
        known.value = HearingValues()
    }

    /** Null if these AirPods refuse it. The other value can still be there. */
    private inline fun <T> ifOffered(read: () -> T?): T? = try {
        read()
    } catch (_: ATTException.Refused) {
        null
    }

    fun change(change: SettingChange) {
        pending.update { it + (change.target to change) }
        if (writer?.isActive == true) return
        writer = scope.launch {
            // Checked again without a pause before this ends, so a change during the last write isn't left behind
            while (pending.value.isNotEmpty()) write()
            if (pages == 0 && forgetting?.isActive != true) known.value = HearingValues()
        }
    }

    private suspend fun write() {
        try {
            link.openHearing {
                var block: TransparencyBlock? = null
                while (true) {
                    val changes = pending.value
                    if (changes.isEmpty()) break
                    val reduction = changes.values.firstNotNullOfOrNull { it as? SettingChange.LoudSoundReduction }
                    if (reduction != null) {
                        writeLoudSoundReduction(reduction.on)
                        known.update { it.copy(loudSoundReduction = reduction.on) }
                    }
                    val ofTransparency = changes.values.filter { it !is SettingChange.LoudSoundReduction }
                    if (ofTransparency.isNotEmpty()) {
                        // Read right before it, because another device may have changed the rest
                        val before = block ?: readTransparency() ?: throw ATTException.NotOpen("not a transparency block")
                        val after = ofTransparency.fold(before, TransparencyBlock::with)
                        if (after != before) writeTransparency(after)
                        block = after
                        known.update { it.copy(transparency = after) }
                    }
                    pending.update { now -> now.filter { (target, change) -> changes[target] != change } }
                    // The next step of a drag may be on its way
                    delay(WritePause)
                }
            }
        } catch (e: ATTException) {
            Log.w(TAG, "couldn't write: ${e.message}")
            // Nobody knows whether it got there
            pending.value = emptyMap()
            if (pages > 0) read() else known.value = HearingValues()
        }
    }

    private companion object {
        const val ReadTries = 3
        val RetryPause = 1.seconds
        val WritePause = 250.milliseconds

        /** Longer than it takes to change from one page to the next. */
        val PageChange = 2.seconds
    }
}

/** The value it changes. */
private val SettingChange.target: Any get() = if (this is SettingChange.Transparency) level else javaClass

/** True if the AirPods keep it on their second channel. */
internal val SettingChange.isHearing: Boolean
    get() = when (this) {
        is SettingChange.LoudSoundReduction, is SettingChange.CustomizeTransparency, is SettingChange.Transparency,
        is SettingChange.ConversationBoost,
        -> true
        else -> false
    }

private fun TransparencyBlock.with(change: SettingChange): TransparencyBlock = when (change) {
    is SettingChange.CustomizeTransparency -> withOn(change.on)
    is SettingChange.ConversationBoost -> withConversationBoost(change.on)
    is SettingChange.Transparency -> when (change.level) {
        TransparencyLevel.Amplification -> withAmplification(change.value)
        TransparencyLevel.Balance -> withBalance(change.value)
        TransparencyLevel.Tone -> withTone(change.value)
        TransparencyLevel.AmbientNoiseReduction -> withAmbientNoiseReduction(change.value)
        TransparencyLevel.OwnVoice -> withOwnVoice(change.value)
    }
    else -> this
}

internal fun TransparencyBlock.toCustomTransparency() = CustomTransparency(
    on = isOn,
    levels = buildMap {
        put(TransparencyLevel.Amplification, amplification)
        put(TransparencyLevel.Balance, balance)
        put(TransparencyLevel.Tone, tone)
        put(TransparencyLevel.AmbientNoiseReduction, ambientNoiseReduction)
        ownVoice?.let { put(TransparencyLevel.OwnVoice, it) }
    },
    conversationBoost = conversationBoost,
)
