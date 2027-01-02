package me.kavishdevar.librepods.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import com.itos.coui.shape.CouiShape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The looks of the Quick Settings tile's popup. */
enum class TilePopupForm {
    /** A sheet at the bottom that can be dragged down. */
    Sheet,

    /** The sheet without the pictures of the AirPods and the case. */
    CompactSheet,

    /** A card in the middle. */
    Card,
}

/**
 * The window for [android.service.quicksettings.TileService.showDialog], which has no activity around it. Dialogs of
 * Compose and COUI can't be opened from here, so [TilePopup] draws the dim and the panel itself.
 * [device] is composed while the popup is open, so that it follows the AirPods: it can collect the host's flow. The
 * popup closes if there is none anymore.
 */
fun tilePopupDialog(
    context: Context,
    form: TilePopupForm,
    state: LibrePodsUiState,
    device: @Composable () -> DeviceUiState?,
    actions: DeviceActions,
    onOpenApp: () -> Unit,
): ComponentDialog {
    val dialog = ComponentDialog(context, R.style.lpui_TilePopup)
    val window = checkNotNull(dialog.window)
    // Only where the phone blurs behind windows; elsewhere the dim is all there is
    val blurs = context.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
    val blurRadius = (TilePopupBlur.value * context.resources.displayMetrics.density).toInt()
    val content = ComposeView(dialog.context).apply {
        setContent {
            val current = device()
            var seen by remember { mutableStateOf(false) }
            if (current == null) {
                // Not yet known, or gone while open: an empty window over the screen would only swallow taps
                if (seen) LaunchedEffect(Unit) { dialog.dismiss() }
                return@setContent
            }
            SideEffect { seen = true }
            TilePopup(
                form = form,
                state = state,
                device = current,
                actions = actions,
                // The app would open behind the popup otherwise
                onOpenApp = {
                    dialog.dismiss()
                    onOpenApp()
                },
                onDismissed = dialog::dismiss,
                onShownChange = { shown ->
                    if (blurs) window.attributes = window.attributes.apply { blurBehindRadius = (blurRadius * shown).toInt() }
                },
            )
        }
    }
    dialog.setContentView(
        content,
        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
    )
    window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    window.setDecorFitsSystemWindows(false)
    window.isNavigationBarContrastEnforced = false
    window.attributes = window.attributes.apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
    }
    if (blurs) window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    dialog.closeOnHome(context.applicationContext)
    return dialog
}

/** The system leaves a tile's dialog over whatever comes next, unless the dialog goes by itself. */
private fun ComponentDialog.closeOnHome(context: Context) {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d("TilePopup", "close system dialogs: ${intent.getStringExtra("reason")}")
            dismiss()
        }
    }
    lifecycle.addObserver(
        LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> context.registerReceiver(
                    receiver,
                    IntentFilter(@Suppress("DEPRECATION") Intent.ACTION_CLOSE_SYSTEM_DIALOGS),
                    Context.RECEIVER_NOT_EXPORTED,
                )
                Lifecycle.Event.ON_STOP -> context.unregisterReceiver(receiver)
                else -> {}
            }
        },
    )
}

private val TilePopupBlur = 24.dp

/**
 * The whole popup, over all of its window: dim, panel and their animations. Tapping outside, going back and, for the
 * sheets, dragging it down close it; [onDismissed] is called once it is gone. [onShownChange] follows how far it has
 * come in, from 0 to 1.
 */
