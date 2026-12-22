package dev.oenderg.librepods.ui

import android.service.notification.NotificationListenerService

/**
 * Only gives the Equalizer access to active media sessions (track, artist, album art, playback state).
 * Android ties the granted notification access to this class name, so don't rename or move it.
 */
class EqMediaListenerService : NotificationListenerService()
