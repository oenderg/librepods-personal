package me.kavishdevar.librepods.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar as MaterialNavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirstOrNull
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Scaffold
import com.itos.coui.layout.rememberCouiImeInsets
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.navigation.CouiNavigationBarAction
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import me.kavishdevar.librepods.ui.couikit.NavigationBar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

private val PagerSnapSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 460f,
)

private val PagerMinimumFlingVelocity = 400.dp

/** Keeps vertical fling velocity inside the page while crossAxisPagerDrag owns horizontal pager drags. */
private object VerticalScrollOnlyConnection : NestedScrollConnection {
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(available.x, 0f)
}

/**
 * LuckyTool-style cross-axis pager drag (run on Main pass so child Sliders / Adaptive mode bars
 * consume horizontal drags first, while HorizontalPager(userScrollEnabled = false) never steals
 * PointerDown during an in-flight tab transition — so tapping a row or scrolling vertically
 * immediately after pressing a navbar tab works seamlessly).
 */
private fun Modifier.crossAxisPagerDrag(
    pagerState: PagerState,
    scope: CoroutineScope,
    rtl: Boolean,
    onDragStart: () -> Unit,
): Modifier = pointerInput(pagerState, rtl) {
    val touchSlop = viewConfiguration.touchSlop
    val minimumVelocity = PagerMinimumFlingVelocity.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
        val tracker = VelocityTracker()
        tracker.addPointerInputChange(down)
        var pointerId = down.id
        var accumulated = Offset.Zero
        var dragging = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.fastFirstOrNull { it.id == pointerId } ?: break
            if (change.isConsumed) break
            if (!change.pressed) {
                val replacement = event.changes.fastFirstOrNull { it.pressed }
                if (replacement != null) {
                    pointerId = replacement.id
                    tracker.resetTracking()
                    tracker.addPointerInputChange(replacement)
                    continue
                }
                tracker.addPointerInputChange(change)
                if (dragging) {
                    change.consume()
                    val sign = pagerState.scrollSign(rtl)
                    val velocity = tracker.calculateVelocity().x * sign
                    scope.launch { pagerState.settle(velocity, minimumVelocity) }
                }
                break
            }
            tracker.addPointerInputChange(change)
            val delta = change.position - change.previousPosition
            accumulated += delta
            if (!dragging) {
                val dx = abs(accumulated.x)
                val dy = abs(accumulated.y)
                if (dx > touchSlop && dx > dy) {
                    dragging = true
                    onDragStart()
                    change.consume()
                    val overSlop = accumulated.x - sign(accumulated.x) * touchSlop
                    pagerState.dispatchRawDelta(overSlop * pagerState.scrollSign(rtl))
                } else if (dy > touchSlop) {
                    break
                }
            } else {
                change.consume()
                pagerState.dispatchRawDelta(delta.x * pagerState.scrollSign(rtl))
            }
        }
    }
}

private fun PagerState.scrollSign(rtl: Boolean): Float =
    if (rtl.xor(layoutInfo.reverseLayout)) 1f else -1f

private suspend fun PagerState.settle(velocity: Float, minimumVelocity: Float) {
    val position = currentPage + currentPageOffsetFraction
    val target = when {
        velocity > minimumVelocity -> ceil(position).toInt()
        velocity < -minimumVelocity -> floor(position).toInt()
        else -> position.roundToInt()
    }
    if (pageCount == 0) return
    animateScrollToPage(target.coerceIn(0, pageCount - 1), animationSpec = PagerSnapSpring)
}

/**
 * Coordinates bottom NavigationBar selection with HorizontalPager (same pattern as LuckyTool's MainPagerState):
 * tapping Devices (0) -> Settings (2) jumps selectedPage straight 0 -> 2 without ever flashing AirPods (1).
 */
@Stable
private class MainPagerController(
    val pagerState: PagerState,
    private val scope: CoroutineScope,
) {
    var selectedPage by mutableIntStateOf(pagerState.currentPage)
        private set

    var isNavigating by mutableStateOf(false)
        private set

    private var navigationJob: Job? = null

    fun animateToPage(target: Int) {
        if (target !in 0 until pagerState.pageCount || target == selectedPage) return
        navigationJob?.cancel()
        selectedPage = target
        isNavigating = true
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val currentJob = coroutineContext.job
            try {
                pagerState.animateScrollToPage(target, animationSpec = PagerSnapSpring)
            } finally {
                if (navigationJob == currentJob) {
                    isNavigating = false
                    selectedPage = pagerState.currentPage
                }
            }
        }
        navigationJob = job
        job.start()
    }

    fun cancelNavigation() {
        navigationJob?.cancel()
        navigationJob = null
        isNavigating = false
    }

    fun syncFromSwipe() {
        if (!isNavigating) {
            selectedPage = pagerState.currentPage
        }
    }
}

