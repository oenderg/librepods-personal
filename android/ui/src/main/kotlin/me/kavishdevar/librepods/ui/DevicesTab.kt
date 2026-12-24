package me.kavishdevar.librepods.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme

private enum class CardActionState {
    Connected,
    Connecting,
    Nearby,
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun DevicesTab(
    state: LibrePodsUiState,
    devices: DevicesUiState,
    actions: DeviceActions,
    dark: Boolean,
    windowBackdrop: CouiBackdrop?,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val activeAndNearby = devices.devices.filter {
        it.connection == DeviceConnectionState.Connected ||
            it.connection == DeviceConnectionState.Nearby
    }.sortedBy { it.connection.ordinal }
    val offlineDevices = devices.devices.filter { it.connection == DeviceConnectionState.Offline }
    val firstConnectedId = activeAndNearby.firstOrNull { it.connected }?.id
    val firstNearbyId = activeAndNearby.firstOrNull { it.nearby }?.id
    val view = LocalView.current

    var inspectedSheetDeviceId by remember { mutableStateOf<String?>(null) }
    val showDeviceInfoSheet = remember { mutableStateOf(false) }
    var forgetTarget by remember { mutableStateOf<DeviceUiState?>(null) }
    val showThumbnailCard = state.showDeviceTileCard

    fun inspectNonConnectedDevice(device: DeviceUiState) {
        inspectedSheetDeviceId = device.id
        showDeviceInfoSheet.value = true
    }

    devices.notice?.let { NoticeCard(it, dark, onAction = { actions.resolve(it) }) }

    // Unified LookaheadScope + keyed cards so Connect / Disconnect glides cards smoothly & expands/collapses in-place
    if (activeAndNearby.isNotEmpty()) {
        LookaheadScope {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = 360f,
                        ),
                    ),
            ) {
                activeAndNearby.forEach { device ->
                    key(device.id) {
                        val sectionTitle = when (device.id) {
                            firstConnectedId -> stringResource(R.string.lpui_connected)
                            firstNearbyId -> stringResource(R.string.lpui_nearby)
                            else -> null
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateBounds(
                                    lookaheadScope = this@LookaheadScope,
                                    boundsTransform = { _, _ ->
                                        spring(
                                            dampingRatio = 0.86f,
                                            stiffness = 340f,
                                        )
                                    },
                                ),
                        ) {
                            DeviceStatusCard(
                                device = device,
                                sectionTitle = sectionTitle,
                                isConnecting = devices.connectingDeviceId == device.id,
                                showThumbnailCard = showThumbnailCard,
                                state = state,
                                actions = actions,
                                dark = dark,
                                onHeaderClick = {
                                    if (device.connected) {
                                        actions.select(device.id)
                                        state.selectTab(MainTab.AirPods)
                                    } else {
                                        inspectNonConnectedDevice(device)
                                    }
                                },
                                onConnectClick = { actions.connect(device.id) },
                                onDisconnectClick = { actions.disconnect(device.id) },
                            )
                        }
                    }
                }
            }
        }
    } else if (devices.notice == null) {
        NoDeviceCard(dark)
    }

    if (offlineDevices.isNotEmpty()) {
        Group(title = stringResource(R.string.lpui_other_devices)) {
            offlineDevices.forEachIndexed { index, device ->
                if (index > 0) Divider()
                OfflineDeviceRow(
                    device = device,
                    isConnecting = devices.connectingDeviceId == device.id,
                    showThumbnailCard = showThumbnailCard,
                    dark = dark,
                    onConnect = {
                        view.couiTick()
                        actions.connect(device.id)
                    },
                    onInspect = {
                        view.couiTick()
                        inspectNonConnectedDevice(device)
                    },
                )
            }
        }
    }

    DeviceInfoSheet(
        device = inspectedSheetDeviceId?.let { devices.device(it) },
        visible = showDeviceInfoSheet,
        dark = dark,
        usePodIcons = state.usePodBatteryIcons,
        onConnect = { id -> actions.connect(id) },
        forgetText = stringResource(
            if (state.host.forgetsInBluetoothSettings) R.string.lpui_forget_in_bluetooth_settings else R.string.lpui_forget_this_device,
        ),
        // Android's settings ask for themselves
        onRequestForget = { target ->
            if (state.host.forgetsInBluetoothSettings) actions.forget(target.id) else forgetTarget = target
        },
    )

    val pendingForget = forgetTarget
    if (pendingForget != null) {
        Dialog(
            onDismissRequest = { forgetTarget = null },
            title = stringResource(R.string.lpui_forget_title, pendingForget.info.name),
            message = stringResource(R.string.lpui_forget_message),
            actionRows = listOf(
                listOf(
                    CouiDialogAction(
                        text = stringResource(R.string.lpui_cancel),
                        onClick = {
                            view.couiTick()
                            forgetTarget = null
                        },
                    ),
                    CouiDialogAction(
                        text = stringResource(R.string.lpui_forget_device),
                        style = CouiDialogActionStyle.Primary,
                        onClick = {
                            view.couiTick()
                            actions.forget(pendingForget.id)
                            forgetTarget = null
                        },
                    ),
                ),
            ),
            dark = dark,
            backdrop = windowBackdrop,
        )
    }
}

