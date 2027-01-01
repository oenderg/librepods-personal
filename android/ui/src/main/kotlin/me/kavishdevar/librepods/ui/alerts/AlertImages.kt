package me.kavishdevar.librepods.ui.alerts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import kotlin.math.ceil
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.R
import me.kavishdevar.librepods.ui.batteryRingColor
import me.kavishdevar.librepods.ui.drawBatteryRing
import me.kavishdevar.librepods.ui.isUnknown
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

/* The pictures of the alerts, drawn as bitmaps because they're shown by the system. */

private const val AccentBlue = 0xFF3898FF.toInt()
private const val IdleWhite = 0xCCFFFFFF.toInt()
private const val White = 0xFFFFFFFF.toInt()
private const val UndoBlue = 0xFF0A84FF.toInt()

/** How bright the rest of an alert's ring is, next to the ring. */
private const val TrackShade = 0.33f

/** The height of a digit in relation to the text size. */
private const val DigitHeight = 0.72f
private const val NumberWeight = 600

/** The listening mode symbols share their canvas: this part of it holds all of them. */
private const val GlyphInset = 0.09f

/**
 * The rings of the alerts, with thickness and size as measured in iPhone screenshots. [inset] is the room around the
 * ring in its picture, [number] the height of the level inside it, both relative.
 */
internal enum class AlertRing(
    val thickness: Float,
    val inset: Float,
    val number: Float?,
    val sizePx: Int,
    /** The empty part, or null for a shade of the ring's color. */
    val track: Color? = null,
) {
    /** 0.53 of the pill's height. */
    ConnectedPill(thickness = 0.106f, inset = 0.1f, number = null, sizePx = 96),

    /** 0.67 of the pill's height. */
    LowBatteryPill(thickness = 0.12f, inset = 0f, number = 0.34f, sizePx = 96),

    Banner(thickness = 0.078f, inset = 0f, number = 0.26f, sizePx = 180),

    /** The open case, as on Apple's own card: the bolt says where each AirPod is, and the level is below. */
    Case(thickness = 0.088f, inset = 0f, number = null, sizePx = 144, track = Color.White.copy(alpha = 0.18f)),

    /** The open case in a notification's picture, on a card that can be light or dark. */
    PlainCase(thickness = 0.1f, inset = 0f, number = null, sizePx = 184, track = Color.Gray.copy(alpha = 0.4f)),
}

/** The battery ring for the dark capsule and card. A number takes the place of the bolt. */
internal fun batteryRingBitmap(reading: BatteryReading, ring: AlertRing): Bitmap {
    val image = ImageBitmap(ring.sizePx, ring.sizePx)
    val size = Size(ring.sizePx.toFloat(), ring.sizePx.toFloat())
    val color = batteryRingColor(reading, dark = true)
    val track = ring.track ?: Color(color.red * TrackShade, color.green * TrackShade, color.blue * TrackShade)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, ComposeCanvas(image), size) {
        inset(ring.sizePx * ring.inset) {
            drawBatteryRing(reading, dark = true, ring.thickness, track, showBolt = ring.number == null)
        }
    }
    val bitmap = image.asAndroidBitmap()
    val height = ring.number
    if (height != null && !reading.isUnknown) {
        val text = reading.percent.toString()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            typeface = Typeface.create(Typeface.DEFAULT, NumberWeight, false)
            textSize = ring.sizePx * (1 - 2 * ring.inset) * height / DigitHeight
            textAlign = Paint.Align.CENTER
        }
        val bounds = Rect().also { paint.getTextBounds(text, 0, text.length, it) }
        val center = ring.sizePx / 2f
        Canvas(bitmap).drawText(text, center, center - bounds.exactCenterY(), paint)
    }
    return bitmap
}

/**
 * The room above and below a pill's picture or symbol, relative to its slot, for the proportion to the ring measured in
 * iPhone screenshots: 0.87 of the ring's height, and 0.74 of the larger ring of low battery.
 */
internal const val PillPicturePadding = 0.15f
internal const val LowBatteryPicturePadding = 0.13f

/**
 * Room left and right of a picture or symbol, relative to the bitmap's height. ColorOS fits a pill's bitmap to whole
 * pixels and cuts what is at its very edge: without the room, the right AirPod had a flat side.
 */
private const val SideMargin = 0.03f

