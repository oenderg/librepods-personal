package me.kavishdevar.librepods.ui.alerts

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TtsSpan
import android.util.TypedValue
import android.view.accessibility.AccessibilityManager
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.toArgb
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.IosRed
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.LpDeviceIcons
import me.kavishdevar.librepods.ui.R
import me.kavishdevar.librepods.ui.isLow
import me.kavishdevar.librepods.ui.isUnknown
import org.json.JSONArray
import org.json.JSONObject

/**
 * Posts an alert as an Android live update. ColorOS shows it as its Fluid Cloud, drawn from the `oplus` extras, which
 * OnePlus doesn't document: this is the one place that knows them. Elsewhere, or if ColorOS ignores them, the plain
 * live update is what remains.
 *
 * Every new alert gets a new notification ID: ColorOS keeps the old layout's size for a reused one.
 */
internal class LiveAlertPoster(
    private val context: Context,
    private val intents: LiveAlertIntents,
    private val platform: AlertPlatform,
) {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private var id = 0

    /** The notification of the alert that is showing. */
    val showingId get() = id

    /** Whether the case that is showing has its AirPods apart. */
    private var caseSplit = false

    /**
     * The pictures that are the same every time, so that only the first alert that has one waits for its drawing. All
     * that makes one differ is in its key: the colors are fixed and no source varies with the theme or the language.
     * There are only as many as pictures of models and listening modes.
     */
    private val pictures = mutableMapOf<String, Icon>()

    private fun kept(key: String, draw: () -> Bitmap) = pictures.getOrPut(key) { Icon.createWithBitmap(draw()) }

    private fun modeIcon(mode: ListeningMode, active: Boolean) = kept("mode/$mode/$active") { modeBitmap(context, mode, active) }

    init {
        createChannels()
        // Left over from a process that ended while one was showing
        notifications.activeNotifications.filter { it.tag == Tag }.forEach {
            id = maxOf(id, it.id)
            notifications.cancel(Tag, it.id)
        }
    }

    /** [inPlace] changes the alert that is showing, which keeps its notification. */
    fun post(shaped: ShapedAlert, inPlace: Boolean) {
        if (!inPlace) {
            cancel()
            id++
        }
        notifications.notify(Tag, id, build(shaped, inPlace))
    }

    fun cancel() = notifications.cancel(Tag, id)

    private fun createChannels() {
        fun channel(id: String, name: Int, importance: Int) = NotificationChannel(id, context.getString(name), importance).apply {
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }
        notifications.createNotificationChannels(
            listOf(
                channel(BannerChannel, R.string.lpui_alert_channel_banner, NotificationManager.IMPORTANCE_HIGH),
                channel(PillChannel, R.string.lpui_alert_channel_pill, NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    /** What an alert says and shows, shared by the card, the capsule and the plain live update. */
    private class Content(
        val caption: String,
        val title: String,
        val image: Int,
        val percent: String? = null,
        /** For the card. */
        val ring: Icon? = null,
        /** The right side of the pill. */
        val trailing: Icon,
        /** The plain live update's chip. */
        val chip: String,
    )

    private fun content(shaped: ShapedAlert): Content {
        fun text(res: Int, vararg args: Any) = context.getString(res, *args)
        return when (val alert = shaped.alert) {
            is LiveAlert.Connected -> {
                val known = !alert.battery.isUnknown && !alert.battery.stale
                val percent = text(R.string.lpui_alert_percent, alert.battery.percent).takeIf { known }
                Content(
                    caption = text(if (alert.takenOver) R.string.lpui_alert_taken_over else R.string.lpui_alert_connected),
                    title = alert.device.name,
                    image = alert.device.pods,
                    percent = percent,
                    ring = Icon.createWithBitmap(batteryRingBitmap(alert.battery, AlertRing.Banner)),
                    trailing = Icon.createWithBitmap(batteryRingBitmap(alert.battery, AlertRing.ConnectedPill)),
                    chip = percent ?: text(R.string.lpui_alert_connected),
                )
            }
            is LiveAlert.LowBattery -> {
                val percent = text(R.string.lpui_alert_percent, alert.battery.percent)
                Content(
                    caption = text(
                        when {
                            alert.part == LowPart.Case -> R.string.lpui_alert_case_low_battery
                            // Nothing else says which it is where there is no card of ours
                            !platform.fluidCloud -> R.string.lpui_alert_airpods_low_battery
                            else -> R.string.lpui_alert_low_battery
                        },
                    ),
                    title = alert.device.name,
                    image = alert.device.case.takeIf { alert.part == LowPart.Case } ?: alert.device.pods,
                    percent = percent,
                    ring = Icon.createWithBitmap(batteryRingBitmap(alert.battery, AlertRing.Banner)),
                    trailing = Icon.createWithBitmap(batteryRingBitmap(alert.battery, AlertRing.LowBatteryPill)),
                    chip = percent,
                )
            }
            is LiveAlert.Moved -> Content(
                caption = text(R.string.lpui_alert_moved, alert.to),
                title = alert.device.name,
                image = alert.device.pods,
                trailing = kept("undoBadge") { undoBadgeBitmap(context) },
                chip = alert.to,
            )
            is LiveAlert.CaseOpen -> {
                fun level(reading: BatteryReading?) =
                    reading?.takeUnless { it.isUnknown }?.let { text(R.string.lpui_alert_percent, it.percent) }.orEmpty()
                val pods = listOfNotNull(alert.left, alert.right).minByOrNull { it.percent } ?: BatteryReading(0)
                val levels = if (alert.isSplit) {
                    listOf(level(alert.left), level(alert.right), level(alert.case))
                } else {
                    listOf(level(pods), level(alert.case))
                }
                Content(
                    caption = levels.filter { it.isNotEmpty() }.joinToString(" · "),
                    title = alert.device.name,
                    image = alert.device.pods,
                    trailing = Icon.createWithBitmap(batteryRingBitmap(pods, AlertRing.ConnectedPill)),
                    chip = level(pods),
                )
            }
            is LiveAlert.ModeChanged -> {
                val mode = text(alert.modes.mode.label)
                Content(
                    caption = alert.device.name,
                    title = mode,
                    image = alert.device.pods,
                    trailing = kept("pillMode/${alert.modes.mode}") { modePillBitmap(context, alert.modes.mode) },
                    chip = mode,
                )
            }
        }
    }

    private fun build(shaped: ShapedAlert, inPlace: Boolean): Notification {
        val alert = shaped.alert
        val content = content(shaped)
        val isPill = shaped.form == AlertForm.Pill
        val buttons = shaped.buttons
        val activeMode = alert.modeState?.mode
        val image = kept("large/${content.image}") { trimmedBitmap(context, content.image) }
        // The card keeps the picture
        val pillPadding = if (alert is LiveAlert.LowBattery) LowBatteryPicturePadding else PillPicturePadding
        val pillImage = if (shaped.symbols) {
            val symbol = symbolFor(alert)
            kept("symbol/${symbol.name}/$pillPadding") { symbolBitmap(symbol, pillPadding) }
        } else {
            kept("pill/${content.image}/$pillPadding") { trimmedBitmap(context, content.image, padding = pillPadding) }
        }

        val line = listOfNotNull(content.caption, content.percent).joinToString(" · ")
        val words: CharSequence = if (platform.fluidCloud) line else plainText(shaped, content.caption, content.percent)
        val builder = Notification.Builder(context, if (isPill) PillChannel else BannerChannel)
            .setSmallIcon(intents.smallIcon)
            .setContentTitle(content.title)
            .setContentText(words)
            .setLargeIcon(image)
            .setContentIntent(intents.open(alert.device))
            .setDeleteIntent(if (alert is LiveAlert.CaseOpen) intents.dismissed(alert.device, id) else null)
            .setCategory(Notification.CATEGORY_STATUS)
            .setColor(UndoColor)
            .setOngoing(true)
            .setLocalOnly(true)
            .setOnlyAlertOnce(isPill || inPlace)
            // In case the app is stopped before it takes the alert down
            .setTimeoutAfter(shaped.duration.inWholeMilliseconds + TimeoutSlackMillis)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) builder.setShortCriticalText(content.chip)
        if (!platform.fluidCloud) {
            plainSmallIcon(alert)?.let(builder::setSmallIcon)
            if (alert is LiveAlert.CaseOpen) builder.setLargeIcon(casePictureBitmap(context, alert))
            // A second line needs the style that has room for it
            if ('\n' in words) builder.setStyle(Notification.BigTextStyle().bigText(words))
        }

        val extras = Bundle().apply {
            putBoolean("android.requestPromotedOngoing", true)
            val options = options(shaped)
            putString("oplusLiveAlertOptions", options)
            // System UI replaces the type in the options with its own, which closes after 3 s. This one it leaves alone.
            if (alert is LiveAlert.CaseOpen) putString("oplusLiveAlertAppConfig", options)
            putString("oplus.livealert.capsule", capsule())
            val cardKey = if (alert is LiveAlert.CaseOpen) CaseCardKey else CardKey
            putString("oplus.livealert.card", card(alert, buttons, activeMode, cardKey))
            putParcelable(ImageKey, pillImage)
            putParcelable(TrailingKey, content.trailing)
            putParcelable(cardKey, if (alert is LiveAlert.CaseOpen) caseViews(alert, inPlace) else cardViews(content))
        }

        if (alert is LiveAlert.Moved) {
            val undo = intents.undo(alert.device)
            val icon = kept("undo") { undoBitmap(context) }
            extras.putParcelable(UndoIconKey, icon)
            extras.putParcelable(UndoIntentKey, undo)
            builder.addAction(Notification.Action.Builder(icon, context.getString(R.string.lpui_alert_undo), undo).build())
        }
        val connect = (alert as? LiveAlert.CaseOpen)?.connect
        if (connect != null) {
            val press = intents.connect(alert.device).takeIf { connect == CaseConnect.Offer }
            extras.putParcelable(ConnectKey, connectViews(connect, press))
            if (press != null) {
                val icon = Icon.createWithResource(context, intents.smallIcon)
                builder.addAction(Notification.Action.Builder(icon, context.getString(connect.label), press).build())
            }
        }
        buttons.forEach { mode ->
            extras.putParcelable(modeIconKey(mode), modeIcon(mode, mode == activeMode))
            extras.putParcelable(modeIntentKey(mode), intents.setMode(alert.device, mode))
        }
        shaped.actionModes(platform).forEach { mode ->
            val icon = modeIcon(mode, mode == activeMode)
            val action = Notification.Action.Builder(icon, context.getString(mode.label), intents.setMode(alert.device, mode))
            // Android 17 can draw the symbols in a live update, the active one filled. Before, it only has the names.
            // Left out for Fluid Cloud, which draws its own buttons.
            if (!platform.fluidCloud && platform.hasSymbolButtons && Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                action.setStyleHint(Notification.Action.STYLE_ICON_ONLY)
                action.setEmphasisHint(if (mode == activeMode) Notification.Action.EMPHASIS_PRIMARY else Notification.Action.EMPHASIS_SECONDARY)
            }
            builder.addAction(action.build())
        }

        return builder.addExtras(extras).build()
    }

    /**
     * The text without Fluid Cloud: [caption] and [percent] as on ColorOS, but with the levels of the open case, which
     * its card shows there, and the active listening mode, which the buttons there show. Levels stand out.
     */
    private fun plainText(shaped: ShapedAlert, caption: String, percent: String?): CharSequence {
        val alert = shaped.alert
        val reading = when (alert) {
            is LiveAlert.Connected -> alert.battery
            is LiveAlert.LowBattery -> alert.battery
            else -> null
        }
        var text: CharSequence = if (percent != null && reading != null) {
            TextUtils.concat(caption, " · ", level(reading))
        } else {
            listOfNotNull(caption, percent).joinToString(" · ")
        }
        if (alert is LiveAlert.CaseOpen) {
            text = if (alert.connect == CaseConnect.Connecting) context.getString(CaseConnect.Connecting.label) else caseText(alert)
        }
        val mode = shaped.modeForText(platform) ?: return text
        val name = context.getString(mode.label)
        val joined = TextUtils.concat(text, " · ", name)
        return when {
            fitsOneLine(joined, besideCasePicture = alert is LiveAlert.CaseOpen) -> joined
            platform.mustNameMode() -> TextUtils.concat(text, "\n", name)
            else -> text
        }
    }

    private fun caseText(alert: LiveAlert.CaseOpen): CharSequence {
        val parts = alert.levels().mapNotNull { (part, reading) ->
            if (reading == null) return@mapNotNull null
            val label: CharSequence = when (part) {
                CasePart.Left -> side(CircledL, R.string.lpui_left)
                CasePart.Right -> side(CircledR, R.string.lpui_right)
                CasePart.AirPods -> context.getString(R.string.lpui_airpods)
                CasePart.Case -> context.getString(R.string.lpui_case)
            }
            TextUtils.concat(label, " ", level(reading))
        }
        return parts.reduceOrNull { all, part -> TextUtils.concat(all, "  ", part) } ?: ""
    }

    /** A level in a text: bold, and red when it's low, where Android keeps that. */
    private fun level(reading: BatteryReading): CharSequence {
        val percent = context.getString(R.string.lpui_alert_percent, reading.percent)
        if (!platform.stylesText) return percent
        val text = SpannableString(percent)
        fun style(span: Any) = text.setSpan(span, 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        style(StyleSpan(Typeface.BOLD))
        if (!reading.isLow) return text
        // Android 17 drops own colors, and picks the shade of its red for a light or dark card
        val semantic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            platform.sdk >= Build.VERSION_CODES.CINNAMON_BUN
        style(
            if (semantic) {
                Notification.createSemanticStyleAnnotation(Notification.SEMANTIC_STYLE_DANGER)
            } else {
                // Android 16 adjusts its contrast
                ForegroundColorSpan(IosRed.toArgb())
            },
        )
        return text
    }

    /** A circled letter, which screen readers hear as the [word]. */
    private fun side(symbol: String, @StringRes word: Int): CharSequence {
        val spoken = context.getString(word)
        // Android 17 drops the span that says so, which leaves a screen reader the word itself
        val reader = context.getSystemService(AccessibilityManager::class.java)
        if (platform.sdk >= Build.VERSION_CODES.CINNAMON_BUN && reader.isTouchExplorationEnabled) return spoken
        return SpannableString(symbol).apply {
            setSpan(TtsSpan.TextBuilder(spoken).build(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** Roughly: the room beside the app's icon and the picture, at the text size of a notification. */
    private fun fitsOneLine(text: CharSequence, besideCasePicture: Boolean): Boolean {
        val metrics = context.resources.displayMetrics
        val paint = TextPaint().apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TextSizeSp, metrics)
        }
        val beside = if (besideCasePicture) BesideCaseTextDp else BesideTextDp
        return Layout.getDesiredWidth(text, paint) <= metrics.widthPixels - beside * metrics.density
    }

    /** For the status bar and its chip, which have no picture: the mode, or that the case is meant. */
    private fun plainSmallIcon(alert: LiveAlert): Icon? = when {
        alert is LiveAlert.ModeChanged -> kept("small/${alert.modes.mode}") {
            modeBitmap(context, alert.modes.mode, active = false, white = true)
        }
        alert is LiveAlert.LowBattery && alert.part == LowPart.Case ->
            kept("small/case") { symbolBitmap(LpDeviceIcons.AirPodsPro3CaseFill, padding = 0.07f) }
        else -> null
    }

    private fun symbolFor(alert: LiveAlert) = when {
        alert is LiveAlert.LowBattery && alert.part == LowPart.Case -> LpDeviceIcons.AirPodsPro3CaseFill
        alert.device.overEar -> LpDeviceIcons.AirPodsMax
        else -> LpDeviceIcons.AirPodsProPair
    }

    private fun cardViews(content: Content) = RemoteViews(context.packageName, R.layout.lpui_alert_card).apply {
        setImageViewResource(R.id.lpui_alert_image, content.image)
        setTextViewText(R.id.lpui_alert_caption, content.caption)
        setTextViewText(R.id.lpui_alert_title, content.title)
        if (content.ring == null) {
            setViewVisibility(R.id.lpui_alert_ring, View.GONE)
        } else {
            setImageViewIcon(R.id.lpui_alert_ring, content.ring)
            // The level is part of the picture
            setContentDescription(R.id.lpui_alert_ring, content.percent)
        }
    }

    /**
     * Our own button: ColorOS's with a text is lower and narrower than the listening mode buttons, so the banner would
     * change its height between them.
     */
    private fun connectViews(connect: CaseConnect, press: PendingIntent?) =
        RemoteViews(context.packageName, R.layout.lpui_alert_connect).apply {
            setTextViewText(R.id.lpui_connect, context.getString(connect.label))
            if (press != null) setOnClickPendingIntent(R.id.lpui_connect, press)
            setFloat(R.id.lpui_connect, "setAlpha", if (press != null) 1f else WaitingAlpha)
        }

    /**
     * The open case. An update builds the card anew, so a layout in which the AirPods have just parted or met starts
     * where the one before it ended, and moves from there.
     */
    private fun caseViews(alert: LiveAlert.CaseOpen, inPlace: Boolean): RemoteViews {
        val split = alert.isSplit
        val moves = inPlace && split != caseSplit && ValueAnimator.areAnimatorsEnabled()
        caseSplit = split

        fun views(layout: Int) = RemoteViews(context.packageName, layout)
        fun level(layout: Int, reading: BatteryReading?) = views(layout).apply {
            val known = reading?.takeUnless { it.isUnknown }
            setImageViewBitmap(R.id.lpui_case_ring, batteryRingBitmap(known ?: BatteryReading(0), AlertRing.Case))
            setTextViewText(R.id.lpui_case_level, known?.let { context.getString(R.string.lpui_alert_percent, it.percent) }.orEmpty())
        }

        val card = views(R.layout.lpui_alert_case_card)
        card.setTextViewText(R.id.lpui_case_title, alert.device.name)

        val pods = views(
            when {
                alert.device.overEar -> R.layout.lpui_case_pods_single
                split -> if (moves) R.layout.lpui_case_pods_parting else R.layout.lpui_case_pods_apart
                else -> if (moves) R.layout.lpui_case_pods_joining else R.layout.lpui_case_pods_joined
            },
        )
        pods.setImageViewResource(R.id.lpui_case_left_image, if (alert.device.overEar) alert.device.pods else alert.device.left)
        if (!alert.device.overEar) pods.setImageViewResource(R.id.lpui_case_right_image, alert.device.right)
        card.addView(R.id.lpui_case_pods, pods)

        val levels = if (split) {
            listOf(level(R.layout.lpui_case_level_left, alert.left), level(R.layout.lpui_case_level_right, alert.right))
        } else {
            listOf(level(R.layout.lpui_case_level, listOfNotNull(alert.left, alert.right).minByOrNull { it.percent }))
        }
        if (moves) {
            val fade = views(R.layout.lpui_case_fade)
            levels.forEach { fade.addView(R.id.lpui_case_fade, it) }
            card.addView(R.id.lpui_case_levels, fade)
        } else {
            levels.forEach { card.addView(R.id.lpui_case_levels, it) }
        }

        val case = alert.device.case
        card.setViewVisibility(R.id.lpui_case_box, if (case == null) View.GONE else View.VISIBLE)
        if (case != null) {
            // Without its margins, so that it is as high as asked for
            card.setImageViewBitmap(R.id.lpui_case_box_image, trimmedBitmap(context, case, padding = 0f))
            card.addView(R.id.lpui_case_box_level, level(R.layout.lpui_case_level, alert.case))
        }
        return card
    }

    /** The status bar only: no row of its own in the notification shade, nothing on the lock screen. */
    private fun options(shaped: ShapedAlert) = JSONObject()
        .put("isMilestone", shaped.form == AlertForm.Banner)
        .put("dataSourcePkgName", context.packageName)
        .put("remindType", remindType(shaped))
        .put("showHostMap", JSONArray().put(HostStatusBar))
        .put("lockScreenShowHostMap", JSONArray())
        .apply {
            // A swipe up closes the card for good instead of folding it into the pill, see the delete intent
            if (shaped.alert is LiveAlert.CaseOpen) put("extensibleActionMap", JSONObject().put("cancelPanelActionConfig", 2))
        }
        .toString()

    /**
     * A banner's card opens and closes into the pill after three seconds: ColorOS 17 gives every notification that type
     * whatever the options say. The open case is to stay until it is closed, see [build].
     */
    private fun remindType(shaped: ShapedAlert) = when {
        shaped.form == AlertForm.Pill -> RemindNone
        shaped.alert is LiveAlert.CaseOpen -> RemindStays
        else -> RemindCard
    }

    private fun capsule(): String {
        fun icon(key: String) = JSONObject().put(
            "icon",
            JSONObject().put("icon", "icon/$key").put("size", "SMALL").put("shape", "RECTANGLE").put("cornerEnable", false),
        )
        return JSONObject()
            .put("capsuleData", JSONObject().put("type", "t_sym").put("firstIcon", icon(ImageKey)).put("lastIcon", icon(TrailingKey)))
            .toString()
    }

    private fun card(alert: LiveAlert, buttons: List<ListeningMode>, activeMode: ListeningMode?, cardKey: String): String {
        fun button(description: String, shape: String, on: Boolean, intentKey: String, iconKey: String) = JSONObject()
            .put("style", "BUTTON")
            .put("type", "ICON_LABEL")
            .put("shape", shape)
            .put("desc", description)
            .put("state", if (on) "ON" else "OFF")
            .put("intent", "pi/$intentKey")
            .put("icon", JSONObject().put("icon", "icon/$iconKey").put("size", "REGULAR").put("shape", "CIRCLE"))

        val card = JSONObject().put("primaryData", JSONObject().put("type", "t_custom").put("rvId", "layout/$cardKey"))
        if (alert is LiveAlert.Moved) {
            val undo = button(context.getString(R.string.lpui_alert_undo), "CIRCLE", true, UndoIntentKey, UndoIconKey)
            card.put("subData", JSONObject().put("type", "t_actions").put("btns", JSONArray().put(undo)))
        }
        if (alert is LiveAlert.CaseOpen && alert.connect != null) {
            card.put("extensionData", JSONObject().put("type", "t_custom").put("rvId", "layout/$ConnectKey"))
        }
        if (buttons.isNotEmpty()) {
            val row = JSONArray()
            buttons.forEach { mode ->
                row.put(button(context.getString(mode.label), PillShape, mode == activeMode, modeIntentKey(mode), modeIconKey(mode)))
            }
            // "eqd": pills of equal width across the card
            card.put("extensionData", JSONObject().put("type", "t_actions").put("arr", "eqd").put("btns", row))
        }
        return card.toString()
    }

    private fun modeIconKey(mode: ListeningMode) = "la_icon_${mode.name}"
    private fun modeIntentKey(mode: ListeningMode) = "la_intent_${mode.name}"

    private companion object {
        const val Tag = "live_alert"
        const val BannerChannel = "live_alert_banner"
        const val PillChannel = "live_alert_pill"
        const val TimeoutSlackMillis = 1_000L
        const val CircledL = "\u24C1"
        const val CircledR = "\u24C7"
        const val TextSizeSp = 14f
        const val BesideTextDp = 185
        /** The open case's picture is wider than the others. */
        const val BesideCaseTextDp = 210
        const val UndoColor = 0xFF0A84FF.toInt()

        const val ImageKey = "la_image"
        const val TrailingKey = "la_trailing"
        const val CardKey = "la_card"
        const val CaseCardKey = "la_case_card"
        const val ConnectKey = "la_connect"
        const val WaitingAlpha = 0.6f
        const val UndoIconKey = "la_undo_icon"
        const val UndoIntentKey = "la_undo_intent"

        const val HostStatusBar = 8
        const val PillShape = "2"
        const val RemindNone = 0
        const val RemindCard = 11
        const val RemindStays = 13
    }
}