@Composable
internal fun NoDeviceCard(dark: Boolean) = MessageCard(
    title = stringResource(R.string.lpui_no_airpods_connected),
    text = stringResource(R.string.lpui_no_airpods_connected_hint),
    icon = AppIcons.bluetooth(),
    dark = dark,
)

/** Can't be dismissed: it goes away with its reason. */
@Composable
internal fun NoticeCard(notice: DeviceNotice, dark: Boolean, onAction: () -> Unit) {
    val view = LocalView.current
    MessageCard(
        title = stringResource(notice.title),
        text = stringResource(notice.text),
        icon = if (notice == DeviceNotice.UnsupportedPhone) AppIcons.phone() else AppIcons.bluetooth(),
        dark = dark,
    ) {
        Button(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            onClick = {
                view.couiTick()
                onAction()
            },
            dark = dark,
            style = CouiButtonStyle.Primary,
        ) {
            CouiText(text = stringResource(notice.action), kind = CouiTextKind.Button)
        }
    }
}

@Composable
private fun MessageCard(title: String, text: String, icon: ImageVector, dark: Boolean, action: @Composable () -> Unit = {}) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    Group {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(subtleSurfaceColor(dark)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = pageColors.accent,
                    modifier = Modifier.size(24.dp),
                )
            }
            CouiText(text = title, kind = CouiTextKind.ItemTitle, color = pageColors.title)
            CouiText(
                text = text,
                kind = CouiTextKind.ItemSummary,
                color = pageColors.summary,
                textAlign = TextAlign.Center,
            )
            action()
        }
    }
}

