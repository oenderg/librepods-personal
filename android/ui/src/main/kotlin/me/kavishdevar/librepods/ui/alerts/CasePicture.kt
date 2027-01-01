package me.kavishdevar.librepods.ui.alerts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.isUnknown

private const val ColumnWidth = 210
private const val PictureHeight = 150
private const val RingSize = 184
private const val RingTop = 172
private const val Height = RingTop + RingSize + 4

/** Behind the white AirPods and case, which would fade into a light card. */
private const val ShadowColor = 0x66000000
private const val ShadowRadius = 7f

/**
 * The open case on a phone without Fluid Cloud, as the notification's large picture: each part over its ring, as on
 * Apple's card. The notification doesn't know whether its card is light or dark, so nothing in it depends on that.
 */
internal fun casePictureBitmap(context: Context, alert: LiveAlert.CaseOpen): Bitmap {
    val columns = alert.levels().map { (part, reading) ->
        val picture = when (part) {
            CasePart.Left -> alert.device.left
            CasePart.Right -> alert.device.right
            CasePart.AirPods -> alert.device.pods
            CasePart.Case -> alert.device.case ?: alert.device.pods
        }
        trimmedBitmap(context, picture, padding = 0f) to reading
    }
    val out = createBitmap(ColumnWidth * columns.size, Height)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(ShadowRadius, BlurMaskFilter.Blur.NORMAL) }
    columns.forEachIndexed { index, (picture, reading) ->
        val center = ColumnWidth * (index + 0.5f)
        // As wide as the column at most, for the pair
        val scale = minOf(PictureHeight.toFloat() / picture.height, (ColumnWidth - 2 * ShadowRadius) / picture.width)
        val width = picture.width * scale
        val height = picture.height * scale
        val top = (PictureHeight - height) / 2 + ShadowRadius
        val place = RectF(center - width / 2, top, center + width / 2, top + height)

        val scaled = Bitmap.createScaledBitmap(picture, width.toInt().coerceAtLeast(1), height.toInt().coerceAtLeast(1), true)
        val offset = IntArray(2)
        val silhouette = scaled.extractAlpha(shadow, offset)
        canvas.drawBitmap(silhouette, place.left + offset[0], place.top + offset[1], Paint().apply { color = ShadowColor })
        canvas.drawBitmap(scaled, place.left, place.top, paint)

        // Unknown is the empty ring
        val ring = batteryRingBitmap(reading?.takeUnless { it.isUnknown } ?: BatteryReading(0), AlertRing.PlainCase)
        val left = center - RingSize / 2f
        canvas.drawBitmap(ring, null, RectF(left, RingTop.toFloat(), left + RingSize, (RingTop + RingSize).toFloat()), paint)
    }
    return out
}
