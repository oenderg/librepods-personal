package me.kavishdevar.librepods.utils

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Compose state, because LSPosed answers a moment after the app has started. */
object XposedState {
    var isAvailable: Boolean by mutableStateOf(false)
    var bluetoothScopeEnabled: Boolean by mutableStateOf(false)
}
