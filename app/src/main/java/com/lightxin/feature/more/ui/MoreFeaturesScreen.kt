package com.lightxin.feature.more.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Grading
import androidx.compose.material.icons.outlined.HomeRepairService
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxGroupCard
import com.lightxin.core.designsystem.component.LxGroupDivider
import com.lightxin.core.designsystem.component.LxMenuRow
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxSelectableGroupCard
import com.lightxin.core.designsystem.component.LxSwitch
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxHeaderCollapsed
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxDanger
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextFaint
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.LxTextSecondary
import com.lightxin.feature.credit.ui.CreditScreen
import com.lightxin.feature.exam.ui.ElectiveCreditsScreen
import com.lightxin.feature.exam.ui.ExamScheduleScreen
import com.lightxin.feature.exam.ui.ExamScreen
import com.lightxin.feature.labor.ui.LaborSummaryScreen

private enum class MoreRightPane { LABOR, EXAM, EXAM_ELECTIVE, EXAM_SCHEDULE, CREDIT }

@Composable
fun MoreFeaturesScreen(
    onBack: () -> Unit,
    onNavigateLabor: () -> Unit,
    onNavigateExam: () -> Unit,
    onNavigateExamSchedule: () -> Unit = {},
    onNavigateCredit: () -> Unit,
    onNavigateLeave: () -> Unit,
    onNavigateRepair: () -> Unit,
    onNavigateWater: () -> Unit,
    onRelogin: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(MORE_PREFS_NAME, Context.MODE_PRIVATE) }
    var liveNotificationEnabled by remember {
        mutableStateOf(prefs.getBoolean(KEY_LIVE_NOTIFICATION_ENABLED, true))
    }
    var permissionRefreshTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    var selectedPane by rememberSaveable { mutableStateOf<MoreRightPane?>(null) }

    BackHandler(enabled = supportsTwoPane && selectedPane == MoreRightPane.EXAM_ELECTIVE) {
        selectedPane = MoreRightPane.EXAM
    }

    val activeMenuKey: MoreRightPane? = when (selectedPane) {
        MoreRightPane.EXAM_ELECTIVE -> MoreRightPane.EXAM
        else -> selectedPane
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exactAlarmGranted = permissionRefreshTick.let { context.canScheduleExactAlarmsCompat() }
    val batteryOptimizationIgnored = permissionRefreshTick.let { context.isIgnoringBatteryOptimizationsCompat() }

    val leftScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = LxCanvas,
            topBar = {
                LxNavBar(
                    onBack = onBack,
                    backLabel = if (supportsTwoPane) "我的" else null,
                    title = "更多功能",
                    collapsed = listState.lxHeaderCollapsed(),
                )
            },
        ) { padding ->
            val listContent: @Composable () -> Unit = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "header") {
                        LxPageHeader(
                            title = "更多功能",
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }

                    item(key = "services") {
                        LxSelectableGroupCard(
                            selectedKey = if (supportsTwoPane) activeMenuKey else null,
                        ) {
                            MoreMenuRow(
                                icon = Icons.Outlined.WorkHistory,
                                title = "劳动教育",
                                selected = supportsTwoPane && activeMenuKey == MoreRightPane.LABOR,
                                modifier = Modifier.slidingSelectionItem(MoreRightPane.LABOR),
                                onClick = {
                                    if (supportsTwoPane) selectedPane = MoreRightPane.LABOR
                                    else onNavigateLabor()
                                },
                            )
                            LxGroupDivider(startIndent = 48.dp)
                            MoreMenuRow(
                                icon = Icons.Outlined.Grading,
                                title = "考试成绩",
                                selected = supportsTwoPane && activeMenuKey == MoreRightPane.EXAM,
                                modifier = Modifier.slidingSelectionItem(MoreRightPane.EXAM),
                                onClick = {
                                    if (supportsTwoPane) selectedPane = MoreRightPane.EXAM
                                    else onNavigateExam()
                                },
                            )
                            LxGroupDivider(startIndent = 48.dp)
                            MoreMenuRow(
                                icon = Icons.Outlined.Event,
                                title = "考试安排",
                                selected = supportsTwoPane && activeMenuKey == MoreRightPane.EXAM_SCHEDULE,
                                modifier = Modifier.slidingSelectionItem(MoreRightPane.EXAM_SCHEDULE),
                                onClick = {
                                    if (supportsTwoPane) selectedPane = MoreRightPane.EXAM_SCHEDULE
                                    else onNavigateExamSchedule()
                                },
                            )
                            LxGroupDivider(startIndent = 48.dp)
                            MoreMenuRow(
                                icon = Icons.Outlined.EmojiEvents,
                                title = "素质学分",
                                selected = supportsTwoPane && activeMenuKey == MoreRightPane.CREDIT,
                                modifier = Modifier.slidingSelectionItem(MoreRightPane.CREDIT),
                                onClick = {
                                    if (supportsTwoPane) selectedPane = MoreRightPane.CREDIT
                                    else onNavigateCredit()
                                },
                            )
                            LxGroupDivider(startIndent = 48.dp)
                            MoreMenuRow(
                                icon = Icons.Outlined.EventNote,
                                title = "请假",
                                onClick = onNavigateLeave,
                            )
                            LxGroupDivider(startIndent = 48.dp)
                            MoreMenuRow(
                                icon = Icons.Outlined.HomeRepairService,
                                title = "报修",
                                onClick = onNavigateRepair,
                            )
                            LxGroupDivider(startIndent = 48.dp)
                            MoreMenuRow(
                                icon = Icons.Outlined.WaterDrop,
                                title = "趣智校园",
                                onClick = onNavigateWater,
                            )
                        }
                    }

                    item(key = "notifications") {
                        LxGroupCard {
                            LiveNotificationRow(
                                enabled = liveNotificationEnabled,
                                onCheckedChange = { enabled ->
                                    liveNotificationEnabled = enabled
                                    prefs.edit().putBoolean(KEY_LIVE_NOTIFICATION_ENABLED, enabled).apply()
                                },
                            )
                            if (liveNotificationEnabled) {
                                LxGroupDivider(startIndent = 48.dp)
                                MoreMenuRow(
                                    icon = Icons.Outlined.Alarm,
                                    title = "精确闹钟权限",
                                    trailing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        if (exactAlarmGranted) "已授权" else "未授权"
                                    } else {
                                        "无需授权"
                                    },
                                    trailingColor = if (exactAlarmGranted) LxTextFaint else LxDanger,
                                    onClick = { context.openExactAlarmSettings() },
                                )
                                LxGroupDivider(startIndent = 48.dp)
                                MoreMenuRow(
                                    icon = Icons.Outlined.BatterySaver,
                                    title = "电池优化白名单",
                                    trailing = if (batteryOptimizationIgnored) "已加入" else "未加入",
                                    trailingColor = if (batteryOptimizationIgnored) LxTextFaint else LxDanger,
                                    onClick = { context.openBatteryOptimizationSettings(batteryOptimizationIgnored) },
                                )
                            }
                        }
                    }
                }
            }
            if (isMedium) {
                LxContentContainer(modifier = Modifier.padding(padding)) { listContent() }
            } else {
                androidx.compose.foundation.layout.Box(modifier = Modifier.padding(padding).fillMaxSize()) {
                    listContent()
                }
            }
        }
    }

    if (supportsTwoPane) {
        LxTwoPaneScaffold(
            paneKey = selectedPane,
            leftPane = { leftScaffold(Modifier) },
            rightPane = { pane ->
                when (pane) {
                    MoreRightPane.LABOR -> LaborSummaryScreen(
                        onBack = { selectedPane = null },
                        onRelogin = onRelogin,
                    )
                    MoreRightPane.EXAM -> ExamScreen(
                        onBack = { selectedPane = null },
                        onOpenElectiveCredits = { selectedPane = MoreRightPane.EXAM_ELECTIVE },
                    )
                    MoreRightPane.EXAM_ELECTIVE -> ElectiveCreditsScreen(
                        onBack = { selectedPane = MoreRightPane.EXAM },
                    )
                    MoreRightPane.EXAM_SCHEDULE -> ExamScheduleScreen(
                        onBack = { selectedPane = null },
                    )
                    MoreRightPane.CREDIT -> CreditScreen(
                        onBack = { selectedPane = null },
                    )
                    null -> LxPaneEmptyState(
                        icon = Icons.Outlined.Apps,
                        title = "选择一项校园服务",
                        subtitle = "劳动教育、考试成绩、考试安排与素质学分将在此直接展开",
                    )
                }
            },
            modifier = modifier,
        )
    } else {
        leftScaffold(modifier)
    }
}

