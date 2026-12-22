package me.kavishdevar.librepods.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.theme.CouiTheme
import me.kavishdevar.librepods.ui.couikit.AdaptiveExpandingSegmentedControl
import me.kavishdevar.librepods.ui.couikit.AdaptiveFillPillSegmentedControl
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun HeroConceptSwitcher(
    selectedConcept: Int,
    onSelectConcept: (Int) -> Unit,
    dark: Boolean,
) {
    val labels = listOf("1 · iOS 26", "2 · Kase", "3 · Studio")
    val view = LocalView.current

    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        SegmentedControl(
            modifier = Modifier.fillMaxWidth(),
            labels = labels,
            selectedIndex = selectedConcept,
            onSelected = {
                if (it != selectedConcept) view.couiTick()
                onSelectConcept(it)
            },
            dark = dark,
            small = true,
        )
    }
}

private data class DarkModePillPalette(
    val container: Color,
    val subTrack: Color,
    val pill: Color,
    val activeIcon: Color,
    val unfilledIcon: Color,
)

private fun DarkPillStyle.palette(): DarkModePillPalette = when (this) {
    DarkPillStyle.White -> DarkModePillPalette(
        container = Color(0xFF1F1F22),
        subTrack = Color(0xFF36363A),
        pill = Color(0xFFECECF0),
        activeIcon = Color(0xFF141416),
        unfilledIcon = Color(0xD9FFFFFF),
    )
    DarkPillStyle.Blue -> DarkModePillPalette(
        container = Color(0xFF1F1F22),
        subTrack = Color(0xFF343438),
        pill = IosBlue,
        activeIcon = Color.White,
        unfilledIcon = Color(0xD9FFFFFF),
    )
    DarkPillStyle.Gray -> DarkModePillPalette(
        container = Color(0xFF1A1A1C),
        subTrack = Color(0xFF2D2D31),
        pill = Color(0xFF5C5C62),
        activeIcon = Color(0xFF2B95FF),
        unfilledIcon = Color(0xCCFFFFFF),
    )
}

@Composable
internal fun ListeningModeBarExpanding(
    selectedMode: ListeningMode,
    includeOff: Boolean,
    adaptiveLevel: Float,
    onAdaptiveLevelChange: (Float) -> Unit,
    dark: Boolean,
    darkPillStyle: DarkPillStyle = DarkPillStyle.Blue,
    onSelect: (ListeningMode) -> Unit,
    showLabels: Boolean = true,
    enabled: Boolean = true,
) {
    val modes = remember(includeOff) {
        if (includeOff) {
            listOf(
                ListeningMode.Off,
                ListeningMode.Transparency,
                ListeningMode.Adaptive,
                ListeningMode.NoiseCancellation,
            )
        } else {
            listOf(
                ListeningMode.Transparency,
                ListeningMode.Adaptive,
                ListeningMode.NoiseCancellation,
            )
        }
    }
    val adaptiveIndex = modes.indexOf(ListeningMode.Adaptive)
    val selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0)
    val pageColors = CouiPageDefaults.themeColors(dark)
    val couiColors = CouiTheme.colorSchemeFor(dark)
    val darkPalette = darkPillStyle.palette()
    // Use translucent white layers matching CouiSegmentedControlDefaults.containerColor(dark = true)
    // so the outer pill and nested adaptive sub-track stay clearly visible on Dark, AMOLED,
    // Material You Dark, and inside Devices tab cards alike.
    val darkContainer = Color(0x1FFFFFFF)
    val darkSubTrack = Color(0x1EFFFFFF)
    val darkPill = if (darkPillStyle == DarkPillStyle.Blue) couiColors.controlAccent else darkPalette.pill
    val accent = if (dark) {
        if (darkPillStyle == DarkPillStyle.Blue) Color.White else darkPalette.activeIcon
    } else {
        couiColors.controlAccent
    }
    val view = LocalView.current

    key(modes.size) {
        AdaptiveExpandingSegmentedControl(
            count = modes.size,
            adaptiveIndex = adaptiveIndex,
            selectedIndex = selectedIndex,
            onSelected = { idx -> onSelect(modes[idx]) },
            adaptiveLevel = adaptiveLevel,
            onAdaptiveLevelChange = onAdaptiveLevelChange,
            onModeHaptic = { view.couiTick() },
            onStepHaptic = { view.couiSliderTick() },
            modifier = Modifier.fillMaxWidth(),
            height = 58.dp,
            dark = dark,
            containerColor = if (dark) darkContainer else Color(0x14000000),
            indicatorColor = if (dark) darkPill else Color(0xFFFDFDFD),
            subTrackColor = if (dark) darkSubTrack else Color(0x14000000),
            enabled = enabled,
            labelContent = if (showLabels) {
                { idx, isSelected, _ ->
                    val mode = modes[idx]
                    Text(
                        text = mode.multilineLabel,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) pageColors.title else pageColors.summary,
                        textAlign = TextAlign.Center,
                        maxLines = if (mode == ListeningMode.NoiseCancellation) 2 else 1,
                        softWrap = mode == ListeningMode.NoiseCancellation,
                    )
                }
            } else {
                null
            },
        ) { index, selected ->
            val mode = modes[index]
            val tint by animateColorAsState(
                targetValue = if (selected) accent else pageColors.summary,
                label = "expandTint",
            )
            ListeningModeIcon(mode = mode, tint = tint, size = 28.dp)
        }
    }
}

