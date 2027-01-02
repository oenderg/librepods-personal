package me.kavishdevar.librepods.ui

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.slider.Slider
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import me.kavishdevar.librepods.ui.alerts.modeBitmap
import me.kavishdevar.librepods.ui.alerts.symbolBitmap

/*
 * The batteries as the icon of the Quick Settings tile. The system draws the icon in one color, so the rest of a ring
 * is a fainter shade, and only the name can have colors.
 */

/** What is inside the ring. */
enum class TileSymbols(@param:StringRes internal val label: Int) {
    AirPods(R.string.lpui_airpods),
    Letters(R.string.lpui_tile_letters),
    Mode(R.string.lpui_tile_mode),
    None(R.string.lpui_tile_nothing),
}

/** What is inside the ring when Listening Mode is selected while disconnected. */
enum class TileDisconnectedSymbols(@param:StringRes internal val label: Int) {
    AirPods(R.string.lpui_airpods),
    Letters(R.string.lpui_tile_letters),
    None(R.string.lpui_tile_nothing),
}

/** What the tile's name shows. */
enum class TileText(@param:StringRes internal val label: Int) {
    AirPodsName(R.string.lpui_tile_text_name),
    ModelName(R.string.lpui_model_name),
    ListeningMode(R.string.lpui_tile_mode),
    BatteryLevels(R.string.lpui_tile_text_battery),
}

@Immutable
data class BatteryTileLook(
    val ring: Boolean = true,
    val symbols: TileSymbols = TileSymbols.AirPods,
    /** What is inside the ring when Listening Mode is selected while disconnected. */
    val disconnectedSymbols: TileDisconnectedSymbols = TileDisconnectedSymbols.AirPods,
    /** Of the symbols inside the ring. */
    val symbolScale: Float = 1f,
    /** What is shown as the tile's name. */
    val text: TileText = TileText.BatteryLevels,
    /** Punches a small hollow dot in the tip of each charging arc. */
    val chargingIndicator: Boolean = true,
) {
    companion object {
        private const val Ring = "tile_ring"
        private const val Symbols = "tile_symbols"
        private const val DisconnectedSymbols = "tile_disconnected_symbols"
        private const val Scale = "tile_symbol_scale"
        private const val Text = "tile_text"
        private const val ChargingIndicator = "tile_charging_indicator"
        private const val LegacyName = "tile_levels_name"
        private const val LegacyLevels = "tile_levels"
        private const val LegacyChargingStyle = "tile_charging_style"
        private const val LegacyForceCharging = "tile_force_charging"
        // Keep the legacy keys so reset() clears them and doesn't fall back to an old choice
        val keys = listOf(
            Ring,
            Symbols,
            DisconnectedSymbols,
            Scale,
            Text,
            ChargingIndicator,
            LegacyName,
            LegacyLevels,
            LegacyChargingStyle,
            LegacyForceCharging,
        )

        fun read(prefs: SharedPreferences): BatteryTileLook {
            val savedText = TileText.entries.firstOrNull { it.name == prefs.getString(Text, null) }
                ?: if (prefs.contains(LegacyName)) {
                    if (prefs.getBoolean(LegacyName, true)) TileText.BatteryLevels else TileText.ListeningMode
                } else {
                    TileText.BatteryLevels
                }
            val savedChargingIndicator = if (prefs.contains(ChargingIndicator)) {
                prefs.getBoolean(ChargingIndicator, true)
            } else if (prefs.contains(LegacyChargingStyle)) {
                prefs.getString(LegacyChargingStyle, null) != "Off"
            } else {
                true
            }
            return BatteryTileLook(
                ring = prefs.getBoolean(Ring, true),
                symbols = TileSymbols.entries.firstOrNull { it.name == prefs.getString(Symbols, null) } ?: TileSymbols.AirPods,
                disconnectedSymbols = TileDisconnectedSymbols.entries.firstOrNull { it.name == prefs.getString(DisconnectedSymbols, null) }
                    ?: TileDisconnectedSymbols.AirPods,
                symbolScale = prefs.getFloat(Scale, 1f),
                text = savedText,
                chargingIndicator = savedChargingIndicator,
            )
        }

        fun write(edit: SharedPreferences.Editor, look: BatteryTileLook) {
            edit.putBoolean(Ring, look.ring)
                .putString(Symbols, look.symbols.name)
                .putString(DisconnectedSymbols, look.disconnectedSymbols.name)
                .putFloat(Scale, look.symbolScale)
                .putString(Text, look.text.name)
                .putBoolean(ChargingIndicator, look.chargingIndicator)
                .remove(LegacyName)
                .remove(LegacyLevels)
                .remove(LegacyChargingStyle)
                .remove(LegacyForceCharging)
        }
    }
}