@Composable
internal fun LibrePodsUiApp(
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
    dark: Boolean,
) {
    val windowBackdrop = rememberCouiWindowBackdrop()
    val pagerState = rememberPagerState(
        initialPage = state.currentTab.index,
        pageCount = { MainTab.entries.size },
    )
    val scope = rememberCoroutineScope()
    val pagerController = remember(pagerState, scope) { MainPagerController(pagerState, scope) }
    val glassRenderer = if (supportsGlass) remember { CouiFloatingRenderer() } else null
    // Scaffold keeps its own page source internal, so the copied NavigationBar gets this one.
    val navBackdrop = rememberCouiBackdrop()
    val pageColors = CouiPageDefaults.themeColors(dark)
    val density = LocalDensity.current
    val imeInsets = rememberCouiImeInsets()
    val imeBottomDp = with(density) { imeInsets.getBottom(density).toDp() }
    val isImeVisible = imeBottomDp > 0.dp

    // Sync user horizontal swipe -> selectedPage + persisted tab (ignored during programmatic tab glide)
    LaunchedEffect(pagerState.currentPage) {
        pagerController.syncFromSwipe()
        if (!pagerController.isNavigating) {
            val tab = MainTab.entries[pagerState.currentPage]
            if (state.currentTab != tab) {
                state.selectTab(tab)
            }
        }
    }

    // Sync programmatic tab changes (e.g. "Open AirPods" button on Devices tab) -> smooth pager glide
    LaunchedEffect(state.currentTab) {
        if (pagerController.selectedPage != state.currentTab.index) {
            pagerController.animateToPage(state.currentTab.index)
        }
    }

    // 1-hop Back from Settings -> last visited main tab (Devices or AirPods);
    // Devices & AirPods leave BackHandler disabled so Android 17 predictive back-to-home works natively.
    BackHandler(enabled = state.inAppBackStack.isEmpty() && pagerController.selectedPage == MainTab.Settings.index) {
        val target = state.lastMainTab
        pagerController.animateToPage(target.index)
        state.selectTab(target)
    }

    val deviceName by remember(devices) {
        derivedStateOf { devices().activeDevice?.info?.name }
    }
    val tabLabels = MainTab.entries.map { stringResource(it.title) }
    val unselectedIcons = listOf(
        AppIcons.navDevices(selected = false),
        AppIcons.navAirPods(selected = false),
        AppIcons.navSettings(selected = false),
    )
    val selectedIcons = listOf(
        AppIcons.navDevices(selected = true),
        AppIcons.navAirPods(selected = true),
        AppIcons.navSettings(selected = true),
    )

    val showTopSearch = state.searchPlacement == SearchPlacement.TopRight || !supportsGlass
    val showBottomSearchOrb = state.searchPlacement == SearchPlacement.BottomOrb &&
        pagerController.selectedPage == MainTab.Settings.index
    val navOrbOffsetX by animateDpAsState(
        targetValue = if (showBottomSearchOrb) (-34).dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "navOrbOffsetX",
    )
    val searchIcon = AppIcons.search()
    val view = LocalView.current

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = pageColors.background,
        topBar = {
            // Shared top-right glass action buttons live outside HorizontalPager so they stay
            // rock-solid in place while swiping between tabs (each tab keeps its own collapsing heading).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(CouiTopAppBarDefaults.windowInsets)
                    .height(CouiTopAppBarDefaults.collapsedHeight)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(
                        visible = showTopSearch,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        TopBarButton(
                            onClick = {
                                view.couiTick()
                                state.push(SubRoute.Search, null)
                            },
                            dark = dark,
                        ) {
                            Icon(
                                imageVector = searchIcon,
                                contentDescription = stringResource(R.string.lpui_search_settings),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    TopBarButton(
                        onClick = {
                            view.couiTick()
                            state.toggleQuickDarkLight(dark)
                        },
                        dark = dark,
                    ) {
                        Icon(
                            imageVector = AppIcons.darkLight(dark),
                            contentDescription = stringResource(R.string.lpui_toggle_light_dark),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = !isImeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val onSelection: (Int) -> Unit = { idx ->
                    if (idx != pagerController.selectedPage) {
                        pagerController.animateToPage(idx)
                        state.selectTab(MainTab.entries[idx])
                    }
                }
                if (glassRenderer == null || !supportsGlass) {
                    PlainNavigationBar(
                        labels = tabLabels.takeUnless { state.hideNavBarTitles },
                        icons = tabLabels.indices.map { if (it == pagerController.selectedPage) selectedIcons[it] else unselectedIcons[it] },
                        selectedIndex = pagerController.selectedPage,
                        onSelection = onSelection,
                    )
                    return@AnimatedVisibility
                }
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val slotWidth = if (state.hideNavBarTitles) 62.dp else 70.dp
                    val idealMenuWidth = (24.dp + slotWidth * tabLabels.size + 8.dp * (tabLabels.size - 1))
                        .coerceAtMost(maxWidth - 32.dp)
                    val orbSafeMaxWidth = (maxWidth - 32.dp - 68.dp).coerceAtLeast(180.dp)
                    val menuWidth by animateDpAsState(
                        targetValue = if (showBottomSearchOrb) idealMenuWidth.coerceAtMost(orbSafeMaxWidth) else idealMenuWidth,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
                        label = "navMenuWidth",
                    )
                    NavigationBar(
                        modifier = Modifier
                            .requiredWidth(menuWidth + 136.dp + 32.dp)
                            .offset(x = navOrbOffsetX),
                        backdrop = navBackdrop,
                        renderer = glassRenderer,
                        items = tabLabels.mapIndexed { index, label ->
                            CouiNavigationItem(
                                title = label,
                                icon = unselectedIcons[index],
                                selectedIcon = selectedIcons[index],
                            )
                        },
                        selectedIndex = pagerController.selectedPage,
                        rightAction = CouiNavigationBarAction(
                            icon = searchIcon,
                            contentDescription = stringResource(R.string.lpui_search_settings),
                            visible = showBottomSearchOrb,
                            onClick = { state.push(SubRoute.Search, null) },
                        ),
                        dark = dark,
                        showSelectionIndicator = true,
                        showLabels = !state.hideNavBarTitles,
                        pagePosition = {
                            // A finger drag moves the pager by raw deltas, which don't count as a scroll in progress.
                            val moving = pagerState.isScrollInProgress || pagerState.currentPageOffsetFraction != 0f
                            if (moving && !pagerController.isNavigating) {
                                pagerState.currentPage + pagerState.currentPageOffsetFraction
                            } else {
                                null
                            }
                        },
                        onSelection = onSelection,
                    )
                }
            }
        },
    ) { shellPadding ->
        val navBottomInset = shellPadding.calculateBottomPadding()
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val gestureScope = rememberCoroutineScope()
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .couiBackdrop(navBackdrop)
                .background(pageColors.background)
                .crossAxisPagerDrag(
                    pagerState = pagerState,
                    scope = gestureScope,
                    rtl = rtl,
                    onDragStart = { pagerController.cancelNavigation() },
                ),
            beyondViewportPageCount = 2,
            overscrollEffect = null,
            userScrollEnabled = false,
            pageNestedScrollConnection = VerticalScrollOnlyConnection,
        ) { page ->
            val pageFocusModifier = Modifier.focusProperties {
                canFocus = (page == pagerController.selectedPage)
            }
            when (page) {
                0 -> TabPageScaffold(
                    title = tabLabels[MainTab.Devices.index],
                    dark = dark,
                    bottomInset = navBottomInset,
                    imeBottom = imeBottomDp,
                    modifier = pageFocusModifier,
                ) {
                    DevicesTab(
                        state = state,
                        devices = devices(),
                        actions = actions,
                        dark = dark,
                        windowBackdrop = windowBackdrop,
                    )
                }
                1 -> TabPageScaffold(
                    title = deviceName ?: tabLabels[MainTab.AirPods.index],
                    dark = dark,
                    bottomInset = navBottomInset,
                    imeBottom = imeBottomDp,
                    modifier = pageFocusModifier,
                ) {
                    val current = devices()
                    val device = current.activeDevice
                    if (device != null) {
                        AirPodsTab(
                            state = state,
                            device = device,
                            isConnecting = current.connectingDeviceId == device.id,
                            actions = actions,
                            dark = dark,
                            windowBackdrop = windowBackdrop,
                        )
                    } else {
                        NoDeviceCard(dark)
                    }
                }
                else -> TabPageScaffold(
                    title = tabLabels[MainTab.Settings.index],
                    dark = dark,
                    bottomInset = navBottomInset,
                    imeBottom = imeBottomDp,
                    modifier = pageFocusModifier,
                ) {
                    SettingsTab(state = state, dark = dark, windowBackdrop = windowBackdrop)
                }
            }
        }
    }
}

@Composable
internal fun DevicePage(
    state: LibrePodsUiState,
    devices: () -> DevicesUiState,
    actions: DeviceActions,
    dark: Boolean,
) {
    val current = devices()
    val device = current.activeDevice ?: return
    val density = LocalDensity.current
    TabPageScaffold(
        title = device.info.name,
        dark = dark,
        bottomInset = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() },
        imeBottom = with(density) { rememberCouiImeInsets().getBottom(density).toDp() },
        onBack = { state.pop() },
    ) {
        AirPodsTab(
            state = state,
            device = device,
            isConnecting = current.connectingDeviceId == device.id,
            actions = actions,
            dark = dark,
            windowBackdrop = rememberCouiWindowBackdrop(),
        )
    }
}

