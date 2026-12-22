package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.drawCouiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun SubRouteHost(
    route: SubRoute,
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
    dark: Boolean,
) {
    val device = devices().activeDevice
    val hostRows = device?.let { state.host.hostRows(route, it) }
    if (hostRows != null && route != SubRoute.AudioAndRouting && route != SubRoute.Equalizer) {
        SubPageScaffold(title = route.hostRowsTitle, dark = dark, onBack = { state.pop() }) {
            HostRows(hostRows, dark)
        }
        return
    }
    when (route) {
        SubRoute.AudioAndRouting -> AudioAndRoutingSubPage(state, device, hostRows, actions, dark)
        SubRoute.Equalizer -> EqualizerSubPage(state, device, actions, dark)
        SubRoute.AutomaticConnections -> AutomaticConnectionsSubPage(state, dark)
        SubRoute.Microphone -> MicrophoneSubPage(state, dark)
        SubRoute.HearingHealth -> HearingHealthSubPage(state, dark)
        SubRoute.HearingProtection -> HearingProtectionSubPage(state, dark)
        SubRoute.HearingAssistance -> HearingAssistanceSubPage(state, dark)
        SubRoute.TransparencyCustomization -> TransparencySubPage(state, dark)
        SubRoute.ControlsAndGestures -> ControlsAndGesturesSubPage(state, dark)
        is SubRoute.PressAndHold -> PressAndHoldSubPage(route.isLeft, state, devices().activeDevice, dark)
        SubRoute.Accessibility -> AccessibilitySubPage(state, dark)
        SubRoute.Battery -> BatterySubPage(state, dark)
        SubRoute.PrivacyAndSensors -> PrivacyAndSensorsSubPage(state, dark)

        // App Settings subpages
        SubRoute.AppAppearance -> AppAppearanceSubPage(state, dark)
        SubRoute.AppOverlays -> AppOverlaysSubPage(state, dark)
        SubRoute.AppQuickSettingsTile -> AppQuickSettingsTileSubPage(state, dark)
        SubRoute.AppBleSettings -> AppBleSettingsSubPage(state, dark)
        SubRoute.AppUiExperiments -> AppUiExperimentsSubPage(state, dark)
        SubRoute.AppAbout -> AppAboutSubPage(state, dark)
        SubRoute.AppLicenses -> AppLicensesSubPage(state, dark)
        SubRoute.Search -> SearchSubPage(state, devices().activeDevice, dark)
    }
}

private val SubRoute.hostRowsTitle: String
    get() = when (this) {
        SubRoute.HearingHealth -> "Hearing Health"
        SubRoute.ControlsAndGestures -> "Controls & Gestures"
        else -> ""
    }

@Composable
private fun EqualizerRow(state: LibrePodsUiState, equalizer: EqualizerState, dark: Boolean) {
    NavRow(
        title = "Equalizer",
        value = if (equalizer.custom) "Custom" else "Recommended",
        dark = dark,
        onClick = { state.push(SubRoute.Equalizer) },
    )
}

@Composable
private fun OffModeGroup(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    val listening = device?.listeningMode?.takeIf { it.offSettingSupported } ?: return
    Group(
        footer = "When on, AirPods listening modes include an Off option. Your hearing is not protected when the listening mode is set to Off.",
    ) {
        HighlightSlot("off_listening_mode", state, dark) {
            SwitchRow(
                title = "Off Listening Mode",
                checked = listening.offAllowed,
                onCheckedChange = { actions.setOffModeAllowed(device.id, it) },
                dark = dark,
            )
        }
    }
}

/**
 * Matches IMG_0334 — Audio & Routing (ColorOS-native grouped layout). With [hostRows], only the connected parts
 * and those rows are shown.
 */
