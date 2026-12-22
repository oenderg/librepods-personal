package me.kavishdevar.librepods.presentation.navigation

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import me.kavishdevar.librepods.core.devices.ConnectionState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** AirPods sometimes drop out for about 3 s, for example when they're put in. */
internal val ReconnectWait = 5.seconds

/** Calls [onLost] once a device that was connected has been gone for [wait]. A reconnect before that cancels it. */
internal suspend fun Flow<ConnectionState>.collectConnectionLost(
    wait: Duration = ReconnectWait,
    onLost: suspend () -> Unit,
) {
    var wasConnected = false
    map { it == ConnectionState.CONNECTED }
        .distinctUntilChanged()
        .collectLatest { connected ->
            if (connected) {
                wasConnected = true
            } else if (wasConnected) {
                delay(wait)
                onLost()
            }
        }
}