/** The parts of the tile's ring, without what isn't reported. Old levels only count if there is nothing newer. */
@Immutable
data class TileBattery(
    val left: BatteryReading? = null,
    val right: BatteryReading? = null,
    val case: BatteryReading? = null,
    val headset: BatteryReading? = null,
) {
    val all: List<BatteryReading> get() = listOfNotNull(headset, left, right, case)
}

fun DeviceBattery.onTile(): TileBattery? {
    val known = listOf(left, right, case, headset).map { it?.takeUnless(BatteryReading::isUnknown) }
    val shown = if (known.any { it != null && !it.stale }) known.map { it?.takeUnless(BatteryReading::stale) } else known
    val (left, right, case, headset) = shown
    return TileBattery(left, right, case, headset).takeIf { it.all.isNotEmpty() }
}

/** An arc clockwise from the top, in degrees. It fills from [from] to [to]. */
internal data class RingPart(val from: Float, val to: Float, val reading: BatteryReading) {
    /** Tip angle from 12 o'clock, working for both clockwise and counter-clockwise arcs. */
    fun tipAngle(percent: Int = reading.percent): Float = from + (to - from) * (percent / 100f)
}

/** Room between two parts, from the middle of one end to the middle of the other. */
private const val PartGap = 30f

/** Left is on the left and right on the right, both filling from the top. The case is at the bottom. */
internal fun TileBattery.ringParts(): List<RingPart> {
    val gap = PartGap / 2
    val caseStart = 97f
    return when {
        headset != null -> listOf(RingPart(0f, 360f, headset))
        all.size == 1 -> listOf(RingPart(0f, 360f, all.single()))
        case == null -> listOf(RingPart(-gap, -180f + gap, left!!), RingPart(gap, 180f - gap, right!!))
        else -> listOfNotNull(
            left?.let { RingPart(-gap, -caseStart + gap, it) },
            right?.let { RingPart(gap, caseStart - gap, it) },
            RingPart(caseStart + gap, 360f - caseStart - gap, case),
        )
    }
}

private const val RingThickness = 0.12f
private const val TrackAlpha = 0.28f
private const val StaleAlpha = 0.5f
private const val ChargingTipHoleRatio = 0.54f

/** As large as ColorOS draws the icon of a system app, before it puts it on the tile at 28 dp. */
private const val IconDp = 34f

