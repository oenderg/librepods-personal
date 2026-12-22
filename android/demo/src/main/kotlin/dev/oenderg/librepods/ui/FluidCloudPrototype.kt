package dev.oenderg.librepods.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import me.kavishdevar.librepods.ui.ListeningMode
import org.json.JSONArray
import org.json.JSONObject
import me.kavishdevar.librepods.ui.R as UiR

enum class FluidCloudVariant(val id: String, val label: String, val subtitle: String) {
    OPLUS_CUSTOM_COMPACT(
        id = "custom_compact",
        label = "1. ColorOS Connect (Compact)",
        subtitle = "Hybrid t_custom · capsule: AirPods + green ring",
    ),
    OPLUS_CUSTOM_CONTROLS(
        id = "custom_controls",
        label = "2. ColorOS Connect (+ Mode Pills)",
        subtitle = "Hybrid t_custom + mode pills · capsule: AirPods + mode icon",
    ),
    OPLUS_HANDOFF_UNDO(
        id = "handoff_undo",
        label = "3. ColorOS Handoff (Moved + Undo)",
        subtitle = "Hybrid t_custom + Undo · capsule: AirPods + blue Undo",
    ),
    OPLUS_LOW_BATTERY(
        id = "low_battery",
        label = "4. ColorOS Low Battery (20%)",
        subtitle = "Hybrid t_custom · capsule: AirPods + red 20% ring",
    ),
    STOCK_COMPACT(
        id = "stock_compact",
        label = "5. Stock Android Connect (Compact)",
        subtitle = "Pure Android 16+ StandardStyle · mode buttons off",
    ),
    STOCK_PROMOTED(
        id = "stock",
        label = "6. Stock Android Connect (+ Mode Pills)",
        subtitle = "Pure Android 16+ StandardStyle + mode pills",
    ),
    STOCK_HANDOFF_UNDO(
        id = "stock_handoff",
        label = "7. Stock Android Handoff (Moved + Undo)",
        subtitle = "Pure Android 16+ StandardStyle fallback",
    ),
    OPLUS_PROXIMITY_CARD(
        id = "proximity",
        label = "8. ColorOS Proximity Card (Case Open)",
        subtitle = "Clean buds + case renders & live charging rings",
    ),
    STOCK_PROXIMITY_CARD(
        id = "stock_proximity",
        label = "9. Stock Proximity Card (Case Open)",
        subtitle = "StandardStyle buds + case live battery",
    ),
}

enum class FluidRemindLevel(val code: Int, val label: String) {
    SHORT_3S(11, "Short 3s (11)"),
    LONG_5S(12, "Long 5s (12)"),
    NORMAL_0(0, "Capsule Only (0)"),
}

enum class FluidCapsuleIconStyle(val id: String, val label: String) {
    RENDER_PAIR("pair", "Render (Pair)"),
    RENDER_SINGLE("single", "Render (Single Pod)"),
    SF_SYMBOL("sf", "SF Symbol"),
}

enum class FluidCapsuleIconSize(val id: String, val label: String, val leftPad: Float, val ringPad: Float) {
    BALANCED("balanced", "Balanced (B)", leftPad = 0.07f, ringPad = 0.04f),
    LARGE("large", "Large (A)", leftPad = 0.00f, ringPad = 0.01f),
}

enum class FluidProximityState(val id: String, val label: String) {
    IN_CASE("in_case", "In Case"),
    LEFT_OUT("left_out", "Left Out"),
    BOTH_OUT("both_out", "Both Out"),
}

object FluidCloudPrototype {
    private const val TAG = "FluidCloudProto"
    private const val CHANNEL_ID = "fluid_cloud_proto_v1"
    private const val CHANNEL_ID_CAPSULE = "fluid_cloud_proto_capsule_v1"
    private const val NOTIF_ID_BASE = 7701

    const val ACTION_TEST = "dev.oenderg.librepods.ui.TEST_FLUID_CLOUD"
    const val ACTION_SET_MODE = "dev.oenderg.librepods.ui.FC_SET_MODE"
    const val ACTION_SET_PROX = "dev.oenderg.librepods.ui.FC_SET_PROX"
    const val ACTION_UNDO = "dev.oenderg.librepods.ui.FC_UNDO"
    const val ACTION_CANCEL = "dev.oenderg.librepods.ui.FC_CANCEL"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var dismissRunnable: Runnable? = null
    private var activeNotifId: Int = NOTIF_ID_BASE
    private var activeVariant: FluidCloudVariant? = null

