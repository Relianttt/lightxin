package com.lightxin.feature.running.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lightxin.core.designsystem.theme.LxTabularNums
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.platform.LocalContext
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxButton
import com.lightxin.core.designsystem.component.LxCard
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxDetailRow
import com.lightxin.core.designsystem.component.LxError
import com.lightxin.core.designsystem.component.LxLoading
import com.lightxin.core.designsystem.component.LxOutlinedButton
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxTopBar
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxPaneSelectedBackground
import com.lightxin.feature.running.domain.ClubSummary
import com.lightxin.feature.running.domain.RunningDashboard
import com.lightxin.feature.running.exercise.ui.ClubDetailScreen
import com.lightxin.feature.running.exercise.ui.ExerciseCheckScreen
import com.lightxin.feature.running.service.RunTrackingService
import kotlinx.coroutines.launch
import java.util.Locale

private sealed interface RunningPaneKey {
    data object Empty : RunningPaneKey
    data object Club : RunningPaneKey
    data class Check(val autoId: String, val memberId: String) : RunningPaneKey
}

@Composable
fun RunningHomeScreen(
    onOpenActive: () -> Unit,
    onOpenSim: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onOpenClub: () -> Unit = {},
    viewModel: RunningViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var permissionError by remember { mutableStateOf<String?>(null) }
    val dashboardError = uiState.dashboardError
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    var showClubInPane by rememberSaveable { mutableStateOf(false) }
    var checkAutoId by rememberSaveable { mutableStateOf<String?>(null) }
    var checkMemberId by rememberSaveable { mutableStateOf<String?>(null) }
    var clubRefreshTick by rememberSaveable { mutableIntStateOf(0) }

    BackHandler(enabled = supportsTwoPane && checkAutoId != null) {
        checkAutoId = null
        checkMemberId = null
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val locationGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!locationGranted) {
            permissionError = "缺少定位权限，无法记录跑步轨迹"
            return@rememberLauncherForActivityResult
        }
        // 通知权限只影响前台服务通知是否可见，不阻断跑步本身
        scope.launch {
            viewModel.startRealRun().onSuccess {
                RunTrackingService.start(context)
                onOpenActive()
            }
        }
    }

    fun requestAndStart() {
        permissionError = null
        if (uiState.isRunSessionActive) {
            onOpenActive()
            return
        }
        // 模板录制与真实跑步共用同一个 tracker，交叉开会让两边互相覆盖
        if (uiState.isTemplateRecordingActive) {
            permissionError = "当前有模板录制进行中，先结束录制再开始跑步"
            return
        }

        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(permissions)
    }

    val leftScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (onBack != null) {
                    LxTopBar(title = "运动跑步", onBack = onBack)
                }
            },
        ) { padding ->
            when {
                uiState.isDashboardLoading -> LxLoading(modifier = Modifier.padding(padding))
                dashboardError != null -> LxError(
                    message = dashboardError,
                    onRetry = viewModel::refreshDashboard,
                    modifier = Modifier.padding(padding),
                )
                else -> {
                    val content: @Composable (Modifier) -> Unit = { contentModifier ->
                        RunningHomeContent(
                            dashboard = uiState.dashboard,
                            isStarting = uiState.isStarting,
                            isActive = uiState.isRunSessionActive,
                            trackerLabel = uiState.trackerState.locationLabel,
                            startError = permissionError ?: uiState.startError,
                            advancedEnabled = uiState.advancedEnabled,
                            clubSelected = supportsTwoPane && (showClubInPane || checkAutoId != null),
                            onOpenClub = {
                                if (supportsTwoPane) {
                                    showClubInPane = true
                                    checkAutoId = null
                                    checkMemberId = null
                                } else {
                                    onOpenClub()
                                }
                            },
                            onPrimaryAction = {
                                if (uiState.isRunSessionActive) {
                                    onOpenActive()
                                } else {
                                    requestAndStart()
                                }
                            },
                            onSimAction = onOpenSim,
                            modifier = contentModifier,
                        )
                    }
                    if (isMedium) {
                        LxContentContainer(modifier = Modifier.padding(padding)) {
                            content(Modifier)
                        }
                    } else {
                        content(Modifier.padding(padding))
                    }
                }
            }
        }
    }

    if (supportsTwoPane) {
        val paneKey: RunningPaneKey = when {
            checkAutoId != null && checkMemberId != null -> RunningPaneKey.Check(checkAutoId!!, checkMemberId!!)
            showClubInPane -> RunningPaneKey.Club
            else -> RunningPaneKey.Empty
        }
        LxTwoPaneScaffold(
            paneKey = paneKey,
            modifier = modifier,
            leftPane = { leftScaffold(Modifier) },
            rightPane = { key ->
                when (key) {
                    is RunningPaneKey.Check -> ExerciseCheckScreen(
                        autoId = key.autoId,
                        memberId = key.memberId,
                        onBack = {
                            checkAutoId = null
                            checkMemberId = null
                        },
                        onCheckSuccess = { clubRefreshTick++ },
                    )
                    RunningPaneKey.Club -> ClubDetailScreen(
                        onBack = { showClubInPane = false },
                        onStartCheck = { autoId, memberId ->
                            checkAutoId = autoId
                            checkMemberId = memberId
                        },
                        shouldRefresh = clubRefreshTick > 0,
                        onRefreshConsumed = { clubRefreshTick = 0 },
                    )
                    RunningPaneKey.Empty -> LxPaneEmptyState(
                        icon = Icons.Default.DirectionsRun,
                        title = "查看体育俱乐部",
                        subtitle = "点击左侧体育课程卡片查看考勤任务与打卡二维码",
                    )
                }
            },
        )
    } else {
        leftScaffold(modifier)
    }
}

