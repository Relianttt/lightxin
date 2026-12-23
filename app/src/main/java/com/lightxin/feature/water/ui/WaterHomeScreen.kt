package com.lightxin.feature.water.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shower
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import com.lightxin.core.designsystem.component.LxSnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxBottomSheet
import com.lightxin.core.designsystem.component.LxConfirmSheet
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxEmptyState
import com.lightxin.core.designsystem.component.LxFloatingAction
import com.lightxin.core.designsystem.component.LxField
import com.lightxin.core.designsystem.component.LxGroupCard
import com.lightxin.core.designsystem.component.LxGroupDivider
import com.lightxin.core.designsystem.component.LxInput
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxPanel
import com.lightxin.core.designsystem.component.LxPrimaryButton
import com.lightxin.core.designsystem.component.LxSectionLabel
import com.lightxin.core.designsystem.component.LxStatus
import com.lightxin.core.designsystem.component.LxTextAction
import com.lightxin.core.designsystem.component.LxTone
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxHeaderCollapsed
import com.lightxin.core.designsystem.component.lxPaneSelectedBackground
import com.lightxin.core.designsystem.component.rememberLxPullToRefreshState
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxHairline
import com.lightxin.core.designsystem.theme.LxRadiusMd
import com.lightxin.core.designsystem.theme.LxRadiusLg
import com.lightxin.core.designsystem.theme.LxSurface
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.LxTextSecondary
import com.lightxin.core.designsystem.theme.LxTint
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.lxStaggerEnter
import com.lightxin.core.designsystem.theme.lxPressable
import com.lightxin.core.designsystem.theme.rememberLxCountUp
import com.lightxin.feature.water.domain.RecentDevice
import com.lightxin.feature.water.domain.deviceSubtitle
import com.lightxin.feature.water.domain.deviceTitle
import com.lightxin.feature.water.domain.formatLi
import com.lightxin.feature.water.domain.formatYuan
import com.lightxin.feature.water.domain.parseDeviceCode
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaterHomeScreen(
    onBack: () -> Unit,
    onRequireLogin: () -> Unit,
    onScan: () -> Unit,
    onOpenDevice: (String) -> Unit,
    modifier: Modifier = Modifier,
    shouldRefresh: Boolean = false,
    onRefreshConsumed: () -> Unit = {},
    viewModel: WaterHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showInputSheet by remember { mutableStateOf(false) }
    var showLogoutSheet by remember { mutableStateOf(false) }
    var staggerDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LxMotion.StaggerWindowMs.toLong())
        staggerDone = true
    }
    val playStagger = !staggerDone
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    var selectedMac by rememberSaveable { mutableStateOf<String?>(null) }
    val ensureScan = rememberBluetoothGate(BluetoothUse.Scan, snackbarHostState)
    val openDevice: (String) -> Unit = { mac ->
        viewModel.stopScan()
        if (supportsTwoPane) selectedMac = mac else onOpenDevice(mac)
    }

    LaunchedEffect(shouldRefresh) {
        if (shouldRefresh) {
            viewModel.refresh()
            onRefreshConsumed()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                WaterEvent.RequireLogin -> onRequireLogin()
                WaterEvent.LoginSuccess -> Unit
                is WaterEvent.Message -> scope.launch { snackbarHostState.showSnackbar(event.text) }
            }
        }
    }

    val leftScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = LxCanvas,
            topBar = {
                LxNavBar(
                    onBack = onBack,
                    backLabel = if (supportsTwoPane) "更多功能" else null,
                    title = "趣智校园",
                    collapsed = listState.lxHeaderCollapsed(),
                    actions = {
                        MoreMenu(
                            onInputCode = { showInputSheet = true },
                            onLogout = { showLogoutSheet = true },
                        )
                    },
                )
            },
            floatingActionButton = {
                LxFloatingAction(text = "扫码", icon = Icons.Outlined.QrCodeScanner, onClick = onScan)
            },
            snackbarHost = { LxSnackbarHost(snackbarHostState) },
        ) { padding ->
            val refreshState = rememberLxPullToRefreshState()
            PullToRefreshBox(
                state = refreshState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = refreshState,
                        isRefreshing = uiState.isRefreshing,
                        modifier = Modifier.align(Alignment.TopCenter),
                        containerColor = LxSurface,
                        color = LxAccent,
                    )
                },
                isRefreshing = uiState.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                val listContent: @Composable () -> Unit = {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 112.dp),
                    ) {
                        item(key = "header") {
                            LxPageHeader(title = "趣智校园")
                            Spacer(Modifier.height(20.dp))
                        }
                        item(key = "balance") {
                            BalancePanel(
                                balance = uiState.balance,
                                loading = uiState.balanceLoading,
                                onRetry = viewModel::refresh,
                                modifier = Modifier.lxStaggerEnter(index = 0, play = playStagger),
                            )
                        }
                        uiState.activeOrder?.let { order ->
                            item(key = "pending") {
                                Spacer(Modifier.height(12.dp))
                                PendingPanel(
                                    title = order.deviceName,
                                    opened = order.opened,
                                    onClick = { openDevice(order.mac) },
                                    modifier = Modifier.lxStaggerEnter(index = 1, play = playStagger),
                                )
                            }
                        }
                        if (uiState.recentDevices.isNotEmpty()) {
                            item(key = "recentLabel") {
                                LxSectionLabel(
                                    text = "最近使用",
                                    modifier = Modifier
                                        .padding(top = 24.dp, bottom = 8.dp)
                                        .lxStaggerEnter(index = 2, play = playStagger),
                                )
                            }
                            item(key = "recent") {
                                DeviceGroup(
                                    devices = uiState.recentDevices,
                                    selectedMac = if (supportsTwoPane) selectedMac else null,
                                    onClick = openDevice,
                                    modifier = Modifier.lxStaggerEnter(index = 3, play = playStagger),
                                )
                            }
                        }
                        item(key = "nearbyLabel") {
                            Row(
                                modifier = Modifier
                                    .padding(top = 20.dp, bottom = 4.dp)
                                    .lxStaggerEnter(index = 4, play = playStagger),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LxSectionLabel(text = "附近设备", modifier = Modifier.weight(1f))
                                val scanning = uiState.nearbyScan == NearbyScan.Scanning
                                LxTextAction(
                                    text = if (scanning) "搜索中…" else "搜索",
                                    onClick = { ensureScan(viewModel::scanNearby) },
                                    enabled = !scanning,
                                )
                            }
                        }
                        // 最近使用里已有的设备不在附近列表重复出现
                        val recentMacs = uiState.recentDevices.mapTo(HashSet()) { it.mac }
                        val nearby = uiState.nearby.map { it.device }.filterNot { it.mac in recentMacs }
                        if (nearby.isNotEmpty()) {
                            item(key = "nearby") {
                                DeviceGroup(
                                    devices = nearby,
                                    selectedMac = if (supportsTwoPane) selectedMac else null,
                                    onClick = openDevice,
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .animateContentSize(tween(LxMotion.StateMs, easing = LxMotion.EaseInOut)),
                                )
                            }
                        }
                        if (uiState.nearbyScan == NearbyScan.Done && nearby.isEmpty()) {
                            item(key = "nearbyEmpty") {
                                Text(
                                    text = if (uiState.nearby.isEmpty()) "附近没有发现设备" else "附近没有其他设备",
                                    fontSize = 13.sp,
                                    color = LxTextMuted,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                            }
                        }
                        if (uiState.localLoaded && uiState.recentDevices.isEmpty() && uiState.activeOrder == null && uiState.nearby.isEmpty()) {
                            item(key = "empty") {
                                Box(
                                    modifier = Modifier
                                        .fillParentMaxHeight(0.45f)
                                        .fillMaxWidth()
                                        .lxStaggerEnter(index = 5, play = playStagger),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LxEmptyState(
                                        title = "还没有使用过的设备",
                                        body = "扫描设备上的二维码开始",
                                    )
                                }
                            }
                        }
                    }
                }
                if (isMedium) {
                    LxContentContainer { listContent() }
                } else {
                    listContent()
                }
            }
        }
    }

    if (supportsTwoPane) {
        LxTwoPaneScaffold(
            paneKey = selectedMac.orEmpty(),
            leftPane = { leftScaffold(Modifier) },
            rightPane = { mac ->
                if (mac.isNotBlank()) {
                    WaterDeviceScreen(
                        mac = mac,
                        onBack = {
                            viewModel.refresh()
                            selectedMac = null
                        },
                        onRequireLogin = onRequireLogin,
                    )
                } else {
                    LxPaneEmptyState(
                        icon = Icons.Outlined.WaterDrop,
                        title = "选择一台设备",
                        subtitle = "此处将显示设备连接、用水控制与实时计费",
                    )
                }
            },
            modifier = modifier,
        )
    } else {
        leftScaffold(modifier)
    }

    if (showInputSheet) {
        DeviceCodeSheet(
            onDismiss = { showInputSheet = false },
            onConfirm = { mac ->
                showInputSheet = false
                openDevice(mac)
            },
        )
    }

    if (showLogoutSheet) {
        LxConfirmSheet(
            title = "退出趣智校园",
            message = "退出后需要重新登录。",
            confirmText = "退出",
            onConfirm = {
                showLogoutSheet = false
                viewModel.logout()
            },
            onDismiss = { showLogoutSheet = false },
            destructive = false,
        )
    }
}