    var lastVariant: FluidCloudVariant? = null
    var lastStatus: String = "Idle"
    var autoDismissBrief: Boolean = true
    var autoDismissMs: Long = 4200L
    var remindLevel: FluidRemindLevel = FluidRemindLevel.SHORT_3S
    var capsuleIconStyle: FluidCapsuleIconStyle = FluidCapsuleIconStyle.RENDER_PAIR
    var capsuleIconSize: FluidCapsuleIconSize = FluidCapsuleIconSize.BALANCED
    var currentMode: ListeningMode = ListeningMode.Adaptive
    var proximityState: FluidProximityState = FluidProximityState.IN_CASE

    fun hasPostPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun canPostPromoted(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        return if (Build.VERSION.SDK_INT >= 36) {
            runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
        } else {
            false
        }
    }

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Fluid Cloud Alerts (Popup)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Live AirPods connection & handoff pop-up alerts"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_ID_CAPSULE) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID_CAPSULE,
                "Fluid Cloud Alerts (Capsule Only)",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Quiet Fluid Cloud status-bar capsule without auto-expanding"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun cancel(context: Context) {
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.cancel(activeNotifId)
        activeVariant = null
        lastStatus = "Cancelled"
        Log.i(TAG, "Cancelled notification $activeNotifId")
    }

    fun post(
        context: Context,
        variant: FluidCloudVariant,
        deviceName: String = "AirPods Pro 3",
        batteryPct: Int = 94,
        mode: ListeningMode = currentMode,
        briefAutoDismiss: Boolean = autoDismissBrief,
        remind: FluidRemindLevel = remindLevel,
        inPlaceUpdate: Boolean = false,
    ) {
        ensureChannel(context)
        currentMode = mode
        lastVariant = variant
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }

        val nm = context.getSystemService(NotificationManager::class.java)
        val reuseId = inPlaceUpdate && activeVariant == variant
        if (!reuseId) {
            if (activeVariant != null) {
                nm.cancel(activeNotifId)
            }
            activeNotifId = if (activeNotifId >= NOTIF_ID_BASE + 16) NOTIF_ID_BASE else activeNotifId + 1
        }
        val notifId = activeNotifId
        activeVariant = variant
        val openAppPi = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val transPi = modePendingIntent(context, ListeningMode.Transparency, variant, 201)
        val adaptivePi = modePendingIntent(context, ListeningMode.Adaptive, variant, 202)
        val ancPi = modePendingIntent(context, ListeningMode.NoiseCancellation, variant, 203)
        val isHandoff = variant == FluidCloudVariant.OPLUS_HANDOFF_UNDO || variant == FluidCloudVariant.STOCK_HANDOFF_UNDO
        val undoPi = PendingIntent.getBroadcast(
            context,
            if (variant == FluidCloudVariant.STOCK_HANDOFF_UNDO) 205 else 204,
            Intent(ACTION_UNDO).apply {
                setPackage(context.packageName)
                putExtra("stock", variant == FluidCloudVariant.STOCK_HANDOFF_UNDO)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val effectiveBattery = if (variant == FluidCloudVariant.OPLUS_LOW_BATTERY) 20 else batteryPct
        val airpodsBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.img_airpods_pro_3_buds)
        val singlePodBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.img_airpods_pro_3_left)
        val caseBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.img_airpods_pro_3_case)
        val batteryRingBitmap = renderBatteryRingBitmap(effectiveBattery)
        val stockRingBitmap = renderBatteryRingBitmap(effectiveBattery, sizePx = 192, paddingFraction = 0.12f)
        val stockProxRingBitmap = renderProximityRingBitmap(
            pct = effectiveBattery,
            charging = proximityState == FluidProximityState.IN_CASE,
            showNumber = proximityState != FluidProximityState.IN_CASE,
            sizePx = 192,
            paddingFraction = 0.12f,
        )
        val capsuleRingIcon = renderCapsuleBatteryRingIcon(effectiveBattery, outerPadFraction = capsuleIconSize.ringPad)
        val airpodsIcon = renderFittedSquareIcon(airpodsBitmap, sizePx = 144)
        val caseIcon = renderFittedSquareIcon(caseBitmap, sizePx = 144)
        val capsuleAirpodsIcon = when (capsuleIconStyle) {
            FluidCapsuleIconStyle.RENDER_PAIR -> renderTrimmedHeightIcon(airpodsBitmap, heightPx = 144, verticalPadFraction = capsuleIconSize.leftPad)
            FluidCapsuleIconStyle.RENDER_SINGLE -> renderTrimmedHeightIcon(singlePodBitmap, heightPx = 144, verticalPadFraction = capsuleIconSize.leftPad)
            FluidCapsuleIconStyle.SF_SYMBOL -> renderTrimmedVectorHeightIcon(context, R.drawable.ic_airpods_chip, tint = 0xFFFFFFFF.toInt(), heightPx = 144, verticalPadFraction = capsuleIconSize.leftPad)
        }
        val transIcon = renderModeIcon(context, UiR.drawable.lpui_ic_transparency, active = mode == ListeningMode.Transparency)
        val adaptiveIcon = renderModeIcon(context, UiR.drawable.lpui_ic_adaptive, active = mode == ListeningMode.Adaptive)
        val ancIcon = renderModeIcon(context, UiR.drawable.lpui_ic_noise_cancellation, active = mode == ListeningMode.NoiseCancellation)
        val capsuleModeIcon = renderModeIcon(
            context,
            when (mode) {
                ListeningMode.Transparency -> UiR.drawable.lpui_ic_transparency
                ListeningMode.Adaptive -> UiR.drawable.lpui_ic_adaptive
                ListeningMode.NoiseCancellation -> UiR.drawable.lpui_ic_noise_cancellation
                else -> UiR.drawable.lpui_ic_adaptive
            },
            active = false,
            tintOverride = 0xFFFFFFFF.toInt(),
        )
        val undoIcon = renderVectorTintedIcon(context, R.drawable.ic_undo, tint = 0xFF3898FF.toInt())
        val capsuleUndoBadgeIcon = renderCapsuleUndoBadgeIcon(context)
        val macbookIcon = renderVectorIcon(context, R.drawable.ic_device_macbook, sizePx = 192, paddingFraction = 0.10f)

        val capsuleOnly = remind == FluidRemindLevel.NORMAL_0
        val builder = Notification.Builder(context, if (capsuleOnly) CHANNEL_ID_CAPSULE else CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_airpods_chip)
            .setContentTitle(deviceName)
            .setContentText(
                when (variant) {
                    FluidCloudVariant.OPLUS_HANDOFF_UNDO,
                    FluidCloudVariant.STOCK_HANDOFF_UNDO -> "Moved to Mac"
                    FluidCloudVariant.OPLUS_LOW_BATTERY -> "Low Battery · $effectiveBattery%"
                    FluidCloudVariant.OPLUS_PROXIMITY_CARD,
                    FluidCloudVariant.STOCK_PROXIMITY_CARD -> when (proximityState) {
                        FluidProximityState.IN_CASE -> "Pods 94% · Case 80%"
                        FluidProximityState.LEFT_OUT -> "L 94% · R 96% · Case 80%"
                        FluidProximityState.BOTH_OUT -> "Pods 94% · Case 80%"
                    }
                    FluidCloudVariant.STOCK_COMPACT -> "Connected"
                    FluidCloudVariant.STOCK_PROMOTED -> "Connected · ${context.getString(mode.label)}"
                    else -> "Connected · $effectiveBattery% · ${context.getString(mode.label)}"
                }
            )
            .setLargeIcon(
                when (variant) {
                    FluidCloudVariant.STOCK_COMPACT,
                    FluidCloudVariant.STOCK_PROMOTED -> Icon.createWithBitmap(stockRingBitmap)
                    FluidCloudVariant.STOCK_PROXIMITY_CARD -> Icon.createWithBitmap(stockProxRingBitmap)
                    FluidCloudVariant.STOCK_HANDOFF_UNDO -> macbookIcon
                    else -> airpodsIcon
                }
            )
            .setOngoing(true)
            .setOnlyAlertOnce(capsuleOnly)
            .setCategory(Notification.CATEGORY_STATUS)
            .setContentIntent(openAppPi)
            .setColor(0xFF0A84FF.toInt())

        if (Build.VERSION.SDK_INT >= 36) {
            builder.setShortCriticalText(if (isHandoff) "Mac" else "$effectiveBattery%")
        }

        val extras = Bundle().apply {
            putBoolean("android.requestPromotedOngoing", true)
        }

        when (variant) {
            FluidCloudVariant.STOCK_COMPACT -> {
                extras.putParcelable("oplus_small_icon", airpodsIcon)
            }

            FluidCloudVariant.STOCK_PROMOTED -> {
                extras.putParcelable("oplus_small_icon", airpodsIcon)
                builder.addAction(Notification.Action.Builder(transIcon, "", transPi).build())
                builder.addAction(Notification.Action.Builder(adaptiveIcon, "", adaptivePi).build())
                builder.addAction(Notification.Action.Builder(ancIcon, "", ancPi).build())
            }

            FluidCloudVariant.OPLUS_CUSTOM_COMPACT,
            FluidCloudVariant.OPLUS_CUSTOM_CONTROLS -> {
                val showControls = variant == FluidCloudVariant.OPLUS_CUSTOM_CONTROLS
                val rv = RemoteViews(context.packageName, R.layout.fluid_cloud_airpods_card).apply {
                    setImageViewResource(R.id.fc_device_img, R.drawable.img_airpods_pro_3_buds)
                    setTextViewText(R.id.fc_subtitle, if (showControls) "Connected · ${context.getString(mode.label)}" else "Connected")
                    setTextViewText(R.id.fc_title, deviceName)
                    setImageViewBitmap(R.id.fc_battery_ring, batteryRingBitmap)
                }
                extras.putParcelable("airpods_img", capsuleAirpodsIcon)
                extras.putParcelable("airpods_connect_rv", rv)
                if (showControls) {
                    extras.putParcelable("capsule_right_icon", capsuleModeIcon)
                    extras.putParcelable("ic_trans", transIcon)
                    extras.putParcelable("ic_adaptive", adaptiveIcon)
                    extras.putParcelable("ic_anc", ancIcon)
                    extras.putParcelable("pi_trans", transPi)
                    extras.putParcelable("pi_adaptive", adaptivePi)
                    extras.putParcelable("pi_anc", ancPi)
                } else {
                    extras.putParcelable("capsule_right_icon", capsuleRingIcon)
                }
                extras.putString("oplusLiveAlertOptions", buildOptionsJson(context, remind.code))
                extras.putString("oplus.livealert.capsule", buildIconPairCapsuleJson("icon/airpods_img", "icon/capsule_right_icon"))
                extras.putString(
                    "oplus.livealert.card",
                    if (showControls) buildCustomHybridControlsCardJson(mode) else buildCustomCardJson(),
                )
            }

            FluidCloudVariant.OPLUS_HANDOFF_UNDO -> {
                val rv = RemoteViews(context.packageName, R.layout.fluid_cloud_handoff_card).apply {
                    setImageViewResource(R.id.fc_device_img, R.drawable.img_airpods_pro_3_buds)
                    setTextViewText(R.id.fc_title, deviceName)
                    setTextViewText(R.id.fc_subtitle, "Moved to Mac")
                }
                extras.putParcelable("airpods_img", capsuleAirpodsIcon)
                extras.putParcelable("airpods_handoff_rv", rv)
                extras.putParcelable("ic_undo", undoIcon)
                extras.putParcelable("capsule_undo_badge", capsuleUndoBadgeIcon)
                extras.putParcelable("pi_undo", undoPi)
                extras.putString("oplusLiveAlertOptions", buildOptionsJson(context, remind.code))
                extras.putString("oplus.livealert.capsule", buildIconPairCapsuleJson("icon/airpods_img", "icon/capsule_undo_badge"))
                extras.putString("oplus.livealert.card", buildHandoffUndoCardJson())
                builder.addAction(Notification.Action.Builder(undoIcon, "Undo", undoPi).build())
            }

            FluidCloudVariant.OPLUS_LOW_BATTERY -> {
                val rv = RemoteViews(context.packageName, R.layout.fluid_cloud_airpods_card).apply {
                    setImageViewResource(R.id.fc_device_img, R.drawable.img_airpods_pro_3_buds)
                    setTextViewText(R.id.fc_subtitle, "Low Battery")
                    setTextViewText(R.id.fc_title, deviceName)
                    setImageViewBitmap(R.id.fc_battery_ring, batteryRingBitmap)
                }
                extras.putParcelable("airpods_img", capsuleAirpodsIcon)
                extras.putParcelable("airpods_connect_rv", rv)
                extras.putParcelable("capsule_right_icon", capsuleRingIcon)
                extras.putString("oplusLiveAlertOptions", buildOptionsJson(context, remind.code))
                extras.putString("oplus.livealert.capsule", buildIconPairCapsuleJson("icon/airpods_img", "icon/capsule_right_icon"))
                extras.putString("oplus.livealert.card", buildCustomCardJson())
            }

            FluidCloudVariant.STOCK_HANDOFF_UNDO -> {
                extras.putParcelable("oplus_small_icon", airpodsIcon)
                builder.addAction(Notification.Action.Builder(undoIcon, "Undo", undoPi).build())
            }

            FluidCloudVariant.OPLUS_PROXIMITY_CARD -> {
                val pState = proximityState
                val rv = RemoteViews(context.packageName, R.layout.fluid_cloud_proximity_card).apply {
                    setTextViewText(R.id.fc_prox_title, deviceName)
                    if (pState == FluidProximityState.LEFT_OUT) {
                        setViewVisibility(R.id.fc_prox_merged, View.GONE)
                        setViewVisibility(R.id.fc_prox_split, View.VISIBLE)
                        setImageViewBitmap(R.id.fc_prox_left_ring, renderProximityRingBitmap(94, charging = false, showNumber = false))
                        setTextViewText(R.id.fc_prox_left_label, "94%")
                        setImageViewBitmap(R.id.fc_prox_right_ring, renderProximityRingBitmap(96, charging = true, showNumber = false))
                        setTextViewText(R.id.fc_prox_right_label, "96%")
                        setImageViewBitmap(R.id.fc_prox_split_case_ring, renderProximityRingBitmap(80, charging = false, showNumber = false))
                        setTextViewText(R.id.fc_prox_split_case_label, "80%")
                    } else {
                        val charging = pState == FluidProximityState.IN_CASE
                        setViewVisibility(R.id.fc_prox_merged, View.VISIBLE)
                        setViewVisibility(R.id.fc_prox_split, View.GONE)
                        setImageViewBitmap(R.id.fc_prox_buds_ring, renderProximityRingBitmap(94, charging = charging, showNumber = false))
                        setTextViewText(R.id.fc_prox_buds_label, "94%")
                        setImageViewBitmap(R.id.fc_prox_case_ring, renderProximityRingBitmap(80, charging = charging, showNumber = false))
                        setTextViewText(R.id.fc_prox_case_label, "80%")
                    }
                }
                extras.putParcelable("airpods_img", capsuleAirpodsIcon)
                extras.putParcelable("capsule_right_icon", capsuleRingIcon)
                extras.putParcelable("airpods_prox_rv", rv)
                extras.putString("oplusLiveAlertOptions", buildOptionsJson(context, remind.code))
                extras.putString("oplus.livealert.capsule", buildIconPairCapsuleJson("icon/airpods_img", "icon/capsule_right_icon"))
                extras.putString("oplus.livealert.card", buildProximityCardJson())
            }

            FluidCloudVariant.STOCK_PROXIMITY_CARD -> {
                extras.putParcelable(
                    "oplus_small_icon",
                    if (proximityState == FluidProximityState.IN_CASE) caseIcon else airpodsIcon,
                )
            }
        }

        builder.addExtras(extras)
        val notif = builder.build()
        val isPromoted = if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                Notification::class.java.getMethod("isPromotedOngoing").invoke(notif) as? Boolean
            }.getOrNull()
        } else {
            null
        }

        nm.notify(notifId, notif)
        lastStatus = "Posted ${variant.id} (#$notifId, remind=${remind.code}, brief=$briefAutoDismiss, isPromoted=$isPromoted)"
        Log.i(TAG, lastStatus)

        if (briefAutoDismiss) {
            val r = Runnable {
                nm.cancel(notifId)
                if (activeNotifId == notifId) activeVariant = null
                lastStatus = "Auto-dismissed ${variant.id} after ${autoDismissMs}ms"
                Log.i(TAG, lastStatus)
            }
            dismissRunnable = r
            mainHandler.postDelayed(r, autoDismissMs)
        }
    }

    private fun modePendingIntent(
        context: Context,
        mode: ListeningMode,
        variant: FluidCloudVariant,
        reqCode: Int,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        reqCode,
        Intent(ACTION_SET_MODE).apply {
            setPackage(context.packageName)
            putExtra("mode", mode.name)
            putExtra("variant", variant.id)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun buildOptionsJson(context: Context, remindType: Int): String = JSONObject().apply {
        put("isMilestone", remindType != 0)
        put("dataSourcePkgName", context.packageName)
        put("remindType", remindType)
        put("showHostMap", JSONArray().put(8)) // 8 = ENTRY_STATUS_BAR only (no shade clutter!)
        put("lockScreenShowHostMap", JSONArray())
    }.toString()

    private fun buildIconPairCapsuleJson(leftIconUri: String, rightIconUri: String): String = JSONObject().apply {
        put("capsuleData", JSONObject().apply {
            put("type", "t_sym")
            put("firstIcon", JSONObject().apply {
                put("icon", JSONObject().apply {
                    put("icon", leftIconUri)
                    put("size", "SMALL")
                    put("shape", "RECTANGLE")
                    put("cornerEnable", false)
                })
            })
            put("lastIcon", JSONObject().apply {
                put("icon", JSONObject().apply {
                    put("icon", rightIconUri)
                    put("size", "SMALL")
                    put("shape", "RECTANGLE")
                    put("cornerEnable", false)
                })
            })
        })
    }.toString()

    private fun buildNativeModeActionsSubData(active: ListeningMode): JSONObject {
        fun iconBtn(desc: String, iconUri: String, intentUri: String, isOn: Boolean): JSONObject = JSONObject().apply {
            put("style", "BUTTON")
            put("type", "ICON_LABEL")
            put("shape", "2") // IconLabelView.Shape.d = full capsule/pill
            put("desc", desc)
            put("state", if (isOn) "ON" else "OFF")
            put("intent", intentUri)
            put("icon", JSONObject().apply {
                put("icon", iconUri)
                put("size", "REGULAR")
                put("shape", "CIRCLE")
            })
        }
        return JSONObject().apply {
            put("type", "t_actions")
            put("arr", "eqd")
            put("btns", JSONArray().apply {
                put(iconBtn("Transparency", "icon/ic_trans", "pi/pi_trans", active == ListeningMode.Transparency))
                put(iconBtn("Adaptive", "icon/ic_adaptive", "pi/pi_adaptive", active == ListeningMode.Adaptive))
                put(iconBtn("Noise Cancellation", "icon/ic_anc", "pi/pi_anc", active == ListeningMode.NoiseCancellation))
            })
        }
    }

    private fun buildCustomCardJson(): String = JSONObject().apply {
        put("primaryData", JSONObject().apply {
            put("type", "t_custom")
            put("rvId", "layout/airpods_connect_rv")
        })
    }.toString()

    private fun buildCustomHybridControlsCardJson(active: ListeningMode): String = JSONObject().apply {
        put("primaryData", JSONObject().apply {
            put("type", "t_custom")
            put("rvId", "layout/airpods_connect_rv")
        })
        put("extensionData", buildNativeModeActionsSubData(active))
    }.toString()

    private fun buildProximityCardJson(): String = JSONObject().apply {
        put("primaryData", JSONObject().apply {
            put("type", "t_custom")
            put("rvId", "layout/airpods_prox_rv")
        })
    }.toString()

    private fun buildHandoffUndoCardJson(): String = JSONObject().apply {
        put("primaryData", JSONObject().apply {
            put("type", "t_custom")
            put("rvId", "layout/airpods_handoff_rv")
        })
        put("subData", JSONObject().apply {
            put("type", "t_actions")
            put("btns", JSONArray().put(JSONObject().apply {
                put("style", "BUTTON")
                put("type", "ICON_LABEL")
                put("shape", "CIRCLE")
                put("desc", "Undo")
                put("state", "ON")
                put("intent", "pi/pi_undo")
                put("icon", JSONObject().apply {
                    put("icon", "icon/ic_undo")
                    put("size", "REGULAR")
                    put("shape", "CIRCLE")
                })
            }))
        })
    }.toString()

    private fun renderVectorIcon(
        context: Context,
        resId: Int,
        sizePx: Int = 192,
        paddingFraction: Float = 0.10f,
    ): Icon {
        val drawable = ContextCompat.getDrawable(context, resId)?.mutate()
            ?: return Icon.createWithResource(context, resId)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val pad = (sizePx * paddingFraction).toInt()
        drawable.setBounds(pad, pad, sizePx - pad, sizePx - pad)
        drawable.draw(canvas)
        return Icon.createWithBitmap(out)
    }

    private fun renderTrimmedHeightIcon(
        src: Bitmap,
        heightPx: Int = 144,
        verticalPadFraction: Float = 0.06f,
    ): Icon {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((pixels[row + x] ushr 24) > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val cropW = if (maxX >= minX) maxX - minX + 1 else w
        val cropH = if (maxY >= minY) maxY - minY + 1 else h
        val srcRect = if (maxX >= minX) android.graphics.Rect(minX, minY, maxX + 1, maxY + 1)
        else android.graphics.Rect(0, 0, w, h)

        val padY = heightPx * verticalPadFraction.coerceIn(0f, 0.35f)
        val drawH = (heightPx - padY * 2f).coerceAtLeast(1f)
        val drawW = (drawH * cropW) / cropH
        val outW = drawW.toInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(outW, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, srcRect, RectF(0f, padY, outW.toFloat(), padY + drawH), paint)
        return Icon.createWithBitmap(out)
    }

    private fun renderTrimmedVectorHeightIcon(
        context: Context,
        resId: Int,
        tint: Int,
        heightPx: Int = 144,
        verticalPadFraction: Float = 0.06f,
    ): Icon {
        val drawable = ContextCompat.getDrawable(context, resId)?.mutate()
            ?: return Icon.createWithResource(context, resId)
        val iw = drawable.intrinsicWidth.coerceAtLeast(1)
        val ih = drawable.intrinsicHeight.coerceAtLeast(1)
        val rawH = heightPx * 2
        val rawW = ((rawH.toFloat() * iw) / ih).toInt().coerceAtLeast(1)
        val raw = Bitmap.createBitmap(rawW, rawH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(raw)
        drawable.setBounds(0, 0, rawW, rawH)
        drawable.setTint(tint)
        drawable.draw(canvas)
        return renderTrimmedHeightIcon(raw, heightPx, verticalPadFraction)
    }

    private fun renderVectorTintedIcon(context: Context, resId: Int, tint: Int, sizePx: Int = 96): Icon {
        val drawable = ContextCompat.getDrawable(context, resId)?.mutate()
            ?: return Icon.createWithResource(context, resId)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val pad = (sizePx * 0.06f).toInt()
        drawable.setBounds(pad, pad, sizePx - pad, sizePx - pad)
        drawable.setTint(tint)
        drawable.draw(canvas)
        return Icon.createWithBitmap(out)
    }

    private fun renderFittedSquareIcon(
        src: Bitmap,
        sizePx: Int = 144,
        paddingFraction: Float = 0.0f,
    ): Icon {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val avail = sizePx * (1f - paddingFraction * 2f)
        val scale = avail / maxOf(src.width, src.height).toFloat()
        val drawW = src.width * scale
        val drawH = src.height * scale
        val left = (sizePx - drawW) / 2f
        val top = (sizePx - drawH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, null, RectF(left, top, left + drawW, top + drawH), paint)
        return Icon.createWithBitmap(out)
    }

    private fun renderModeIcon(
        context: Context,
        resId: Int,
        active: Boolean,
        sizePx: Int = 96,
        tintOverride: Int? = null,
    ): Icon {
        val src = BitmapFactory.decodeResource(context.resources, resId)
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((pixels[row + x] ushr 24) > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val cropW = if (maxX >= minX) maxX - minX + 1 else w
        val cropH = if (maxY >= minY) maxY - minY + 1 else h
        val srcRect = if (maxX >= minX) android.graphics.Rect(minX, minY, maxX + 1, maxY + 1)
        else android.graphics.Rect(0, 0, w, h)

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = sizePx.toFloat() / maxOf(cropW, cropH).toFloat()
        val drawW = cropW * scale
        val drawH = cropH * scale
        val left = (sizePx - drawW) / 2f
        val top = (sizePx - drawH) / 2f
        val dst = RectF(left, top, left + drawW, top + drawH)
        val tint = tintOverride ?: if (active) 0xFF3898FF.toInt() else 0xCCFFFFFF.toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(src, srcRect, dst, paint)
        return Icon.createWithBitmap(out)
    }

    private fun renderCapsuleBatteryRingIcon(
        pct: Int,
        sizePx: Int = 96,
        outerPadFraction: Float = 0.05f,
    ): Icon {
        val clamped = pct.coerceIn(0, 100)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val outerInset = sizePx * outerPadFraction.coerceIn(0f, 0.25f)
        val stroke = (sizePx - outerInset * 2f) * 0.145f
        val pad = outerInset + stroke / 2f
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        val ringColor = if (clamped > 20) 0xFF30D158.toInt() else 0xFFFF453A.toInt()
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = (ringColor and 0x00FFFFFF) or 0x45000000
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = ringColor
        }
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        canvas.drawArc(rect, -90f, 360f * (clamped / 100f), false, arcPaint)
        return Icon.createWithBitmap(bmp)
    }

    private fun renderCapsuleUndoBadgeIcon(context: Context, sizePx: Int = 96): Icon {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0A84FF.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx * 0.46f, bgPaint)
        ContextCompat.getDrawable(context, R.drawable.ic_undo)?.mutate()?.let { d ->
            val pad = (sizePx * 0.22f).toInt()
            d.setBounds(pad, pad, sizePx - pad, sizePx - pad)
            d.setTint(0xFFFFFFFF.toInt())
            d.draw(canvas)
        }
        return Icon.createWithBitmap(bmp)
    }

    private fun renderProximityRingBitmap(
        pct: Int,
        charging: Boolean,
        showNumber: Boolean = false,
        sizePx: Int = 128,
        paddingFraction: Float = 0.04f,
    ): Bitmap {
        val clamped = pct.coerceIn(0, 100)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val inset = sizePx * paddingFraction
        val innerSize = sizePx - inset * 2f
        val stroke = innerSize * 0.115f
        val pad = inset + stroke * 0.65f
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        val ringColor = if (clamped > 20 || charging) 0xFF30D158.toInt() else 0xFFFF453A.toInt()

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = (ringColor and 0x00FFFFFF) or 0x3D000000
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = ringColor
        }
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        canvas.drawArc(rect, -90f, 360f * (clamped / 100f), false, arcPaint)

        if (charging && !showNumber) {
            // Crisp green lightning bolt inside the ring (matches iOS Proximity Sheet)
            val cx = sizePx / 2f
            val cy = sizePx / 2f
            val r = innerSize * 0.25f
            val bolt = android.graphics.Path().apply {
                moveTo(cx + r * 0.12f, cy - r * 1.05f)
                lineTo(cx - r * 0.62f, cy + r * 0.12f)
                lineTo(cx - r * 0.04f, cy + r * 0.12f)
                lineTo(cx - r * 0.14f, cy + r * 1.05f)
                lineTo(cx + r * 0.62f, cy - r * 0.12f)
                lineTo(cx + r * 0.04f, cy - r * 0.12f)
                close()
            }
            val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ringColor
                style = Paint.Style.FILL
            }
            canvas.drawPath(bolt, boltPaint)
        } else if (showNumber) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ringColor
                textSize = innerSize * 0.34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val fm = textPaint.fontMetrics
            val baseline = sizePx / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText("$clamped", sizePx / 2f, baseline, textPaint)
        }
        return bmp
    }

    private fun renderBatteryRingBitmap(
        pct: Int,
        sizePx: Int = 144,
        paddingFraction: Float = 0.0f,
    ): Bitmap {
        val clamped = pct.coerceIn(0, 100)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val inset = sizePx * paddingFraction
        val innerSize = sizePx - inset * 2f
        val stroke = innerSize * 0.095f
        val pad = inset + stroke * 0.7f
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        val ringColor = if (clamped > 20) 0xFF30D158.toInt() else 0xFFFF453A.toInt()

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = (ringColor and 0x00FFFFFF) or 0x3D000000
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = ringColor
        }
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        canvas.drawArc(rect, -90f, 360f * (clamped / 100f), false, arcPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ringColor
            textSize = innerSize * 0.36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val baseline = sizePx / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(clamped.toString(), sizePx / 2f, baseline, textPaint)
        return bmp
    }
}

class FluidCloudActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FluidCloudPrototype.ACTION_TEST -> {
                val id = intent.getStringExtra("mode") ?: "custom_compact"
                val brief = intent.getBooleanExtra("brief", FluidCloudPrototype.autoDismissBrief)
                val remindCode = intent.getIntExtra("remind", FluidCloudPrototype.remindLevel.code)
                intent.getStringExtra("cap_icon")?.let { capId ->
                    FluidCapsuleIconStyle.entries.firstOrNull { it.id == capId }?.let {
                        FluidCloudPrototype.capsuleIconStyle = it
                    }
                }
                intent.getStringExtra("cap_size")?.let { szId ->
                    FluidCapsuleIconSize.entries.firstOrNull { it.id == szId }?.let {
                        FluidCloudPrototype.capsuleIconSize = it
                    }
                }
                intent.getStringExtra("prox")?.let { pId ->
                    FluidProximityState.entries.firstOrNull { it.id == pId }?.let {
                        FluidCloudPrototype.proximityState = it
                    }
                }
                val variant = FluidCloudVariant.entries.firstOrNull { it.id == id } ?: FluidCloudVariant.OPLUS_CUSTOM_COMPACT
                val remind = FluidRemindLevel.entries.firstOrNull { it.code == remindCode } ?: FluidRemindLevel.SHORT_3S
                FluidCloudPrototype.post(
                    context = context,
                    variant = variant,
                    briefAutoDismiss = brief,
                    remind = remind,
                )
            }

            FluidCloudPrototype.ACTION_SET_MODE -> {
                val modeName = intent.getStringExtra("mode")
                val mode = ListeningMode.entries.firstOrNull { it.name == modeName } ?: return
                val variantId = intent.getStringExtra("variant")
                val variant = FluidCloudVariant.entries.firstOrNull { it.id == variantId }
                    ?: FluidCloudPrototype.lastVariant
                    ?: FluidCloudVariant.OPLUS_CUSTOM_CONTROLS
                FluidCloudPrototype.post(
                    context = context,
                    variant = variant,
                    mode = mode,
                    inPlaceUpdate = true,
                )
            }

            FluidCloudPrototype.ACTION_SET_PROX -> {
                val pId = intent.getStringExtra("prox")
                val state = FluidProximityState.entries.firstOrNull { it.id == pId } ?: return
                val variantId = intent.getStringExtra("variant")
                val variant = FluidCloudVariant.entries.firstOrNull { it.id == variantId }
                    ?: FluidCloudPrototype.lastVariant
                    ?: FluidCloudVariant.OPLUS_PROXIMITY_CARD
                FluidCloudPrototype.proximityState = state
                FluidCloudPrototype.post(
                    context = context,
                    variant = variant,
                    inPlaceUpdate = true,
                )
            }

            FluidCloudPrototype.ACTION_UNDO -> {
                val fromStock = intent.getBooleanExtra("stock", false)
                FluidCloudPrototype.post(
                    context = context,
                    variant = if (fromStock) FluidCloudVariant.STOCK_COMPACT else FluidCloudVariant.OPLUS_CUSTOM_COMPACT,
                    deviceName = "AirPods Pro 3",
                    batteryPct = 94,
                )
            }

            FluidCloudPrototype.ACTION_CANCEL -> {
                FluidCloudPrototype.cancel(context)
            }
        }
    }
}
