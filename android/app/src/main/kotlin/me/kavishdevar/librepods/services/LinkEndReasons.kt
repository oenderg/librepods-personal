package me.kavishdevar.librepods.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/** Android can report why a link ended just before or just after the app sees it gone (4 ms after, 2026-12-29). */
internal const val LINK_END_REASON_WAIT_MS = 2_000L

/** A reason reported longer than this before the app saw the link gone is about an earlier one. */
internal const val LINK_END_REASON_EARLY_MS = 2_000L

/** Hands the reason a link ended with to whoever notices the link is gone, whichever comes first. */
internal class LinkEndReasons<K> {
    private data class End(val reason: Int, val at: Long)

    private val ends = MutableStateFlow(emptyMap<K, End>())

    fun ended(key: K, reason: Int, now: Long) = ends.update { it + (key to End(reason, now)) }

    /** The reason for the link of [key] that was seen gone at [seenGoneAt], or null if Android reports none. */
    suspend fun reason(key: K, seenGoneAt: Long): Int? = withTimeoutOrNull(LINK_END_REASON_WAIT_MS) {
        ends.mapNotNull { all -> all[key]?.takeIf { it.at >= seenGoneAt - LINK_END_REASON_EARLY_MS }?.reason }.first()
    }
}

/**
 * Whether Media audio / Phone calls go back on without Android connecting them: the link timed out with both buds
 * out, and connecting then brought the AirPods back while they lay on the table.
 */
internal fun restoresWithoutConnecting(budsOut: Boolean, reason: Int?) = budsOut && reason == DISCONNECT_REASON_TIMEOUT
