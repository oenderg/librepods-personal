package me.kavishdevar.librepods.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.graphics.path.PathSegment
import androidx.graphics.path.iterator

private const val ROUNDED_FONT_ASSET = "fonts/material_symbols_rounded.ttf"

internal object MaterialSymbols {
    // Official Google Fonts Material Symbols Unicode codepoints
    const val Devices = 0xE326
    const val Headphones = 0xF01F
    const val Settings = 0xE8B8
    const val ArrowBack = 0xE5C4
    const val ChevronRight = 0xE5CC
    const val Search = 0xE8B6
    const val UnfoldMore = 0xE5D7
    const val LightMode = 0xE518
    const val DarkMode = 0xE51C
    const val VolumeUp = 0xE050
    const val Hearing = 0xE023
    const val TouchApp = 0xE913
    const val AccessibilityNew = 0xE92C
    const val BatteryChargingFull = 0xE1A3
    const val FrontHand = 0xE769
    const val GraphicEq = 0xE1B8
    const val Favorite = 0xE87E
    const val Bluetooth = 0xE1A7
    const val BluetoothSearching = 0xE60F
    const val Palette = 0xE40A
    const val Layers = 0xE53B
    const val Info = 0xE88E
    const val Check = 0xE668
    const val Bolt = 0xEA0B
    const val PlayArrow = 0xE037

    // Fixed variable-font axes; only the fill changes (selected tabs)
    private const val Weight = 400
    private const val Grade = 0
    private const val OpticalSize = 24

    private val typefaceCache = LruCache<Int, Typeface>(2)
    private val vectorCache = LruCache<String, ImageVector>(512)

    private fun getTypeface(context: Context, fill: Int): Typeface {
        typefaceCache.get(fill)?.let { return it }
        val settings = "'FILL' $fill, 'wght' $Weight, 'GRAD' $Grade, 'opsz' $OpticalSize"
        val tf = Typeface.Builder(context.applicationContext.assets, ROUNDED_FONT_ASSET)
            .setFontVariationSettings(settings)
            .build()
        typefaceCache.put(fill, tf)
        return tf
    }

    @Composable
    fun vector(
        codepoint: Int,
        filled: Boolean = false,
    ): ImageVector {
        val context = LocalContext.current
        val fill = if (filled) 1 else 0
        return remember(codepoint, fill) { buildVector(context, codepoint, fill) }
    }

    private fun buildVector(context: Context, codepoint: Int, fill: Int): ImageVector {
        val key = "${codepoint.toString(16)}:$fill"
        vectorCache.get(key)?.let { return it }

        val tf = getTypeface(context, fill)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = 24f
        }
        val glyphStr = String(Character.toChars(codepoint))
        val androidPath = Path()
        // Material Symbols unitsPerEm = 960 with glyph grid in y=[0..960], so baseline = 24f centers 0..24 exactly.
        paint.getTextPath(glyphStr, 0, glyphStr.length, 0f, 24f, androidPath)

        val pb = PathBuilder()
        val iter = androidPath.iterator()
        val pts = FloatArray(8)
        while (iter.hasNext()) {
            when (iter.next(pts, 0)) {
                PathSegment.Type.Move -> pb.moveTo(pts[0], pts[1])
                PathSegment.Type.Line -> pb.lineTo(pts[2], pts[3])
                PathSegment.Type.Quadratic -> pb.quadTo(pts[2], pts[3], pts[4], pts[5])
                PathSegment.Type.Conic -> pb.quadTo(pts[2], pts[3], pts[4], pts[5])
                PathSegment.Type.Cubic -> pb.curveTo(pts[2], pts[3], pts[4], pts[5], pts[6], pts[7])
                PathSegment.Type.Close -> pb.close()
                else -> Unit
            }
        }

        val vec = ImageVector.Builder(
            name = "MS_$key",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = pb.nodes,
            pathFillType = PathFillType.NonZero,
            fill = SolidColor(Color.Black),
        ).build()

        vectorCache.put(key, vec)
        return vec
    }
}
