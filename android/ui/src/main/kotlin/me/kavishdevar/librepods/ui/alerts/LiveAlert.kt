package me.kavishdevar.librepods.ui.alerts

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import me.kavishdevar.librepods.ui.DeviceBattery
import me.kavishdevar.librepods.ui.OverlayStyle
import me.kavishdevar.librepods.ui.AppSettings
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.isUnknown
import me.kavishdevar.librepods.ui.podsCombined
import me.kavishdevar.librepods.ui.ListeningModeState
import me.kavishdevar.librepods.ui.R
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/*
 * The alerts that appear around the camera: what there is to say, and in which shape and for how long. "Pill" is the
 * capsule around the camera, "banner" the card it opens into.
 */

/** The pair an alert is about, with the host's pictures of it. */
data class AlertDevice(
    val id: String,
    val name: String,
    @param:DrawableRes val pods: Int,
    @param:DrawableRes val case: Int? = null,
    @param:DrawableRes val left: Int = pods,
    @param:DrawableRes val right: Int = pods,
    /** Headphones, which have their own symbol. */
    val overEar: Boolean = false,
)

sealed interface LiveAlert {
    val device: AlertDevice

    /** [takenOver] from another device. [modes] adds buttons for the listening modes. */
    data class Connected(
        override val device: AlertDevice,
        val battery: BatteryReading,
        val modes: ListeningModeState? = null,
        val takenOver: Boolean = false,
    ) : LiveAlert

    /** The AirPods went to [to], and can be taken back. */
    data class Moved(override val device: AlertDevice, val to: String) : LiveAlert

    data class ModeChanged(override val device: AlertDevice, val modes: ListeningModeState) : LiveAlert

    data class LowBattery(override val device: AlertDevice, val part: LowPart, val battery: BatteryReading) : LiveAlert

    /**
     * The case was opened. An AirPod that charges is in it. A new one of these updates the showing one, which stays
     * until [LiveAlerts.closeCase] or a swipe. Below the case it can have a [connect] button or, once connected,
     * buttons for the listening [modes].
     */
    data class CaseOpen(
        override val device: AlertDevice,
        val left: BatteryReading?,
        val right: BatteryReading?,
        val case: BatteryReading?,
        val modes: ListeningModeState? = null,
        val connect: CaseConnect? = null,
    ) : LiveAlert {
        /**
         * The AirPods don't share a ring, by the rule of their page: one is in the case and the other isn't, or their
         * levels are far apart. A missing level doesn't part them.
         */
        val isSplit get() = left.known() != null && right.known() != null && !DeviceBattery(left, right).podsCombined
    }
}

/** Null for a level that is missing. */
internal fun BatteryReading?.known() = this?.takeUnless { it.isUnknown }

enum class LowPart { AirPods, Case }

/** The Connect button of the open case: to press, or pressed and waiting. */
enum class CaseConnect(@param:StringRes val label: Int) {
    Offer(R.string.lpui_alert_connect),
    Connecting(R.string.lpui_alert_connecting),
}

/** How the user wants an alert. */
enum class AlertStyle(@param:StringRes val label: Int) {
    Banner(R.string.lpui_alert_banner),
    Pill(R.string.lpui_alert_pill),
    Off(R.string.lpui_off),
}

/** What opening the case shows. */
enum class CaseAlert(@param:StringRes val label: Int) {
    Banner(R.string.lpui_alert_banner),
    Off(R.string.lpui_off),
}

enum class AlertForm { Pill, Banner }

/**
 * The app's own windows over other apps, which draw some alerts in place of a live update. A pill is the compact
 * Island, a banner the expanded one.
 */
enum class AlertWindow { Island, Card }

/**
 * An [alert] in the form it appears in. With [symbols], its pill has symbols instead of pictures. With a [window], that
 * draws it instead of a live update.
 */
