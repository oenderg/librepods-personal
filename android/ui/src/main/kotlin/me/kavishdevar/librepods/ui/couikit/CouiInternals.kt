/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Small COUI-Kit internals (https://github.com/ItosEO/COUI-Kit, v17.0.2) that this package
 * needs: PointerEvents.kt, the capsule shadow from CouiNavigationBarDefaults.kt and the drag
 * takeover from CouiTouchInput.kt.
 */
package me.kavishdevar.librepods.ui.couikit

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import com.itos.coui.effect.CouiFloatingShadow
import com.itos.coui.motion.CouiTouchMotion

// Compose 合成的 CANCEL 没有平台事件, 且将上一帧原地转为已消费的抬手。
internal fun PointerEvent.isCouiTouchCancelled(): Boolean =
    motionEvent == null && changes.any { it.previousPressed } && changes.all {
        !it.pressed && (!it.previousPressed ||
            (it.isConsumed && it.uptimeMillis == it.previousUptimeMillis &&
                it.position == it.previousPosition))
    }

/**
 * Takes over a drag once it passes the touch slop, so parent scrolling and item clicks are cancelled.
 * Place it right after the public couiTouchMotion, which only observes; upstream does both in one node.
 */
internal fun Modifier.consumeDrag(motion: CouiTouchMotion, enabled: Boolean): Modifier =
    pointerInput(motion, enabled) {
        if (!enabled) return@pointerInput
        awaitPointerEventScope {
            var active: PointerId? = null
            var origin = Offset.Zero
            var ownsDrag = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.isCouiTouchCancelled()) {
                    active = null
                    ownsDrag = false
                    continue
                }
                val coordinates = motion.coordinates?.takeIf { it.isAttached } ?: continue
                val newPointer = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                val oldPointer = event.changes.firstOrNull { it.id == active }
                val heldPointer = if (oldPointer?.pressed == false) event.changes.firstOrNull { it.pressed } else null
                val pointer = newPointer ?: heldPointer ?: oldPointer ?: continue
                // The node itself is scaled and moved by the press motion, so measure in window space.
                val position = coordinates.localToWindow(pointer.position)
                if (active == null) {
                    origin = position
                    ownsDrag = false
                } else if (pointer.id != active && oldPointer != null) {
                    origin += position - coordinates.localToWindow(oldPointer.position)
                }
                if (pointer.pressed &&
                    (ownsDrag || (position - origin).getDistance() > viewConfiguration.touchSlop)
                ) {
                    ownsDrag = true
                    event.changes.forEach { change ->
                        if (change.pressed && change.position != change.previousPosition) change.consume()
                    }
                }
                active = if (pointer.pressed) pointer.id else null
            }
        }
    }

internal fun capsuleShadow(
    dark: Boolean,
    density: Float,
    contour: Boolean,
    lightColor: Color,
): CouiFloatingShadow {
    fun pixelOffset(dp: Float) = (dp * density).toInt().toFloat()
    fun pixelSize(dp: Float): Float {
        val px = dp * density
        return (if (px >= 0f) px + 0.5f else px - 0.5f).toInt().toFloat()
    }
    return CouiFloatingShadow(
        elevation = pixelSize(if (contour) 24f else 350f),
        color = when {
            contour -> Color(0x2D000000)
            dark -> Color(0x78000000)
            else -> Color(0x28000000)
        },
        lightY = pixelSize(if (contour) -320f else -160f),
        lightZ = if (contour) 0f else pixelSize(10000f),
        lightRadius = pixelSize(if (contour) 1600f else 2000f),
        causticColor = lightColor.copy(alpha = 0x42 / 255f),
        layout = Rect(0f, 0f, 0f, pixelOffset(4.9f)),
        sdf = pixelOffset(10.4f),
        smoothCorner = true,
    )
}
