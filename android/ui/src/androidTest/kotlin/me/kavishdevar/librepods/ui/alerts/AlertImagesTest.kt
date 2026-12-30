package me.kavishdevar.librepods.ui.alerts

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.LpDeviceIcons
import org.junit.Assert.assertTrue
import org.junit.Test

/** ColorOS cuts what is at the very edge of a pill's bitmap. */
class AlertImagesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val paddings = listOf(PillPicturePadding, LowBatteryPicturePadding)

    private fun assertClearOfEdges(bitmap: Bitmap, name: String) {
        val drawn = (0 until bitmap.width).any { x -> (0 until bitmap.height).any { y -> bitmap.getPixel(x, y) ushr 24 > 0 } }
        assertTrue("$name is empty", drawn)
        val edge = (0 until bitmap.width).flatMap { listOf(it to 0, it to bitmap.height - 1) } +
            (0 until bitmap.height).flatMap { listOf(0 to it, bitmap.width - 1 to it) }
        assertTrue("$name touches its edge", edge.all { (x, y) -> bitmap.getPixel(x, y) ushr 24 == 0 })
    }

    @Test
    fun picturesStayClearOfTheEdges() {
        paddings.forEach { padding ->
            ListeningMode.entries.forEach {
                assertClearOfEdges(trimmedBitmap(context, it.glyph, padding = padding), "picture ${it.name} $padding")
            }
        }
    }

    @Test
    fun symbolsStayClearOfTheEdges() {
        val symbols = listOf(LpDeviceIcons.AirPodsProPair, LpDeviceIcons.AirPodsPro3CaseFill, LpDeviceIcons.AirPodsMax)
        paddings.forEach { padding ->
            symbols.forEach { assertClearOfEdges(symbolBitmap(it, padding), "symbol ${it.name} $padding") }
        }
    }

    @Test
    fun modeSymbolsStayClearOfTheEdges() {
        ListeningMode.entries.forEach { assertClearOfEdges(modePillBitmap(context, it), "mode ${it.name}") }
    }
}
