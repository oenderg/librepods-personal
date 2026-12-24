package me.kavishdevar.librepods.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

// Measured on iPadOS battery rings, relative to the ring's outer diameter
private const val StrokeWidth = 0.10f
private const val TickInnerEnd = 0.23f
private const val BoltWidth = 0.25f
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

@Composable
internal fun BatteryRing(
    reading: BatteryReading,
    dark: Boolean,
) {
    val trackColor = if (dark) Color(0xFF2C2C2E) else Color(0xFFDCDCE2)
    val arcColor by animateColorAsState(
        targetValue = when {
            reading.stale -> if (dark) Color(0xFF636366) else Color(0xFFB5B5BC)
            reading.percent <= 20 -> IosRed
            else -> if (dark) Color(0xFF30D158) else IosGreen
        },
        label = "ringColor",
    )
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
    Box(
        modifier = Modifier
            .size(diameter)
            .then(if (reading.isUnknown) Modifier.semantics { contentDescription = unknown } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(diameter)) {
            val trackEnd = 1f - (1f - OptimizedLimitPosition) * limit
            drawRing(trackColor, to = trackEnd, tick = limit)
            if (level > 0f) drawRing(arcColor, to = level.coerceAtMost(trackEnd), tick = limitReached)
        }
        if (boltScale > 0.01f) {
            Icon(
                imageVector = ChargingBolt,
                contentDescription = stringResource(R.string.lpui_charging),
                tint = arcColor,
                modifier = Modifier
                    .size(width = diameter * BoltWidth, height = diameter * BoltHeight)
                    .scale(boltScale),
            )
        }
    }
}

/** An arc from the top up to the fraction [to], ending in a line towards the center when [tick] is above 0. */
private fun DrawScope.drawRing(color: Color, to: Float, tick: Float) {
    val diameter = size.minDimension
    val stroke = diameter * StrokeWidth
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
internal val ChargingBolt: ImageVector by lazy {
    ImageVector.Builder("ChargingBolt", 9.dp, 13.7.dp, viewportWidth = 50f, viewportHeight = 76f).apply {
        path(
            fill = SolidColor(Color.Black),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 5f,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(35f, 2.5f)
            lineTo(2.5f, 42f)
            lineTo(22f, 42f)
            lineTo(15f, 73.5f)
            lineTo(47.5f, 34f)
            lineTo(28f, 34f)
            close()
        }
    }.build()
}