@Composable
fun TilePopup(
    form: TilePopupForm,
    state: LibrePodsUiState,
    device: DeviceUiState,
    actions: DeviceActions,
    onOpenApp: () -> Unit,
    onDismissed: () -> Unit,
    onShownChange: (Float) -> Unit = {},
) {
    LibrePodsAppTheme(state) { dark ->
        val sheet = form != TilePopupForm.Card
        val scope = rememberCoroutineScope()
        // 0 while gone, 1 once in place
        val shown = remember { Animatable(0f) }
        var closing by remember { mutableStateOf(false) }
        var height by remember { mutableFloatStateOf(0f) }
        var dragged by remember { mutableFloatStateOf(0f) }
        var back by remember { mutableFloatStateOf(0f) }
        val dismissed by rememberUpdatedState(onDismissed)
        val shownChange by rememberUpdatedState(onShownChange)

        fun close(velocity: Float = 0f) {
            if (closing) return
            closing = true
            scope.launch {
                if (sheet && height > 0f) {
                    shown.snapTo((shown.value - dragged / height).coerceIn(0f, 1f))
                    dragged = 0f
                    shown.animateTo(0f, SheetExit, initialVelocity = -velocity / height)
                } else {
                    shown.animateTo(0f, CardExit)
                }
                dismissed()
            }
        }

        LaunchedEffect(Unit) { shown.animateTo(1f, if (sheet) SheetEnter else CardEnter) }
        LaunchedEffect(Unit) { snapshotFlow { shown.value.coerceIn(0f, 1f) }.collect { shownChange(it) } }

        PredictiveBackHandler(enabled = !closing) { events ->
            try {
                events.collect { back = it.progress }
                close()
            } catch (e: CancellationException) {
                scope.launch { Animatable(back).animateTo(0f) { back = value } }
                throw e
            }
        }

        val dim = CouiDialogDefaults.themeColors(dark).dimAmount
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pulled = if (sheet && height > 0f) dragged / height else 0f
                        alpha = (shown.value - pulled).coerceIn(0f, 1f)
                    }
                    .background(Color.Black.copy(alpha = dim))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = stringResource(R.string.lpui_close_popup),
                    ) { close() },
            )

            val surface = popupSurface(dark)
            if (sheet) {
                val dismissVelocity = with(LocalDensity.current) { 500.dp.toPx() }
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .widthIn(max = 540.dp)
                        .fillMaxWidth()
                        .onSizeChanged { height = it.height.toFloat() }
                        .graphicsLayer {
                            // Invisible until it is measured
                            alpha = if (height > 0f) 1f else 0f
                            translationY = (1f - shown.value) * height + dragged + back * height * 0.08f
                        }
                        .draggable(
                            orientation = Orientation.Vertical,
                            enabled = !closing,
                            state = rememberDraggableState { dragged = (dragged + it).coerceAtLeast(0f) },
                            onDragStopped = { velocity ->
                                if (velocity > dismissVelocity || dragged > height / 2f) {
                                    close(velocity)
                                } else {
                                    Animatable(dragged).animateTo(0f, SheetReturn, velocity) { dragged = value }
                                }
                            },
                        )
                        .background(surface, SheetShape)
                        // Keeps taps on the panel from reaching the dim behind it
                        .pointerInput(Unit) {},
                ) {
                    val scroll = rememberScrollState()
                    Column(
                        Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .verticalScroll(scroll, enabled = scroll.maxValue > 0),
                    ) {
                        DragHandle(dark)
                        PopupContent(state, device, actions, dark, onOpenApp, compact = form == TilePopupForm.CompactSheet)
                        Spacer(Modifier.height(16.dp))
                    }
                }
            } else {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp)
                        .widthIn(max = 392.dp)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val size = 0.8f + 0.2f * shown.value - 0.05f * back
                            scaleX = size
                            scaleY = size
                            alpha = shown.value.coerceIn(0f, 1f)
                        }
                        .clip(CouiDialogDefaults.shape)
                        .background(surface)
                        .pointerInput(Unit) {},
                ) {
                    val scroll = rememberScrollState()
                    Column(Modifier.verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
                        // The same to the button's corner as at the sides
                        Spacer(Modifier.height(16.dp))
                        PopupContent(state, device, actions, dark, onOpenApp)
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

/** What every form shows. [compact] leaves out the pictures of the AirPods and the case. */
@Composable
private fun PopupContent(
    state: LibrePodsUiState,
    device: DeviceUiState,
    actions: DeviceActions,
    dark: Boolean,
    onOpenApp: () -> Unit,
    compact: Boolean = false,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = device.info.name,
                // As in the page's large header: smaller down to about 70%, then cut off
                autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = 18.sp),
                fontWeight = FontWeight.SemiBold,
                color = pageColors.title,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    // The same on both sides, so that the name stays centered
                    .padding(horizontal = 48.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(subtleSurfaceColor(dark))
                    .clickable(role = Role.Button) {
                        view.couiTick()
                        onOpenApp()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AppIcons.openInBrowser(),
                    contentDescription = stringResource(R.string.lpui_open_librepods),
                    tint = pageColors.title,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        if (compact) {
            BatteryRingRow(info = device.info, battery = device.battery, dark = dark)
        } else {
            Ios26HeroHeader(info = device.info, battery = device.battery, dark = dark)
        }

        device.listeningMode?.let { listening ->
            Box(
                Modifier
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                    .alpha(if (device.connected) 1f else 0.38f),
            ) {
                ListeningModeSelector(
                    listening = listening,
                    onSelect = { actions.setListeningMode(device.id, it) },
                    onAdaptiveLevelChange = { actions.setAdaptiveLevel(device.id, it) },
                    dark = dark,
                    darkPillStyle = state.darkPillStyle,
                    enabled = device.connected,
                )
            }
        }

        device.conversationAwareness?.let { enabled ->
            Group {
                SwitchRow(
                    title = stringResource(SettingSpecs.ConversationAwareness.title),
                    checked = enabled,
                    onCheckedChange = { actions.setConversationAwareness(device.id, it) },
                    dark = dark,
                    enabled = device.connected,
                )
            }
        }
    }
}

/**
 * The rings of [Ios26HeroHeader] without its pictures, so each one says beside it what it is, also the one both AirPods
 * share. The middle of the ring stays free for the bolt. Merged, grey and left out as there.
 */
@Composable
private fun BatteryRingRow(info: DeviceInfo, battery: DeviceBattery, dark: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (info.overEar) {
            NamedBatteryRing(battery.headset.orMissing(), LpDeviceIcons.AirPodsMax, 14.dp, info.name, dark)
            return@Row
        }
        if (battery.podsCombined) {
            NamedBatteryRing(
                battery.combinedPods,
                LpDeviceIcons.AirPodsProPair,
                14.dp,
                stringResource(R.string.lpui_airpods),
                dark,
            )
        } else {
            NamedBatteryRing(
                battery.left.orMissing(),
                LpDeviceIcons.LeftCircleFill,
                14.5.dp,
                stringResource(R.string.lpui_left),
                dark,
            )
            NamedBatteryRing(
                battery.right.orMissing(),
                LpDeviceIcons.RightCircleFill,
                14.5.dp,
                stringResource(R.string.lpui_right),
                dark,
            )
        }
        NamedBatteryRing(
            battery.case.orMissing(),
            LpDeviceIcons.AirPodsPro3CaseFill,
            13.5.dp,
            stringResource(R.string.lpui_case),
            dark,
        )
    }
}

/** An unknown level is the empty ring alone. */
@Composable
private fun NamedBatteryRing(
    reading: BatteryReading,
    icon: ImageVector,
    iconHeight: Dp,
    name: String,
    dark: Boolean,
) {
    // The colors under the rings on the AirPods page
    val color = when {
        reading.stale -> if (dark) Color.White.copy(alpha = 0.32f) else Color.Black.copy(alpha = 0.30f)
        else -> if (dark) Color(0xFFAEAEB2) else Color(0xFF63636A)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BatteryRing(reading = reading, dark = dark)
        if (!reading.isUnknown) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = icon,
                    contentDescription = name,
                    tint = color,
                    modifier = Modifier.size(width = iconHeight * (icon.viewportWidth / icon.viewportHeight), height = iconHeight),
                )
                Text(text = reading.label, fontSize = 13.sp, color = color, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** The pages' background in light, where the cards are white. In dark it has to stand out from a black screen. */
@Composable
private fun popupSurface(dark: Boolean): Color {
    val background = CouiPageDefaults.themeColors(dark).background
    return if (dark && background == Color.Black) {
        Color.White.copy(alpha = 0.11f).compositeOver(Color.Black)
    } else {
        background
    }
}

/** Like COUI's BottomSheet: the corners are only at the top, the rest goes on below the screen's edge. */
private val SheetShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val below = with(density) { 96.dp.toPx() }
        return CouiShape(45.dp, 3f).createOutline(Size(size.width, size.height + below), layoutDirection, density)
    }
}

@Composable
private fun DragHandle(dark: Boolean) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 4.dp)
                .clip(CircleShape)
                .background(if (dark) Color(0x40FFFFFF) else Color(0x29000000)),
        )
    }
}

private val SheetEnter = spring<Float>(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = 0.001f)
private val SheetExit = spring<Float>(dampingRatio = 1f, stiffness = 500f, visibilityThreshold = 0.001f)
private val SheetReturn = spring<Float>(dampingRatio = 0.85f, stiffness = 400f)
private val CardEnter = tween<Float>(250, easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f))
private val CardExit = tween<Float>(150, easing = CubicBezierEasing(0.3f, 0f, 1f, 1f))
