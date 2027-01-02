/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * LibrePods addition to COUI-Kit v17.0.1 (https://github.com/ItosEO/COUI-Kit), segmentbutton/ package.
 * Never part of an upstream release: this is the only maintained copy.
 */
package me.kavishdevar.librepods.ui.couikit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.segmentbutton.CouiSegmentedControlDefaults
import com.itos.coui.shape.CouiShape
import com.itos.coui.theme.CouiTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** Same as COUI-Kit's internal CouiSegmentedControlDefaults.padding. */
private val SegmentPadding = 4.dp

private fun lerpF(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

/**
 * Variant A — Apple / Official LibrePods expanding Adaptive Track built on native COUI-Kit springs,
 * touch deformation, press motion, and indicator rendering.
 *
 * - Unified critically-damped CouiSpring (minimumChange = 0.001f) drives linear slot interpolation
 *   and GPU sub-pixel icon/label translation at 120Hz (zero per-frame re-layout jitter).
 * - Tapping only switches modes (never accidentally moves the Adaptive strength slider).
 * - Dragging from NC <-> Transparency across Adaptive stays in compact mode and never modifies
 *   your custom Adaptive strength; only grabbing the pill while already in Adaptive scrubs strength.
 */
@Composable
fun AdaptiveExpandingSegmentedControl(
    count: Int,
    adaptiveIndex: Int,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    adaptiveLevel: Float,
    onAdaptiveLevelChange: (Float) -> Unit,
    onModeHaptic: () -> Unit = {},
    onStepHaptic: () -> Unit = {},
    modifier: Modifier = Modifier,
    height: Dp = 58.dp,
    dark: Boolean = CouiTheme.isDark,
    containerColor: Color = CouiSegmentedControlDefaults.containerColor(dark),
    indicatorColor: Color = if (dark) Color(0xFF5C5C62) else Color(0xFFFDFDFD),
    subTrackColor: Color = if (dark) Color(0xFF2D2D31) else Color(0x14000000),
    enabled: Boolean = true,
    labelContent: (@Composable (index: Int, selected: Boolean, expanded: Boolean) -> Unit)? = null,
    iconContent: @Composable (index: Int, selected: Boolean) -> Unit,
) {
    require(count in 3..4 && adaptiveIndex in 0 until count && selectedIndex in 0 until count)
    val density = LocalDensity.current
    val paddingPx = with(density) { SegmentPadding.toPx() }
    val dotTint = if (dark) Color(0xCCFFFFFF) else Color(0x991C1C1E)
    val shape = remember { CouiShape(999.dp, 2f) }

    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentLevel by rememberUpdatedState(adaptiveLevel)
    val submitMode by rememberUpdatedState(onSelected)
    val submitLevel by rememberUpdatedState(onAdaptiveLevelChange)
    val modeHaptic by rememberUpdatedState(onModeHaptic)
    val stepHaptic by rememberUpdatedState(onStepHaptic)

    val touch = rememberCouiTouchMotion(true)
    val press = rememberCouiPressMotion()
    val indicatorPress = rememberCouiPressMotion()

    // CRITICAL: minimumChange = 0.001f for normalized [0..1] spring (default 1f snaps in 1 frame!)
    val expandSpring = remember {
        CouiSpring(if (selectedIndex == adaptiveIndex) 1f else 0f, minimumChange = 0.001f)
    }
    val centerSpring = remember { CouiSpring(0f, minimumChange = 0.5f) }
    val widthSpring = remember { CouiSpring(0f, minimumChange = 0.5f) }
    var initialized by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var isScrubbingAdaptive by remember { mutableStateOf(false) }
    var iconTracksPill by remember { mutableStateOf(selectedIndex == adaptiveIndex) }
    var lastHapticStep by remember { mutableIntStateOf((adaptiveLevel * 20f).roundToInt()) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var inputCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            expandSpring.cancelComplete()
            centerSpring.cancelComplete()
            widthSpring.cancelComplete()
        }
    }

    // Smooth linear interpolation of slot widths (exact formula from official LibrePods)
    fun slotBounds(totalWidth: Float, e: Float): Pair<FloatArray, FloatArray> {
        val inner = (totalWidth - paddingPx * 2f).coerceAtLeast(1f)
        val collapsedModeW = inner / count.toFloat()
        val expandedModeW = inner / 5f
        val modeW = lerpF(collapsedModeW, expandedModeW, e)
        val adaptiveW = lerpF(collapsedModeW, expandedModeW * 3f, e)
        val offW = if (count == 4) lerpF(collapsedModeW, 0f, e) else 0f

        val lefts = FloatArray(count)
        val widths = FloatArray(count)
        if (count == 4) {
            widths[0] = offW
            widths[1] = modeW
            widths[2] = adaptiveW
            widths[3] = (inner - offW - modeW - adaptiveW).coerceAtLeast(0f)
        } else {
            widths[0] = modeW
            widths[1] = adaptiveW
            widths[2] = (inner - modeW - adaptiveW).coerceAtLeast(0f)
        }
        var x = paddingPx
        for (i in 0 until count) {
            lefts[i] = x
            x += widths[i]
        }
        return lefts to widths
    }

    fun targetIndicator(totalWidth: Float, sel: Int, level: Float, expanded: Boolean): Pair<Float, Float> {
        val targetE = if (expanded) 1f else 0f
        val (lefts, widths) = slotBounds(totalWidth, targetE)
        val pillW = if (expanded && sel == adaptiveIndex) widths[count - 1] else widths[sel]
        val cx = if (expanded && sel == adaptiveIndex) {
            val minC = lefts[adaptiveIndex] + pillW / 2f
            val maxC = lefts[adaptiveIndex] + widths[adaptiveIndex] - pillW / 2f
            minC + (maxC - minC) * level.coerceIn(0f, 1f)
        } else {
            lefts[sel] + widths[sel] / 2f
        }
        return cx to pillW
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val totalHeightPx = with(density) { height.toPx() }
        val indicatorHeightPx = (totalHeightPx - paddingPx * 2f).coerceAtLeast(1f)
        val iconBoxDp = 44.dp
        val iconBoxPx = with(density) { iconBoxDp.toPx() }
        // Grows with the font, or a long word is cut off; hardly beyond a mode's share of the width
        val slotDp = with(density) { (totalWidthPx / count).toDp() }
        val labelBoxDp = (86.dp * density.fontScale).coerceIn(86.dp, maxOf(86.dp, slotDp + 12.dp))
        val labelBoxPx = with(density) { labelBoxDp.toPx() }

        LaunchedEffect(selectedIndex, totalWidthPx) {
            if (totalWidthPx <= 0f) return@LaunchedEffect
            val expanded = selectedIndex == adaptiveIndex
            val targetE = if (expanded) 1f else 0f
            val (targetCx, targetW) = targetIndicator(totalWidthPx, selectedIndex, currentLevel, expanded)
            if (!initialized) {
                expandSpring.snapTo(targetE)
                centerSpring.snapTo(targetCx)
                widthSpring.snapTo(targetW)
                iconTracksPill = expanded
                initialized = true
            } else if (!isDragging) {
                // Keep the Adaptive icon anchored to its own sub-track position while the pill glides
                // in from NC/Transparency (or out to NC/Transparency), so it never jumps across modes.
                iconTracksPill = false
                expandSpring.animateTo(targetE, response = 0.36f, bounce = 0f)
                centerSpring.animateTo(targetCx, response = 0.36f, bounce = 0f)
                widthSpring.animateTo(targetW, response = 0.36f, bounce = 0f)
            }
        }

        LaunchedEffect(adaptiveLevel, totalWidthPx) {
            if (!initialized || isDragging || currentSelected != adaptiveIndex || totalWidthPx <= 0f) return@LaunchedEffect
            iconTracksPill = true
            val (targetCx, targetW) = targetIndicator(totalWidthPx, adaptiveIndex, adaptiveLevel, expanded = true)
            val (expLefts, expWidths) = slotBounds(totalWidthPx, 1f)
            val modeW = expWidths[count - 1]
            val minC = expLefts[adaptiveIndex] + modeW / 2f
            val maxC = expLefts[adaptiveIndex] + expWidths[adaptiveIndex] - modeW / 2f
            centerSpring.animateTo(targetCx, response = 0.30f, bounce = 0f, onFrame = { curX ->
                val frac = if (maxC > minC) ((curX - minC) / (maxC - minC)).coerceIn(0f, 1f) else adaptiveLevel
                val step = (frac * 20f).roundToInt()
                if (step != lastHapticStep) {
                    lastHapticStep = step
                    stepHaptic()
                }
            })
            widthSpring.animateTo(targetW, response = 0.36f, bounce = 0f)
        }

        val e = expandSpring.value.coerceIn(0f, 1f)
        val (lefts, widths) = slotBounds(totalWidthPx, e)
        val livePillW = if (initialized) widthSpring.value.coerceAtLeast(1f) else widths[selectedIndex]
        val livePillCx = if (initialized) centerSpring.value else (lefts[selectedIndex] + widths[selectedIndex] / 2f)
        val clampedCx = livePillCx.coerceIn(paddingPx + livePillW / 2f, totalWidthPx - paddingPx - livePillW / 2f)
        val indScale = indicatorPress.scale.value
        val drawPillW = livePillW * indScale
        val drawPillH = indicatorHeightPx * indScale
        val pillRect = Rect(
            left = (clampedCx - drawPillW / 2f).coerceAtLeast(paddingPx),
            top = totalHeightPx / 2f - drawPillH / 2f,
            right = (clampedCx + drawPillW / 2f).coerceAtMost(totalWidthPx - paddingPx),
            bottom = totalHeightPx / 2f + drawPillH / 2f,
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .onSizeChanged { bounds = it }
                    .graphicsLayer {
                        translationX = touch.translationX.value
                        translationY = touch.translationY.value
                        scaleX = touch.scaleX.value + press.scale.value - 1f
                        scaleY = touch.scaleY.value + press.scale.value - 1f
                    }
                    .clip(shape)
                    .onGloballyPositioned { inputCoords = it }
                    .pointerInput(totalWidthPx, count, adaptiveIndex, enabled) {
                        if (!enabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val coords = inputCoords?.takeIf { it.isAttached } ?: return@awaitEachGesture
                            val startWin = coords.localToWindow(down.position)
                            touch.begin(startWin, bounds)
                            press.press(bounds)

                            val downX = down.position.x
                            val (downLefts, downWidths) = slotBounds(totalWidthPx, expandSpring.value.coerceIn(0f, 1f))
                            val downSlot = (0 until count).firstOrNull { i ->
                                downWidths[i] > 2f && downX >= downLefts[i] && downX <= downLefts[i] + downWidths[i]
                            } ?: currentSelected

                            val startedOnPill = downX >= centerSpring.value - widthSpring.value / 2f - 16f &&
                                downX <= centerSpring.value + widthSpring.value / 2f + 16f
                            val startedOnSelected = downSlot == currentSelected || startedOnPill
                            // ONLY scrub Adaptive strength if Adaptive was ALREADY active when finger went down!
                            var scrubbingAdaptive = currentSelected == adaptiveIndex && startedOnSelected

                            if (startedOnSelected) {
                                indicatorPress.press(
                                    IntSize(widthSpring.value.roundToInt().coerceAtLeast(1), indicatorHeightPx.roundToInt()),
                                )
                            }

                            var ownsDrag = false
                            var movedPastSlop = false
                            var activeMode = currentSelected
                            var activeLevel = currentLevel
                            val tracker = CouiVelocityTracker(down.uptimeMillis)
                            try {
                                tracker.add(down, coords)
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.isCouiTouchCancelled() || event.changes.size != 1) break
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!coords.isAttached) break
                                    val winPos = coords.localToWindow(change.position)
                                    val delta = winPos - startWin
                                    if (change.isConsumed) break

                                    if (!ownsDrag) {
                                        if (abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) > abs(delta.x)) break
                                        if (abs(delta.x) > viewConfiguration.touchSlop) {
                                            movedPastSlop = true
                                            if (startedOnSelected) {
                                                ownsDrag = true
                                                isDragging = true
                                                isScrubbingAdaptive = scrubbingAdaptive
                                                if (!scrubbingAdaptive) iconTracksPill = false
                                            }
                                        }
                                    }

                                    if (ownsDrag) {
                                        change.consume()
                                    } else {
                                        val pass = if (change.pressed) PointerEventPass.Final else PointerEventPass.Main
                                        if (awaitPointerEvent(pass).changes.any { it.id == down.id && it.isConsumed }) break
                                    }

                                    tracker.add(change, coords)
                                    if (change.pressed) touch.move(winPos)

                                    if (ownsDrag && change.pressed) {
                                        val fingerX = change.position.x.coerceIn(paddingPx, totalWidthPx - paddingPx)

                                        if (scrubbingAdaptive) {
                                            // Scrubbing inside expanded Adaptive sub-track
                                            val (expLefts, expWidths) = slotBounds(totalWidthPx, 1f)
                                            val hitSlot = (0 until count).firstOrNull { i ->
                                                expWidths[i] > 2f && fingerX >= expLefts[i] && fingerX < expLefts[i] + expWidths[i]
                                            } ?: if (fingerX <= paddingPx) 0 else count - 1

                                            if (hitSlot != adaptiveIndex) {
                                                // Exited Adaptive into Transparency or ANC -> stop scrubbing & collapse!
                                                scrubbingAdaptive = false
                                                isScrubbingAdaptive = false
                                                iconTracksPill = false
                                                activeMode = hitSlot
                                                modeHaptic()
                                                submitMode(hitSlot)
                                                expandSpring.animateTo(0f, response = 0.36f, bounce = 0f)
                                                val (tCx, tW) = targetIndicator(totalWidthPx, hitSlot, activeLevel, expanded = false)
                                                centerSpring.animateTo(tCx, response = 0.36f, bounce = 0f)
                                                widthSpring.animateTo(tW, response = 0.36f, bounce = 0f)
                                            } else {
                                                val modeW = expWidths[count - 1]
                                                val minC = expLefts[adaptiveIndex] + modeW / 2f
                                                val maxC = expLefts[adaptiveIndex] + expWidths[adaptiveIndex] - modeW / 2f
                                                val clampedFinger = fingerX.coerceIn(minC, maxC)
                                                centerSpring.animateTo(clampedFinger, response = 0.10f, bounce = 0f)
                                                val nextLevel = if (maxC > minC) ((clampedFinger - minC) / (maxC - minC)).coerceIn(0f, 1f) else 0.5f
                                                activeLevel = nextLevel
                                                submitLevel(nextLevel)
                                                val step = (nextLevel * 20f).roundToInt()
                                                if (step != lastHapticStep) {
                                                    lastHapticStep = step
                                                    stepHaptic()
                                                }
                                            }
                                        } else {
                                            // Pure mode-switching drag (e.g. NC -> Transparency across Adaptive):
                                            // stays in compact mode and NEVER modifies adaptiveLevel!
                                            val (compactLefts, compactWidths) = slotBounds(totalWidthPx, 0f)
                                            val hitSlot = (0 until count).firstOrNull { i ->
                                                compactWidths[i] > 2f && fingerX >= compactLefts[i] && fingerX < compactLefts[i] + compactWidths[i]
                                            } ?: if (fingerX <= paddingPx) 0 else count - 1

                                            if (hitSlot != activeMode) {
                                                activeMode = hitSlot
                                                modeHaptic()
                                                submitMode(hitSlot)
                                                val (tCx, tW) = targetIndicator(totalWidthPx, hitSlot, activeLevel, expanded = false)
                                                centerSpring.animateTo(tCx, response = 0.34f, bounce = 0f)
                                                widthSpring.animateTo(tW, response = 0.34f, bounce = 0f)
                                            }
                                        }
                                    }

                                    if (!change.pressed) {
                                        if (!movedPastSlop) {
                                            val (curLefts, curWidths) = slotBounds(totalWidthPx, expandSpring.value.coerceIn(0f, 1f))
                                            val tapX = change.position.x
                                            val tapSlot = (0 until count).firstOrNull { i ->
                                                curWidths[i] > 2f && tapX >= curLefts[i] && tapX <= curLefts[i] + curWidths[i]
                                            }
                                            if (tapSlot != null) {
                                                if (tapSlot != currentSelected) {
                                                    activeMode = tapSlot
                                                    modeHaptic()
                                                    submitMode(tapSlot)
                                                } else if (tapSlot == adaptiveIndex) {
                                                    // Tap inside expanded Adaptive track -> jump smoothly to tapped location!
                                                    val (expLefts, expWidths) = slotBounds(totalWidthPx, 1f)
                                                    val modeW = expWidths[count - 1]
                                                    val minC = expLefts[adaptiveIndex] + modeW / 2f
                                                    val maxC = expLefts[adaptiveIndex] + expWidths[adaptiveIndex] - modeW / 2f
                                                    val nextLevel = if (maxC > minC) ((tapX - minC) / (maxC - minC)).coerceIn(0f, 1f) else 0.5f
                                                    activeLevel = nextLevel
                                                    submitLevel(nextLevel)
                                                }
                                            }
                                        }
                                        touch.release(tracker.releaseVelocity())
                                        change.consume()
                                        break
                                    }
                                }
                            } finally {
                                tracker.recycle()
                                isDragging = false
                                isScrubbingAdaptive = false
                                press.release()
                                indicatorPress.release()
                                touch.release(Offset.Zero)
                                if (movedPastSlop) {
                                    val finalExpanded = activeMode == adaptiveIndex
                                    val (finalCx, finalW) = targetIndicator(totalWidthPx, activeMode, activeLevel, expanded = finalExpanded)
                                    expandSpring.animateTo(if (finalExpanded) 1f else 0f, response = 0.36f, bounce = 0f)
                                    centerSpring.animateTo(finalCx, response = 0.36f, bounce = 0f)
                                    widthSpring.animateTo(finalW, response = 0.36f, bounce = 0f)
                                }
                            }
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val outerPath = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@Canvas)) }
                    clipPath(outerPath) {
                        drawRect(containerColor)

                        // Inner expanded Adaptive sub-track (smoothly morphs outward with expandSpring)
                        if (e > 0.005f) {
                            val subLeft = lefts[adaptiveIndex]
                            val subW = widths[adaptiveIndex]
                            val subRect = Rect(subLeft, paddingPx, subLeft + subW, size.height - paddingPx)
                            val subCorner = CornerRadius(subRect.height / 2f)
                            drawRoundRect(
                                color = subTrackColor.copy(alpha = subTrackColor.alpha * e),
                                topLeft = subRect.topLeft,
                                size = subRect.size,
                                cornerRadius = subCorner,
                            )
                            val dotAlpha = ((e - 0.25f) / 0.75f).coerceIn(0f, 1f)
                            if (dotAlpha > 0.01f) {
                                // Clip out the sliding pill so the dotted/solid circles NEVER show through it
                                val pillMask = Path().apply {
                                    addOutline(shape.createOutline(pillRect.size, layoutDirection, this@Canvas))
                                    translate(pillRect.topLeft)
                                }
                                clipPath(pillMask, ClipOp.Difference) {
                                    val dotRadius = 7.dp.toPx()
                                    val modeW = widths[count - 1]
                                    val dotInset = (modeW / 2f).coerceAtLeast(18.dp.toPx())
                                    val cy = size.height / 2f
                                    val strokePx = 1.6.dp.toPx()
                                    drawCircle(
                                        color = dotTint.copy(alpha = dotTint.alpha * dotAlpha),
                                        radius = dotRadius,
                                        center = Offset(subRect.left + dotInset, cy),
                                        style = Stroke(
                                            width = strokePx,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.4.dp.toPx(), 2.4.dp.toPx()), 0f),
                                        ),
                                    )
                                    drawCircle(
                                        color = dotTint.copy(alpha = dotTint.alpha * dotAlpha),
                                        radius = dotRadius,
                                        center = Offset(subRect.right - dotInset, cy),
                                        style = Stroke(width = strokePx),
                                    )
                                }
                            }
                        }

                        drawCouiPillIndicator(
                            rect = pillRect,
                            containerHeight = size.height,
                            shape = shape,
                            dark = dark,
                            color = indicatorColor,
                        )
                    }
                }

                // All icons positioned with sub-pixel GPU graphicsLayer (zero per-frame re-layout!)
                val subPillW = widths[count - 1]
                val subMinC = lefts[adaptiveIndex] + subPillW / 2f
                val subMaxC = (lefts[adaptiveIndex] + widths[adaptiveIndex] - subPillW / 2f).coerceAtLeast(subMinC)
                val adaptiveLevelCenter = subMinC + (subMaxC - subMinC) * adaptiveLevel.coerceIn(0f, 1f)
                if (!iconTracksPill && selectedIndex == adaptiveIndex && !isDragging && e > 0.95f && abs(clampedCx - adaptiveLevelCenter) < 2f) {
                    iconTracksPill = true
                }
                for (i in 0 until count) {
                    val isAdaptiveIcon = i == adaptiveIndex
                    val centerX = when {
                        isAdaptiveIcon && selectedIndex == adaptiveIndex && (isScrubbingAdaptive || iconTracksPill) -> clampedCx
                        isAdaptiveIcon && e > 0.005f -> adaptiveLevelCenter
                        else -> lefts[i] + widths[i] / 2f
                    }
                    val iconAlpha = if (count == 4 && i == 0) (1f - e).coerceIn(0f, 1f) else 1f
                    if (iconAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .width(iconBoxDp)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    translationX = centerX - iconBoxPx / 2f
                                    alpha = iconAlpha
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            iconContent(i, i == selectedIndex)
                        }
                    }
                }
            }

            // Optional labels underneath synced to the EXACT same 120Hz expandSpring via GPU translationX
            if (labelContent != null) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 30.dp),
                ) {
                    for (i in 0 until count) {
                        val labelAlpha = if (count == 4 && i == 0) (1f - e).coerceIn(0f, 1f) else 1f
                        if (labelAlpha > 0.01f) {
                            val centerX = lefts[i] + widths[i] / 2f
                            Box(
                                modifier = Modifier
                                    .width(labelBoxDp)
                                    .graphicsLayer {
                                        translationX = (centerX - labelBoxPx / 2f)
                                            .coerceIn(0f, (totalWidthPx - labelBoxPx).coerceAtLeast(0f))
                                        alpha = labelAlpha
                                    },
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                labelContent(i, i == selectedIndex, e > 0.5f)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Variant B — Inline Fill-Slider Adaptive Pill ("Stretchy Sliders" style) built on native COUI-Kit
 * springs, touch deformation, press motion, and radial drop shadow.
 */
@Composable
fun AdaptiveFillPillSegmentedControl(
    count: Int,
    adaptiveIndex: Int,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    adaptiveLevel: Float,
    onAdaptiveLevelChange: (Float) -> Unit,
    onModeHaptic: () -> Unit = {},
    onStepHaptic: () -> Unit = {},
    modifier: Modifier = Modifier,
    height: Dp = 58.dp,
    dark: Boolean = CouiTheme.isDark,
    containerColor: Color = CouiSegmentedControlDefaults.containerColor(dark),
    indicatorColor: Color = if (dark) Color(0xFF5C5C62) else Color(0xFFFDFDFD),
    fillActiveColor: Color = indicatorColor,
    fillTrackColor: Color = if (dark) Color(0xFF2D2D31) else Color(0x14000000),
    enabled: Boolean = true,
    labelContent: (@Composable (index: Int, selected: Boolean) -> Unit)? = null,
    iconContent: @Composable (index: Int, selected: Boolean, onFilledSide: Boolean) -> Unit,
) {
    require(count in 3..4 && adaptiveIndex in 0 until count && selectedIndex in 0 until count)
    val density = LocalDensity.current
    val paddingPx = with(density) { SegmentPadding.toPx() }
    val shape = remember { CouiShape(999.dp, 2f) }

    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentLevel by rememberUpdatedState(adaptiveLevel)
    val submitMode by rememberUpdatedState(onSelected)
    val submitLevel by rememberUpdatedState(onAdaptiveLevelChange)
    val modeHaptic by rememberUpdatedState(onModeHaptic)
    val stepHaptic by rememberUpdatedState(onStepHaptic)

    val touch = rememberCouiTouchMotion(true)
    val press = rememberCouiPressMotion()
    val indicatorPress = rememberCouiPressMotion()

    // CRITICAL: minimumChange = 0.001f for normalized [0..1] springs!
    val expandSpring = remember {
        CouiSpring(if (selectedIndex == adaptiveIndex) 1f else 0f, minimumChange = 0.001f)
    }
    val centerSpring = remember { CouiSpring(0f, minimumChange = 0.5f) }
    val widthSpring = remember { CouiSpring(0f, minimumChange = 0.5f) }
    val fillSpring = remember { CouiSpring(adaptiveLevel.coerceIn(0f, 1f), minimumChange = 0.001f) }
    var initialized by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var isScrubbingAdaptive by remember { mutableStateOf(false) }
    var iconTracksPill by remember { mutableStateOf(selectedIndex == adaptiveIndex) }
    var lastHapticStep by remember { mutableIntStateOf((adaptiveLevel * 20f).roundToInt()) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var inputCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            expandSpring.cancelComplete()
            centerSpring.cancelComplete()
            widthSpring.cancelComplete()
            fillSpring.cancelComplete()
        }
    }

    fun slotBounds(totalWidth: Float, e: Float): Pair<FloatArray, FloatArray> {
        val inner = (totalWidth - paddingPx * 2f).coerceAtLeast(1f)
        val collapsedW = inner / count.toFloat()
        // When Adaptive is expanded, Off smoothly collapses to 0 (matching Design A)
        // and the remaining 3 slots distribute 1 : 1.85 : 1.
        val expandedSideW = inner / (2f + 1.85f)
        val expandedAdaptW = expandedSideW * 1.85f
        val sideW = lerpF(collapsedW, expandedSideW, e)
        val adaptW = lerpF(collapsedW, expandedAdaptW, e)
        val offW = if (count == 4) lerpF(collapsedW, 0f, e) else 0f

        val lefts = FloatArray(count)
        val widths = FloatArray(count)
        if (count == 4) {
            widths[0] = offW
            widths[1] = sideW
            widths[2] = adaptW
            widths[3] = (inner - offW - sideW - adaptW).coerceAtLeast(0f)
        } else {
            widths[0] = sideW
            widths[1] = adaptW
            widths[2] = (inner - sideW - adaptW).coerceAtLeast(0f)
        }
        var x = paddingPx
        for (i in 0 until count) {
            lefts[i] = x
            x += widths[i]
        }
        return lefts to widths
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val totalHeightPx = with(density) { height.toPx() }
        val indicatorHeightPx = (totalHeightPx - paddingPx * 2f).coerceAtLeast(1f)
        val overdragSwitchPx = with(density) { 30.dp.toPx() }
        val iconBoxDp = 44.dp
        val iconBoxPx = with(density) { iconBoxDp.toPx() }
        val labelBoxDp = 86.dp
        val labelBoxPx = with(density) { labelBoxDp.toPx() }

        LaunchedEffect(selectedIndex, totalWidthPx) {
            if (totalWidthPx <= 0f) return@LaunchedEffect
            val targetE = if (selectedIndex == adaptiveIndex) 1f else 0f
            val (tLefts, tWidths) = slotBounds(totalWidthPx, targetE)
            val tCx = tLefts[selectedIndex] + tWidths[selectedIndex] / 2f
            val tW = tWidths[selectedIndex]
            if (!initialized) {
                expandSpring.snapTo(targetE)
                centerSpring.snapTo(tCx)
                widthSpring.snapTo(tW)
                fillSpring.snapTo(currentLevel.coerceIn(0f, 1f))
                initialized = true
            } else if (!isDragging) {
                expandSpring.animateTo(targetE, response = 0.36f, bounce = 0f)
                centerSpring.animateTo(tCx, response = 0.36f, bounce = 0f)
                widthSpring.animateTo(tW, response = 0.36f, bounce = 0f)
            }
        }

        LaunchedEffect(adaptiveLevel) {
            if (initialized && !isDragging) {
                fillSpring.animateTo(adaptiveLevel.coerceIn(0f, 1f), response = 0.28f, bounce = 0f, onFrame = { curF ->
                    val step = (curF.coerceIn(0f, 1f) * 20f).roundToInt()
                    if (step != lastHapticStep) {
                        lastHapticStep = step
                        stepHaptic()
                    }
                })
            }
        }

        val e = expandSpring.value.coerceIn(0f, 1f)
        val (lefts, widths) = slotBounds(totalWidthPx, e)
        val livePillW = if (initialized) widthSpring.value.coerceAtLeast(1f) else widths[selectedIndex]
        val livePillCx = if (initialized) centerSpring.value else (lefts[selectedIndex] + widths[selectedIndex] / 2f)
        val clampedCx = livePillCx.coerceIn(paddingPx + livePillW / 2f, totalWidthPx - paddingPx - livePillW / 2f)
        val indScale = indicatorPress.scale.value
        val drawPillW = livePillW * indScale
        val drawPillH = indicatorHeightPx * indScale
        val pillRect = Rect(
            left = (clampedCx - drawPillW / 2f).coerceAtLeast(paddingPx),
            top = totalHeightPx / 2f - drawPillH / 2f,
            right = (clampedCx + drawPillW / 2f).coerceAtMost(totalWidthPx - paddingPx),
            bottom = totalHeightPx / 2f + drawPillH / 2f,
        )
        val fillFrac = fillSpring.value.coerceIn(0f, 1f)
        val splitXInPill = pillRect.width * fillFrac

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .onSizeChanged { bounds = it }
                    .graphicsLayer {
                        translationX = touch.translationX.value
                        translationY = touch.translationY.value
                        scaleX = touch.scaleX.value + press.scale.value - 1f
                        scaleY = touch.scaleY.value + press.scale.value - 1f
                    }
                    .clip(shape)
                    .onGloballyPositioned { inputCoords = it }
                    .pointerInput(totalWidthPx, count, adaptiveIndex, enabled) {
                        if (!enabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val coords = inputCoords?.takeIf { it.isAttached } ?: return@awaitEachGesture
                            val startWin = coords.localToWindow(down.position)
                            touch.begin(startWin, bounds)
                            press.press(bounds)

                            val downX = down.position.x
                            val (downLefts, downWidths) = slotBounds(totalWidthPx, expandSpring.value.coerceIn(0f, 1f))
                            val downSlot = (0 until count).firstOrNull { i ->
                                downWidths[i] > 2f && downX >= downLefts[i] && downX <= downLefts[i] + downWidths[i]
                            } ?: currentSelected

                            val startedOnSelected = downSlot == currentSelected
                            if (startedOnSelected) {
                                indicatorPress.press(
                                    IntSize(widthSpring.value.roundToInt().coerceAtLeast(1), indicatorHeightPx.roundToInt()),
                                )
                            }

                            var ownsDrag = false
                            var movedPastSlop = false
                            var activeMode = currentSelected
                            var scrubbingAdaptive = currentSelected == adaptiveIndex && downSlot == adaptiveIndex
                            val tracker = CouiVelocityTracker(down.uptimeMillis)
                            try {
                                tracker.add(down, coords)
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.isCouiTouchCancelled() || event.changes.size != 1) break
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!coords.isAttached) break
                                    val winPos = coords.localToWindow(change.position)
                                    val delta = winPos - startWin
                                    if (change.isConsumed) break

                                    if (!ownsDrag) {
                                        if (abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) > abs(delta.x)) break
                                        if (abs(delta.x) > viewConfiguration.touchSlop) {
                                            movedPastSlop = true
                                            if (startedOnSelected) {
                                                ownsDrag = true
                                                isDragging = true
                                                isScrubbingAdaptive = scrubbingAdaptive
                                                if (!scrubbingAdaptive) iconTracksPill = false
                                            }
                                        }
                                    }

                                    if (ownsDrag) {
                                        change.consume()
                                    } else {
                                        val pass = if (change.pressed) PointerEventPass.Final else PointerEventPass.Main
                                        if (awaitPointerEvent(pass).changes.any { it.id == down.id && it.isConsumed }) break
                                    }

                                    tracker.add(change, coords)
                                    if (change.pressed) touch.move(winPos)

                                    if (ownsDrag && change.pressed) {
                                        val fingerX = change.position.x
                                        if (scrubbingAdaptive) {
                                            val (expLefts, expWidths) = slotBounds(totalWidthPx, 1f)
                                            val aLeft = expLefts[adaptiveIndex]
                                            val aRight = aLeft + expWidths[adaptiveIndex]

                                            if (fingerX < aLeft - overdragSwitchPx && adaptiveIndex > 0) {
                                                scrubbingAdaptive = false
                                                activeMode = adaptiveIndex - 1
                                                modeHaptic()
                                                submitMode(activeMode)
                                                val (tL, tW) = slotBounds(totalWidthPx, 0f)
                                                expandSpring.animateTo(0f, response = 0.36f, bounce = 0f)
                                                centerSpring.animateTo(tL[activeMode] + tW[activeMode] / 2f, response = 0.36f, bounce = 0f)
                                                widthSpring.animateTo(tW[activeMode], response = 0.36f, bounce = 0f)
                                            } else if (fingerX > aRight + overdragSwitchPx && adaptiveIndex < count - 1) {
                                                scrubbingAdaptive = false
                                                activeMode = adaptiveIndex + 1
                                                modeHaptic()
                                                submitMode(activeMode)
                                                val (tL, tW) = slotBounds(totalWidthPx, 0f)
                                                expandSpring.animateTo(0f, response = 0.36f, bounce = 0f)
                                                centerSpring.animateTo(tL[activeMode] + tW[activeMode] / 2f, response = 0.36f, bounce = 0f)
                                                widthSpring.animateTo(tW[activeMode], response = 0.36f, bounce = 0f)
                                            } else {
                                                val nextLevel = ((fingerX - aLeft) / expWidths[adaptiveIndex]).coerceIn(0f, 1f)
                                                fillSpring.animateTo(nextLevel, response = 0.10f, bounce = 0f)
                                                submitLevel(nextLevel)
                                                val step = (nextLevel * 20f).roundToInt()
                                                if (step != lastHapticStep) {
                                                    lastHapticStep = step
                                                    stepHaptic()
                                                }
                                            }
                                        } else {
                                            val (curLefts, curWidths) = slotBounds(totalWidthPx, 0f)
                                            val clampedX = fingerX.coerceIn(paddingPx, totalWidthPx - paddingPx)
                                            val hitSlot = (0 until count).firstOrNull { i ->
                                                clampedX >= curLefts[i] && clampedX < curLefts[i] + curWidths[i]
                                            } ?: if (clampedX <= paddingPx) 0 else count - 1
                                            if (hitSlot != activeMode) {
                                                activeMode = hitSlot
                                                modeHaptic()
                                                submitMode(hitSlot)
                                                centerSpring.animateTo(curLefts[hitSlot] + curWidths[hitSlot] / 2f, response = 0.34f, bounce = 0f)
                                                widthSpring.animateTo(curWidths[hitSlot], response = 0.34f, bounce = 0f)
                                            }
                                        }
                                    }

                                    if (!change.pressed) {
                                        if (!movedPastSlop) {
                                            val (curLefts, curWidths) = slotBounds(totalWidthPx, expandSpring.value.coerceIn(0f, 1f))
                                            val tapX = change.position.x
                                            val tapSlot = (0 until count).firstOrNull { i ->
                                                curWidths[i] > 2f && tapX >= curLefts[i] && tapX <= curLefts[i] + curWidths[i]
                                            }
                                            if (tapSlot != null) {
                                                if (tapSlot != currentSelected) {
                                                    activeMode = tapSlot
                                                    modeHaptic()
                                                    submitMode(tapSlot)
                                                } else if (tapSlot == adaptiveIndex) {
                                                    val (expLefts, expWidths) = slotBounds(totalWidthPx, 1f)
                                                    val nextLevel = ((tapX - expLefts[adaptiveIndex]) / expWidths[adaptiveIndex]).coerceIn(0f, 1f)
                                                    submitLevel(nextLevel)
                                                }
                                            }
                                        }
                                        touch.release(tracker.releaseVelocity())
                                        change.consume()
                                        break
                                    }
                                }
                            } finally {
                                tracker.recycle()
                                isDragging = false
                                isScrubbingAdaptive = false
                                press.release()
                                indicatorPress.release()
                                touch.release(Offset.Zero)
                                if (movedPastSlop) {
                                    val targetE = if (activeMode == adaptiveIndex) 1f else 0f
                                    val (tL, tW) = slotBounds(totalWidthPx, targetE)
                                    expandSpring.animateTo(targetE, response = 0.36f, bounce = 0f)
                                    centerSpring.animateTo(tL[activeMode] + tW[activeMode] / 2f, response = 0.36f, bounce = 0f)
                                    widthSpring.animateTo(tW[activeMode], response = 0.36f, bounce = 0f)
                                }
                            }
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val outerPath = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@Canvas)) }
                    clipPath(outerPath) {
                        drawRect(containerColor)

                        // Continuously morph pill from two-tone fill slider (e=1) to solid COUI pill (e=0)
                        // with zero abrupt snap at any threshold!
                        val pillPath = Path().apply { addOutline(shape.createOutline(pillRect.size, layoutDirection, this@Canvas)) }
                        translate(pillRect.left, pillRect.top) {
                            clipPath(pillPath, ClipOp.Difference) {
                                val shadowSize = Size(pillRect.width, (size.height - pillRect.top - 2.dp.toPx()).coerceAtLeast(0f))
                                if (dark) {
                                    drawRoundRect(Color(0x18000000), Offset(0f, 2.dp.toPx()), shadowSize, CornerRadius(pillRect.height / 2f))
                                } else {
                                    val shadowBrush = Brush.radialGradient(
                                        listOf(Color(0x0E000000), Color(0x03000000)),
                                        Offset(pillRect.width / 2f, pillRect.height / 2f),
                                        (pillRect.width / 2f).coerceAtLeast(1f),
                                    )
                                    drawRoundRect(shadowBrush, Offset(0f, 2.dp.toPx()), shadowSize, CornerRadius(pillRect.height / 2f))
                                }
                            }
                            clipPath(pillPath) {
                                val fw = (pillRect.width * fillFrac).coerceIn(0f, pillRect.width)
                                // Left filled region stays 100% solid active pill color throughout transition
                                if (fw > 0f) {
                                    drawRect(color = fillActiveColor, size = Size(fw, pillRect.height))
                                }
                                // Right region smoothly cross-fades between fillTrackColor (e=1) and fillActiveColor (e=0)
                                val rw = (pillRect.width - fw).coerceAtLeast(0f)
                                if (rw > 0f) {
                                    if (e > 0.001f) {
                                        drawRect(
                                            color = fillTrackColor.copy(alpha = fillTrackColor.alpha * e),
                                            topLeft = Offset(fw, 0f),
                                            size = Size(rw, pillRect.height),
                                        )
                                    }
                                    if (e < 0.999f) {
                                        drawRect(
                                            color = fillActiveColor.copy(alpha = 1f - e),
                                            topLeft = Offset(fw, 0f),
                                            size = Size(rw, pillRect.height),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Icons positioned via sub-pixel GPU translationX
                for (i in 0 until count) {
                    val iconAlpha = if (count == 4 && i == 0) (1f - e).coerceIn(0f, 1f) else 1f
                    if (iconAlpha <= 0.01f) continue
                    val isAdaptiveSelected = i == adaptiveIndex && selectedIndex == adaptiveIndex && e > 0.01f
                    val centerX = lefts[i] + widths[i] / 2f
                    if (!isAdaptiveSelected) {
                        Box(
                            modifier = Modifier
                                .width(iconBoxDp)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    translationX = centerX - iconBoxPx / 2f
                                    alpha = iconAlpha
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            iconContent(i, i == selectedIndex, false)
                        }
                    } else {
                        val localSplit = (pillRect.left + splitXInPill) - (centerX - iconBoxPx / 2f)
                        Box(
                            modifier = Modifier
                                .width(iconBoxDp)
                                .fillMaxHeight()
                                .graphicsLayer { translationX = centerX - iconBoxPx / 2f },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        clipRect(left = 0f, top = 0f, right = localSplit.coerceIn(0f, size.width), bottom = size.height) {
                                            this@drawWithContent.drawContent()
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                iconContent(adaptiveIndex, true, true)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        clipRect(left = localSplit.coerceIn(0f, size.width), top = 0f, right = size.width, bottom = size.height) {
                                            this@drawWithContent.drawContent()
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                iconContent(adaptiveIndex, true, false)
                            }
                        }
                    }
                }
            }

            // Optional labels synced to the exact same 120Hz expandSpring via GPU translationX
            if (labelContent != null) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp),
                ) {
                    for (i in 0 until count) {
                        val labelAlpha = if (count == 4 && i == 0) (1f - e).coerceIn(0f, 1f) else 1f
                        if (labelAlpha <= 0.01f) continue
                        val centerX = lefts[i] + widths[i] / 2f
                        Box(
                            modifier = Modifier
                                .width(labelBoxDp)
                                .graphicsLayer {
                                    translationX = (centerX - labelBoxPx / 2f)
                                        .coerceIn(0f, (totalWidthPx - labelBoxPx).coerceAtLeast(0f))
                                    alpha = labelAlpha
                                },
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            labelContent(i, i == selectedIndex)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawCouiPillIndicator(
    rect: Rect,
    containerHeight: Float,
    shape: CouiShape,
    dark: Boolean,
    color: Color,
) {
    if (rect.width <= 0f || rect.height <= 0f) return
    val path = Path().apply { addOutline(shape.createOutline(rect.size, layoutDirection, this@drawCouiPillIndicator)) }
    translate(rect.left, rect.top) {
        clipPath(path, ClipOp.Difference) {
            val shadowSize = Size(rect.width, (containerHeight - rect.top - 2.dp.toPx()).coerceAtLeast(0f))
            if (dark) {
                drawRoundRect(Color(0x14000000), Offset(0f, 2.dp.toPx()), shadowSize, CornerRadius(rect.height / 2f))
            } else {
                val shadowBrush = Brush.radialGradient(
                    listOf(Color(0x0D000000), Color(0x03000000)),
                    Offset(rect.width / 2f, rect.height / 2f),
                    (rect.width / 2f).coerceAtLeast(1f),
                )
                drawRoundRect(shadowBrush, Offset(0f, 2.dp.toPx()), shadowSize, CornerRadius(rect.height / 2f))
            }
        }
        clipPath(path) {
            drawRect(color, size = rect.size)
        }
    }
}