data class ShapedAlert(
    val alert: LiveAlert,
    val form: AlertForm,
    val symbols: Boolean = false,
    val window: AlertWindow? = null,
) {
    /** The listening modes offered as buttons, empty for none. */
    val buttons get() = alert.modeState?.modes.orEmpty()

    /** How long it stays, unless something replaces it. A pill opened by a tap goes with it. */
    val duration: Duration
        get() = if (window == AlertWindow.Island) IslandTime else when (form) {
            AlertForm.Pill -> when (alert) {
                is LiveAlert.Connected -> 4.seconds
                is LiveAlert.ModeChanged -> 3.seconds
                is LiveAlert.Moved, is LiveAlert.LowBattery -> 8.seconds
                is LiveAlert.CaseOpen -> CaseTimeout
            }
            AlertForm.Banner -> when (alert) {
                is LiveAlert.Connected -> if (alert.modes == null) 4.seconds else 6.seconds
                is LiveAlert.ModeChanged -> 6.seconds
                is LiveAlert.Moved -> 8.seconds
                // As long as its pill, whose chip it leaves behind
                is LiveAlert.LowBattery -> 8.seconds
                is LiveAlert.CaseOpen -> CaseTimeout
            }
        }

    private companion object {
        /** The Island closes by its own timer, this long after it opens or was last touched. */
        val IslandTime = 4500.milliseconds

        /** In case the lid closing is never seen. */
        val CaseTimeout = 2.minutes
    }
}

internal val LiveAlert.modeState: ListeningModeState?
    get() = when (this) {
        is LiveAlert.Connected -> modes
        is LiveAlert.ModeChanged -> modes
        is LiveAlert.CaseOpen -> modes
        is LiveAlert.Moved, is LiveAlert.LowBattery -> null
    }

internal fun LiveAlert.withModes(modes: ListeningModeState): LiveAlert = when (this) {
    is LiveAlert.Connected -> copy(modes = modes)
    is LiveAlert.ModeChanged -> copy(modes = modes)
    is LiveAlert.CaseOpen -> copy(modes = modes)
    is LiveAlert.Moved, is LiveAlert.LowBattery -> this
}

/**
 * How these settings show [alert] on [platform], null if they don't. Whether a low battery warning is shown at all is
 * the charging notifications' setting. It's a live alert in both styles.
 */
fun AppSettings.shapeOf(alert: LiveAlert, platform: AlertPlatform): ShapedAlert? {
    if (overlayStyle == OverlayStyle.IslandAndCard && alert !is LiveAlert.LowBattery) return windowShapeOf(alert)
    fun shaped(form: AlertForm, shown: LiveAlert = alert) = ShapedAlert(shown, form, symbols = pillSymbols)
    fun shaped(style: AlertStyle, shown: LiveAlert) = when (style) {
        AlertStyle.Off -> null
        // A saved pill acts as a banner where nobody would see it
        AlertStyle.Pill -> shaped(if (platform.hasPills) AlertForm.Pill else AlertForm.Banner, shown)
        AlertStyle.Banner -> shaped(AlertForm.Banner, shown)
    }
    return when (alert) {
        is LiveAlert.Connected ->
            shaped(connectedAlert, if (listeningModeButtons) alert else alert.copy(modes = null))
        is LiveAlert.Moved -> shaped(movedAlert, alert)
        is LiveAlert.ModeChanged -> shaped(AlertForm.Pill).takeIf { modeChangeAlerts && platform.hasPills }
        // Without Fluid Cloud a pill is a small chip, too little for a warning
        is LiveAlert.LowBattery -> shaped(if (platform.fluidCloud) AlertForm.Pill else AlertForm.Banner)
        is LiveAlert.CaseOpen ->
            shaped(AlertForm.Banner, if (listeningModeButtons) alert else alert.copy(modes = null))
                .takeIf { caseAlert == CaseAlert.Banner }
    }
}

/** With the Island and the card. They have no alert of their own for a mode changed on the AirPods. */
private fun AppSettings.windowShapeOf(alert: LiveAlert): ShapedAlert? {
    fun island(style: AlertStyle) = when (style) {
        AlertStyle.Off -> null
        AlertStyle.Pill -> ShapedAlert(alert, AlertForm.Pill, window = AlertWindow.Island)
        AlertStyle.Banner -> ShapedAlert(alert, AlertForm.Banner, window = AlertWindow.Island)
    }
    return when (alert) {
        is LiveAlert.Connected -> island(connectedAlert)
        is LiveAlert.Moved -> island(movedAlert)
        // The card has no listening mode buttons
        is LiveAlert.CaseOpen ->
            ShapedAlert(alert.copy(modes = null), AlertForm.Banner, window = AlertWindow.Card)
                .takeIf { caseAlert == CaseAlert.Banner }
        is LiveAlert.ModeChanged, is LiveAlert.LowBattery -> null
    }
}
