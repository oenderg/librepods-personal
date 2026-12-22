package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Immutable
internal data class NowPlayingUiState(
    val title: String? = null,
    val artist: String? = null,
    val artwork: ImageBitmap? = null,
    val isPlaying: Boolean = false,
    val hasSession: Boolean = false,
    val hasNotificationAccess: Boolean = false,
)

internal class NowPlayingBridge(
    private val context: Context,
    private val listenerComponent: ComponentName,
    private val onStateChanged: (NowPlayingUiState) -> Unit,
) {
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val audioManager = context.getSystemService(AudioManager::class.java)

    private var activeControllers: List<MediaController> = emptyList()
    private val callbacks = mutableListOf<Pair<MediaController, MediaController.Callback>>()
    private var primaryController: MediaController? = null
    private var lastArtworkKey: String? = null
    private var lastArtworkBitmap: ImageBitmap? = null
    private var registered = false

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachControllers(controllers.orEmpty())
    }

    fun start() {
        val msm = sessionManager ?: run {
            publishFallback(hasAccess = false)
            return
        }
        try {
            if (!registered) {
                msm.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
                registered = true
            }
            attachControllers(msm.getActiveSessions(listenerComponent))
        } catch (_: SecurityException) {
            registered = false
            detachControllers()
            publishFallback(hasAccess = false)
        }
    }

    fun stop() {
        if (registered) {
            runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
            registered = false
        }
        detachControllers()
    }

    fun togglePlayPause() {
        val controller = primaryController
        if (controller != null) {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            return
        }
        // Fallback when Notification Access isn't granted yet: send system media key
        audioManager?.let { am ->
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        }
    }

    fun openNotificationAccessSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }
    }

    private fun attachControllers(controllers: List<MediaController>) {
        detachControllers()
        activeControllers = controllers
        for (controller in controllers) {
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publishFromControllers()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publishFromControllers()
                override fun onSessionDestroyed() = publishFromControllers()
            }
            controller.registerCallback(cb)
            callbacks += controller to cb
        }
        publishFromControllers()
    }

    private fun detachControllers() {
        for ((controller, cb) in callbacks) {
            runCatching { controller.unregisterCallback(cb) }
        }
        callbacks.clear()
        activeControllers = emptyList()
        primaryController = null
    }

    private fun publishFromControllers() {
        val playing = activeControllers.firstOrNull { isPlayingState(it.playbackState?.state) }
        val chosen = playing
            ?: activeControllers.firstOrNull { !extractTitle(it.metadata).isNullOrBlank() }
            ?: activeControllers.firstOrNull()
        primaryController = chosen

        if (chosen == null) {
            onStateChanged(
                NowPlayingUiState(
                    isPlaying = audioManager?.isMusicActive == true,
                    hasSession = false,
                    hasNotificationAccess = true,
                ),
            )
            return
        }

        val meta = chosen.metadata
        val title = extractTitle(meta)
        val artist = extractArtist(meta)
        val isPlaying = isPlayingState(chosen.playbackState?.state)
        val art = extractArtwork(meta, title, artist)

        onStateChanged(
            NowPlayingUiState(
                title = title,
                artist = artist,
                artwork = art,
                isPlaying = isPlaying,
                hasSession = !title.isNullOrBlank() || isPlaying,
                hasNotificationAccess = true,
            ),
        )
    }

    private fun publishFallback(hasAccess: Boolean) {
        onStateChanged(
            NowPlayingUiState(
                isPlaying = audioManager?.isMusicActive == true,
                hasSession = false,
                hasNotificationAccess = hasAccess,
            ),
        )
    }

    private fun isPlayingState(state: Int?): Boolean =
        state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING

    private fun extractTitle(meta: MediaMetadata?): String? =
        meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }

    private fun extractArtist(meta: MediaMetadata?): String? =
        meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.takeIf { it.isNotBlank() }
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)?.takeIf { it.isNotBlank() }

    private fun extractArtwork(meta: MediaMetadata?, title: String?, artist: String?): ImageBitmap? {
        if (meta == null) return null
        val bmp: Bitmap? = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val uriStr = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)

        val key = "${title.orEmpty()}|${artist.orEmpty()}|${bmp?.generationId ?: 0}|${uriStr.orEmpty()}"
        if (key == lastArtworkKey && lastArtworkBitmap != null) {
            return lastArtworkBitmap
        }

        val resolved: Bitmap? = bmp ?: uriStr?.let { loadLocalUriBitmap(it) }
        val img = resolved?.asImageBitmap()
        lastArtworkKey = key
        lastArtworkBitmap = img
        return img
    }

    private fun loadLocalUriBitmap(uriString: String): Bitmap? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (uri.scheme != "content" && uri.scheme != "file") return null
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }
}

@Composable
internal fun rememberNowPlayingMedia(listener: ComponentName): Pair<NowPlayingUiState, NowPlayingBridge> {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    var state by remember { mutableStateOf(NowPlayingUiState()) }
    val bridge = remember(context, listener) {
        NowPlayingBridge(context, listener) { next -> state = next }
    }

    DisposableEffect(bridge, lifecycleOwner) {
        bridge.start()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bridge.start()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            bridge.stop()
        }
    }
    return state to bridge
}
