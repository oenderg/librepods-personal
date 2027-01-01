package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import androidx.annotation.StringRes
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
import androidx.compose.ui.draw.alpha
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow

@Composable
internal fun SubRouteHost(
    route: SubRoute,
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
    dark: Boolean,
) {
    val device = devices().activeDevice
    when (route) {
        SubRoute.AudioAndRouting -> AudioAndRoutingSubPage(state, device, actions, dark)
        SubRoute.Equalizer -> EqualizerSubPage(state, device, actions, dark)
        SubRoute.AutomaticConnections -> AutomaticConnectionsSubPage(state, device, actions, dark)
        SubRoute.Microphone -> MicrophoneSubPage(state, device, actions, dark)
        SubRoute.HiResMicrophone -> HiResMicrophoneSubPage(state, dark)
        SubRoute.HearingHealth -> HearingHealthSubPage(state, device, actions, dark)
        SubRoute.HearingProtection -> HearingProtectionSubPage(state, device, actions, dark)
        SubRoute.HearingAssistance -> HearingAssistanceSubPage(state, dark)
        SubRoute.TransparencyCustomization -> TransparencySubPage(state, device, actions, dark)
        SubRoute.ControlsAndGestures -> ControlsAndGesturesSubPage(state, device, actions, dark)
        is SubRoute.PressAndHold -> PressAndHoldSubPage(route.isLeft, state, device, actions, dark)
        SubRoute.Accessibility -> AccessibilitySubPage(state, device, actions, dark)
        SubRoute.Battery -> BatterySubPage(state, device, actions, dark)
        SubRoute.PrivacyAndSensors -> PrivacyAndSensorsSubPage(state, device, actions, dark)

        // App Settings subpages
        SubRoute.AppAppearance -> AppAppearanceSubPage(state, dark)
        SubRoute.AppOverlays -> AppOverlaysSubPage(state, dark)
        SubRoute.AppNotifications -> AppNotificationsSubPage(state, dark)
        SubRoute.AppAdvanced -> AppAdvancedSubPage(state, dark)
        SubRoute.AppBleSettings -> AppBleSettingsSubPage(state, dark)
        SubRoute.AppUiExperiments -> AppUiExperimentsSubPage(state, dark)
        SubRoute.AppAbout -> AppAboutSubPage(state, dark)
        SubRoute.AppLicenses -> AppLicensesSubPage(state, dark)
        SubRoute.Search -> SearchSubPage(state, devices().activeDevice, dark)
    }
}

@Composable
private fun EqualizerRow(equalizer: EqualizerState, dark: Boolean) {
    NavRow(
        setting = SettingSpecs.Equalizer,
        value = stringResource(if (equalizer.custom) R.string.lpui_custom else R.string.lpui_recommended),
        dark = dark,
    )
}

@Composable
private fun OffModeGroup(device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    if (!isAvailable(SettingSpecs.OffListeningMode)) return
    val listening = device?.listeningMode ?: return
    Group(
        footer = stringResource(R.string.lpui_off_listening_mode_footer),
    ) {
        SwitchRow(
            setting = SettingSpecs.OffListeningMode,
            checked = listening.offAllowed,
            onCheckedChange = { actions.setOffModeAllowed(device.id, it) },
            dark = dark,
        )
    }
}

