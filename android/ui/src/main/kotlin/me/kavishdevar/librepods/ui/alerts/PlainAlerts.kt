package me.kavishdevar.librepods.ui.alerts

import android.os.Build
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningMode

/*
 * What is different on a phone without Fluid Cloud, where the notification is all there is: what the card of our own
 * says on ColorOS has to be in its text, picture and buttons.
 */

/** A live update takes this many buttons. */
private const val MaxButtons = 3

/** Android 17 can draw a button as its symbol, and fill the active one. */
internal val AlertPlatform.hasSymbolButtons get() = sdk >= Build.VERSION_CODES.CINNAMON_BUN

/** The listening modes that are buttons of the notification itself, which ColorOS doesn't draw. */
internal fun ShapedAlert.actionModes(platform: AlertPlatform): List<ListeningMode> {
    // A button that is only a name can't show that it's the active one, so the text names that one instead
    val offered = if (platform.fluidCloud || platform.hasSymbolButtons) buttons else buttons - setOfNotNull(alert.modeState?.mode)
    // Off is the one left out
    return if (offered.size > MaxButtons) offered - ListeningMode.Off else offered
}

/** The active listening mode, where the text is to name it besides the rest: with buttons, and unless it's the title. */
internal fun ShapedAlert.modeForText(platform: AlertPlatform): ListeningMode? =
    alert.modeState?.mode?.takeIf { !platform.fluidCloud && buttons.isNotEmpty() && alert !is LiveAlert.ModeChanged }

/**
 * Android 16 keeps a live update's own text styling, 17 some of it. Before, there are no live updates, and the text
 * stays plain.
 */
internal val AlertPlatform.stylesText get() = !fluidCloud && sdk >= Build.VERSION_CODES.BAKLAVA

/** Whether the text has to name the mode, as the buttons don't show it. */
internal fun AlertPlatform.mustNameMode() = !fluidCloud && !hasSymbolButtons

internal enum class CasePart { Left, Right, AirPods, Case }

/**
 * The levels of the open case as its banner has them: the AirPods as one unless they are apart, and then each. A level
 * that is unknown is null.
 */
internal fun LiveAlert.CaseOpen.levels(): List<Pair<CasePart, BatteryReading?>> {
    val pods = if (isSplit) {
        listOf(CasePart.Left to left.known(), CasePart.Right to right.known())
    } else {
        listOf(CasePart.AirPods to listOfNotNull(left.known(), right.known()).minByOrNull { it.percent })
    }
    // Headphones and pairs without a case have only themselves to show
    return if (device.case == null) pods else pods + (CasePart.Case to case.known())
}
