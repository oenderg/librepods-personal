package me.kavishdevar.librepods.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import com.itos.coui.shape.CouiShape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The window of the Quick Settings tile's popup, for [android.service.quicksettings.TileService.showDialog]. There is no
 * activity around it, so dialogs and sheets of Compose and COUI can't be opened: [TilePopup] draws the dim and the sheet
 * itself.
 * [device] is composed while the popup is open, so that it follows the AirPods: it can collect the host's flow. The
 * popup closes if there is none anymore.
 */
fun tilePopupDialog(
    context: Context,
    state: LibrePodsUiState,
    device: @Composable () -> DeviceUiState?,
    actions: DeviceActions,
    onOpenApp: () -> Unit,
    connectingDeviceId: @Composable () -> String? = { null },
): ComponentDialog {
    val dialog = ComponentDialog(context, R.style.lpui_TilePopup)
    val window = checkNotNull(dialog.window)
    // Only where the phone blurs behind windows; elsewhere the dim is all there is
    val blurs = context.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
    val blurRadius = (TilePopupBlur.value * context.resources.displayMetrics.density).toInt()
    val content = ComposeView(dialog.context).apply {
        setContent {
            val current = device()
            val connectingId = connectingDeviceId()
            var seen by remember { mutableStateOf(false) }
            if (current == null) {
                // Not yet known, or gone while open: an empty window over the screen would only swallow taps
                if (seen) {
                    LaunchedEffect(Unit) { dialog.dismiss() }
                } else {
                    LaunchedEffect(Unit) {
                        delay(DEVICE_WAIT_MS)
                        dialog.dismiss()
                    }
                }
                return@setContent
            }
            SideEffect { seen = true }
            TilePopup(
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
                isConnecting = connectingId == current.id,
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
private const val DEVICE_WAIT_MS = 500L

/** How long the sheet waits for Quick Settings to fade. Measured on ColorOS 17, where closing takes half a second. */
private const val ShadeFadeMs = 270L

/**
 * The tile's popup over all of its window: the dim, a sheet at the bottom and their animations. Tapping outside, going
 * back and dragging the sheet down close it; [onDismissed] is called once it is gone. [onShownChange] follows how far
 * the dim has come in, from 0 to 1.
 */
@Composable
fun TilePopup(
    state: LibrePodsUiState,
    device: DeviceUiState,
    actions: DeviceActions,
    onOpenApp: () -> Unit,
    onDismissed: () -> Unit,
    onShownChange: (Float) -> Unit = {},
    isConnecting: Boolean = false,
) {
    LibrePodsAppTheme(state) { dark ->
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        // 0 while gone, 1 once in place. The dim comes first, see below
        val shown = remember { Animatable(0f) }
        val dimmed = remember { Animatable(0f) }
        var closing by remember { mutableStateOf(false) }
        var height by remember { mutableFloatStateOf(0f) }
        var dragged by remember { mutableFloatStateOf(0f) }
        var back by remember { mutableFloatStateOf(0f) }
        val dismissed by rememberUpdatedState(onDismissed)
        val shownChange by rememberUpdatedState(onShownChange)
        val dismissVelocity = with(LocalDensity.current) { 500.dp.toPx() }

        // The theme only does this for an activity. The navigation buttons are on the sheet. The status bar is over the
        // app behind, which is likely light if the phone is, and stays so under the light theme's thin dim only
        val lightBehind = !dark && !isSystemInDarkTheme()
        SideEffect {
            val status = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            val navigation = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            view.windowInsetsController?.setSystemBarsAppearance(
                (if (lightBehind) status else 0) or (if (dark) 0 else navigation),
                status or navigation,
            )
        }

        fun close(velocity: Float = 0f) {
            if (closing) return
            closing = true
            scope.launch {
                if (height > 0f) {
                    val pulled = dragged / height
                    shown.snapTo((shown.value - pulled).coerceIn(0f, 1f))
                    dimmed.snapTo((dimmed.value - pulled).coerceIn(0f, 1f))
                    dragged = 0f
                    coroutineScope {
                        launch { dimmed.animateTo(0f, SheetExit, initialVelocity = -velocity / height) }
                        shown.animateTo(0f, SheetExit, initialVelocity = -velocity / height)
                    }
                }
                dismissed()
            }
        }

        /** Where a drag ends: closed if it was fast or far enough, else back in place. */
        suspend fun release(velocity: Float) {
            if (velocity > dismissVelocity || dragged > height / 2f) {
                close(velocity)
            } else {
                Animatable(dragged).animateTo(0f, SheetReturn, velocity) { dragged = value }
            }
        }

        // A sheet taller than the screen scrolls: what the scrolling leaves over moves the sheet
        val scrolled = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || available.y >= 0f || dragged <= 0f) return Offset.Zero
                    val used = maxOf(available.y, -dragged)
                    dragged += used
                    return Offset(0f, used)
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                    dragged += available.y
                    return Offset(0f, available.y)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragged <= 0f) return Velocity.Zero
                    release(available.y)
                    return available
                }
            }
        }

        // While Quick Settings closes, ColorOS keeps drawing a blurred and slightly late picture of what is behind it: a
        // sheet that moves then is seen twice. Most of it has faded after a quarter of a second, when the spring has only
        // just begun. The window gets the focus once Quick Settings is gone for good, or right away if it wasn't open
        val window = LocalWindowInfo.current
        LaunchedEffect(Unit) {
            launch { dimmed.animateTo(1f, SheetEnter) }
            withTimeoutOrNull(ShadeFadeMs) { snapshotFlow { window.isWindowFocused }.first { it } }
            if (!closing) shown.animateTo(1f, SheetEnter)
        }
        LaunchedEffect(Unit) { snapshotFlow { dimmed.value.coerceIn(0f, 1f) }.collect { shownChange(it) } }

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
                        val pulled = if (height > 0f) dragged / height else 0f
                        alpha = (dimmed.value - pulled).coerceIn(0f, 1f)
                    }
                    .background(Color.Black.copy(alpha = dim))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = stringResource(R.string.lpui_close_popup),
                    ) { close() },
            )

            Column(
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
                        onDragStopped = { release(it) },
                    )
                    .background(popupSurface(dark), SheetShape)
                    // Keeps taps on the sheet from reaching the dim behind it
                    .pointerInput(Unit) {}
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                DragHandle(dark)
                val scroll = rememberScrollState()
                Column(
                    Modifier
                        .nestedScroll(scrolled)
                        .verticalScroll(scroll, enabled = scroll.maxValue > 0),
                ) {
                    PopupContent(state, device, actions, dark, isConnecting, onOpenApp)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** What the sheet shows. */
@Composable
private fun PopupContent(
    state: LibrePodsUiState,
    device: DeviceUiState,
    actions: DeviceActions,
    dark: Boolean,
    isConnecting: Boolean,
    onOpenApp: () -> Unit,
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

        Ios26HeroHeader(info = device.info, battery = device.battery, dark = dark)

        // Keep the last look while it collapses after connecting
        val away = remember(device.id) { AwayLook() }
        if (!device.connected) {
            away.nearby = device.nearby
            away.connecting = isConnecting
        }
        AnimatedVisibility(
            visible = !device.connected,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
                ConnectButton(
                    nearby = away.nearby,
                    connecting = away.connecting,
                    dark = dark,
                    onClick = {
                        if (!device.connected) {
                            view.couiTick()
                            actions.connect(device.id)
                        }
                    },
                )
            }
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

private val SheetEnter = spring<Float>(dampingRatio = 1f, stiffness = 450f, visibilityThreshold = 0.001f)
private val SheetExit = spring<Float>(dampingRatio = 1f, stiffness = 500f, visibilityThreshold = 0.001f)
private val SheetReturn = spring<Float>(dampingRatio = 0.85f, stiffness = 400f)