/** White, to the very edge: the system gives it a color and the room around it. */
fun batteryTileIcon(context: Context, battery: TileBattery, mode: ListeningMode?, look: BatteryTileLook): Bitmap {
    val size = (IconDp * context.resources.displayMetrics.density).roundToInt()
    val out = createBitmap(size, size)
    val canvas = Canvas(out)
    val stroke = size * RingThickness
    val radius = (size - stroke) / 2f
    val middle = size / 2f
    val ring = RectF(stroke / 2, stroke / 2, size - stroke / 2, size - stroke / 2)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
    }
    val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    // Draw all tracks, fills, and CLEAR tip dots before inner symbols so CLEAR can never clip a symbol
    battery.ringParts().forEach { part ->
        val (from, to, reading) = part
        fun arc(fraction: Float, alpha: Float) {
            paint.color = Color.White.copy(alpha = alpha).toArgb()
            canvas.drawArc(ring, from - 90f, (to - from) * fraction, false, paint)
        }
        arc(1f, TrackAlpha)
        if (reading.percent > 0) {
            arc(reading.percent / 100f, if (reading.stale) StaleAlpha else 1f)
            if (look.chargingIndicator && reading.charging && !reading.stale) {
                val rad = Math.toRadians((part.tipAngle() - 90f).toDouble())
                val cx = middle + cos(rad).toFloat() * radius
                val cy = middle + sin(rad).toFloat() * radius
                canvas.drawCircle(cx, cy, stroke * ChargingTipHoleRatio / 2f, clearPaint)
            }
        }
    }

    val filter = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun row(symbols: List<Bitmap>, centerY: Float) {
        val gap = size * 0.03f
        var x = (size - symbols.sumOf { it.width } - gap * (symbols.size - 1)) / 2
        symbols.forEach {
            canvas.drawBitmap(it, x, centerY - it.height / 2f, filter)
            x += it.width + gap
        }
    }
    fun px(share: Float) = (size * share * look.symbolScale).roundToInt().coerceAtLeast(1)

    val drawnSymbols = if (look.symbols == TileSymbols.Mode && mode == null) {
        when (look.disconnectedSymbols) {
            TileDisconnectedSymbols.AirPods -> TileSymbols.AirPods
            TileDisconnectedSymbols.Letters -> TileSymbols.Letters
            TileDisconnectedSymbols.None -> TileSymbols.None
        }
    } else {
        look.symbols
    }

    when (drawnSymbols) {
        TileSymbols.None -> {}
        TileSymbols.Mode -> mode?.let { row(listOf(modeBitmap(context, it, active = false, white = true, sizePx = px(0.52f))), middle) }
        TileSymbols.AirPods, TileSymbols.Letters -> {
            val letters = drawnSymbols == TileSymbols.Letters
            val pods = listOfNotNull(
                battery.left?.let { if (letters) LpDeviceIcons.LeftCircleFill else LpDeviceIcons.AirPodsProLeft },
                battery.right?.let { if (letters) LpDeviceIcons.RightCircleFill else LpDeviceIcons.AirPodsProRight },
                battery.headset?.let { LpDeviceIcons.AirPodsMax },
            )
            val case = battery.case?.let { LpDeviceIcons.AirPodsPro3CaseFill }
            val podHeight = when {
                case != null -> if (letters) 0.24f else 0.30f
                pods.size == 1 -> if (letters) 0.44f else 0.52f
                else -> if (letters) 0.30f else 0.42f
            }
            val upper = pods.map { symbolBitmap(it, padding = 0f, heightPx = px(podHeight)) }
            val lower = case?.let { symbolBitmap(it, padding = 0f, heightPx = px(if (upper.isEmpty()) 0.36f else 0.20f)) }
            if (upper.isEmpty() || lower == null) {
                row(upper + listOfNotNull(lower), middle)
            } else {
                val gap = size * 0.05f
                val top = middle - (upper[0].height + gap + lower.height) / 2
                row(upper, top + upper[0].height / 2f)
                row(listOf(lower), top + upper[0].height + gap + lower.height / 2f)
            }
        }
    }
    return out
}

/** Left, right and case battery levels as plain uncolored text. */
fun batteryTileName(battery: TileBattery): String = battery.all.joinToString(" ") { "${it.percent}%" }

/** Text for the tile's name, falling back to [fallback] when the chosen value is missing or blank. */
fun batteryTileLabel(
    text: TileText,
    battery: TileBattery?,
    deviceName: String?,
    modelName: String?,
    modeName: String?,
    fallback: String,
): String = when (text) {
    TileText.AirPodsName -> deviceName?.takeIf { it.isNotBlank() } ?: fallback
    TileText.ModelName -> modelName?.takeIf { it.isNotBlank() } ?: fallback
    TileText.ListeningMode -> modeName?.takeIf { it.isNotBlank() } ?: fallback
    TileText.BatteryLevels -> battery?.let(::batteryTileName) ?: fallback
}

private val SymbolScales = 0.7f..1.6f

private val PreviewBatteries = listOf(
    DeviceBattery(
        left = BatteryReading(35),
        right = BatteryReading(70, BatteryCharge.Charging),
        case = BatteryReading(75, BatteryCharge.Charging),
    ),
    DeviceBattery(
        left = BatteryReading(35),
        right = BatteryReading(70, BatteryCharge.Charging),
    ),
    DeviceBattery(right = BatteryReading(70, BatteryCharge.Charging)),
)