@Composable
private fun BalancePanel(
    balance: String?,
    loading: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetYuan = remember(balance) { balance?.trim()?.toBigDecimalOrNull() }
    val targetFloat = targetYuan?.toFloat() ?: 0f
    val animated by rememberLxCountUp(targetFloat)
    val showFailure = balance == null && !loading

    LxPanel(radius = LxRadiusLg, padding = 20.dp, modifier = modifier.fillMaxWidth()) {
        LxSectionLabel("余额")
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (showFailure) {
                Text(
                    text = "—",
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                )
                LxTextAction(text = "重试", onClick = onRetry)
            } else {
                val text = when {
                    balance != null && targetYuan == null -> "—"
                    balance != null && animated == targetFloat -> formatYuan(balance)
                    else -> formatLi((animated * 100f).roundToLong() * 10L)
                }
                Text(
                    text = text,
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun PendingPanel(
    title: String,
    opened: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LxPanel(padding = 16.dp, modifier = modifier.lxPressable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                if (opened) {
                    LxStatus(text = "使用中", tone = LxTone.Accent)
                } else {
                    LxStatus(text = "未结算", tone = LxTone.Warning)
                }
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = LxText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            LxTextAction(text = if (opened) "查看" else "去结算", onClick = onClick)
        }
    }
}

@Composable
private fun DeviceGroup(
    devices: List<RecentDevice>,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedMac: String? = null,
) {
    LxGroupCard(modifier = modifier) {
        devices.forEachIndexed { index, device ->
            if (index > 0) LxGroupDivider()
            RecentDeviceRow(
                device = device,
                selected = selectedMac != null && selectedMac.equals(device.mac, ignoreCase = true),
                onClick = { onClick(device.mac) },
            )
        }
    }
}

@Composable
private fun MoreMenu(
    onInputCode: () -> Unit,
    onLogout: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button) { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreHoriz,
                contentDescription = "更多",
                tint = LxTextSecondary,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(LxRadiusMd),
            containerColor = LxSurface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(0.5.dp, LxHairline),
        ) {
            MoreMenuItem(text = "输入设备号") {
                expanded = false
                onInputCode()
            }
            MoreMenuItem(text = "退出登录") {
                expanded = false
                onLogout()
            }
        }
    }
}

@Composable
private fun MoreMenuItem(text: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text = text, fontSize = 15.sp, color = LxText) },
        onClick = onClick,
        modifier = Modifier.widthIn(min = 148.dp),
    )
}

@Composable
private fun RecentDeviceRow(
    device: RecentDevice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .lxPaneSelectedBackground(selected)
            .lxPressable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(LxTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (device.bigTypeId == 5) Icons.Outlined.WaterDrop else Icons.Outlined.Shower,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = LxTextSecondary,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = deviceTitle(device.bigTypeId, device.roomName).ifBlank { device.deviceName },
                fontSize = 15.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Medium,
                color = LxText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = deviceSubtitle(device.areaName, device.buildingName, device.floorName)
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = LxTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun DeviceCodeSheet(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    LxBottomSheet(onDismiss = onDismiss) {
        Text(text = "输入设备号", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = LxText)
        Spacer(Modifier.height(16.dp))
        LxField(label = "设备号", error = error) {
            LxInput(
                value = value,
                onValueChange = {
                    value = it
                    error = null
                },
                placeholder = "12 位设备号",
                modifier = Modifier.focusRequester(focusRequester),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
            )
        }
        Spacer(Modifier.height(20.dp))
        LxPrimaryButton(
            text = "确定",
            onClick = {
                val mac = parseDeviceCode(value)
                if (mac == null) error = "无法识别设备号" else onConfirm(mac)
            },
            enabled = value.isNotBlank(),
        )
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
    }
}