@Composable
private fun LiveNotificationRow(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.NotificationsActive,
            contentDescription = null,
            tint = LxTextSecondary,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "实况通知",
                fontSize = 15.sp,
                color = LxText,
            )
            Text(
                text = "为保障实况通知正常发送，请授予精确闹钟权限和电池优化白名单，该功能不会增加耗电量",
                modifier = Modifier.padding(top = 4.dp),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = LxTextMuted,
            )
        }
        LxSwitch(
            checked = enabled,
            onCheckedChange = { checked ->
                haptic.performHapticFeedback(
                    if (checked) {
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn
                    } else {
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOff
                    },
                )
                onCheckedChange(checked)
            },
        )
    }
}

@Composable
private fun MoreMenuRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    trailingColor: Color = LxTextFaint,
    selected: Boolean = false,
) {
    LxMenuRow(
        icon = icon,
        title = title,
        hint = trailing,
        hintColor = trailingColor,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
    )
}

private const val MORE_PREFS_NAME = "app_prefs"
private const val KEY_LIVE_NOTIFICATION_ENABLED = "live_notification_enabled"

private fun Context.canScheduleExactAlarmsCompat(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return alarmManager.canScheduleExactAlarms()
}

private fun Context.isIgnoringBatteryOptimizationsCompat(): Boolean {
    val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
    return powerManager.isIgnoringBatteryOptimizations(packageName)
}

private fun Context.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    startActivity(
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:$packageName")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
    )
}

private fun Context.openBatteryOptimizationSettings(alreadyIgnored: Boolean) {
    val intent = if (alreadyIgnored) {
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    } else {
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
    }
    startActivity(intent.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
}
