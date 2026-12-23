package me.kavishdevar.librepods.presentation.main

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import me.kavishdevar.librepods.presentation.design.OldDesign
import me.kavishdevar.librepods.presentation.navigation.AppNavGraph
import me.kavishdevar.librepods.presentation.navigation.Screen
import me.kavishdevar.librepods.presentation.navigation.rememberScreenNavBackStack
import me.kavishdevar.librepods.services.LibrePodsService

/** A page of the old design, and what it leads to, for what the new design doesn't have yet. */
class OldPageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = try {
            Cbor.decodeFromByteArray<Screen>(intent.getByteArrayExtra(EXTRA_SCREEN)!!)
        } catch (e: Exception) {
            Log.e("OldPageActivity", "Unknown page", e)
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            OldDesign {
                AppNavGraph(
                    backStack = rememberScreenNavBackStack(screen),
                    devicesState = remember { LibrePodsService.running.flatMapLatest { it?.devices ?: flowOf(emptyMap()) } }
                        .collectAsState(LibrePodsService.instance?.devices?.value.orEmpty()),
                    exit = ::finish,
                )
            }
        }
    }

    internal companion object {
        private const val EXTRA_SCREEN = "screen"

        fun intent(context: Context, screen: Screen): Intent =
            Intent(context, OldPageActivity::class.java).putExtra(EXTRA_SCREEN, Cbor.encodeToByteArray(screen))
    }
}