/** Tab bar for Android 13, which can't draw COUI's glass one. */
@Composable
private fun PlainNavigationBar(
    labels: List<String>?,
    icons: List<ImageVector>,
    selectedIndex: Int,
    onSelection: (Int) -> Unit,
) {
    MaterialNavigationBar {
        icons.forEachIndexed { index, icon ->
            NavigationBarItem(
                selected = index == selectedIndex,
                onClick = { onSelection(index) },
                icon = { Icon(icon, contentDescription = stringResource(MainTab.entries[index].title), modifier = Modifier.size(24.dp)) },
                label = labels?.let { { Text(it[index]) } },
            )
        }
    }
}

/**
 * Long names shrink to fit while the title is large. LargeTopAppBar moves its text size towards the small title's
 * while the page scrolls, and the shrinking fades out along the way: the small title is left as it is.
 */
@Composable
private fun TopBarTitle(title: String) {
    val style = LocalCouiTextStyle.current
    val sizeRatio = style.fontSize.value / CouiTopAppBarDefaults.titleTextStyle().fontSize.value
    BasicText(
        text = title,
        modifier = Modifier.shrinkToFit(minTitleScale(sizeRatio)),
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 70% while the title is at least half as large again as the small one, 100% at the small one's size. */
internal fun minTitleScale(sizeRatio: Float): Float = 1f - 0.3f * ((sizeRatio - 1f) / 0.5f).coerceIn(0f, 1f)

/** How far a line of [width] shrinks to fit into [available]. Below [min] it's cut off instead. */
internal fun titleScale(width: Int, available: Int, min: Float): Float =
    if (width <= available) 1f else (available.toFloat() / width).coerceAtLeast(min)

/** Draws a line of text smaller if it's too wide. Its height and baseline stay those of the full size. */
private fun Modifier.shrinkToFit(minScale: Float): Modifier = layout { measurable, constraints ->
    val width = measurable.maxIntrinsicWidth(constraints.maxHeight)
    val scale = titleScale(width, constraints.maxWidth, minScale)
    val lineWidth = if (width * scale <= constraints.maxWidth + 1) width else (constraints.maxWidth / scale).toInt()
    val line = measurable.measure(constraints.copy(minWidth = 0, maxWidth = lineWidth))
    val baseline = line[FirstBaseline]
    layout((line.width * scale).roundToInt().coerceIn(constraints.minWidth, constraints.maxWidth), line.height) {
        line.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, baseline.toFloat() / line.height)
        }
    }
}