@Composable
private fun DeviceStatusCard(
    device: DeviceUiState,
    sectionTitle: String?,
    isConnecting: Boolean,
    showThumbnailCard: Boolean,
    state: LibrePodsUiState,
    actions: DeviceActions,
    dark: Boolean,
    onHeaderClick: () -> Unit,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    val isConnected = device.connected
    val actionState = when {
        isConnected -> CardActionState.Connected
        isConnecting -> CardActionState.Connecting
        else -> CardActionState.Nearby
    }

    Group(title = sectionTitle) {
        // Header row: Connected -> opens AirPods tab; Nearby -> opens BottomSheet or Subpage
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    view.couiTick()
                    onHeaderClick()
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeviceThumbnail(
                info = device.info,
                connection = device.connection,
                size = 56.dp,
                cornerRadius = 16.dp,
                showCard = showThumbnailCard,
                dark = dark,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = device.info.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = pageColors.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (device.battery.isKnown) Spacer(Modifier.height(4.dp))
                DeviceCompactBatteryRow(
                    info = device.info,
                    battery = device.battery,
                    usePodIcons = state.usePodBatteryIcons,
                    dark = dark,
                )
            }
            Icon(
                imageVector = AppIcons.chevronRight(),
                contentDescription = stringResource(
                    if (isConnected) R.string.lpui_open_airpods else R.string.lpui_device_info,
                ),
                tint = pageColors.summary.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }

        // Live controls smoothly expand/collapse in-place on Connect / Disconnect
        AnimatedVisibility(
            visible = isConnected,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 340f,
                ),
            ) + fadeIn(tween(220)),
            exit = shrinkVertically(
                animationSpec = spring(
                    dampingRatio = 0.90f,
                    stiffness = 360f,
                ),
            ) + fadeOut(tween(150)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Divider()

                // Quick Listening Mode (Design A — Apple Expanding)
                device.listeningMode?.let { listening ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CouiText(
                            text = stringResource(SettingSpecs.ListeningMode.title),
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                        ListeningModeSelector(
                            listening = listening,
                            onSelect = { actions.setListeningMode(device.id, it) },
                            onAdaptiveLevelChange = { actions.setAdaptiveLevel(device.id, it) },
                            dark = dark,
                            darkPillStyle = state.darkPillStyle,
                        )
                    }

                    if (device.conversationAwareness != null) Divider()
                }

                // Quick Conversation Awareness toggle
                device.conversationAwareness?.let { enabled ->
                    SwitchRow(
                        title = stringResource(SettingSpecs.ConversationAwareness.title),
                        checked = enabled,
                        onCheckedChange = { actions.setConversationAwareness(device.id, it) },
                        dark = dark,
                    )
                }
            }
        }

        Divider()

        // Smooth morph between [Connect] -> [Connecting...] -> [Open AirPods | Disconnect]
        AnimatedContent(
            targetState = actionState,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "cardActionButtons",
        ) { target ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (target) {
                    CardActionState.Connected -> {
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                view.couiTick()
                                actions.select(device.id)
                                state.selectTab(MainTab.AirPods)
                            },
                            dark = dark,
                            style = CouiButtonStyle.Primary,
                        ) {
                            CouiText(text = stringResource(R.string.lpui_open_airpods), kind = CouiTextKind.Button)
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                view.couiTick()
                                onDisconnectClick()
                            },
                            dark = dark,
                            style = CouiButtonStyle.Secondary,
                        ) {
                            CouiText(text = stringResource(R.string.lpui_disconnect), kind = CouiTextKind.Button)
                        }
                    }
                    CardActionState.Connecting -> {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { },
                            dark = dark,
                            style = CouiButtonStyle.Primary,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                                CouiText(text = stringResource(R.string.lpui_connecting), kind = CouiTextKind.Button)
                            }
                        }
                    }
                    CardActionState.Nearby -> {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                view.couiTick()
                                onConnectClick()
                            },
                            dark = dark,
                            style = CouiButtonStyle.Primary,
                        ) {
                            CouiText(text = stringResource(R.string.lpui_connect), kind = CouiTextKind.Button)
                        }
                    }
                }
            }
        }
    }
}

/** Parts without a known level are left out. */
@Composable
internal fun DeviceCompactBatteryRow(
    info: DeviceInfo,
    battery: DeviceBattery,
    usePodIcons: Boolean,
    dark: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (info.overEar) {
            CompactBatteryChip(
                icon = LpDeviceIcons.AirPodsMax,
                contentDescription = info.name,
                reading = battery.headset,
                dark = dark,
                iconHeight = 14.dp,
            )
        } else {
            if (battery.podsCombined) {
                CompactBatteryChip(
                    icon = LpDeviceIcons.AirPodsProPair,
                    contentDescription = stringResource(R.string.lpui_airpods),
                    reading = battery.combinedPods.takeUnless { it.isUnknown },
                    dark = dark,
                    iconHeight = 14.dp,
                )
            } else {
                CompactBatteryChip(
                    icon = if (usePodIcons) LpDeviceIcons.AirPodsProLeft else LpDeviceIcons.LeftCircleFill,
                    contentDescription = stringResource(R.string.lpui_left),
                    reading = battery.left,
                    dark = dark,
                    iconHeight = if (usePodIcons) 14.dp else 13.dp,
                )
                CompactBatteryChip(
                    icon = if (usePodIcons) LpDeviceIcons.AirPodsProRight else LpDeviceIcons.RightCircleFill,
                    contentDescription = stringResource(R.string.lpui_right),
                    reading = battery.right,
                    dark = dark,
                    iconHeight = if (usePodIcons) 14.dp else 13.dp,
                )
            }
            CompactBatteryChip(
                icon = LpDeviceIcons.AirPodsPro3CaseFill,
                contentDescription = stringResource(R.string.lpui_case),
                reading = battery.case,
                dark = dark,
                iconHeight = 12.5.dp,
            )
        }
    }
}