@Composable
private fun AudioAndRoutingSubPage(
    state: LibrePodsUiState,
    device: DeviceUiState?,
    hostRows: List<HostRowGroup>?,
    actions: DeviceActions,
    dark: Boolean,
) {
    SubPageScaffold(title = "Audio & Routing", dark = dark, onBack = { state.pop() }) {
        if (hostRows != null) {
            device?.equalizer?.let { Group { EqualizerRow(state, it, dark) } }
            OffModeGroup(state, device, actions, dark)
            HostRows(hostRows, dark)
            return@SubPageScaffold
        }

        Group(title = "Adaptive Audio") {
            HighlightSlot("personalized_volume", state, dark) {
                SwitchRow(
                    title = "Personalized Volume",
                    subtitle = "Adjusts media volume in response to your environment",
                    checked = state.personalizedVolume,
                    onCheckedChange = { state.personalizedVolume = it },
                    dark = dark,
                )
            }
        }

        Group(title = "Audio Routing") {
            HighlightSlot("automatic_ear_detection", state, dark) {
                SwitchRow(
                    title = "Automatic Ear Detection",
                    subtitle = "Automatically transfer audio to your AirPods when placed in your ears",
                    checked = state.automaticEarDetection,
                    onCheckedChange = { state.automaticEarDetection = it },
                    dark = dark,
                )
            }
            Divider()
            NavRow(
                title = "Connect to This Phone",
                value = state.smartRoutingMode,
                dark = dark,
                onClick = { state.push(SubRoute.AutomaticConnections) },
            )
        }

        Group(title = "Sound") {
            device?.equalizer?.let {
                EqualizerRow(state, it, dark)
                Divider()
            }
            NavRow(
                title = "Microphone",
                value = state.microphoneMode.shortLabel,
                dark = dark,
                onClick = { state.push(SubRoute.Microphone) },
            )
        }

        Group(title = "Playback & Case") {
            HighlightSlot("pause_falling_asleep", state, dark) {
                SwitchRow(
                    title = "Pause Media When Falling Asleep",
                    checked = state.pauseWhenFallingAsleep,
                    onCheckedChange = { state.pauseWhenFallingAsleep = it },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("charging_case_sounds", state, dark) {
                SwitchRow(
                    title = "Enable Charging Case Sounds",
                    checked = state.chargingCaseSounds,
                    onCheckedChange = { state.chargingCaseSounds = it },
                    dark = dark,
                )
            }
        }

        OffModeGroup(state, device, actions, dark)
    }
}

private const val EQ_LENS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float isDark;

float circleMap(float x) {
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float radius = min(halfSize.x, halfSize.y);
    float2 centered = (coord - offset) - halfSize;
    float dist = length(centered);
    float sd = dist - radius;

    // Exact Apple iOS/iPadOS 27 Liquid Glass inner-refraction profile:
    // Flat undistorted core for (-sd >= refractionHeight), then steep circular bevel
    // pulling rays inward via circleMap(u) * (-refractionAmount), looping the baseline
    // dots into the signature refracted arc along the rim and wrapping the curve color
    // cleanly around the outer 1-2px perimeter.
    float2 sampleCoord = coord;
    if (-sd < refractionHeight && dist > 0.001) {
        float u = clamp(1.0 - (-sd) / max(refractionHeight, 1.0), 0.0, 1.0);
        float d = -circleMap(u) * refractionAmount;
        float2 grad = centered / dist;
        sampleCoord = coord + d * grad;
    }

    half4 sampled = content.eval(sampleCoord);
    // Composite premultiplied sample over opaque card color so even boundary pixels never turn black
    half3 bgFill = isDark > 0.5 ? half3(0.11, 0.11, 0.118) : half3(1.0);
    half3 col = sampled.rgb + bgFill * (half(1.0) - sampled.a);
    half lum = dot(col, half3(0.213, 0.715, 0.072));

    if (isDark > 0.5) {
        // Dark mode: calibrated directly from iOS 27.2 .glassEffect(.clear) pixels
        // Lifts #262628 MID bg -> #505052 smoky glass veil and softens contrast on behind-glass dots/curve
        col = lum + (col - lum) * half(1.28);
        col = col * half(0.76) + half3(0.195);
        // Subtle inner bevel luminance ramp (r = 0.85..0.97) + crisp Fresnel specular rim (r = 0.97..1.0)
        float bevelGlow = smoothstep(radius * 0.84, radius * 0.97, dist);
        col += half3(bevelGlow * 0.095);
        float rimT = smoothstep(radius - 2.8, radius, dist);
        float diagLight = 0.45 + 0.55 * abs(dot(centered / max(dist, 1.0), normalize(float2(-0.65, -0.76))));
        col = mix(col, half3(1.0), half(rimT * diagLight * 0.44));
    } else {
        // Light mode: calibrated from iPadOS 27 IMG_0353/0354 & iOS 27.2 .glassEffect(.clear)
        // Soft luminous white glass veil + gentle vibrancy so behind-glass dots look dreamy & frosted
        col = lum + (col - lum) * half(1.24) + half3(0.05);
        col = mix(col, half3(1.0), half(0.20));
        float rimT = smoothstep(radius - 2.6, radius, dist);
        float angW = 0.35 + 0.45 * abs(centered.y / max(dist, 1.0));
        col = mix(col, half3(1.0), half(rimT * angW * 0.65));
    }

    return half4(clamp(col, half3(0.0), half3(1.0)), half(1.0));
}
"""

private fun eqRainbowColor(yOffset: Float, maxOffset: Float): Color {
    // Sampled directly from iPadOS 27 AirPods Equalizer (amber -> yellow -> mint -> aqua -> sky cyan)
    val f = ((yOffset + maxOffset) / (2f * maxOffset)).coerceIn(0f, 1f)
    val stops = listOf(
        0.0f to Color(0xFFFFB62B),
        0.25f to Color(0xFFF6E259),
        0.5f to Color(0xFF74F5B8),
        0.75f to Color(0xFF6AEFF6),
        1.0f to Color(0xFF57DCFC),
    )
    val (start, end) = stops.zipWithNext().firstOrNull { f <= it.second.first } ?: (stops[3] to stops[4])
    val t = ((f - start.first) / (end.first - start.first)).coerceIn(0f, 1f)
    return lerpColor(start.second, end.second, t)
}

/** Matches iPadOS 27 AirPods Equalizer: media preview bar, MID band shading, baseline dots / live spectrum, draggable curve & Liquid Glass loupe. */
@Composable
private fun EqualizerSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current

    SubPageScaffold(title = "Equalizer", dark = dark, onBack = { state.pop() }) {
        val equalizer = device?.equalizer ?: return@SubPageScaffold
        Group(
            footer = "AirPods are designed and engineered to faithfully represent music, TV shows, movies, and calls. If you prefer a different sound profile, you can customize how AirPods represent any audio played.",
        ) {
            CheckRow(
                title = "Recommended",
                selected = !equalizer.custom,
                dark = dark,
                onClick = { if (equalizer.custom) actions.setCustomEqualizer(device.id, false) },
            )
            Divider()
            CheckRow(
                title = "Custom",
                selected = equalizer.custom,
                dark = dark,
                onClick = { if (!equalizer.custom) actions.setCustomEqualizer(device.id, true) },
            )
        }

        AnimatedVisibility(
            visible = equalizer.custom,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Group {
                    AppleStyleEqualizerCard(
                        low = equalizer.low,
                        mid = equalizer.mid,
                        high = equalizer.high,
                        onBandChange = { band, next ->
                            actions.setEqualizerBand(device.id, EqualizerBand.entries[band], next)
                        },
                        mediaListener = state.host.mediaListener,
                        dark = dark,
                    )
                }

                val isDefault = listOf(equalizer.low, equalizer.mid, equalizer.high).all { abs(it - 0.5f) < 0.005f }

                Group {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isDefault) {
                                view.couiTick()
                                EqualizerBand.entries.forEach { actions.setEqualizerBand(device.id, it, 0.5f) }
                            }
                            .padding(vertical = 15.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CouiText(
                            text = "Reset",
                            kind = CouiTextKind.ItemTitle,
                            color = if (isDefault) pageColors.summary.copy(alpha = 0.45f) else pageColors.accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleStyleEqualizerCard(
    low: Float,
    mid: Float,
    high: Float,
    onBandChange: (band: Int, value: Float) -> Unit,
    mediaListener: ComponentName,
    dark: Boolean,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val density = LocalDensity.current
    val view = LocalView.current
    val graphHeight = 186.dp
    val maxOffset = with(density) { graphHeight.toPx() } / 2f

    val lowY = lerp(maxOffset, -maxOffset, low.coerceIn(0f, 1f))
    val midY = lerp(maxOffset, -maxOffset, mid.coerceIn(0f, 1f))
    val highY = lerp(maxOffset, -maxOffset, high.coerceIn(0f, 1f))
    val isFlat = abs(low - 0.5f) < 0.005f && abs(mid - 0.5f) < 0.005f && abs(high - 0.5f) < 0.005f

    val (nowPlaying, mediaBridge) = rememberNowPlayingMedia(mediaListener)
    val isPlaying = nowPlaying.isPlaying
    val infiniteTransition = rememberInfiniteTransition(label = "eqSpectrum")
    val spectrumPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spectrumPhase",
    )
    val playEnergy by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "playEnergy",
    )

    val dashColor = pageColors.title.copy(alpha = if (dark) 0.22f else 0.14f)
    val midBandBg = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.045f)
    val haloColor = pageColors.card.compositeOver(pageColors.background)
    val eqBackdrop = rememberCouiBackdrop()
    val lensShader = remember { runCatching { RuntimeShader(EQ_LENS_AGSL) }.getOrNull() }
    var cardRootY by remember { mutableFloatStateOf(0f) }
    var graphRootY by remember { mutableFloatStateOf(0f) }

    fun pathBrush(startY: Float, endY: Float): Brush {
        val stops = (0..20).map { i ->
            val t = i / 20f
            val y = lerp(startY, endY, t)
            t to eqRainbowColor(y, maxOffset)
        }
        return Brush.linearGradient(colorStops = stops.toTypedArray())
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { cardRootY = it.positionInRoot().y },
    ) {
        // Layer 1: couiBackdrop wraps the ENTIRE card (header + divider + graph + labels) so
        // dragging a knob all the way to the top/bottom never samples outside the recorded bounds.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .couiBackdrop(eqBackdrop)
                .background(pageColors.card),
        ) {
            // Live Now Playing bar (hooks into Android MediaSessionManager via EqMediaListenerService)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!nowPlaying.hasNotificationAccess) {
                            Modifier.clickable {
                                view.couiTick()
                                mediaBridge.openNotificationAccessSettings()
                            }
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val artPlaceholder = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(artPlaceholder),
                    contentAlignment = Alignment.Center,
                ) {
                    val art = nowPlaying.artwork
                    if (art != null) {
                        Image(
                            bitmap = art,
                            contentDescription = nowPlaying.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (nowPlaying.hasSession || !nowPlaying.hasNotificationAccess) {
                        Icon(
                            imageVector = AppIcons.MaterialMusicNote,
                            contentDescription = null,
                            tint = pageColors.summary.copy(alpha = 0.65f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val displayTitle = when {
                        !nowPlaying.title.isNullOrBlank() -> nowPlaying.title
                        !nowPlaying.hasNotificationAccess -> "Now Playing"
                        else -> ""
                    }
                    val displaySubtitle = when {
                        !nowPlaying.artist.isNullOrBlank() -> nowPlaying.artist
                        !nowPlaying.hasNotificationAccess -> "Tap to allow Notification Access"
                        else -> ""
                    }
                    if (displayTitle.isNotEmpty()) {
                        Text(
                            text = displayTitle,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = pageColors.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (displaySubtitle.isNotEmpty()) {
                        Text(
                            text = displaySubtitle,
                            fontSize = 13.5.sp,
                            color = pageColors.summary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val canControl = nowPlaying.hasSession || !nowPlaying.hasNotificationAccess
                val btnBg = when {
                    canControl -> pageColors.accent.copy(alpha = if (dark) 0.22f else 0.14f)
                    else -> if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
                }
                val btnTint = if (canControl) pageColors.accent else pageColors.summary.copy(alpha = 0.45f)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(btnBg)
                        .clickable(enabled = canControl) {
                            view.couiTick()
                            mediaBridge.togglePlayPause()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) AppIcons.MaterialPause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = btnTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Divider()

            Spacer(Modifier.height(28.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(graphHeight)
                    .onGloballyPositioned { graphRootY = it.positionInRoot().y }
                    .padding(horizontal = 14.dp),
            ) {
                    // Subtle vertical gradient gray shading behind the MID column (exact iPadOS 27 detail)
                    Row(modifier = Modifier.fillMaxSize()) {
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        (if (dark) 0.40f else 0.16f) to midBandBg,
                                        (if (dark) 0.60f else 0.84f) to midBandBg,
                                        1.0f to Color.Transparent,
                                    ),
                                ),
                        )
                        Spacer(Modifier.weight(1f))
                    }

                    // 3 vertical faded dashed guide columns
                    Row(modifier = Modifier.fillMaxSize()) {
                        val dashCount = (graphHeight / 9.dp).toInt()
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxHeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    for (i in 1..dashCount) {
                                        val t = i.toFloat() / dashCount
                                        val centerDistance = abs(0.5f - t)
                                        val alpha = (1f - centerDistance * 2f).coerceIn(0f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .height(7.dp)
                                                .width(1.dp)
                                                .background(
                                                    dashColor.copy(alpha = dashColor.alpha * alpha * 2.1f),
                                                    RoundedCornerShape(28.dp),
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Baseline blue dots / live mirrored spectrum bars + rainbow cubic-Bezier curve
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val centerY = maxOffset

                        // 38 plump tightly packed dots (paused + curved) / vertical mirrored spectrum pills (playing)
                        // Exact iPadOS 27 loupe-to-dot ratio (10.6 pitches across 84dp loupe, 85% fill / 15% gap)
                        val barCount = 38
                        val pitch = w / barCount
                        val barWidth = pitch * 0.85f
                        val dotRadius = barWidth / 2f
                        val maxHalfBar = 40.dp.toPx()
                        val showBaselineDots = !isFlat || playEnergy > 0.01f

                        val baseBlue = Color(0xFF4EACF9)
                        val midCyan = Color(0xFF68E0FB)
                        val tipAqua = Color(0xFF7BF8EE)

                        if (showBaselineDots) {
                            for (idx in 0 until barCount) {
                                val u = (idx + 0.5f) / barCount
                                val x = u * w
                                // Band gain weight so spectrum reacts naturally to Low / Mid / High boosts
                                val bandGain = when {
                                    u < 0.5f -> lerp(low, mid, u / 0.5f)
                                    else -> lerp(mid, high, (u - 0.5f) / 0.5f)
                                }
                                val gainScale = 0.62f + bandGain * 0.90f
                                // Musical spectral shape matching IMG_0350: warm bass shelf, punchy MID vocal peaks, natural HIGH rolloff
                                val bassShelf = 0.42f * exp(-((u - 0.14f) * (u - 0.14f)) / 0.025f)
                                val midPeak = 0.96f * exp(-((u - 0.52f) * (u - 0.52f)) / 0.032f)
                                val hiTail = 0.24f * (1f - u) * (1f - u)
                                val envelope = (bassShelf + midPeak + hiTail).coerceIn(0.05f, 1.0f)
                                // Multi-frequency organic bar variation (avoids artificial sine scalloping)
                                val jitter = 0.55f + 0.45f * sin(idx * 2.37f + 0.8f) * sin(idx * 1.13f)
                                val wave = (
                                    0.42f +
                                        0.30f * sin(spectrumPhase * 2f + idx * 0.71f) +
                                        0.19f * sin(spectrumPhase * 3f - idx * 1.29f) +
                                        0.14f * sin(spectrumPhase + idx * 2.17f)
                                    ).coerceIn(0.08f, 1f) * (0.65f + 0.55f * jitter)

                                val extH = playEnergy * maxHalfBar * envelope * wave * gainScale
                                val halfH = (dotRadius + extH).coerceAtMost(maxOffset * 0.88f)
                                val top = centerY - halfH
                                val barH = halfH * 2f
                                val heightFrac = (extH / maxHalfBar).coerceIn(0f, 1f)

                                if (heightFrac < 0.08f) {
                                    drawRoundRect(
                                        color = baseBlue,
                                        topLeft = Offset(x - dotRadius, top),
                                        size = Size(barWidth, barH),
                                        cornerRadius = CornerRadius(dotRadius, dotRadius),
                                    )
                                } else {
                                    val tipColor = lerpColor(
                                        baseBlue,
                                        lerpColor(midCyan, tipAqua, heightFrac),
                                        (heightFrac * 1.25f).coerceIn(0f, 1f),
                                    )
                                    val midStopColor = lerpColor(baseBlue, midCyan, heightFrac * 0.45f)
                                    val barBrush = Brush.verticalGradient(
                                        0.0f to tipColor,
                                        0.28f to midStopColor,
                                        0.50f to baseBlue,
                                        0.72f to midStopColor,
                                        1.0f to tipColor,
                                        startY = top,
                                        endY = top + barH,
                                    )
                                    drawRoundRect(
                                        brush = barBrush,
                                        topLeft = Offset(x - dotRadius, top),
                                        size = Size(barWidth, barH),
                                        cornerRadius = CornerRadius(dotRadius, dotRadius),
                                    )
                                }
                            }
                        }

                        // Smooth cubic-Bezier rainbow EQ curve with crisp card-color halo (matching IMG_0350 & IMG_0353)
                        val haloWidth = 9.4.dp.toPx()
                        val strokeWidth = 4.2.dp.toPx()
                        val handleSpan = w * 0.14f

                        val y0 = lowY + maxOffset
                        val y1 = midY + maxOffset
                        val y2 = highY + maxOffset

                        // Left lead-in
                        drawLine(
                            color = haloColor,
                            start = Offset(0f, y0),
                            end = Offset(w / 6f, y0),
                            strokeWidth = haloWidth,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = eqRainbowColor(lowY, maxOffset),
                            start = Offset(0f, y0),
                            end = Offset(w / 6f, y0),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round,
                        )

                        // Low -> Mid cubic Bezier
                        val lowToMid = Path().apply {
                            moveTo(w / 6f, y0)
                            cubicTo(
                                w / 6f + handleSpan, y0,
                                w * 0.5f - handleSpan, y1,
                                w * 0.5f, y1,
                            )
                        }
                        drawPath(color = haloColor, path = lowToMid, style = Stroke(width = haloWidth, cap = StrokeCap.Round))
                        drawPath(brush = pathBrush(lowY, midY), path = lowToMid, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))

                        // Mid -> High cubic Bezier
                        val midToHigh = Path().apply {
                            moveTo(w * 0.5f, y1)
                            cubicTo(
                                w * 0.5f + handleSpan, y1,
                                w * 5f / 6f - handleSpan, y2,
                                w * 5f / 6f, y2,
                            )
                        }
                        drawPath(color = haloColor, path = midToHigh, style = Stroke(width = haloWidth, cap = StrokeCap.Round))
                        drawPath(brush = pathBrush(midY, highY), path = midToHigh, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))

                        // Right lead-out
                        drawLine(
                            color = haloColor,
                            start = Offset(w * 5f / 6f, y2),
                            end = Offset(w, y2),
                            strokeWidth = haloWidth,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = eqRainbowColor(highY, maxOffset),
                            start = Offset(w * 5f / 6f, y2),
                            end = Offset(w, y2),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // LOW / MID / HIGH labels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 18.dp, start = 14.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("LOW", "MID", "HIGH").forEach { label ->
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.6.sp,
                            color = pageColors.summary.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Layer 2: 3 draggable knobs with iPadOS 27 Liquid Glass dome loupe aligned exactly over Graph Box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(x = 0, y = (graphRootY - cardRootY).roundToInt().coerceAtLeast(0)) }
                    .padding(horizontal = 14.dp)
                    .height(graphHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val bandOffsets = listOf(lowY, midY, highY)
                for (i in 0..2) {
                    val currentY = bandOffsets[i]
                    val latestY by rememberUpdatedState(currentY)
                    val knobTopColor = eqRainbowColor(currentY - with(density) { 8.dp.toPx() }, maxOffset)
                    val knobBotColor = eqRainbowColor(currentY + with(density) { 8.dp.toPx() }, maxOffset)
                    var pressed by remember { mutableStateOf(false) }
                    var lastStep by remember { mutableIntStateOf(-1) }
                    val loupeProgress by animateFloatAsState(
                        targetValue = if (pressed) 1f else 0f,
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "eqLoupe",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier.offset { IntOffset(x = 0, y = currentY.roundToInt()) },
                            contentAlignment = Alignment.Center,
                        ) {
                            // Apple iPadOS 27 Liquid Glass loupe: 84dp circular lens with blur -> circleMap refraction
                            if (loupeProgress > 0.01f) {
                                Box(
                                    modifier = Modifier
                                        .size(96.dp)
                                        .graphicsLayer {
                                            alpha = loupeProgress
                                            val s = 0.68f + 0.32f * loupeProgress
                                            scaleX = s
                                            scaleY = s
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // Whisper-light outer elevation shadow only outside the glass perimeter (never darkens interior)
                                    if (dark) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    0.86f to Color.Transparent,
                                                    0.89f to Color.Black.copy(alpha = 0.26f),
                                                    1.0f to Color.Transparent,
                                                    center = Offset(size.width / 2f, size.height / 2f + 1.5.dp.toPx()),
                                                    radius = size.minDimension / 2f,
                                                ),
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(84.dp)
                                            .drawCouiBackdrop(
                                                backdrop = eqBackdrop,
                                                shape = { CircleShape },
                                                effects = {
                                                    if (lensShader != null && size.width > 0f && size.height > 0f) {
                                                        // Calibrated from iOS 27.2 .glassEffect(.clear) dot edge ramp on opaque backdrop
                                                        val blurPx = 2.8.dp.toPx()
                                                        val pad = ceil(blurPx)
                                                        padding = pad
                                                        val radius = size.minDimension * 0.5f
                                                        lensShader.setFloatUniform("size", size.width, size.height)
                                                        lensShader.setFloatUniform("offset", pad, pad)
                                                        lensShader.setFloatUniform("refractionHeight", radius * 0.444f)
                                                        lensShader.setFloatUniform("refractionAmount", radius * 1.333f)
                                                        lensShader.setFloatUniform("isDark", if (dark) 1f else 0f)
                                                        val blurEffect = AndroidRenderEffect.createBlurEffect(
                                                            blurPx,
                                                            blurPx,
                                                            AndroidShader.TileMode.CLAMP,
                                                        )
                                                        val lensEffect = AndroidRenderEffect.createRuntimeShaderEffect(
                                                            lensShader,
                                                            "content",
                                                        )
                                                        renderEffect = AndroidRenderEffect
                                                            .createChainEffect(lensEffect, blurEffect)
                                                            .asComposeRenderEffect()
                                                    }
                                                },
                                            ),
                                    )
                                }
                            }

                            // Generous 56dp vertical-drag hit area centered on the crisp 19.5dp knob (pops loupe immediately on touch down)
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .pointerInput(maxOffset) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            down.consume()
                                            var dragY = latestY
                                            pressed = true
                                            view.couiTick()
                                            try {
                                                verticalDrag(down.id) { change ->
                                                    val delta = change.positionChange().y
                                                    if (delta != 0f) {
                                                        change.consume()
                                                        dragY = (dragY + delta).coerceIn(-maxOffset, maxOffset)
                                                        val nextNorm = (1f - (dragY / (2f * maxOffset) + 0.5f)).coerceIn(0f, 1f)
                                                        onBandChange(i, nextNorm)
                                                        val step = (nextNorm * 20f).roundToInt()
                                                        if (step != lastStep) {
                                                            lastStep = step
                                                            view.couiSliderTick()
                                                        }
                                                    }
                                                }
                                            } finally {
                                                pressed = false
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(19.5.dp)
                                        .background(
                                            Brush.verticalGradient(listOf(knobTopColor, knobBotColor)),
                                            CircleShape,
                                        )
                                        .border(2.2.dp, haloColor, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun AutomaticConnectionsSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Connect to This Phone", dark = dark, onBack = { state.pop() }) {
        Group {
            CheckRow(
                title = "Automatically",
                selected = state.smartRoutingMode == "Automatically",
                dark = dark,
                onClick = { state.smartRoutingMode = "Automatically" },
            )
            Divider()
            CheckRow(
                title = "When Last Connected to This Phone",
                selected = state.smartRoutingMode == "When Last Connected",
                dark = dark,
                onClick = { state.smartRoutingMode = "When Last Connected" },
            )
        }
        Group(title = "Smart Routing Rules") {
            SwitchRow(
                title = "Phone Call Routing",
                subtitle = "Switch AirPods to this phone for incoming calls",
                checked = state.smartRoutingPhoneCalls,
                onCheckedChange = { state.smartRoutingPhoneCalls = it },
                dark = dark,
            )
            Divider()
            SwitchRow(
                title = "Media Audio Routing",
                subtitle = "Claim audio when media starts playing on this phone",
                checked = state.smartRoutingMediaAudio,
                onCheckedChange = { state.smartRoutingMediaAudio = it },
                dark = dark,
            )
            Divider()
            SwitchRow(
                title = "Only Connect by These Rules",
                subtitle = "Hold system Bluetooth-on auto-connect (Xposed)",
                checked = state.smartRoutingHoldBootReconnect,
                onCheckedChange = { state.smartRoutingHoldBootReconnect = it },
                dark = dark,
            )
        }
    }
}

/** Matches IMG_0339 — Microphone + LibrePods Hi-Res Mic */
@Composable
private fun MicrophoneSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Microphone", dark = dark, onBack = { state.pop() }) {
        Group {
            MicrophoneMode.entries.forEachIndexed { idx, mode ->
                if (idx > 0) Divider()
                CheckRow(
                    title = mode.label,
                    selected = state.microphoneMode == mode,
                    dark = dark,
                    onClick = { state.microphoneMode = mode },
                )
            }
        }

        Group(title = "LibrePods Hi-Res Microphone") {
            HighlightSlot("hi_res_mic", state, dark) {
                SwitchRow(
                    title = "Hi-Res AAC-ELD Microphone",
                    subtitle = "Use 48 kHz AACP mic stream instead of low-bitrate HFP",
                    checked = state.hiResMicEnabled,
                    onCheckedChange = { state.hiResMicEnabled = it },
                    dark = dark,
                )
            }
            Divider()
            SwitchRow(
                title = "Only for Bluetooth-Mic Apps",
                subtitle = "Keep phone mic for apps that don't request SCO",
                checked = state.hiResMicOnlyBtApps,
                onCheckedChange = { state.hiResMicOnlyBtApps = it },
                dark = dark,
                enabled = state.hiResMicEnabled,
            )
        }
    }
}

/** Matches IMG_0335 — Hearing Health */
@Composable
private fun HearingHealthSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Hearing Health", dark = dark, onBack = { state.pop() }) {
        Group(
            title = "Hearing Health",
            footer = "AirPods Pro can help protect your hearing. You can also use them with an audiogram to match your unique ability to hear.",
        ) {
            NavRow(
                title = "Hearing Protection",
                value = if (state.loudSoundReduction) "On" else "Off",
                dark = dark,
                onClick = { state.push(SubRoute.HearingProtection) },
            )
            Divider()
            NavRow(
                title = "Hearing Assistance",
                value = if (state.hearingAssistanceEnabled) "On" else "Off",
                dark = dark,
                onClick = { state.push(SubRoute.HearingAssistance) },
            )
            Divider()
            NavRow(
                title = "Transparency Customization",
                dark = dark,
                onClick = { state.push(SubRoute.TransparencyCustomization) },
            )
            Divider()
            ActionRow(
                title = "Take a Hearing Test",
                dark = dark,
                onClick = { state.push(SubRoute.HearingAssistance) },
            )
        }
    }
}

/** Matches IMG_0336, IMG_0358 & IMG_0359 — Hearing Protection & EN 352 Setup */
@Composable
private fun HearingProtectionSubPage(state: LibrePodsUiState, dark: Boolean) {
    val showEn352Sheet = remember { mutableStateOf(false) }
    SubPageScaffold(title = "Hearing Protection", dark = dark, onBack = { state.pop() }) {
        if (state.en352ProtectionEnabled) {
            Group(
                title = "Workplace Use",
                footer = "EN 352 Protection limits the maximum level of media to 82 dBA and meets applicable EN 352 Standard requirements for personal hearing protection.",
            ) {
                NavRow(
                    title = "EN 352 Protection is On",
                    dark = dark,
                    showChevron = false,
                )
                Divider()
                NavRow(
                    title = "Loud Sound Reduction",
                    value = "On",
                    dark = dark,
                    showChevron = false,
                )
                Divider()
                NavRow(
                    title = "Media Volume Limit",
                    value = "82 dBA",
                    dark = dark,
                    showChevron = false,
                )
                Divider()
                ActionRow(
                    title = "Turn Off EN 352 Protection",
                    dark = dark,
                    onClick = { state.en352ProtectionEnabled = false },
                )
            }
        } else {
            Group(
                title = "Environmental Noise",
                footer = "Loud Sound Reduction is not active in Off mode.",
            ) {
                HighlightSlot("loud_sound_reduction", state, dark) {
                    SwitchRow(
                        title = "Loud Sound Reduction",
                        subtitle = "Actively reduce loud environmental sounds in Transparency and Adaptive modes",
                        checked = state.loudSoundReduction,
                        onCheckedChange = { state.loudSoundReduction = it },
                        dark = dark,
                    )
                }
            }

            Group(
                title = "Workplace Use",
                footer = "EN 352 Protection limits the maximum level of media to 82 dBA and meets applicable EN 352 Standard requirements for personal hearing protection.",
            ) {
                HighlightSlot("en352_protection", state, dark) {
                    ActionRow(
                        title = "Set Up EN 352 Protection",
                        dark = dark,
                        onClick = { showEn352Sheet.value = true },
                    )
                }
            }
        }
    }
    En352SetupSheet(
        visible = showEn352Sheet,
        dark = dark,
        onTurnOn = {
            state.en352ProtectionEnabled = true
            state.loudSoundReduction = true
            showEn352Sheet.value = false
        },
    )
}

/** Matches IMG_0337 — Hearing Assistance */
@Composable
private fun HearingAssistanceSubPage(state: LibrePodsUiState, dark: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current

    SubPageScaffold(title = "Hearing Assistance", dark = dark, onBack = { state.pop() }) {
        Group {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Hearing Assistance",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = pageColors.title,
                )
                CouiText(
                    text = "AirPods Pro can use the results of a hearing test or an audiogram from an audiologist to make adjustments that support your hearing.",
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.hearingHealth(), contentDescription = null, tint = pageColors.accent, modifier = Modifier.size(26.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        CouiText(text = "Hearing Aid", kind = CouiTextKind.ItemTitle, color = pageColors.title)
                        CouiText(
                            text = "If you have mild or moderate hearing loss, AirPods Pro can boost voices and sounds around you.",
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.equalizer(), contentDescription = null, tint = pageColors.accent, modifier = Modifier.size(26.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        CouiText(text = "Media Assist", kind = CouiTextKind.ItemTitle, color = pageColors.title)
                        CouiText(
                            text = "AirPods Pro can make adjustments that improve the clarity of music, videos, and calls.",
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        view.couiTick()
                        state.hearingAssistanceEnabled = !state.hearingAssistanceEnabled
                    },
                    dark = dark,
                    style = CouiButtonStyle.Primary,
                ) {
                    CouiText(
                        text = if (state.hearingAssistanceEnabled) "Disable Hearing Aid" else "Enable Hearing Aid",
                        kind = CouiTextKind.Button,
                    )
                }
            }
        }
    }
}

@Composable
private fun TransparencySubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Transparency", dark = dark, onBack = { state.pop() }) {
        Group(title = "Custom Transparency Mode") {
            LabeledSlider("Amplification", state.transparencyAmplification, { state.transparencyAmplification = it }, dark)
            Divider()
            LabeledSlider("Balance", state.transparencyBalance, { state.transparencyBalance = it }, dark)
            Divider()
            LabeledSlider("Tone", state.transparencyTone, { state.transparencyTone = it }, dark)
            Divider()
            LabeledSlider("Ambient Noise Reduction", state.transparencyAmbientReduction, { state.transparencyAmbientReduction = it }, dark)
        }
    }
}

@Composable
private fun LabeledSlider(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    dark: Boolean,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var lastStep by remember { mutableIntStateOf(-1) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            CouiText(text = title, kind = CouiTextKind.ItemTitle, color = pageColors.title)
            CouiText(text = "${(value * 100).roundToInt()}%", kind = CouiTextKind.ItemValue, color = pageColors.summary)
        }
        Slider(
            modifier = Modifier.fillMaxWidth(),
            value = value,
            hapticEnabled = false,
            onValueChange = { next ->
                onValueChange(next)
                val step = (next * 20f).roundToInt()
                if (step != lastStep) {
                    lastStep = step
                    view.couiSliderTick()
                }
            },
            dark = dark,
        )
    }
}

/** Matches IMG_0340 — Controls & Gestures */
@Composable
private fun ControlsAndGesturesSubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Controls & Gestures", dark = dark, onBack = { state.pop() }) {
        Group(title = "Press and Hold AirPods") {
            NavRow(
                title = "Left",
                value = state.leftPressHoldAction.label,
                dark = dark,
                onClick = { state.push(SubRoute.PressAndHold(isLeft = true)) },
            )
            Divider()
            NavRow(
                title = "Right",
                value = state.rightPressHoldAction.label,
                dark = dark,
                onClick = { state.push(SubRoute.PressAndHold(isLeft = false)) },
            )
        }

        Group(title = "Call Controls") {
            NavRow(
                title = "Answer Call",
                value = "Press Once",
                dark = dark,
                showChevron = false,
            )
            Divider()
            HighlightSlot("call_controls", state, dark) {
                DropdownRow(
                    title = "Mute & Unmute",
                    selected = state.muteUnmuteGesture,
                    options = PressGesture.entries,
                    labelFor = { it.label },
                    dark = dark,
                    onSelect = { state.muteUnmuteGesture = it },
                )
            }
            Divider()
            DropdownRow(
                title = "End Call",
                selected = state.endCallGesture,
                options = PressGesture.entries,
                labelFor = { it.label },
                dark = dark,
                onSelect = { state.endCallGesture = it },
            )
        }

        Group(
            title = "Gestures",
            footer = "When using AirPods for camera actions, Press Once disables media controls and Press and Hold disables listening mode and assistant gestures.",
        ) {
            HighlightSlot("head_gestures", state, dark) {
                SwitchRow(
                    title = "Head Gestures",
                    subtitle = "Nod yes or shake no to accept or decline calls",
                    checked = state.headGesturesEnabled,
                    onCheckedChange = { state.headGesturesEnabled = it },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("camera_remote", state, dark) {
                DropdownRow(
                    title = "Camera Remote",
                    selected = state.cameraRemoteAction,
                    options = CameraRemoteAction.entries,
                    labelFor = { it.label },
                    dark = dark,
                    onSelect = { state.cameraRemoteAction = it },
                )
            }
        }
    }
}

/** Matches IMG_0341 — Press and Hold Left / Right */
@Composable
private fun PressAndHoldSubPage(isLeft: Boolean, state: LibrePodsUiState, device: DeviceUiState?, dark: Boolean) {
    val action = if (isLeft) state.leftPressHoldAction else state.rightPressHoldAction
    val cycleList = if (isLeft) state.leftCycleModes else state.rightCycleModes
    val modes = device?.listeningMode?.modes.orEmpty()

    SubPageScaffold(title = if (isLeft) "Left" else "Right", dark = dark, onBack = { state.pop() }) {
        Group {
            PressHoldAction.entries.forEachIndexed { idx, opt ->
                if (idx > 0) Divider()
                CheckRow(
                    title = opt.label,
                    selected = action == opt,
                    dark = dark,
                    onClick = {
                        if (isLeft) state.leftPressHoldAction = opt else state.rightPressHoldAction = opt
                    },
                )
            }
        }

        if (action == PressHoldAction.ListeningMode) {
            Group(
                title = "Listening Mode",
                footer = "Press and hold the stem to cycle between the selected listening modes.",
            ) {
                modes.forEachIndexed { idx, mode ->
                    if (idx > 0) Divider()
                    val isChecked = mode in cycleList
                    CheckRow(
                        title = mode.label,
                        subtitle = mode.description,
                        selected = isChecked,
                        dark = dark,
                        leadingIcon = {
                            val modeAccent = CouiTheme.colorSchemeFor(dark).accent
                            when (mode) {
                                ListeningMode.Off -> Image(
                                    painterResource(R.drawable.lpui_ic_noise_cancellation),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(modeAccent),
                                    modifier = Modifier.size(22.dp),
                                )
                                ListeningMode.Transparency -> Image(
                                    painterResource(R.drawable.lpui_ic_transparency),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(modeAccent),
                                    modifier = Modifier.size(22.dp),
                                )
                                ListeningMode.Adaptive -> Image(
                                    painterResource(R.drawable.lpui_ic_adaptive),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(modeAccent),
                                    modifier = Modifier.size(22.dp),
                                )
                                ListeningMode.NoiseCancellation -> Image(
                                    painterResource(R.drawable.lpui_ic_noise_cancellation),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(modeAccent),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        },
                        onClick = {
                            if (isChecked) {
                                if (cycleList.size > 2) cycleList.remove(mode)
                            } else {
                                cycleList.add(mode)
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Matches IMG_0345 & IMG_0346 — Accessibility */
@Composable
private fun AccessibilitySubPage(state: LibrePodsUiState, dark: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var lastToneStep by remember { mutableIntStateOf(-1) }

    SubPageScaffold(title = "Accessibility", dark = dark, onBack = { state.pop() }) {
        HighlightSlot("press_speed", state, dark) {
            Group(
                title = "Press Speed",
                footer = "Adjust the speed required to press two or three times on your AirPods.",
            ) {
                PressSpeed.entries.forEachIndexed { idx, opt ->
                    if (idx > 0) Divider()
                    CheckRow(
                        title = opt.label,
                        selected = state.pressSpeed == opt,
                        dark = dark,
                        onClick = { state.pressSpeed = opt },
                    )
                }
            }
        }

        Group(
            title = "Press and Hold Duration",
            footer = "Adjust the duration required to press and hold on your AirPods.",
        ) {
            PressDuration.entries.forEachIndexed { idx, opt ->
                if (idx > 0) Divider()
                CheckRow(
                    title = opt.label,
                    selected = state.pressDuration == opt,
                    dark = dark,
                    onClick = { state.pressDuration = opt },
                )
            }
        }

        Group(title = "Audio & Noise Control") {
            HighlightSlot("one_airpod_anc", state, dark) {
                SwitchRow(
                    title = "Noise Cancellation with One AirPod",
                    subtitle = "Allow noise cancellation when only one AirPod is in your ear",
                    checked = state.oneAirPodAnc,
                    onCheckedChange = { state.oneAirPodAnc = it },
                    dark = dark,
                )
            }
        }

        Group(
            title = "Tone Volume",
            footer = "Adjust the tone volume of sound effects played by AirPods.",
        ) {
            HighlightSlot("tone_volume", state, dark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CouiText(
                            text = "Sound Effects",
                            kind = CouiTextKind.ItemTitle,
                            color = pageColors.title,
                        )
                        CouiText(
                            text = "${(state.toneVolume * 100).roundToInt()}%",
                            kind = CouiTextKind.ItemValue,
                            color = pageColors.summary,
                        )
                    }
                    Slider(
                        modifier = Modifier.fillMaxWidth(),
                        value = state.toneVolume,
                        hapticEnabled = false,
                        onValueChange = { next ->
                            state.toneVolume = next
                            val step = (next * 20f).roundToInt()
                            if (step != lastToneStep) {
                                lastToneStep = step
                                view.couiSliderTick()
                            }
                        },
                        dark = dark,
                    )
                }
            }
        }

        Group(title = "Volume Control") {
            HighlightSlot("volume_swipe", state, dark) {
                SwitchRow(
                    title = "Volume Swipe",
                    subtitle = "Swipe up or down on the touch control to adjust media and call volume",
                    checked = state.volumeSwipeEnabled,
                    onCheckedChange = { state.volumeSwipeEnabled = it },
                    dark = dark,
                )
            }
        }

        if (state.volumeSwipeEnabled) {
            Group(
                title = "Swipe Wait Time",
                footer = "To prevent unintended volume adjustments, select preferred wait time between swipes.",
            ) {
                SwipeWait.entries.forEachIndexed { idx, opt ->
                    if (idx > 0) Divider()
                    CheckRow(
                        title = opt.label,
                        selected = state.volumeSwipeWait == opt,
                        dark = dark,
                        onClick = { state.volumeSwipeWait = opt },
                    )
                }
            }
        }
    }
}

/** Matches IMG_0347 — Battery */
@Composable
private fun BatterySubPage(state: LibrePodsUiState, dark: Boolean) {
    SubPageScaffold(title = "Battery", dark = dark, onBack = { state.pop() }) {
        Group(
            footer = "AirPods batteries, like all rechargeable batteries, have a limited lifespan and may eventually need to be serviced or recycled.",
        ) {
            HighlightSlot("optimized_charge_limit", state, dark) {
                SwitchRow(
                    title = "Optimized Charge Limit",
                    subtitle = "Learn from daily usage to decide when to charge to an optimized limit or full charge",
                    checked = state.optimizedChargeLimit,
                    onCheckedChange = { state.optimizedChargeLimit = it },
                    dark = dark,
                )
            }
            Divider()
            HighlightSlot("charging_notifications", state, dark) {
                SwitchRow(
                    title = "Charging Notifications",
                    subtitle = "Remind you when battery is low and notify when AirPods are fully charged",
                    checked = state.chargingNotifications,
                    onCheckedChange = { state.chargingNotifications = it },
                    dark = dark,
                )
            }
        }
    }
}

/** Matches IMG_0349 — Privacy & Sensors */
@Composable
private fun PrivacyAndSensorsSubPage(state: LibrePodsUiState, dark: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    SubPageScaffold(title = "Privacy & Sensors", dark = dark, onBack = { state.pop() }) {
        Group(title = "Privacy") {
            HighlightSlot("heart_rate", state, dark) {
                SwitchRow(
                    title = "Heart Rate",
                    subtitle = "Allow LibrePods to read optical heart rate sensors on AirPods Pro 3",
                    checked = state.heartRateSensorEnabled,
                    onCheckedChange = { state.heartRateSensorEnabled = it },
                    dark = dark,
                )
            }
        }

        if (state.heartRateSensorEnabled) {
            Group(title = "Live Reading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.heart(), contentDescription = null, tint = IosRed, modifier = Modifier.size(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text("72 BPM", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = pageColors.title)
                        CouiText(text = "In-ear PPG sensor active", kind = CouiTextKind.ItemSummary, color = pageColors.summary)
                    }
                }
            }
        }
    }
}

/** Outlined ear with a small filled shield, set apart from the ear by a gap. */
@Composable
private fun HearingShieldIcon(tint: Color, size: Dp = 64.dp) {
    val ear = rememberVectorPainter(AppIcons.hearingHealth())
    Canvas(
        Modifier
            .size(size)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        with(ear) { draw(this@Canvas.size, colorFilter = ColorFilter.tint(tint)) }
        val width = this.size.width * 0.36f
        val height = width * 1.18f
        val left = this.size.width - width - this.size.width * 0.04f
        val top = this.size.height - height - this.size.height * 0.05f
        val shield = Path().apply {
            // Point at the top, straight shoulders, sides curving to a point at the bottom
            moveTo(left + width / 2f, top)
            lineTo(left + width, top + height * 0.18f)
            lineTo(left + width, top + height * 0.50f)
            cubicTo(
                left + width, top + height * 0.76f,
                left + width * 0.78f, top + height * 0.92f,
                left + width / 2f, top + height,
            )
            cubicTo(
                left + width * 0.22f, top + height * 0.92f,
                left, top + height * 0.76f,
                left, top + height * 0.50f,
            )
            lineTo(left, top + height * 0.18f)
            close()
        }
        val corner = width * 0.12f
        val gap = width * 0.22f
        drawPath(shield, tint, style = Stroke(corner + gap * 2f, join = StrokeJoin.Round), blendMode = BlendMode.Clear)
        drawPath(shield, tint)
        drawPath(shield, tint, style = Stroke(corner, join = StrokeJoin.Round))
    }
}

@Composable
internal fun En352SetupSheet(
    visible: MutableState<Boolean>,
    dark: Boolean,
    onTurnOn: () -> Unit,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current

    BottomSheet(
        visible = visible,
        sheetHeight = null,
        colors = CouiDialogDefaults.themeColors(dark),
        material = if (CouiDialogDefaults.isMaterialSupported()) {
            CouiSheetDefaults.material(dark)
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val couiColors = CouiTheme.colorSchemeFor(dark)
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                HearingShieldIcon(tint = pageColors.accent)
            }

            Text(
                text = "EN 352 Protection",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = pageColors.title,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(couiColors.controlAccent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.check(),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
                CouiText(
                    text = "EN 352 Protection ensures your AirPods Pro meet applicable EN 352 Standard requirements for personal hearing protection.",
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(26.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.headphones(),
                        contentDescription = null,
                        tint = pageColors.accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
                CouiText(
                    text = "Your AirPods Pro will actively reduce your exposure to loud environmental sounds and will limit the maximum level of media to 82 dBA.",
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(2.dp))

            Text(
                text = "Note: EN 352 is off when there is no battery charge. Properly fitting and functioning AirPods Pro are required for EN 352 to work as intended.\n\nWith Hearing Aid feature on, Transparency mode does not meet EN 352 Standard requirements.",
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = pageColors.summary.copy(alpha = 0.65f),
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        view.couiTick()
                        onTurnOn()
                    },
                    dark = dark,
                    style = CouiButtonStyle.Primary,
                ) {
                    CouiText(text = "Turn On EN 352 Protection", kind = CouiTextKind.Button)
                }
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        view.couiTick()
                        visible.value = false
                    },
                    dark = dark,
                    style = CouiButtonStyle.Secondary,
                ) {
                    CouiText(text = "Cancel", kind = CouiTextKind.Button)
                }
            }
        }
    }
}

/** Native COUI BottomSheet for AirPods firmware & protocol version info. */
@Composable
internal fun VersionInfoSheet(
    info: DeviceInfo,
    connected: Boolean,
    visible: MutableState<Boolean>,
    dark: Boolean,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current

    BottomSheet(
        visible = visible,
        sheetHeight = null,
        colors = CouiDialogDefaults.themeColors(dark),
        material = if (CouiDialogDefaults.isMaterialSupported()) {
            CouiSheetDefaults.material(dark)
        } else {
            null
        },
        titleContent = {
            Text(
                text = "Version",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = pageColors.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingButton = CouiSheetButton(
            label = "Done",
            onClick = {
                view.couiTick()
                visible.value = false
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CouiPageDefaults.shape)
                    .background(pageColors.card),
            ) {
                NavRow(
                    title = "Firmware Version",
                    value = info.firmwareVersion,
                    dark = dark,
                    showChevron = false,
                    copyValue = info.firmwareVersion,
                )
                info.caseFirmwareVersion?.let { version ->
                    Divider()
                    NavRow(
                        title = "Case Firmware",
                        value = version,
                        dark = dark,
                        showChevron = false,
                        copyValue = version,
                    )
                }
                Divider()
                NavRow(
                    title = "Model Number",
                    value = info.modelNumber,
                    dark = dark,
                    showChevron = false,
                    copyValue = info.modelNumber,
                )
                Divider()
                NavRow(
                    title = "AACP Protocol",
                    value = if (connected) "Connected (L2CAP)" else "Not Connected",
                    dark = dark,
                    showChevron = false,
                    copyValue = if (connected) "Connected (L2CAP)" else "Not Connected",
                )
            }
        }
    }
}

/** Native COUI BottomSheet for inspecting a Nearby / Offline device without hijacking the AirPods tab. */
@Composable
internal fun DeviceInfoSheet(
    device: DeviceUiState?,
    visible: MutableState<Boolean>,
    dark: Boolean,
    usePodIcons: Boolean = true,
    onConnect: (String) -> Unit,
    onRequestForget: (DeviceUiState) -> Unit,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var serialRevealed by remember(device?.id) { mutableStateOf(false) }

    BottomSheet(
        visible = visible,
        sheetHeight = null,
        colors = CouiDialogDefaults.themeColors(dark),
        material = if (CouiDialogDefaults.isMaterialSupported()) {
            CouiSheetDefaults.material(dark)
        } else {
            null
        },
        titleContent = {
            val title = device?.info?.name.orEmpty()
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = pageColors.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingButton = CouiSheetButton(
            label = "Done",
            onClick = {
                view.couiTick()
                visible.value = false
            },
        ),
    ) {
        val current = device ?: return@BottomSheet
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Compact centered device status & live BLE battery strip (no duplicate title)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (current.nearby) {
                    DeviceCompactBatteryRow(
                        info = current.info,
                        battery = current.battery,
                        usePodIcons = usePodIcons,
                        dark = dark,
                    )
                } else {
                    CouiText(
                        text = "Not Connected · ${current.lastConnectedLabel}",
                        kind = CouiTextKind.ItemSummary,
                        color = pageColors.summary,
                    )
                }
            }

            // Cached About info card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(pageColors.card),
            ) {
                NavRow(
                    title = "Model Name",
                    value = current.info.modelName,
                    dark = dark,
                    showChevron = false,
                    copyValue = current.info.modelName,
                )
                Divider()
                NavRow(
                    title = "Model Number",
                    value = current.info.modelNumber,
                    dark = dark,
                    showChevron = false,
                    copyValue = current.info.modelNumber,
                )
                Divider()
                NavRow(
                    title = "Serial Number",
                    value = if (serialRevealed) current.info.serialNumber else current.info.serialMasked,
                    dark = dark,
                    showChevron = false,
                    copyValue = current.info.serialNumber,
                    onClick = { serialRevealed = !serialRevealed },
                )
                Divider()
                NavRow(
                    title = "Version",
                    value = current.info.firmwareVersion,
                    dark = dark,
                    showChevron = false,
                    copyValue = current.info.firmwareVersion,
                )
            }

            // Primary Connect + Secondary Forget
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        view.couiTick()
                        visible.value = false
                        onConnect(current.id)
                    },
                    dark = dark,
                    style = CouiButtonStyle.Primary,
                ) {
                    CouiText(text = "Connect", kind = CouiTextKind.Button)
                }
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        view.couiTick()
                        visible.value = false
                        onRequestForget(current)
                    },
                    dark = dark,
                    style = CouiButtonStyle.Secondary,
                ) {
                    CouiText(text = "Forget This Device", kind = CouiTextKind.Button, color = IosRed)
                }
            }
        }
    }
}
