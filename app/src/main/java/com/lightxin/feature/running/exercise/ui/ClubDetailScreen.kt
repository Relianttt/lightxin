package com.lightxin.feature.running.exercise.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.LocalInDetailPane
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxCard
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxError
import com.lightxin.core.designsystem.component.LxLoading
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPrimaryButton
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxHeaderCollapsed
import com.lightxin.core.designsystem.component.lxScreenContainerColor
import com.lightxin.core.designsystem.component.lxScreenWindowInsets
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxDanger
import com.lightxin.core.designsystem.theme.LxHairline
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxSage
import com.lightxin.core.designsystem.theme.LxSand
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextFaint
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.LxTextSecondary
import com.lightxin.core.designsystem.theme.LxTint
import com.lightxin.feature.running.exercise.domain.ClubCheckRecord
import com.lightxin.feature.running.exercise.domain.ClubTask

@Composable
fun ClubDetailScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onStartCheck: (autoId: String, memberId: String) -> Unit = { _, _ -> },
    shouldRefresh: Boolean = false,
    onRefreshConsumed: () -> Unit = {},
    viewModel: ClubDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val inDetailPane = LocalInDetailPane.current
    val isWide = LocalLxWindowWidthClass.current != LxWindowWidthClass.Compact

    LaunchedEffect(shouldRefresh) {
        if (shouldRefresh) {
            viewModel.load()
            onRefreshConsumed()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = lxScreenContainerColor(),
        contentWindowInsets = lxScreenWindowInsets(),
        topBar = {
            LxNavBar(
                onBack = onBack,
                title = "俱乐部详情",
                collapsed = listState.lxHeaderCollapsed(),
            )
        },
    ) { padding ->
        when {
            uiState.isLoading -> LxLoading(modifier = Modifier.padding(padding))
            uiState.error != null -> LxError(
                message = uiState.error!!,
                onRetry = viewModel::load,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val listContent: @Composable () -> Unit = {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "header") {
                            LxPageHeader(
                                title = "俱乐部详情",
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                        items(uiState.tasks, key = { it.autoId }) { task ->
                            TaskCard(task = task, onStartCheck = onStartCheck)
                        }
                    }
                }
                if (!inDetailPane && isWide) {
                    LxContentContainer(modifier = Modifier.padding(padding)) {
                        listContent()
                    }
                } else {
                    Box(modifier = Modifier.padding(padding)) {
                        listContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: ClubTask,
    onStartCheck: (String, String) -> Unit,
) {
    var expanded by remember { mutableStateOf(task.canCheck) }
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val pendingSignOut = remember(task.checkRecords) {
        task.checkRecords.firstOrNull { it.endDate.isBlank() }
    }
    LxCard {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = !expanded },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = task.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = LxText,
                )
                StatusBadge(active = task.canCheck)
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = LxTextFaint,
                    modifier = Modifier.size(20.dp).rotate(chevronRotation),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(LxMotion.StateMs)) + fadeIn(tween(LxMotion.StateMs)),
                exit = shrinkVertically(tween(LxMotion.CollapseMs)) + fadeOut(tween(LxMotion.QuickFadeMs)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    DurationBar(completed = task.completedMinutes, required = task.requiredMinutes)
                    if (pendingSignOut != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        PendingSignOutBanner(startDate = pendingSignOut.startDate)
                    }
                    if (task.checkRecords.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = LxHairline)
                        task.checkRecords.forEach { record ->
                            Spacer(modifier = Modifier.height(14.dp))
                            CheckRecordRow(record)
                        }
                    }
                    if (task.canCheck) {
                        Spacer(modifier = Modifier.height(20.dp))
                        LxPrimaryButton(
                            text = if (pendingSignOut != null) "出示签退二维码" else "出示打卡二维码（签到 / 签退）",
                            onClick = { onStartCheck(task.autoId, task.memberId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingSignOutBanner(startDate: String) {
    val timeLabel = remember(startDate) {
        Regex("""(\d{2}:\d{2})""").find(startDate)?.groupValues?.get(1)
    }
    val message = if (timeLabel != null) {
        "今日 $timeLabel 已签到，离开时请再次出示二维码完成签退"
    } else {
        "当前有进行中的签到，离开时请再次出示二维码完成签退"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(LxTint)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(LxAccent),
        )
        Text(
            text = message,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            color = LxTextSecondary,
        )
    }
}

@Composable
private fun StatusBadge(active: Boolean) {
    val color = if (active) LxAccent else LxTextMuted
    val bg = if (active) LxAccent.copy(alpha = 0.12f) else LxSand
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = if (active) "进行中" else "已结束",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

@Composable
private fun DurationBar(completed: Int, required: Int) {
    val fraction = if (required > 0) (completed.toFloat() / required).coerceIn(0f, 1f) else 0f
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("记录时长", style = MaterialTheme.typography.bodySmall, color = LxTextMuted)
            Text(
                text = "$completed / $required 分钟",
                style = MaterialTheme.typography.labelMedium,
                color = LxTextSecondary,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(LxSand),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(LxAccent),
            )
        }
    }
}

@Composable
private fun CheckRecordRow(record: ClubCheckRecord) {
    val endLabel = record.endDate.ifBlank { "进行中" }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${record.startDate} - $endLabel",
                style = MaterialTheme.typography.bodySmall,
                color = LxTextSecondary,
            )
            Text(
                listOf(record.venueName, record.duration).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = LxTextMuted,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isPending = record.endDate.isBlank()
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isPending -> LxAccent
                            record.isNormal -> LxSage
                            else -> LxDanger
                        },
                    ),
            )
            Text(
                text = when {
                    isPending -> "进行中"
                    record.isNormal -> "正常"
                    else -> "异常"
                },
                style = MaterialTheme.typography.labelSmall,
                color = LxTextMuted,
            )
        }
    }
}