/** Settings for how the battery appears on the Quick Settings tile. */
@Composable
internal fun BatteryTileGroup(look: BatteryTileLook, dark: Boolean, onChange: (BatteryTileLook) -> Unit) {
    val view = LocalView.current
    val pageColors = CouiPageDefaults.themeColors(dark)
    val sliderEnabled = look.ring && look.symbols != TileSymbols.None
    val drag = rememberSliderDrag(look.symbolScale, usable = sliderEnabled) { (it * 20).roundToInt() / 20f }
    Group(title = stringResource(R.string.lpui_tile_group)) {
        TilePreviews(look)
        SwitchRow(
            setting = SettingSpecs.TileBatteryRing,
            checked = look.ring,
            onCheckedChange = { onChange(look.copy(ring = it)) },
            dark = dark,
        )
        Divider()
        DropdownRow(
            setting = SettingSpecs.TileRingSymbols,
            selected = look.symbols,
            options = TileSymbols.entries,
            labelFor = { stringResource(it.label) },
            dark = dark,
            enabled = look.ring,
            onSelect = { onChange(look.copy(symbols = it)) },
        )
        Divider()
        DropdownRow(
            setting = SettingSpecs.TileDisconnectedSymbols,
            selected = look.disconnectedSymbols,
            options = TileDisconnectedSymbols.entries,
            labelFor = { stringResource(it.label) },
            dark = dark,
            enabled = look.ring && look.symbols == TileSymbols.Mode,
            onSelect = { onChange(look.copy(disconnectedSymbols = it)) },
        )
        Divider()
        SettingSlot(SettingSpecs.TileSymbolSize, dark) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (sliderEnabled) 1f else 0.38f)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text(stringResource(SettingSpecs.TileSymbolSize.title), color = pageColors.title, fontSize = 16.sp)
                    Text(percentText((drag.shown * 100).roundToInt()), color = pageColors.accent, fontSize = 14.sp)
                }
                Slider(
                    modifier = Modifier.fillMaxWidth(),
                    value = drag.position,
                    valueRange = SymbolScales,
                    enabled = sliderEnabled,
                    hapticEnabled = false,
                    onValueChange = { position ->
                        if (drag.moveTo(position)) {
                            view.couiSliderTick()
                            onChange(look.copy(symbolScale = drag.shown))
                        }
                    },
                    onValueChangeFinished = drag::release,
                    dark = dark,
                )
            }
        }
        Divider()
        DropdownRow(
            setting = SettingSpecs.TileText,
            selected = look.text,
            options = TileText.entries,
            labelFor = { stringResource(it.label) },
            dark = dark,
            onSelect = { onChange(look.copy(text = it)) },
        )
        Divider()
        SwitchRow(
            setting = SettingSpecs.TileChargingIndicator,
            checked = look.chargingIndicator,
            onCheckedChange = { onChange(look.copy(chargingIndicator = it)) },
            dark = dark,
            enabled = look.ring,
        )
    }
}

/** The three forms at the size of a small tile that is on. */
@Composable
private fun TilePreviews(look: BatteryTileLook) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val modeIconPx = remember(density) { with(density) { 28.dp.roundToPx() } }
    val sampleName = stringResource(R.string.lpui_tile_sample_name)
    val sampleModel = stringResource(R.string.lpui_tile_sample_model)
    val sampleMode = stringResource(ListeningMode.NoiseCancellation.label)
    val fallback = stringResource(R.string.lpui_airpods)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .background(Color(0xFF3A3A3C), RoundedCornerShape(20.dp))
            .padding(vertical = 16.dp),
        Arrangement.SpaceEvenly,
    ) {
        PreviewBatteries.mapNotNull { it.onTile() }.forEach { battery ->
            val icon = remember(look, battery, modeIconPx) {
                val bitmap = if (look.ring) {
                    batteryTileIcon(context, battery, ListeningMode.NoiseCancellation, look)
                } else {
                    modeBitmap(context, ListeningMode.NoiseCancellation, active = false, white = true, sizePx = modeIconPx)
                }
                bitmap.asImageBitmap()
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(61.dp).background(Color.White, CircleShape), Alignment.Center) {
                    Image(icon, contentDescription = null, Modifier.size(28.dp), colorFilter = ColorFilter.tint(Color(0xFF0A7AFF)))
                }
                Text(
                    text = batteryTileLabel(
                        text = look.text,
                        battery = battery,
                        deviceName = sampleName,
                        modelName = sampleModel,
                        modeName = sampleMode,
                        fallback = fallback,
                    ),
                    color = Color.White,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 84.dp),
                )
            }
        }
    }
}
