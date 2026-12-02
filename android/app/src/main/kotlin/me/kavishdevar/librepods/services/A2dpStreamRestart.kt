package me.kavishdevar.librepods.services

import android.content.Context
import android.media.AudioManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Fixes the quiet bud after the AirPods mic stream (AACP 0x58) stops.
 *
 * After STOP the AirPods keep playing music, but ~0.5 s later one bud goes much quieter until they are
 * reconnected (seen on Pro 3; also reported in librepods PRs #655 and #888 and in wpods). Upstream fixes
 * it by disconnecting and reconnecting A2DP, which looks like unplugged headphones, so media apps pause.
 * A short AVDTP suspend/start fixes it without a disconnect (tested 2026-12-02: both buds back, Spotify
 * kept playing), same as PR #888 and wpods.
 */
object A2dpStreamRestart {
    private const val TAG = "HiResMic"
    private const val AFTER_STOP_MS = 800L
    private const val GAP_MS = 400L

    /**
     * [callActive] says whether a call owns the Bluetooth link (then AudioService holds A2dpSuspended itself, so
     * this mustn't touch it). Without it, any mode other than NORMAL counts as a call. An app call kept on A2DP
     * (mode IN_COMMUNICATION, no SCO) needs the restart too: skipping it left only the left bud playing
     * (2026-12-02 22:22, Nagram call after a mute).
     */
    fun afterMicStop(context: Context, scope: CoroutineScope, callActive: (() -> Boolean)? = null) {
        val am = context.getSystemService(AudioManager::class.java)
        val inCall = callActive ?: { am.mode != AudioManager.MODE_NORMAL }
        scope.launch {
            delay(AFTER_STOP_MS)
            if (inCall()) {
                Log.i(TAG, "A2DP restart skipped: call or Bluetooth call link active (mode ${am.mode})")
                return@launch
            }
            am.setParameters("A2dpSuspended=true")
            delay(GAP_MS)
            if (inCall()) {
                Log.i(TAG, "A2DP restart: call started during the gap, leaving resume to the system")
                return@launch
            }
            am.setParameters("A2dpSuspended=false")
            Log.i(TAG, "A2DP stream restarted after mic STOP (suspended $GAP_MS ms)")
        }
    }
}