@Composable
private fun TabPageScaffold(
    title: String,
    dark: Boolean,
    bottomInset: Dp,
    imeBottom: Dp,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val scrollBehavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(scrollState)
    val pageColors = CouiPageDefaults.themeColors(dark)
    val density = LocalDensity.current

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = pageColors.background,
        topBar = {
            LargeTopAppBar(
                title = { TopBarTitle(title) },
                navigationIcon = { if (onBack != null) BackButton(onBack, dark) },
                scrollBehavior = scrollBehavior,
                dark = dark,
                colors = CouiTopAppBarDefaults.colors(
                    titleColor = pageColors.title,
                    dark = dark,
                ),
            )
        },
    ) { innerPadding ->
        // Keep topPadding lazy so calculateTopPadding() is read only in the layout phase
        // in lockstep with Scaffold's SubcomposeLayout (eliminates 1-frame fast scroll-up jitter).
        val topPadding = remember(scrollBehavior.state, innerPadding, density) {
            scrollBehavior.state.contentPadding(innerPadding, density)
        }
        val combinedPadding = remember(topPadding, bottomInset, imeBottom) {
            object : PaddingValues {
                override fun calculateLeftPadding(layoutDirection: LayoutDirection) =
                    topPadding.calculateLeftPadding(layoutDirection)

                override fun calculateTopPadding() =
                    topPadding.calculateTopPadding()

                override fun calculateRightPadding(layoutDirection: LayoutDirection) =
                    topPadding.calculateRightPadding(layoutDirection)

                override fun calculateBottomPadding() =
                    if (imeBottom > 0.dp) 24.dp else bottomInset + 24.dp
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding)
                .padding(bottom = imeBottom)
                .appVerticalScroll(scrollState)
                .padding(combinedPadding),
            content = content,
        )
    }
}
