package me.kavishdevar.librepods.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/*
 * The ring of the pages and of the alerts, which draw it into bitmaps (see AlertImages): everything about its look is
 * here.
 */

// Measured on iPadOS battery rings, relative to the ring's outer diameter
private const val StrokeWidth = 0.10f
private const val TickInnerEnd = 0.23f
private const val BoltHeight = 0.38f

/** Where Optimized Battery Charging ends the ring, as a fraction of the circle. */
internal const val OptimizedLimitPosition = 0.87f

/** From here on the ring is filled up to the tick (seen at 84%, not yet at 76%). */
internal const val OptimizedLimitPercent = 84

/** How far around the ring the level goes. Optimized charging never fills past its tick. */
internal fun BatteryReading.ringFraction(): Float {
    val level = percent.coerceIn(0, 100) / 100f
    return when {
        !showsLimit -> level
        percent >= OptimizedLimitPercent -> OptimizedLimitPosition
        else -> level
    }
}

/** The open ring with a tick at the limit belongs to optimized charging only. */
internal val BatteryReading.showsLimit: Boolean
    get() = charge == BatteryCharge.Optimized && !stale

/** Shown in red: a level that is current and at 20% or less. */
internal val BatteryReading.isLow: Boolean get() = !stale && percent <= 20

/** Gray while the level isn't current, red from 20%. */
internal fun batteryRingColor(reading: BatteryReading, dark: Boolean): Color = when {
    reading.stale -> if (dark) Color(0xFF636366) else Color(0xFFB5B5BC)
    reading.isLow -> IosRed
    else -> if (dark) Color(0xFF30D158) else IosGreen
}

private fun batteryRingTrack(dark: Boolean) = if (dark) Color(0xFF2C2C2E) else Color(0xFFDCDCE2)

/**
 * [reading] as it looks once nothing moves. The alerts have Apple's thinner or thicker rings and a track in a shade of
 * the ring's color; [thickness] is relative to the diameter. [showBolt] is off where a number takes its place.
 */
internal fun DrawScope.drawBatteryRing(
    reading: BatteryReading,
    dark: Boolean,
    thickness: Float = StrokeWidth,
    track: Color = batteryRingTrack(dark),
    showBolt: Boolean = true,
) = drawBatteryRing(
    track = track,
    arcColor = batteryRingColor(reading, dark),
    level = reading.ringFraction(),
    limit = if (reading.showsLimit) 1f else 0f,
    limitReached = if (reading.showsLimit && reading.percent >= OptimizedLimitPercent) 1f else 0f,
    bolt = if (showBolt && reading.charging && !reading.stale) 1f else 0f,
    thickness = thickness,
)

/** [limit], [limitReached] and [bolt] are how far the tick at the limit and the bolt have appeared, 0 to 1. */
private fun DrawScope.drawBatteryRing(
    track: Color,
    arcColor: Color,
    level: Float,
    limit: Float,
    limitReached: Float,
    bolt: Float,
    thickness: Float = StrokeWidth,
) {
    val trackEnd = 1f - (1f - OptimizedLimitPosition) * limit
    drawRing(track, to = trackEnd, tick = limit, thickness = thickness)
    if (level > 0f) drawRing(arcColor, to = level.coerceAtMost(trackEnd), tick = limitReached, thickness = thickness)
    if (bolt > 0.01f) drawBolt(arcColor, bolt)
}

private fun DrawScope.drawBolt(color: Color, shown: Float) {
    val diameter = size.minDimension
    val unit = diameter * BoltHeight / BoltViewportHeight
    val path = Path().apply {
        BoltCorners.forEachIndexed { index, (x, y) ->
            val px = center.x + (x - BoltViewportWidth / 2f) * unit
            val py = center.y + (y - BoltViewportHeight / 2f) * unit
            if (index == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    scale(shown, pivot = center) {
        drawPath(path, color)
        drawPath(path, color, style = Stroke(BoltRounding * unit, join = StrokeJoin.Round))
    }
}

@Composable
internal fun BatteryRing(
    reading: BatteryReading,
    dark: Boolean,
) {
    val arcColor by animateColorAsState(targetValue = batteryRingColor(reading, dark), label = "ringColor")
    val level by animateFloatAsState(
        targetValue = reading.ringFraction(),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "ringLevel",
    )
    val limit by animateFloatAsState(
        targetValue = if (reading.showsLimit) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow),
        label = "ringLimit",
    )
    val limitReached by animateFloatAsState(
        targetValue = if (reading.showsLimit && reading.percent >= OptimizedLimitPercent) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow),
        label = "ringLimitReached",
    )
    val boltScale by animateFloatAsState(
        targetValue = if (reading.charging && !reading.stale) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "boltScale",
    )

    val diameter = 36.dp
    val unknown = stringResource(R.string.lpui_battery_level_unknown)
    val charging = stringResource(R.string.lpui_charging)
    val spoken = when {
        reading.isUnknown -> unknown
        reading.charging && !reading.stale -> charging
        else -> null
    }
    Canvas(
        Modifier
            .size(diameter)
            .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
    ) {
        drawBatteryRing(batteryRingTrack(dark), arcColor, level, limit, limitReached, boltScale)
    }
}

/** An arc from the top up to the fraction [to], ending in a line towards the center when [tick] is above 0. */
private fun DrawScope.drawRing(color: Color, to: Float, tick: Float, thickness: Float) {
    val diameter = size.minDimension
    val stroke = diameter * thickness
    val radius = (diameter - stroke) / 2f
    val path = Path().apply {
        // arcTo draws nothing for a full circle
        arcTo(Rect(center, radius), -90f, (to * 360f).coerceAtMost(359.9f), forceMoveTo = true)
        if (tick > 0f) {
            val angle = Math.toRadians(to * 360.0 - 90.0)
            // The round cap reaches half a stroke further in
            val end = radius + (diameter * TickInnerEnd + stroke / 2f - radius) * tick
            lineTo(center.x + end * cos(angle).toFloat(), center.y + end * sin(angle).toFloat())
        }
    }
    drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Six straight edges, rounded by the outline around them. */
private val BoltCorners = listOf(35f to 2.5f, 2.5f to 42f, 22f to 42f, 15f to 73.5f, 47.5f to 34f, 28f to 34f)
private const val BoltViewportWidth = 50f
private const val BoltViewportHeight = 76f
private const val BoltRounding = 5f

/** The bolt on its own, as an icon. */
internal val ChargingBolt: ImageVector by lazy {
    ImageVector.Builder("ChargingBolt", 9.dp, 13.7.dp, BoltViewportWidth, BoltViewportHeight).apply {
        path(
            fill = SolidColor(Color.Black),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = BoltRounding,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            BoltCorners.forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x, y) else lineTo(x, y) }
            close()
        }
    }.build()
}