@Composable
internal fun CompactBatteryChip(
    icon: ImageVector,
    contentDescription: String,
    reading: BatteryReading?,
    dark: Boolean,
    iconHeight: androidx.compose.ui.unit.Dp = 13.dp,
) {
    if (reading == null) return
    val stale = reading.stale
    val subColor = when {
        stale -> if (dark) Color.White.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.28f)
        else -> if (dark) Color(0xFFAEAEB2) else Color(0xFF63636A)
    }
    val aspect = (icon.viewportWidth / icon.viewportHeight).coerceIn(0.5f, 1.8f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = subColor,
            modifier = Modifier.size(width = iconHeight * aspect, height = iconHeight),
        )
        Text(text = reading.label, fontSize = 12.sp, color = subColor, fontWeight = FontWeight.Medium)
        if (reading.charging && !stale) {
            Icon(
                imageVector = ChargingBolt,
                contentDescription = stringResource(R.string.lpui_charging),
                tint = IosGreen,
                modifier = Modifier.size(width = 7.dp, height = 10.6.dp),
            )
        }
    }
}

@Composable
private fun DeviceThumbnail(
    info: DeviceInfo,
    connection: DeviceConnectionState,
    size: androidx.compose.ui.unit.Dp,
    cornerRadius: androidx.compose.ui.unit.Dp,
    showCard: Boolean,
    dark: Boolean,
) {
    val accent = CouiTheme.colorSchemeFor(dark).accent
    val tileBg = when (connection) {
        DeviceConnectionState.Connected -> accent.copy(alpha = if (dark) 0.22f else 0.13f)
        DeviceConnectionState.Nearby -> subtleSurfaceColor(dark)
        DeviceConnectionState.Offline -> subtleSurfaceColor(dark)
    }
    val imageAlpha = if (connection == DeviceConnectionState.Offline) 0.68f else 1f
    val drawableRes = if (info.overEar) info.images.main else info.images.right
    val bitmap = ImageBitmap.imageResource(id = drawableRes)

    Box(
        modifier = Modifier
            .size(size)
            .then(
                if (showCard) {
                    Modifier
                        .clip(CouiShape(cornerRadius, 3f))
                        .background(tileBg)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = info.name,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
            modifier = Modifier
                .size(
                    when {
                        !showCard -> size * 0.90f
                        info.overEar -> size * 0.80f
                        else -> size
                    },
                )
                .then(
                    if (showCard && !info.overEar) {
                        Modifier.padding(horizontal = 6.dp)
                    } else {
                        Modifier
                    },
                )
                .alpha(imageAlpha)
                .graphicsLayer {
                    if (showCard && !info.overEar) {
                        // Larger single right pod with bottom stem cleanly meeting the tile edge
                        scaleX = 1.06f
                        scaleY = 1.06f
                        translationY = this.size.height * 0.09f
                    }
                },
        )
    }
}

@Composable
private fun OfflineDeviceRow(
    device: DeviceUiState,
    isConnecting: Boolean,
    showThumbnailCard: Boolean,
    dark: Boolean,
    onConnect: () -> Unit,
    onInspect: () -> Unit,
) {
    val pageColors = CouiPageDefaults.themeColors(dark)
    val pillBg = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeviceThumbnail(
            info = device.info,
            connection = device.connection,
            size = 44.dp,
            cornerRadius = 13.dp,
            showCard = showThumbnailCard,
            dark = dark,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            CouiText(text = device.info.name, kind = CouiTextKind.ItemTitle, color = pageColors.title)
            Spacer(Modifier.height(2.dp))
            CouiText(text = device.lastConnectedLabel ?: stringResource(R.string.lpui_not_connected), kind = CouiTextKind.ItemSummary, color = pageColors.summary)
        }
        Spacer(Modifier.width(10.dp))
        // Secondary/tonal Connect pill: calmer than Nearby's primary blue button, still tappable for Classic BT fallback
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillBg)
                .clickable(enabled = !isConnecting, onClick = onConnect)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isConnecting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                        color = pageColors.title,
                    )
                    Text(
                        text = stringResource(R.string.lpui_connecting_short),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = pageColors.title,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.lpui_connect),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pageColors.title,
                )
            }
        }
    }
}

/** The only place to see it: every phone with Android 17 counts as supported. */
@Preview
@Composable
private fun UnsupportedPhonePreview() {
    CouiTheme(darkTheme = false) { NoticeCard(DeviceNotice.UnsupportedPhone, dark = false, onAction = {}) }
}