@Composable
internal fun ListeningModeBarFillPill(
    selectedMode: ListeningMode,
    includeOff: Boolean,
    adaptiveLevel: Float,
    onAdaptiveLevelChange: (Float) -> Unit,
    dark: Boolean,
    darkPillStyle: DarkPillStyle = DarkPillStyle.Blue,
    onSelect: (ListeningMode) -> Unit,
    showLabels: Boolean = true,
) {
    val modes = remember(includeOff) {
        if (includeOff) {
            listOf(
                ListeningMode.Off,
                ListeningMode.Transparency,
                ListeningMode.Adaptive,
                ListeningMode.NoiseCancellation,
            )
        } else {
            listOf(
                ListeningMode.Transparency,
                ListeningMode.Adaptive,
                ListeningMode.NoiseCancellation,
            )
        }
    }
    val adaptiveIndex = modes.indexOf(ListeningMode.Adaptive)
    val selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0)
    val pageColors = CouiPageDefaults.themeColors(dark)
    val darkPalette = darkPillStyle.palette()
    val accent = if (dark) darkPalette.activeIcon else Color(0xFF007AFF)
    val view = LocalView.current

    key(modes.size) {
        AdaptiveFillPillSegmentedControl(
            count = modes.size,
            adaptiveIndex = adaptiveIndex,
            selectedIndex = selectedIndex,
            onSelected = { idx -> onSelect(modes[idx]) },
            adaptiveLevel = adaptiveLevel,
            onAdaptiveLevelChange = onAdaptiveLevelChange,
            onModeHaptic = { view.couiTick() },
            onStepHaptic = { view.couiSliderTick() },
            modifier = Modifier.fillMaxWidth(),
            height = 58.dp,
            dark = dark,
            containerColor = if (dark) darkPalette.container else Color(0x14000000),
            indicatorColor = if (dark) darkPalette.pill else Color(0xFFFDFDFD),
            fillActiveColor = if (dark) darkPalette.pill else Color(0xFFFDFDFD),
            fillTrackColor = if (dark) darkPalette.subTrack else Color(0x14000000),
            labelContent = if (showLabels) {
                { idx, isSelected ->
                    val mode = modes[idx]
                    Text(
                        text = mode.multilineLabel,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) pageColors.title else pageColors.summary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }
            } else {
                null
            },
        ) { index, selected, onFilledSide ->
            val mode = modes[index]
            val tint = when {
                selected && index == adaptiveIndex -> {
                    if (onFilledSide) accent else if (dark) darkPalette.unfilledIcon else Color(0xFF3A3A3C)
                }
                selected -> accent
                else -> pageColors.summary
            }
            ListeningModeIcon(mode = mode, tint = tint, size = 28.dp)
        }
    }
}