@Composable
private fun RunningHomeContent(
    dashboard: RunningDashboard?,
    isStarting: Boolean,
    isActive: Boolean,
    trackerLabel: String,
    startError: String?,
    advancedEnabled: Boolean,
    onPrimaryAction: () -> Unit,
    onSimAction: () -> Unit,
    modifier: Modifier = Modifier,
    clubSelected: Boolean = false,
    onOpenClub: () -> Unit = {},
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = if (isActive) "继续本次跑步" else "智慧运动",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isActive) {
                    "当前会话仍在保留，$trackerLabel"
                } else {
                    "查看运动任务进度，开始或继续你的跑步记录"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        dashboard?.clubSummary?.let { club ->
            item {
                ClubSummaryCard(club = club, selected = clubSelected, onClick = onOpenClub)
            }
        }

        item {
            SummaryCard(dashboard = dashboard, trackerLabel = trackerLabel, isActive = isActive)
        }

        item {
            InsightCard(dashboard = dashboard)
        }

        if (!startError.isNullOrBlank()) {
            item {
                Text(
                    text = startError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        item {
            val primaryText = when {
                isStarting -> "正在启动..."
                isActive -> "继续跑步"
                else -> "开始跑步"
            }
            LxButton(
                text = primaryText,
                onClick = onPrimaryAction,
                enabled = !isStarting,
            )
            if (advancedEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                LxOutlinedButton(
                    text = "模拟提交",
                    onClick = onSimAction,
                    enabled = !isStarting,
                )
            }
        }
    }
}

@Composable
private fun ClubSummaryCard(
    club: ClubSummary,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    LxCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .lxPaneSelectedBackground(selected)
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = club.courseName.ifBlank { "体育课程" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = listOf(club.term, club.teacherName.let { if (it.isBlank()) "" else "指导老师 $it" })
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (club.memberLevel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = club.memberLevel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "俱乐部详情",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryCard(
    dashboard: RunningDashboard?,
    trackerLabel: String,
    isActive: Boolean,
) {
    val todayKm = dashboard?.todayKm ?: 0.0
    val completedKm = dashboard?.completedKm ?: 0.0
    val targetKm = dashboard?.taskTargetKm ?: 0.0
    val progress = if (targetKm > 0) completedKm / targetKm else 0.0

    LxCard {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "今日里程",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatKm(todayKm, 2),
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Icon(
                    imageVector = Icons.Default.DirectionsRun,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricBlock(
                    title = "任务进度",
                    value = if (targetKm > 0.0) {
                        "${formatKmValue(completedKm)} / ${formatKmValue(targetKm)} km"
                    } else {
                        formatKm(completedKm, 2)
                    },
                    modifier = Modifier.weight(1f),
                )
                MetricBlock(
                    title = if (isActive) "会话状态" else "进度占比",
                    value = if (isActive) trackerLabel else String.format(Locale.CHINA, "%.0f%%", progress * 100),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun InsightCard(dashboard: RunningDashboard?) {
    val singleRunTargetKm = dashboard?.singleRunTargetKm ?: 0.0
    val leftKm = dashboard?.leftKm ?: 0.0
    val maxKm = dashboard?.maxKm ?: 0.0
    val maxKmDate = dashboard?.maxKmDate.orEmpty()

    LxCard {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "跑步概览",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(14.dp))

            LxDetailRow(
                label = "学生类型",
                value = dashboard?.studentTypeLabel?.ifBlank { "未知" } ?: "未知",
                labelWidth = 76.dp,
                showDivider = false,
            )
            LxDetailRow(
                label = "单次达标",
                value = if (singleRunTargetKm > 0.0) formatKm(singleRunTargetKm, 0) else "待确认",
                labelWidth = 76.dp,
                showDivider = false,
            )
            LxDetailRow(
                label = "剩余里程",
                value = formatKm(leftKm, 2),
                labelWidth = 76.dp,
                showDivider = false,
            )
            LxDetailRow(
                label = "最高单次",
                value = if (maxKm > 0.0) {
                    buildString {
                        append(formatKm(maxKm, 2))
                        if (maxKmDate.isNotBlank()) {
                            append(" · ")
                            append(maxKmDate)
                        }
                    }
                } else {
                    "暂无记录"
                },
                labelWidth = 76.dp,
                showDivider = false,
            )
            LxDetailRow(
                label = "任务状态",
                value = if (dashboard?.dsFlag == true) "当前阶段需要完成" else "暂无强制任务",
                labelWidth = 76.dp,
                showDivider = false,
            )
        }
    }
}

@Composable
private fun MetricBlock(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        // 单行 + 末尾省略：保证左右两块高度恒等，不会因 "48 / 120 km" 之类长文本折行失衡
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.merge(LxTabularNums),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatKm(value: Double, digits: Int): String =
    String.format(Locale.CHINA, "%.${digits}f km", value)

private fun formatKmValue(value: Double): String =
    if (value % 1.0 == 0.0) {
        String.format(Locale.CHINA, "%.0f", value)
    } else {
        String.format(Locale.CHINA, "%.1f", value)
    }