/** Matches IMG_0334 — Audio & Routing (ColorOS-native grouped layout) */
@Composable
private fun AudioAndRoutingSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    SubPageScaffold(SubRoute.AudioAndRouting, dark, onBack = { state.pop() }) {
        val settings = device?.settings ?: return@SubPageScaffold
        fun change(change: SettingChange) = actions.change(device.id, change)

        SettingGroup(title = stringResource(R.string.lpui_adaptive_audio)) {
            row(SettingSpecs.PersonalizedVolume) {
                SwitchRow(
                    setting = SettingSpecs.PersonalizedVolume,
                    checked = settings.personalizedVolume == true,
                    onCheckedChange = { change(SettingChange.PersonalizedVolume(it)) },
                    dark = dark,
                )
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_audio_routing)) {
            row(SettingSpecs.AutomaticEarDetection) {
                SwitchRow(
                    setting = SettingSpecs.AutomaticEarDetection,
                    checked = settings.earDetection == true,
                    onCheckedChange = { change(SettingChange.EarDetection(it)) },
                    dark = dark,
                )
            }
            row(SettingSpecs.DisconnectWhenNotWearing) {
                val missing = when {
                    !settings.canDisconnectAudio -> R.string.lpui_needs_root_module
                    settings.earDetection == false -> R.string.lpui_disconnect_when_not_wearing_needs_ear_detection
                    else -> null
                }
                SwitchRow(
                    setting = SettingSpecs.DisconnectWhenNotWearing,
                    checked = settings.disconnectWhenNotWearing == true,
                    onCheckedChange = { change(SettingChange.DisconnectWhenNotWearing(it)) },
                    dark = dark,
                    subtitle = missing?.let { stringResource(it) },
                    enabled = missing == null,
                )
            }
            row(SettingSpecs.ConnectToThisPhone) {
                NavRow(
                    setting = SettingSpecs.ConnectToThisPhone,
                    value = settings.connectionRule?.let { stringResource(it.shortLabel) },
                    dark = dark,
                )
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_sound)) {
            row(SettingSpecs.Equalizer) { device.equalizer?.let { EqualizerRow(it, dark) } }
            row(SettingSpecs.Microphone) {
                NavRow(
                    setting = SettingSpecs.Microphone,
                    value = settings.microphone?.let { stringResource(it.shortLabel) },
                    dark = dark,
                )
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_playback_and_case)) {
            row(SettingSpecs.PauseFallingAsleep) {
                SwitchRow(
                    setting = SettingSpecs.PauseFallingAsleep,
                    checked = settings.pauseWhenAsleep == true,
                    onCheckedChange = { change(SettingChange.PauseWhenAsleep(it)) },
                    dark = dark,
                )
            }
            row(SettingSpecs.ChargingCaseSounds) {
                SwitchRow(
                    setting = SettingSpecs.ChargingCaseSounds,
                    checked = state.chargingCaseSounds,
                    onCheckedChange = { state.chargingCaseSounds = it },
                    dark = dark,
                )
            }
        }

        OffModeGroup(device, actions, dark)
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

    SubPageScaffold(SubRoute.Equalizer, dark, onBack = { state.pop() }) {
        val equalizer = device?.equalizer ?: return@SubPageScaffold
        Group(
            footer = stringResource(R.string.lpui_equalizer_footer),
        ) {
            CheckRow(
                title = stringResource(R.string.lpui_recommended),
                selected = !equalizer.custom,
                dark = dark,
                onClick = { if (equalizer.custom) actions.setCustomEqualizer(device.id, false) },
            )
            Divider()
            CheckRow(
                title = stringResource(R.string.lpui_custom),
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
                        modifier = Modifier.inactive(!LocalPageEnabled.current),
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
                val canReset = !isDefault && LocalPageEnabled.current

                Group {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = canReset) {
                                view.couiTick()
                                EqualizerBand.entries.forEach { actions.setEqualizerBand(device.id, it, 0.5f) }
                            }
                            .padding(vertical = 15.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CouiText(
                            text = stringResource(R.string.lpui_reset),
                            kind = CouiTextKind.ItemTitle,
                            color = if (!canReset) pageColors.summary.copy(alpha = 0.45f) else pageColors.accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleStyleEqualizerCard(
    modifier: Modifier,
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
        modifier = modifier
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
                        !nowPlaying.hasNotificationAccess -> stringResource(R.string.lpui_now_playing)
                        else -> ""
                    }
                    val displaySubtitle = when {
                        !nowPlaying.artist.isNullOrBlank() -> nowPlaying.artist
                        !nowPlaying.hasNotificationAccess -> stringResource(R.string.lpui_now_playing_allow_access)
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
                        contentDescription = if (isPlaying) stringResource(R.string.lpui_pause) else stringResource(R.string.lpui_play),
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
                    listOf(
                        R.string.lpui_equalizer_low,
                        R.string.lpui_equalizer_mid,
                        R.string.lpui_equalizer_high,
                    ).forEach { label ->
                        Text(
                            text = stringResource(label),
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

/** Matches IMG_0339 — Microphone */
@Composable
private fun MicrophoneSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    SubPageScaffold(SubRoute.Microphone, dark, onBack = { state.pop() }) {
        device?.settings?.microphone?.let { current ->
            Group {
                MicrophoneMode.entries.forEachIndexed { idx, mode ->
                    if (idx > 0) Divider()
                    CheckRow(
                        title = stringResource(mode.label),
                        selected = current == mode,
                        dark = dark,
                        onClick = { if (current != mode) actions.change(device.id, SettingChange.Microphone(mode)) },
                    )
                }
            }
        }

        SettingGroup {
            row(SettingSpecs.HiResMicrophone) {
                NavRow(
                    setting = SettingSpecs.HiResMicrophone,
                    value = stringResource(if (state.common.values.isHiResMicOn) R.string.lpui_on else R.string.lpui_off),
                    dark = dark,
                )
            }
        }
    }
}

/**
 * Asks the AirPods for what the hearing pages show, while one of them is visible. They only answer an Apple device:
 * returns what is missing otherwise.
 */
@Composable
private fun hearingNeeds(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions): String? {
    val app = state.app.values
    val canAsk = app.actAsAppleDevice && app.canActAsAppleDevice
    val asked = device?.id?.takeIf { canAsk }
    remember(asked, actions) { asked?.let(actions::hearing) ?: emptyFlow() }.collectAsStateWithLifecycle(initialValue = Unit)
    return if (canAsk) null else stringResource(R.string.lpui_needs_act_as_apple_device)
}

/** Matches IMG_0335 — Hearing Health */
@Composable
private fun HearingHealthSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    val needs = hearingNeeds(state, device, actions)
    val settings = device?.settings
    val protection = when {
        settings?.en352 == true || settings?.loudSoundReduction == true -> R.string.lpui_on
        settings?.loudSoundReduction == false -> R.string.lpui_off
        // Not asked yet
        else -> null
    }
    val hearingTest = isAvailable(SettingSpecs.HearingAssistance)
    SubPageScaffold(SubRoute.HearingHealth, dark, onBack = { state.pop() }) {
        SettingGroup(
            title = stringResource(R.string.lpui_hearing_health),
            footer = stringResource(R.string.lpui_hearing_health_footer),
        ) {
            row(SettingSpecs.HearingProtection) {
                NavRow(
                    setting = SettingSpecs.HearingProtection,
                    value = protection?.let { stringResource(it) },
                    dark = dark,
                )
            }
            row(SettingSpecs.HearingAssistance) {
                NavRow(
                    setting = SettingSpecs.HearingAssistance,
                    value = stringResource(if (state.hearingAssistanceEnabled) R.string.lpui_on else R.string.lpui_off),
                    dark = dark,
                )
            }
            row(SettingSpecs.TransparencyCustomization) {
                NavRow(
                    setting = SettingSpecs.TransparencyCustomization,
                    dark = dark,
                    subtitle = needs ?: SettingSpecs.TransparencyCustomization.subtitle(),
                    enabled = needs == null,
                )
            }
            if (hearingTest) {
                row {
                    ActionRow(
                        title = stringResource(R.string.lpui_take_hearing_test),
                        dark = dark,
                        onClick = { state.push(SubRoute.HearingAssistance, device?.id) },
                    )
                }
            }
        }
    }
}

/** Matches IMG_0336, IMG_0358 & IMG_0359 — Hearing Protection & EN 352 Setup */
@Composable
private fun HearingProtectionSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    val showEn352Sheet = remember { mutableStateOf(false) }
    val needs = hearingNeeds(state, device, actions)
    val reduction = device?.settings?.loudSoundReduction

    SubPageScaffold(SubRoute.HearingProtection, dark, onBack = { state.pop() }) {
        if (device?.settings?.en352 == true) {
            SettingGroup(
                title = stringResource(R.string.lpui_workplace_use),
                footer = stringResource(R.string.lpui_en352_footer),
            ) {
                row(SettingSpecs.En352Protection) {
                    SettingSlot(SettingSpecs.En352Protection, dark) {
                        NavRow(
                            title = stringResource(R.string.lpui_en352_is_on),
                            dark = dark,
                            showChevron = false,
                        )
                    }
                }
                row(SettingSpecs.LoudSoundReduction) {
                    SettingSlot(SettingSpecs.LoudSoundReduction, dark) {
                        NavRow(
                            title = stringResource(SettingSpecs.LoudSoundReduction.title),
                            value = stringResource(R.string.lpui_on),
                            dark = dark,
                            showChevron = false,
                        )
                    }
                }
                row {
                    NavRow(
                        title = stringResource(R.string.lpui_media_volume_limit),
                        value = stringResource(R.string.lpui_media_volume_limit_value),
                        dark = dark,
                        showChevron = false,
                    )
                }
                row {
                    ActionRow(
                        title = stringResource(R.string.lpui_en352_turn_off),
                        dark = dark,
                        onClick = { actions.change(device.id, SettingChange.En352(false)) },
                    )
                }
            }
        } else {
            SettingGroup(title = stringResource(R.string.lpui_environmental_noise)) {
                row(SettingSpecs.LoudSoundReduction) {
                    SwitchRow(
                        setting = SettingSpecs.LoudSoundReduction,
                        checked = reduction == true && needs == null,
                        onCheckedChange = { on -> device?.let { actions.change(it.id, SettingChange.LoudSoundReduction(on)) } },
                        dark = dark,
                        subtitle = needs ?: SettingSpecs.LoudSoundReduction.subtitle(),
                        enabled = reduction != null && needs == null,
                    )
                }
            }
            SettingGroup(
                title = stringResource(R.string.lpui_workplace_use),
                footer = stringResource(R.string.lpui_en352_footer),
            ) {
                row(SettingSpecs.En352Protection) {
                    SettingSlot(SettingSpecs.En352Protection, dark) {
                        ActionRow(
                            title = stringResource(R.string.lpui_en352_set_up),
                            dark = dark,
                            onClick = { showEn352Sheet.value = true },
                        )
                    }
                }
            }
        }
    }
    En352SetupSheet(
        visible = showEn352Sheet,
        dark = dark,
        onTurnOn = {
            device?.let { actions.change(it.id, SettingChange.En352(true)) }
            showEn352Sheet.value = false
        },
    )
}

/** Matches IMG_0337 — Hearing Assistance */
@Composable
private fun HearingAssistanceSubPage(state: LibrePodsUiState, dark: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current

    SubPageScaffold(SubRoute.HearingAssistance, dark, onBack = { state.pop() }) {
        Group {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.lpui_hearing_assistance),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = pageColors.title,
                )
                CouiText(
                    text = stringResource(R.string.lpui_hearing_assistance_intro),
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.hearingHealth(), contentDescription = null, tint = pageColors.accent, modifier = Modifier.size(26.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        CouiText(text = stringResource(R.string.lpui_hearing_aid), kind = CouiTextKind.ItemTitle, color = pageColors.title)
                        CouiText(
                            text = stringResource(R.string.lpui_hearing_aid_description),
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.equalizer(), contentDescription = null, tint = pageColors.accent, modifier = Modifier.size(26.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        CouiText(text = stringResource(R.string.lpui_media_assist), kind = CouiTextKind.ItemTitle, color = pageColors.title)
                        CouiText(
                            text = stringResource(R.string.lpui_media_assist_description),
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
                        text = stringResource(
                            if (state.hearingAssistanceEnabled) R.string.lpui_hearing_aid_disable else R.string.lpui_hearing_aid_enable,
                        ),
                        kind = CouiTextKind.Button,
                    )
                }
            }
        }
    }
}

@Composable
private fun TransparencySubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    val needs = hearingNeeds(state, device, actions)
    val custom = device?.settings?.customTransparency.takeIf { needs == null }
    val isOn = custom?.on == true
    fun change(change: SettingChange) {
        device?.let { actions.change(it.id, change) }
    }

    @Composable
    fun LevelSlider(
        setting: SettingSpec,
        level: TransparencyLevel,
        @StringRes from: Int? = null,
        @StringRes to: Int? = null,
    ) = TransparencySlider(
        setting = setting,
        level = level,
        value = custom?.levels?.get(level),
        onValueChange = { change(SettingChange.Transparency(level, it)) },
        ends = if (from != null && to != null) stringResource(from) to stringResource(to) else null,
        enabled = isOn,
        dark = dark,
    )

    SubPageScaffold(SubRoute.TransparencyCustomization, dark, onBack = { state.pop() }) {
        SettingGroup {
            row(SettingSpecs.CustomizeTransparency) {
                SwitchRow(
                    setting = SettingSpecs.CustomizeTransparency,
                    checked = isOn,
                    onCheckedChange = { change(SettingChange.CustomizeTransparency(it)) },
                    dark = dark,
                    subtitle = needs,
                    enabled = custom != null,
                )
            }
        }
        SettingGroup {
            row(SettingSpecs.Amplification) { LevelSlider(SettingSpecs.Amplification, TransparencyLevel.Amplification) }
            row(SettingSpecs.Balance) {
                LevelSlider(SettingSpecs.Balance, TransparencyLevel.Balance, R.string.lpui_left, R.string.lpui_right)
            }
            row(SettingSpecs.Tone) {
                LevelSlider(SettingSpecs.Tone, TransparencyLevel.Tone, R.string.lpui_tone_darker, R.string.lpui_tone_brighter)
            }
            row(SettingSpecs.AmbientNoiseReduction) {
                LevelSlider(SettingSpecs.AmbientNoiseReduction, TransparencyLevel.AmbientNoiseReduction)
            }
            row(SettingSpecs.OwnVoiceAmplification) {
                LevelSlider(
                    SettingSpecs.OwnVoiceAmplification,
                    TransparencyLevel.OwnVoice,
                    R.string.lpui_own_voice_less,
                    R.string.lpui_own_voice_more,
                )
            }
        }
        SettingGroup {
            row(SettingSpecs.ConversationBoost) {
                SwitchRow(
                    setting = SettingSpecs.ConversationBoost,
                    checked = custom?.conversationBoost == true,
                    onCheckedChange = { change(SettingChange.ConversationBoost(it)) },
                    dark = dark,
                    enabled = isOn,
                )
            }
        }
    }
}

/**
 * Keeps a slider under the finger while [value] follows a bit later, because it comes back from the AirPods. COUI's slider
 * takes any value that isn't under the finger for a change from outside, and lets go of the finger.
 *
 * [rounded] turns a place on the slider into the value to send.
 */
@Composable
private fun rememberSliderDrag(value: Float, usable: Boolean, rounded: (Float) -> Float): SliderDrag {
    val current = rememberUpdatedState(value)
    val drag = remember { SliderDrag(current, rounded) }
    LaunchedEffect(drag.released, value, usable) {
        if (usable) {
            if (!drag.released) return@LaunchedEffect
            if (rounded(value) != drag.finger) delay(1.seconds)
        }
        drag.finger = null
    }
    return drag
}

private class SliderDrag(value: State<Float>, private val rounded: (Float) -> Float) {
    private val value by value

    /** Stays for a moment after the finger is gone, until [value] is there too. */
    var finger by mutableStateOf<Float?>(null)
    var released by mutableStateOf(false)
        private set

    /** For the slider itself. */
    val position get() = finger ?: rounded(value)

    /** For everything else. */
    val shown get() = rounded(finger ?: value)

    /** True if that is another value than before. */
    fun moveTo(position: Float): Boolean {
        val before = shown
        finger = position
        released = false
        return shown != before
    }

    fun release() {
        finger = finger?.let(rounded)
        released = true
    }
}

/** Shows the percentage, or [ends] for a slider with two directions. [value] is null while it isn't known. */
@Composable
private fun TransparencySlider(
    setting: SettingSpec,
    level: TransparencyLevel,
    value: Float?,
    onValueChange: (Float) -> Unit,
    ends: Pair<String, String>?,
    enabled: Boolean,
    dark: Boolean,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var lastStep by remember { mutableIntStateOf(-1) }

    SettingSlot(setting, dark) {
        val usable = enabled && LocalPageEnabled.current
        val drag = rememberSliderDrag(level.shown(value), usable, level::snapped)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (usable) 1f else 0.38f)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                CouiText(text = stringResource(setting.title), kind = CouiTextKind.ItemTitle, color = pageColors.title)
                if (ends == null && value != null) {
                    CouiText(
                        text = percentText((level.positionOf(drag.shown) * 100).roundToInt()),
                        kind = CouiTextKind.ItemValue,
                        color = pageColors.summary,
                    )
                }
            }
            Slider(
                modifier = Modifier.fillMaxWidth(),
                value = drag.position,
                valueRange = level.range,
                enabled = usable,
                hapticEnabled = false,
                onValueChange = { position ->
                    if (drag.moveTo(position)) onValueChange(drag.shown)
                    val step = (level.positionOf(drag.shown) * 20f).roundToInt()
                    if (step != lastStep) {
                        lastStep = step
                        view.couiSliderTick()
                    }
                },
                onValueChangeFinished = drag::release,
                dark = dark,
            )
            ends?.let { (from, to) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    CouiText(text = from, kind = CouiTextKind.ItemSummary, color = pageColors.summary)
                    CouiText(text = to, kind = CouiTextKind.ItemSummary, color = pageColors.summary)
                }
            }
        }
    }
}

/** Matches IMG_0340 — Controls & Gestures */
@Composable
private fun ControlsAndGesturesSubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    val assistantReady = SettingSpecs.HoldForAssistant.isReady
    val cameraReady = SettingSpecs.CameraRemote.isReady
    SubPageScaffold(SubRoute.ControlsAndGestures, dark, onBack = { state.pop() }) {
        val settings = device?.settings ?: return@SubPageScaffold

        SettingGroup(title = stringResource(R.string.lpui_press_and_hold_airpods)) {
            row(SettingSpecs.PressHoldLeft) {
                NavRow(
                    setting = SettingSpecs.PressHoldLeft,
                    title = stringResource(R.string.lpui_left),
                    value = stringResource(state.pressHoldAction(isLeft = true, assistantReady).label),
                    dark = dark,
                )
            }
            row(SettingSpecs.PressHoldRight) {
                NavRow(
                    setting = SettingSpecs.PressHoldRight,
                    title = stringResource(R.string.lpui_right),
                    value = stringResource(state.pressHoldAction(isLeft = false, assistantReady).label),
                    dark = dark,
                )
            }
        }

        settings.muteGesture?.let { mute ->
            // Muting and ending a call share one setting: each takes the gesture that the other doesn't
            val end = mute.other
            SettingGroup(title = stringResource(R.string.lpui_call_controls)) {
                row {
                    NavRow(
                        title = stringResource(R.string.lpui_answer_call),
                        value = stringResource(R.string.lpui_press_once),
                        dark = dark,
                        showChevron = false,
                    )
                }
                row(SettingSpecs.MuteUnmute) {
                    DropdownRow(
                        setting = SettingSpecs.MuteUnmute,
                        selected = mute,
                        options = PressGesture.entries,
                        labelFor = { stringResource(it.label) },
                        dark = dark,
                        onSelect = { if (it != mute) actions.change(device.id, SettingChange.MuteGesture(it)) },
                    )
                }
                row(SettingSpecs.EndCall) {
                    DropdownRow(
                        setting = SettingSpecs.EndCall,
                        selected = end,
                        options = PressGesture.entries,
                        labelFor = { stringResource(it.label) },
                        dark = dark,
                        onSelect = { if (it != end) actions.change(device.id, SettingChange.MuteGesture(it.other)) },
                    )
                }
            }
        }

        SettingGroup(
            title = stringResource(R.string.lpui_gestures),
            footer = if (cameraReady) stringResource(R.string.lpui_gestures_footer) else null,
        ) {
            row(SettingSpecs.HeadGestures) {
                SwitchRow(
                    setting = SettingSpecs.HeadGestures,
                    checked = settings.headGestures == true,
                    onCheckedChange = { actions.change(device.id, SettingChange.HeadGestures(it)) },
                    dark = dark,
                )
            }
            row(SettingSpecs.CameraRemote) {
                DropdownRow(
                    setting = SettingSpecs.CameraRemote,
                    selected = state.cameraRemoteAction,
                    options = CameraRemoteAction.entries,
                    labelFor = { stringResource(it.label) },
                    dark = dark,
                    onSelect = { state.cameraRemoteAction = it },
                )
            }
        }
    }
}

