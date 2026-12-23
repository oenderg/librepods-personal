package me.kavishdevar.librepods.presentation.main

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

private const val PREF_NEW_DESIGN = "new_design"

/**
 * The "New design" switch, on by default. Kept out of the Room database, whose version would stop an older APK from
 * opening it. The switch it replaces, `new_airpods_page`, isn't read or changed.
 */
internal var SharedPreferences.newDesign: Boolean
    get() = getBoolean(PREF_NEW_DESIGN, true)
    set(on) = edit { putBoolean(PREF_NEW_DESIGN, on) }

internal val Context.lpPreferences: SharedPreferences
    get() = getSharedPreferences("settings", Context.MODE_PRIVATE)

@Composable
internal fun rememberNewDesign(): MutableState<Boolean> {
    val context = LocalContext.current
    val prefs = remember(context) { context.lpPreferences }
    val value = remember(prefs) { mutableStateOf(prefs.newDesign) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PREF_NEW_DESIGN) value.value = prefs.newDesign
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(prefs, value) {
        object : MutableState<Boolean> by value {
            override var value: Boolean
                get() = value.value
                set(on) {
                    prefs.newDesign = on
                }
        }
    }
}
