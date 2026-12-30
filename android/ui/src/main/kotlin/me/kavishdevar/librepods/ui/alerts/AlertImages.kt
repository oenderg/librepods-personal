package me.kavishdevar.librepods.ui.alerts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.R
import me.kavishdevar.librepods.ui.drawBatteryRing
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

/* The pictures of the alerts, drawn as bitmaps because they're shown by the system. */

private const val AccentBlue = 0xFF3898FF.toInt()
private const val IdleWhite = 0xCCFFFFFF.toInt()
private const val White = 0xFFFFFFFF.toInt()
private const val UndoBlue = 0xFF0A84FF.toInt()

/** The listening mode symbols share their canvas: this part of it holds all of them. */
private const val GlyphInset = 0.09f

/** The pages' battery ring, on the dark capsule and card. */
internal fun batteryRingBitmap(reading: BatteryReading, sizePx: Int = 144, padding: Float = 0f): Bitmap {
    val image = ImageBitmap(sizePx, sizePx)
    val size = Size(sizePx.toFloat(), sizePx.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, ComposeCanvas(image), size) {
        inset(sizePx * padding) { drawBatteryRing(reading, dark = true) }
    }
    return image.asAndroidBitmap()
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

/** [resId] without its transparent margins, [heightPx] high. */
internal fun trimmedBitmap(context: Context, @DrawableRes resId: Int, heightPx: Int = 144, padding: Float = 0.07f): Bitmap {
    val source = BitmapFactory.decodeResource(context.resources, resId)
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    var left = source.width
    var top = source.height
    var right = 0
    var bottom = 0
    pixels.forEachIndexed { index, pixel ->
        if (pixel ushr 24 > 12) {
            val x = index % source.width
            val y = index / source.width
            left = minOf(left, x)
            top = minOf(top, y)
            right = maxOf(right, x + 1)
            bottom = maxOf(bottom, y + 1)
        }
    }
    val bounds = if (right > left) Rect(left, top, right, bottom) else Rect(0, 0, source.width, source.height)
    val pad = heightPx * padding
    val height = heightPx - 2 * pad
    val width = (height * bounds.width() / bounds.height()).toInt().coerceAtLeast(1)
    val out = createBitmap(width, heightPx)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    Canvas(out).drawBitmap(source, bounds, RectF(0f, pad, width.toFloat(), pad + height), paint)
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
