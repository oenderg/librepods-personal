package me.kavishdevar.librepods.ui.alerts

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import me.kavishdevar.librepods.ui.ListeningModeState

/**
 * Shows the alerts, one at a time. Use one instance, from the main thread only.
 *
 * With the screen off, nothing is shown or kept. A low battery warning also needs an unlocked phone, as its pill
 * doesn't show on the lock screen: it returns [Outcome.NotSeen], and the caller asks again once the phone is unlocked.
 */
class LiveAlerts(context: Context, intents: LiveAlertIntents) {
    enum class Outcome {
        Shown,

        /** For its turn after the one that is showing. */
        Waiting,
        ScreenOff,
        NotSeen,

        /** Notifications or live updates aren't allowed. */
        NotAllowed,
    }

    private val context = context.applicationContext
    private val poster = LiveAlertPoster(this.context, intents)
    private val queue = AlertQueue()
    private val handler = Handler(Looper.getMainLooper())
    private val end = Runnable {
        poster.cancel()
        queue.finished()?.let(::post)
    }

    private val isScreenOn get() = context.getSystemService(PowerManager::class.java).isInteractive

    /** Whether a pill would be visible: the lock screen hides it. */
    val isSeen: Boolean
        get() = isScreenOn && !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** False without notifications, or without live updates, which would leave a normal notification. */
    fun canShow(): Boolean {
        val notifications = context.getSystemService(NotificationManager::class.java)
        if (!notifications.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA || notifications.canPostPromotedNotifications()
    }

    fun show(shaped: ShapedAlert, stillTrue: () -> Boolean = { true }, onShown: () -> Unit = {}): Outcome {
        val isLow = shaped.alert is LiveAlert.LowBattery
        if (!canShow()) return Outcome.NotAllowed
        if (!isScreenOn) return Outcome.ScreenOff
        if (isLow && !isSeen) return Outcome.NotSeen
        val visible = { if (isLow) isSeen else isScreenOn }
        val post = queue.offer(AlertRequest(shaped, { visible() && stillTrue() }, onShown)) ?: return Outcome.Waiting
        post(post)
        return Outcome.Shown
    }

    /** After the listening mode changed from a button or in the app: an alert with buttons shows the new one. */
    fun follow(deviceId: String, modes: ListeningModeState) {
        queue.follow(deviceId, modes)?.let(::post)
    }

    /** Takes down the banner of the open case. */
    fun closeCase(deviceId: String) {
        if (queue.closeCase(deviceId)) dismiss()
    }

    /** Ends the showing alert, such as after its Undo button. Waiting ones follow. */
    fun dismiss() {
        handler.removeCallbacks(end)
        end.run()
    }

    private fun post(post: AlertPost) {
        handler.removeCallbacks(end)
        val shaped = post.request.shaped
        poster.post(shaped, post.inPlace)
        handler.postDelayed(end, shaped.duration.inWholeMilliseconds)
        post.request.onShown()
    }
}