private fun LibrePodsUiState.pressHoldAction(isLeft: Boolean, assistantReady: Boolean): PressHoldAction = when {
    !assistantReady -> PressHoldAction.ListeningMode
    isLeft -> leftPressHoldAction
    else -> rightPressHoldAction
}

/** Matches IMG_0341 — Press and Hold Left / Right */
@Composable
private fun PressAndHoldSubPage(
    isLeft: Boolean,
    state: LibrePodsUiState,
    device: DeviceUiState?,
    actions: DeviceActions,
    dark: Boolean,
) {
    val assistantReady = SettingSpecs.HoldForAssistant.isReady
    val action = state.pressHoldAction(isLeft, assistantReady)
    val modes = device?.listeningMode?.holdModes.orEmpty()
    val chosen = device?.settings?.holdModes.orEmpty().intersect(modes.toSet())

    fun select(action: PressHoldAction) {
        if (isLeft) state.leftPressHoldAction = action else state.rightPressHoldAction = action
    }

    SubPageScaffold(SubRoute.PressAndHold(isLeft), dark, onBack = { state.pop() }) {
        Group {
            CheckRow(
                title = stringResource(PressHoldAction.ListeningMode.label),
                selected = action == PressHoldAction.ListeningMode,
                dark = dark,
                onClick = { select(PressHoldAction.ListeningMode) },
            )
            if (isAvailable(SettingSpecs.HoldForAssistant)) {
                Divider()
                SettingSlot(SettingSpecs.HoldForAssistant, dark) {
                    CheckRow(
                        title = stringResource(PressHoldAction.Assistant.label),
                        selected = action == PressHoldAction.Assistant,
                        dark = dark,
                        subtitle = SettingSpecs.HoldForAssistant.subtitle(),
                        enabled = assistantReady,
                        onClick = { select(PressHoldAction.Assistant) },
                    )
                }
            }
        }

        if (action == PressHoldAction.ListeningMode && modes.isNotEmpty()) {
            Group(
                title = stringResource(R.string.lpui_listening_mode),
                footer = stringResource(
                    if (chosen.size < 2) R.string.lpui_press_hold_unknown_footer else R.string.lpui_press_hold_footer,
                ),
            ) {
                modes.forEachIndexed { idx, mode ->
                    if (idx > 0) Divider()
                    CheckRow(
                        title = stringResource(mode.label),
                        subtitle = stringResource(mode.description),
                        selected = mode in chosen,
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
                            chosen.toggled(mode)?.let { next ->
                                device?.let { actions.change(it.id, SettingChange.HoldModes(next)) }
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
private fun AccessibilitySubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    var lastToneStep by remember { mutableIntStateOf(-1) }

    SubPageScaffold(SubRoute.Accessibility, dark, onBack = { state.pop() }) {
        val settings = device?.settings ?: return@SubPageScaffold
        fun change(change: SettingChange) = actions.change(device.id, change)

        SettingSlot(SettingSpecs.PressSpeed, dark) {
            Group(
                title = stringResource(SettingSpecs.PressSpeed.title),
                footer = stringResource(R.string.lpui_press_speed_footer),
            ) {
                PressSpeed.entries.forEachIndexed { idx, opt ->
                    if (idx > 0) Divider()
                    CheckRow(
                        title = stringResource(opt.label),
                        selected = settings.pressSpeed == opt,
                        dark = dark,
                        onClick = { if (settings.pressSpeed != opt) change(SettingChange.Speed(opt)) },
                    )
                }
            }
        }

        SettingSlot(SettingSpecs.PressDuration, dark) {
            Group(
                title = stringResource(SettingSpecs.PressDuration.title),
                footer = stringResource(R.string.lpui_press_duration_footer),
            ) {
                PressDuration.entries.forEachIndexed { idx, opt ->
                    if (idx > 0) Divider()
                    CheckRow(
                        title = stringResource(opt.label),
                        selected = settings.pressDuration == opt,
                        dark = dark,
                        onClick = { if (settings.pressDuration != opt) change(SettingChange.Duration(opt)) },
                    )
                }
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_audio_and_noise_control)) {
            row(SettingSpecs.OneAirPodAnc) {
                SwitchRow(
                    setting = SettingSpecs.OneAirPodAnc,
                    checked = settings.oneAirPodAnc == true,
                    onCheckedChange = { change(SettingChange.OneAirPodAnc(it)) },
                    dark = dark,
                )
            }
        }

        val tone = settings.toneVolume ?: ToneVolumeRange.start
        SettingGroup(
            title = stringResource(SettingSpecs.ToneVolume.title),
            footer = stringResource(R.string.lpui_tone_volume_footer),
        ) {
            row(SettingSpecs.ToneVolume) {
                SettingSlot(SettingSpecs.ToneVolume, dark) {
                    val enabled = LocalPageEnabled.current
                    // The AirPods only know whole percents
                    val drag = rememberSliderDrag(tone, enabled) { it.roundToInt().toFloat() }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (enabled) 1f else 0.38f)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CouiText(
                                text = stringResource(R.string.lpui_sound_effects),
                                kind = CouiTextKind.ItemTitle,
                                color = pageColors.title,
                            )
                            CouiText(
                                text = percentText(drag.shown.roundToInt()),
                                kind = CouiTextKind.ItemValue,
                                color = pageColors.summary,
                            )
                        }
                        Slider(
                            modifier = Modifier.fillMaxWidth(),
                            value = drag.position.coerceIn(ToneVolumeRange),
                            valueRange = ToneVolumeRange,
                            enabled = enabled,
                            hapticEnabled = false,
                            onValueChange = { position ->
                                if (drag.moveTo(position)) change(SettingChange.ToneVolume(drag.shown))
                                val step = (position / 5f).roundToInt()
                                if (step != lastToneStep) {
                                    lastToneStep = step
                                    view.couiSliderTick()
                                }
                            },
                            onValueChangeFinished = drag::release,
                            dark = dark,
                        )
                    }
                }
            }
        }

        SettingGroup(title = stringResource(R.string.lpui_volume_control)) {
            row(SettingSpecs.VolumeSwipe) {
                SwitchRow(
                    setting = SettingSpecs.VolumeSwipe,
                    checked = settings.volumeSwipe == true,
                    onCheckedChange = { change(SettingChange.VolumeSwipe(it)) },
                    dark = dark,
                )
            }
        }

        if (SettingSpecs.SwipeWaitTime.isShown(state, device)) {
            SettingSlot(SettingSpecs.SwipeWaitTime, dark) {
                Group(
                    title = stringResource(SettingSpecs.SwipeWaitTime.title),
                    footer = stringResource(R.string.lpui_swipe_wait_time_footer),
                ) {
                    SwipeWait.entries.forEachIndexed { idx, opt ->
                        if (idx > 0) Divider()
                        CheckRow(
                            title = stringResource(opt.label),
                            selected = settings.swipeWait == opt,
                            dark = dark,
                            onClick = { if (settings.swipeWait != opt) change(SettingChange.Wait(opt)) },
                        )
                    }
                }
            }
        }
    }
}

/** Matches IMG_0347 — Battery */
@Composable
private fun BatterySubPage(state: LibrePodsUiState, device: DeviceUiState?, actions: DeviceActions, dark: Boolean) {
    SubPageScaffold(SubRoute.Battery, dark, onBack = { state.pop() }) {
        SettingGroup(
            footer = stringResource(R.string.lpui_battery_footer),
        ) {
            row(SettingSpecs.OptimizedChargeLimit) {
                SwitchRow(
                    setting = SettingSpecs.OptimizedChargeLimit,
                    checked = device?.settings?.optimizedChargeLimit == true,
                    onCheckedChange = { on -> device?.let { actions.change(it.id, SettingChange.OptimizedChargeLimit(on)) } },
                    dark = dark,
                )
            }
            row(SettingSpecs.ChargingNotifications) {
                SwitchRow(
                    setting = SettingSpecs.ChargingNotifications,
                    checked = state.common.values.chargingNotifications,
                    onCheckedChange = { on -> state.common.update { it.copy(chargingNotifications = on) } },
                    dark = dark,
                )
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
                text = stringResource(R.string.lpui_en352),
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
                    text = stringResource(R.string.lpui_en352_sheet_requirements),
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
                    text = stringResource(R.string.lpui_en352_sheet_limit),
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(2.dp))

            Text(
                text = stringResource(R.string.lpui_en352_sheet_note),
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
                    CouiText(text = stringResource(R.string.lpui_en352_turn_on), kind = CouiTextKind.Button)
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
                    CouiText(text = stringResource(R.string.lpui_cancel), kind = CouiTextKind.Button)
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
                text = stringResource(R.string.lpui_version),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = pageColors.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingButton = CouiSheetButton(
            label = stringResource(R.string.lpui_done),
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
                    title = stringResource(R.string.lpui_firmware_version),
                    value = info.firmwareVersion,
                    dark = dark,
                    showChevron = false,
                    copyValue = info.firmwareVersion,
                )
                info.caseFirmwareVersion?.let { version ->
                    Divider()
                    NavRow(
                        title = stringResource(R.string.lpui_case_firmware),
                        value = version,
                        dark = dark,
                        showChevron = false,
                        copyValue = version,
                    )
                }
                Divider()
                NavRow(
                    title = stringResource(R.string.lpui_model_number),
                    value = info.modelNumber,
                    dark = dark,
                    showChevron = false,
                    copyValue = info.modelNumber,
                )
                Divider()
                NavRow(
                    title = stringResource(R.string.lpui_aacp_protocol),
                    value = stringResource(if (connected) R.string.lpui_aacp_connected else R.string.lpui_not_connected),
                    dark = dark,
                    showChevron = false,
                    copyValue = stringResource(if (connected) R.string.lpui_aacp_connected else R.string.lpui_not_connected),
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
    forgetText: String,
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
            label = stringResource(R.string.lpui_done),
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
                        text = current.lastConnectedLabel?.let { stringResource(R.string.lpui_not_connected_since, it) }
                            ?: stringResource(R.string.lpui_not_connected),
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
                    title = stringResource(R.string.lpui_model_name),
                    value = current.info.modelName,
                    dark = dark,
                    showChevron = false,
                    copyValue = current.info.modelName,
                )
                Divider()
                NavRow(
                    title = stringResource(R.string.lpui_model_number),
                    value = current.info.modelNumber,
                    dark = dark,
                    showChevron = false,
                    copyValue = current.info.modelNumber,
                )
                Divider()
                NavRow(
                    title = stringResource(R.string.lpui_serial_number),
                    value = if (serialRevealed) current.info.serialNumber else current.info.serialMasked,
                    dark = dark,
                    showChevron = false,
                    copyValue = current.info.serialNumber,
                    onClick = { serialRevealed = !serialRevealed },
                )
                Divider()
                NavRow(
                    title = stringResource(R.string.lpui_version),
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
                    CouiText(text = stringResource(R.string.lpui_connect), kind = CouiTextKind.Button)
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
                    CouiText(text = forgetText, kind = CouiTextKind.Button, color = IosRed)
                }
            }
        }
    }
}
