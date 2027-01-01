package me.kavishdevar.librepods.ui.alerts

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager
import me.kavishdevar.librepods.ui.ListeningModeState

/** The app's own windows, which draw the alerts that have an [AlertWindow]. */
interface AlertWindows {
    /** Whether they may be drawn over other apps. */
    val allowed: Boolean

    /** Opens the window of [shaped], or with [inPlace] changes the one that is showing. */
    fun show(shaped: ShapedAlert, inPlace: Boolean)

    /** Takes [window] down, if it's there. */
    fun close(window: AlertWindow)
}

/**
 * Shows the alerts, one at a time, as live updates or in the app's [windows]. Use one instance, from the main thread
 * only.
 *
 * A pill shows only with the screen on and unlocked, upright and with the status bar visible. A low battery warning
 * that comes at another time is kept and checked again, so that none is lost. The other alerts are dropped with the
 * screen off.
 */
class LiveAlerts(
    context: Context,
    intents: LiveAlertIntents,
    platform: AlertPlatform = AlertPlatform.current,
    private val windows: AlertWindows? = null,
) {
    enum class Outcome {
        Shown,

        /** For its turn after the one that is showing, or until a pill can be seen. */
        Waiting,

        /** The screen is off, for the open case locked, or the open case's banner says it already. */
        Dropped,

        /** Notifications or live updates aren't allowed, or for a window, drawing over other apps. */
        NotAllowed,
    }

    private val context = context.applicationContext
    private val poster = LiveAlertPoster(this.context, intents, platform)

    /** The window that draws the showing alert, null while it's a live update. */
    private var window: AlertWindow? = null
    private val queue = AlertQueue(canSee = { isSeen })
    private val handler = Handler(Looper.getMainLooper())
    private val end = Runnable { finish(timedOut = true) }

    // Knows the status bar's place without a window of its own
    private val windowContext by lazy {
        val display = this.context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        this.context.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }

    private val isScreenOn get() = context.getSystemService(PowerManager::class.java).isInteractive

    private val isUnlocked get() = isScreenOn && !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** Whether a pill would be visible: the lock screen, landscape and full screen apps hide it. */
    val isSeen: Boolean
        get() = isUnlocked &&
            context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE &&
            windowContext.getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets
                .isVisible(WindowInsets.Type.statusBars())

    private val recheck = Runnable { checkHeld() }

    /** Registered only while a warning is held. */
    private var watching: BroadcastReceiver? = null

    /** False without notifications, or without live updates, which would leave a normal notification. */
    fun canShow(): Boolean {
        val notifications = context.getSystemService(NotificationManager::class.java)
        if (!notifications.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA || notifications.canPostPromotedNotifications()
    }

    private fun canShow(shaped: ShapedAlert) = if (shaped.window == null) canShow() else windows?.allowed == true

    /** [onShown] is called once it's actually shown, which for a warning that waits can be much later. */
    fun show(shaped: ShapedAlert, stillTrue: () -> Boolean = { true }, onShown: () -> Unit = {}): Outcome {
        if (!canShow(shaped)) return Outcome.NotAllowed
        val isLow = shaped.alert is LiveAlert.LowBattery
        // The open case says it already
        if ((shaped.alert is LiveAlert.Connected || shaped.alert is LiveAlert.ModeChanged) && queue.hasCase(shaped.alert.device.id)) {
            return Outcome.Dropped
        }
        if (!isLow && !(if (shaped.alert is LiveAlert.CaseOpen) isUnlocked else isScreenOn)) return Outcome.Dropped
        val post = queue.offer(AlertRequest(shaped, stillTrue, onShown))
        post?.let(::post)
        checkHeld()
        return when {
            post != null -> Outcome.Shown
            isLow && !stillTrue() -> Outcome.Dropped
            else -> Outcome.Waiting
        }
    }

    /** The open case changed, see [AlertQueue.updateCase]. */
    fun updateCase(shaped: ShapedAlert) {
        queue.updateCase(AlertRequest(shaped))?.let(::post)
    }

    /** After the listening mode changed from a button or in the app: an alert with buttons shows the new one. */
    fun follow(deviceId: String, modes: ListeningModeState) {
        queue.follow(deviceId, modes)?.let(::post)
    }

    /** Takes down the banner of the open case. */
    fun closeCase(deviceId: String) {
        if (queue.closeCase(deviceId)) dismiss()
    }

    /**
     * The user swiped the alert of [notification] away, see [LiveAlertIntents.dismissed]. False if it isn't the one
     * showing anymore.
     */
    fun dismissed(notification: Int): Boolean {
        if (window != null || notification != poster.showingId || queue.showing == null) return false
        dismiss()
        return true
    }

    /** The user closed [closed]. False if it isn't showing an alert anymore, such as an Island that stayed. */
    fun windowClosed(closed: AlertWindow): Boolean {
        if (window != closed) return false
        dismiss()
        return true
    }

    /**
     * After a change of who draws the alerts: what is there is taken down. Low battery warnings stay, which are the
     * same either way.
     */
    fun takeDown() {
        if (queue.dropAllButWarnings()) dismiss()
        // An Island can stay after its alert is over
        AlertWindow.entries.forEach { windows?.close(it) }
    }

    /** Takes back a listening mode change that turned out to come from an AirPod going in or out. */
    fun closeModeChange(deviceId: String) {
        if (queue.closeModeChange(deviceId)) dismiss()
    }

    /** Ends the showing alert, such as after its Undo button. Waiting ones follow. */
    fun dismiss() {
        handler.removeCallbacks(end)
        finish(timedOut = false)
    }

    private fun finish(timedOut: Boolean) {
        when (window) {
            null -> poster.cancel()
            // It closes by its own timer, or stays as the compact one
            AlertWindow.Island -> if (!timedOut) windows?.close(AlertWindow.Island)
            AlertWindow.Card -> windows?.close(AlertWindow.Card)
        }
        window = null
        queue.finished()?.let(::post)
        checkHeld()
    }

    /** Takes everything down, for when the app stops. */
    fun clear() {
        handler.removeCallbacks(end)
        queue.clear()
        poster.cancel()
        AlertWindow.entries.forEach { windows?.close(it) }
        window = null
        checkHeld()
    }

    /**
     * Shows held warnings once a pill can be seen. Asked again every few seconds while there are any, as nothing says
     * when a full screen app closes, but not with the screen off: turning it on starts it again.
     */
    private fun checkHeld() {
        handler.removeCallbacks(recheck)
        if (queue.isHolding) queue.release()?.let(::post)
        if (queue.isHolding) {
            watchScreen()
            if (isScreenOn) handler.postDelayed(recheck, RecheckMillis)
        } else {
            watching?.let(context::unregisterReceiver)
            watching = null
        }
    }

    private fun watchScreen() {
        if (watching != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = checkHeld()
        }
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_ON) }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        watching = receiver
    }

    private fun post(post: AlertPost) {
        val shaped = post.request.shaped
        val before = window
        window = shaped.window
        if (before != null && before != shaped.window) windows?.close(before)
        if (shaped.window == null) {
            poster.post(shaped, post.inPlace)
        } else {
            poster.cancel()
            windows?.show(shaped, post.inPlace)
        }
        // A redraw of the open case doesn't give it more time
        if (!(post.inPlace && shaped.alert is LiveAlert.CaseOpen)) {
            handler.removeCallbacks(end)
            handler.postDelayed(end, shaped.duration.inWholeMilliseconds)
        }
        post.request.onShown()
    }

    private companion object {
        const val RecheckMillis = 5_000L
    }
}