/** The app's own symbol of a device, white, as high as a picture with the same [padding]. */
internal fun symbolBitmap(symbol: ImageVector, padding: Float, heightPx: Int = 144): Bitmap {
    val paths = mutableListOf<Pair<Path, Float>>()
    fun add(node: VectorNode) {
        when (node) {
            is VectorGroup -> node.forEach(::add)
            is VectorPath -> {
                val path = node.pathData.toPath().asAndroidPath()
                if (node.pathFillType == PathFillType.EvenOdd) path.fillType = Path.FillType.EVEN_ODD
                paths += path to node.fillAlpha
            }
        }
    }
    add(symbol.root)
    // What is drawn, without the margins of the symbol's own frame
    val bounds = RectF()
    paths.forEach { (path, _) -> bounds.union(RectF().also { path.computeBounds(it, true) }) }

    val pad = heightPx * padding
    val scale = (heightPx - 2 * pad) / bounds.height()
    val margin = ceil(heightPx * SideMargin).toInt()
    val out = createBitmap(ceil(bounds.width() * scale).toInt().coerceAtLeast(1) + 2 * margin, heightPx)
    val canvas = Canvas(out).apply {
        translate(margin.toFloat(), pad)
        scale(scale, scale)
        translate(-bounds.left, -bounds.top)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = White }
    paths.forEach { (path, alpha) ->
        paint.alpha = (alpha * 255).toInt()
        canvas.drawPath(path, paint)
    }
    return out
}

@get:DrawableRes
internal val ListeningMode.glyph: Int
    get() = when (this) {
        // Off has Apple's symbol for noise cancellation too, on purpose
        ListeningMode.Off, ListeningMode.NoiseCancellation -> R.drawable.lpui_ic_noise_cancellation
        ListeningMode.Transparency -> R.drawable.lpui_ic_transparency
        ListeningMode.Adaptive -> R.drawable.lpui_ic_adaptive
    }

/** A listening mode symbol, blue for the active mode. */
internal fun modeBitmap(context: Context, mode: ListeningMode, active: Boolean, white: Boolean = false, sizePx: Int = 96): Bitmap {
    val source = BitmapFactory.decodeResource(context.resources, mode.glyph)
    val crop = (source.width * GlyphInset).toInt()
    val out = createBitmap(sizePx, sizePx)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(if (white) White else if (active) AccentBlue else IdleWhite, PorterDuff.Mode.SRC_IN)
    }
    Canvas(out).drawBitmap(
        source,
        Rect(crop, crop, source.width - crop, source.height - crop),
        RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
        paint,
    )
    return out
}

/** A listening mode symbol for the pill: white, as high as the pictures there, in the middle of the ring's place. */
internal fun modePillBitmap(context: Context, mode: ListeningMode, sizePx: Int = 96): Bitmap {
    val source = modeBitmap(context, mode, active = false, white = true, sizePx = 256)
    val bounds = source.drawnBounds()
    val height = sizePx * (1 - 2 * PillPicturePadding)
    val width = height * bounds.width() / bounds.height()
    val place = RectF((sizePx - width) / 2, (sizePx - height) / 2, (sizePx + width) / 2, (sizePx + height) / 2)
    val out = createBitmap(sizePx, sizePx)
    Canvas(out).drawBitmap(source, bounds, place, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    return out
}

/** The part that isn't transparent, or everything if all of it is. */
private fun Bitmap.drawnBounds(): Rect {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    var left = width
    var top = height
    var right = 0
    var bottom = 0
    pixels.forEachIndexed { index, pixel ->
        if (pixel ushr 24 > 12) {
            val x = index % width
            val y = index / width
            left = minOf(left, x)
            top = minOf(top, y)
            right = maxOf(right, x + 1)
            bottom = maxOf(bottom, y + 1)
        }
    }
    return if (right > left) Rect(left, top, right, bottom) else Rect(0, 0, width, height)
}

/** [resId] without its transparent margins, [heightPx] high. */
internal fun trimmedBitmap(context: Context, @DrawableRes resId: Int, heightPx: Int = 144, padding: Float = 0.07f): Bitmap {
    val source = BitmapFactory.decodeResource(context.resources, resId)
    val bounds = source.drawnBounds()
    val pad = heightPx * padding
    val height = heightPx - 2 * pad
    val width = height * bounds.width() / bounds.height()
    val margin = ceil(heightPx * SideMargin).toInt()
    val out = createBitmap(ceil(width).toInt().coerceAtLeast(1) + 2 * margin, heightPx)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    Canvas(out).drawBitmap(source, bounds, RectF(margin.toFloat(), pad, margin + width, pad + height), paint)
    return out
}

internal fun undoBitmap(context: Context, color: Int = AccentBlue, sizePx: Int = 96, inset: Float = 0.06f): Bitmap {
    val out = createBitmap(sizePx, sizePx)
    drawUndo(context, Canvas(out), color, sizePx, inset)
    return out
}

/** White on a blue disc, for the capsule. */
internal fun undoBadgeBitmap(context: Context, sizePx: Int = 96): Bitmap {
    val out = createBitmap(sizePx, sizePx)
    val canvas = Canvas(out)
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx * 0.46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = UndoBlue })
    drawUndo(context, canvas, White, sizePx, 0.22f)
    return out
}

private fun drawUndo(context: Context, canvas: Canvas, color: Int, sizePx: Int, inset: Float) {
    val drawable = ContextCompat.getDrawable(context, R.drawable.lpui_ic_undo)?.mutate() ?: return
    val pad = (sizePx * inset).toInt()
    drawable.setBounds(pad, pad, sizePx - pad, sizePx - pad)
    drawable.setTint(color)
    drawable.draw(canvas)
}