@Composable
internal fun ListeningModeBar(
    selectedMode: ListeningMode,
    includeOff: Boolean,
    dark: Boolean,
    onSelect: (ListeningMode) -> Unit,
    showLabels: Boolean = true,
) {
    val modes = remember(includeOff) {
        if (includeOff) {
            listOf(
                ListeningMode.Off,
                ListeningMode.Transparency,
                ListeningMode.Adaptive,
                ListeningMode.NoiseCancellation,
            )
        } else {
            listOf(
                ListeningMode.Transparency,
                ListeningMode.Adaptive,
                ListeningMode.NoiseCancellation,
            )
        }
    }
    val selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0)
    val pageColors = CouiPageDefaults.themeColors(dark)
    val accent = CouiTheme.colorSchemeFor(dark).controlAccent
    val view = LocalView.current
    val selectorHeight = 58.dp
    val iconSize = selectorHeight * 0.50f

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        key(modes.size) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(selectorHeight),
                contentAlignment = Alignment.Center,
            ) {
                SegmentedControl(
                    modifier = Modifier.fillMaxSize(),
                    labels = List(modes.size) { "" },
                    selectedIndex = selectedIndex,
                    onSelected = { idx ->
                        val next = modes[idx]
                        if (next != selectedMode) view.couiTick()
                        onSelect(next)
                    },
                    dark = dark,
                    small = false,
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    modes.forEach { mode ->
                        val isSelected = mode == selectedMode
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) accent else pageColors.summary,
                            label = "nativeModeTint",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            ListeningModeIcon(mode = mode, tint = tint, size = iconSize)
                        }
                    }
                }
            }
        }

        if (showLabels) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            ) {
                modes.forEach { mode ->
                    val isSelected = mode == selectedMode
                    Text(
                        text = mode.multilineLabel,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) pageColors.title else pageColors.summary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ListeningModeIcon(
    mode: ListeningMode,
    tint: Color,
    size: Dp,
) {
    when (mode) {
        ListeningMode.Off -> Image(
            painter = painterResource(R.drawable.lpui_ic_noise_cancellation),
            contentDescription = mode.label,
            colorFilter = ColorFilter.tint(tint),
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
        ListeningMode.Transparency -> Image(
            painter = painterResource(R.drawable.lpui_ic_transparency),
            contentDescription = mode.label,
            colorFilter = ColorFilter.tint(tint),
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
        ListeningMode.Adaptive -> Image(
            painter = painterResource(R.drawable.lpui_ic_adaptive),
            contentDescription = mode.label,
            colorFilter = ColorFilter.tint(tint),
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
        ListeningMode.NoiseCancellation -> Image(
            painter = painterResource(R.drawable.lpui_ic_noise_cancellation),
            contentDescription = mode.label,
            colorFilter = ColorFilter.tint(tint),
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
private fun Modifier.batteryTap(part: BatteryPart, onTap: ((BatteryPart) -> Unit)?): Modifier {
    if (onTap == null) return this
    val view = LocalView.current
    return clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
    ) {
        view.couiTick()
        onTap(part)
    }
}

/**
 * Concept 1 · iOS 26 / iOS 27 Reference Hero (matching IMG_0332):
 * - When both pods are within 5% charge and share the same state (charging/normal/stale),
 *   they smoothly slide closer together and display a single battery ring without L/R icons.
 * - When their charge diverges or state differs, they slide apart into separate L / R rings.
 * - Tapping Left pod, Right pod, or Case cycles preview states (normal, divided charging,
 *   near-100% charging, low battery, stale grey).
 */
@Composable
internal fun Ios26HeroHeader(
    info: DeviceInfo,
    battery: DeviceBattery,
    dark: Boolean,
    inCard: Boolean = false,
    onBatteryTap: ((BatteryPart) -> Unit)? = null,
) {
    val labelColor = if (dark) Color(0xFFAEAEB2) else Color(0xFF63636A)
    val staleLabelColor = if (dark) Color.White.copy(alpha = 0.32f) else Color.Black.copy(alpha = 0.30f)
    val left = battery.left.orMissing()
    val right = battery.right.orMissing()
    val case = battery.case
    val headset = battery.headset.orMissing()
    val podsCombined = battery.podsCombined
    val podGap by animateDpAsState(
        targetValue = if (podsCombined) 6.dp else 30.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "ios26PodGap",
    )
    // Equal 1:1 column weights when combined so both battery rings sit equidistant from screen edges;
    // widens smoothly to 1.55:1 when split so Left, Right, and Case stay evenly balanced.
    val podsWeight by animateFloatAsState(
        targetValue = if (podsCombined) 1.0f else 1.55f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "ios26PodsWeight",
    )

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (inCard) 16.dp else 24.dp,
                    vertical = if (inCard) 18.dp else 6.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (info.overEar) {
                val txtColor by animateColorAsState(
                    targetValue = if (headset.stale) staleLabelColor else labelColor,
                    label = "maxLbl",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.batteryTap(BatteryPart.Headset, onBatteryTap),
                ) {
                    Image(
                        painter = painterResource(info.images.main),
                        contentDescription = info.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(104.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    BatteryRing(
                        reading = headset,
                        dark = dark,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = headset.label,
                        fontSize = 13.sp,
                        color = txtColor,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top,
                ) {
            // Left + Right AirPods unit (smoothly slides closer when combined, apart when split)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(if (case != null) podsWeight else 1f),
            ) {
                Box(
                    modifier = Modifier.height(82.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(podGap),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Image(
                            painter = painterResource(info.images.left),
                            contentDescription = "Left AirPod",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(74.dp)
                                .batteryTap(BatteryPart.Left, onBatteryTap),
                        )
                        Image(
                            painter = painterResource(info.images.right),
                            contentDescription = "Right AirPod",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(74.dp)
                                .batteryTap(BatteryPart.Right, onBatteryTap),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                AnimatedContent(
                    targetState = podsCombined,
                    transitionSpec = {
                        (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                            scaleIn(initialScale = 0.92f, animationSpec = spring(stiffness = Spring.StiffnessMedium))) togetherWith
                            (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                                scaleOut(targetScale = 0.92f, animationSpec = spring(stiffness = Spring.StiffnessMedium))) using
                            SizeTransform(clip = false)
                    },
                    contentAlignment = Alignment.TopCenter,
                    label = "podsBatteryMode",
                ) { combined ->
                    if (combined) {
                        val txtColor by animateColorAsState(
                            targetValue = if (left.stale) staleLabelColor else labelColor,
                            label = "combinedLbl",
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.batteryTap(BatteryPart.Left, onBatteryTap),
                        ) {
                            BatteryRing(
                                reading = battery.combinedPods,
                                dark = dark,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = battery.combinedPods.label,
                                fontSize = 13.sp,
                                color = txtColor,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else {
                        val leftTxtColor by animateColorAsState(
                            targetValue = if (left.stale) staleLabelColor else labelColor,
                            label = "leftLbl",
                        )
                        val rightTxtColor by animateColorAsState(
                            targetValue = if (right.stale) staleLabelColor else labelColor,
                            label = "rightLbl",
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(26.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.batteryTap(BatteryPart.Left, onBatteryTap),
                            ) {
                                BatteryRing(
                                    reading = left,
                                    dark = dark,
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = LpDeviceIcons.LeftCircleFill,
                                        contentDescription = "Left",
                                        tint = leftTxtColor,
                                        modifier = Modifier.size(14.5.dp),
                                    )
                                    Text(
                                        text = left.label,
                                        fontSize = 13.sp,
                                        color = leftTxtColor,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.batteryTap(BatteryPart.Right, onBatteryTap),
                            ) {
                                BatteryRing(
                                    reading = right,
                                    dark = dark,
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = LpDeviceIcons.RightCircleFill,
                                        contentDescription = "Right",
                                        tint = rightTxtColor,
                                        modifier = Modifier.size(14.5.dp),
                                    )
                                    Text(
                                        text = right.label,
                                        fontSize = 13.sp,
                                        color = rightTxtColor,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Charging Case 
            if (case != null) {
                val caseTxtColor by animateColorAsState(
                    targetValue = if (case.stale) staleLabelColor else labelColor,
                    label = "caseLbl",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .batteryTap(BatteryPart.Case, onBatteryTap),
                ) {
                    Box(
                        modifier = Modifier.height(82.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Image(
                            painter = painterResource(info.images.case),
                            contentDescription = "Charging Case",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(82.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    BatteryRing(
                        reading = case,
                        dark = dark,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = LpDeviceIcons.AirPodsPro3CaseFill,
                            contentDescription = "Case",
                            tint = caseTxtColor,
                            modifier = Modifier.size(width = 17.5.dp, height = 13.5.dp),
                        )
                        Text(
                            text = case.label,
                            fontSize = 13.sp,
                            color = caseTxtColor,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            }
            }
        }
    }

    if (inCard) {
        Group {
            content()
        }
    } else {
        content()
    }
}

@Composable
private fun BatteryRing(
    reading: BatteryReading,
    dark: Boolean,
) {
    val (percent, charging, stale) = reading
    val trackColor = if (dark) Color(0xFF2C2C2E) else Color(0xFFDCDCE2)
    val staleArcColor = if (dark) Color(0xFF636366) else Color(0xFFB5B5BC)
    val targetArcColor = when {
        stale -> staleArcColor
        percent <= 20 -> IosRed
        else -> if (dark) Color(0xFF30D158) else IosGreen
    }
    val arcColor by animateColorAsState(targetValue = targetArcColor, label = "ringColor")
    val animPercent by animateFloatAsState(
        targetValue = percent.coerceIn(0, 100) / 100f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "ringPercent",
    )
    val showBolt = charging && !stale
    val boltScale by animateFloatAsState(
        targetValue = if (showBolt) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "boltScale",
    )
    // Show Apple's divided charging ring with inward radial tick when charging, EXCEPT when close to
    // 100% (>= 89%) or very low (< 12%) where the hook would collide with 12 o'clock and look cramped.
    val showRadialHook = showBolt && percent in 12..88
    val hookFactor by animateFloatAsState(
        targetValue = if (showRadialHook) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "radialHook",
    )

    Box(
        modifier = Modifier.size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(36.dp)) {
            val strokePx = 3.4.dp.toPx()
            val inset = strokePx / 2f
            val arcRect = Rect(inset, inset, size.width - inset, size.height - inset)
            val arcRadius = (size.minDimension - strokePx) / 2f
            val sweep = animPercent * 360f

            // Background track (subtle full circle; gently fades out in the open gap for divided charging ring)
            drawArc(
                color = trackColor.copy(alpha = trackColor.alpha * (1f - 0.55f * hookFactor)),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(arcRect.width, arcRect.height),
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            if (hookFactor > 0.01f && sweep > 5f && sweep < 355f) {
                val endAngleDeg = -90f + sweep
                val endRad = Math.toRadians(endAngleDeg.toDouble())
                val hookLen = arcRadius * 0.34f * hookFactor
                val innerX = center.x + (arcRadius - hookLen) * cos(endRad).toFloat()
                val innerY = center.y + (arcRadius - hookLen) * sin(endRad).toFloat()

                val path = Path().apply {
                    arcTo(
                        rect = arcRect,
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = sweep,
                        forceMoveTo = true,
                    )
                    lineTo(innerX, innerY)
                }
                drawPath(
                    path = path,
                    color = arcColor,
                    style = Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            } else {
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(arcRect.width, arcRect.height),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        if (boltScale > 0.01f) {
            Icon(
                imageVector = AppIcons.MaterialBolt,
                contentDescription = "Charging",
                tint = arcColor,
                modifier = Modifier
                    .size(16.dp)
                    .scale(boltScale),
            )
        }
    }
}

/**
 * Concept 2 · Kase Rings (ported 1:1 from proto-coui-kit):
 * Centered AirPods + Case composition + 3 large 76dp Kase circular battery rings.
 */
@Composable
internal fun KaseHeroCard(
    info: DeviceInfo,
    battery: DeviceBattery,
    dark: Boolean,
    inCard: Boolean = false,
    onBatteryTap: ((BatteryPart) -> Unit)? = null,
) {
    val left = battery.left.orMissing()
    val right = battery.right.orMissing()
    val case = battery.case
    val headset = battery.headset.orMissing()
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = if (inCard) 18.dp else 6.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Centered studio hardware composition
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(info.images.main),
                        contentDescription = info.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(106.dp),
                    )
                    if (case != null) {
                        Image(
                            painter = painterResource(info.images.case),
                            contentDescription = "Charging Case",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(98.dp),
                        )
                    }
                }
            }

            // Kase circular battery rings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (info.overEar) {
                    KaseBatteryRing(
                        label = "Headphones",
                        reading = headset,
                        dark = dark,
                        modifier = Modifier.batteryTap(BatteryPart.Headset, onBatteryTap),
                    )
                } else {
                    KaseBatteryRing(
                        label = "Left",
                        reading = left,
                        dark = dark,
                        modifier = Modifier.batteryTap(BatteryPart.Left, onBatteryTap),
                    )
                    KaseBatteryRing(
                        label = "Right",
                        reading = right,
                        dark = dark,
                        modifier = Modifier.batteryTap(BatteryPart.Right, onBatteryTap),
                    )
                    if (case != null) {
                        KaseBatteryRing(
                            label = "Case",
                            reading = case,
                            dark = dark,
                            modifier = Modifier.batteryTap(BatteryPart.Case, onBatteryTap),
                        )
                    }
                }
            }
        }
    }

    if (inCard) {
        Group {
            content()
        }
    } else {
        content()
    }
}

@Composable
private fun KaseBatteryRing(
    label: String,
    reading: BatteryReading,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val (percent, charging, stale) = reading
    val pageColors = CouiPageDefaults.themeColors(dark)
    val staleArc = if (dark) Color(0xFF636366) else Color(0xFFB5B5BC)
    val arcColor = when {
        stale -> staleArc
        percent <= 20 -> IosRed
        else -> if (dark) Color(0xFF30D158) else IosGreen
    }
    val textColor = if (stale) pageColors.title.copy(alpha = 0.35f) else pageColors.title
    val subTextColor = if (stale) pageColors.summary.copy(alpha = 0.45f) else pageColors.summary
    val track = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier,
    ) {
        Box(modifier = Modifier.size(76.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 5.5.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = track,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = 360f * (percent.coerceIn(0, 100) / 100f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = reading.number,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                    )
                    Text(
                        text = "%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = subTextColor,
                        modifier = Modifier.padding(bottom = 2.dp, start = 1.dp),
                    )
                }
                if (charging && !stale) {
                    Icon(
                        imageVector = AppIcons.MaterialBolt,
                        contentDescription = "Charging",
                        tint = arcColor,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = subTextColor,
        )
    }
}

/**
 * Concept 3 · Studio Capsule (ported 1:1 from proto-coui-kit):
 * Clean COUI Group card with two 92dp rings framing Left & Right AirPods PNGs + horizontal Case bar.
 */
@Composable
internal fun StudioHeroCard(
    info: DeviceInfo,
    battery: DeviceBattery,
    dark: Boolean,
    onBatteryTap: ((BatteryPart) -> Unit)? = null,
) {
    val left = battery.left.orMissing()
    val right = battery.right.orMissing()
    val case = battery.case
    val headset = battery.headset.orMissing()
    val pageColors = CouiPageDefaults.themeColors(dark)
    val green = if (dark) Color(0xFF30D158) else IosGreen
    val staleGray = if (dark) Color(0xFF636366) else Color(0xFFB5B5BC)
    val track = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)

    Group {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Large ring(s) framing the actual AirPods hardware PNGs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (info.overEar) {
                    BudInRingStat(
                        drawableRes = info.images.main,
                        sideIcon = AppIcons.headphones(),
                        contentDescription = info.name,
                        reading = headset,
                        dark = dark,
                        modifier = Modifier.batteryTap(BatteryPart.Headset, onBatteryTap),
                    )
                } else {
                    BudInRingStat(
                        drawableRes = info.images.left,
                        sideIcon = LpDeviceIcons.LeftCircleFill,
                        contentDescription = "Left",
                        reading = left,
                        dark = dark,
                        modifier = Modifier.batteryTap(BatteryPart.Left, onBatteryTap),
                    )
                    BudInRingStat(
                        drawableRes = info.images.right,
                        sideIcon = LpDeviceIcons.RightCircleFill,
                        contentDescription = "Right",
                        reading = right,
                        dark = dark,
                        modifier = Modifier.batteryTap(BatteryPart.Right, onBatteryTap),
                    )
                }
            }

            if (case != null) {
                Divider()

                val caseBarColor = when {
                    case.stale -> staleGray
                    case.percent <= 20 -> IosRed
                    else -> green
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .batteryTap(BatteryPart.Case, onBatteryTap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(info.images.case),
                        contentDescription = "Case",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(34.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Charging Case",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (case.stale) pageColors.title.copy(alpha = 0.4f) else pageColors.title,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (case.charging && !case.stale) {
                                    Icon(
                                        imageVector = AppIcons.MaterialBolt,
                                        contentDescription = "Charging",
                                        tint = caseBarColor,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = case.label,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (case.stale) pageColors.title.copy(alpha = 0.4f) else pageColors.title,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(track),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(case.percent.coerceIn(0, 100) / 100f)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(caseBarColor),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudInRingStat(
    drawableRes: Int,
    sideIcon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    reading: BatteryReading,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val (percent, charging, stale) = reading
    val pageColors = CouiPageDefaults.themeColors(dark)
    val staleGray = if (dark) Color(0xFF636366) else Color(0xFFB5B5BC)
    val green = when {
        stale -> staleGray
        percent <= 20 -> IosRed
        else -> if (dark) Color(0xFF30D158) else IosGreen
    }
    val track = if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f)
    val labelColor = if (stale) pageColors.summary.copy(alpha = 0.45f) else pageColors.summary
    val percentColor = if (stale) pageColors.title.copy(alpha = 0.4f) else pageColors.title

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 5.5.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = track,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = green,
                    startAngle = -90f,
                    sweepAngle = 360f * (percent.coerceIn(0, 100) / 100f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Image(
                painter = painterResource(drawableRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(54.dp),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = sideIcon,
                contentDescription = contentDescription,
                tint = labelColor,
                modifier = Modifier.size(15.dp),
            )
            if (charging && !stale) {
                Icon(
                    imageVector = AppIcons.MaterialBolt,
                    contentDescription = "Charging",
                    tint = green,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = reading.label,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = percentColor,
            )
        }
    }
}
