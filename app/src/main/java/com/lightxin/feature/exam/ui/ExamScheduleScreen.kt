package com.lightxin.feature.exam.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.*
import com.lightxin.core.designsystem.theme.*
import com.lightxin.feature.exam.domain.ParsedExamItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamScheduleScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExamScheduleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    var selectedExam by remember { mutableStateOf<ParsedExamItem?>(null) }

    val inDetailPane = LocalInDetailPane.current
    val isWide = LocalLxWindowWidthClass.current != LxWindowWidthClass.Compact

    Scaffold(
        modifier = modifier,
        containerColor = lxScreenContainerColor(),
        contentWindowInsets = lxScreenWindowInsets(),
        topBar = {
            LxNavBar(
                onBack = onBack,
                title = "考试安排",
                collapsed = listState.lxHeaderCollapsed(),
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(LxRadiusSm))
                            .lxPressable(
                                onClick = {
                                    if (state.sessionExpired) viewModel.openAuthSheet()
                                    else viewModel.refresh(silent = true)
                                },
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "同步",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = LxTextSecondary,
                        )
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = {
                if (state.sessionExpired) viewModel.openAuthSheet()
                else viewModel.refresh(silent = true)
            },
            state = rememberLxPullToRefreshState(),
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            val listContent: @Composable () -> Unit = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                item("header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        LxPageHeader("考试安排", modifier = Modifier.weight(1f))
                        val termDisplay = state.partition?.termDisplay.orEmpty()
                        if (termDisplay.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 4.dp)
                                    .clip(RoundedCornerShape(LxRadiusSm))
                                    .background(LxTint)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = termDisplay,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = LxTextMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                }

                if (state.sessionExpired) {
                    item("session_banner") {
                        LxSessionBanner(
                            title = "门户会话已过期",
                            body = if (state.partition != null) "当前显示上次缓存，输入密码即可同步最新排考" else "输入一次校园网密码同步本学期考试安排",
                            actionText = "重新同步",
                            onAction = viewModel::openAuthSheet,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
                        )
                    }
                }

                when {
                    state.isLoading && state.partition == null -> item("loading") { LxLoading() }
                    state.error != null && state.partition == null -> item("error") {
                        LxErrorState(state.error!!, { viewModel.refresh(silent = false) }, Modifier.padding(top = 24.dp))
                    }
                    state.partition != null -> {
                        val partition = state.partition!!
                        val nextExam = partition.nextExam
                        if (nextExam != null) {
                            item("focus") { NextExamFocusPanel(nextExam) }
                            item("upcoming_label") {
                                LxSectionLabel(
                                    "待考 · ${partition.upcoming.size}",
                                    Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 4.dp),
                                )
                            }
                            item("upcoming_group") {
                                LxGroupCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                                    partition.upcoming.forEachIndexed { index, item ->
                                        if (index > 0) LxGroupDivider(startIndent = 68.dp)
                                        ExamScheduleRow(item = item, onClick = { selectedExam = item })
                                    }
                                }
                            }
                        } else if (partition.past.isEmpty()) {
                            item("empty") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 32.dp, vertical = 56.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "当前学期暂无考试安排",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LxTextSecondary,
                                    )
                                    Text(
                                        text = "学校排考后可下拉或点击右上角同步",
                                        fontSize = 12.5.sp,
                                        color = LxTextMuted,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                            }
                        }

                        if (partition.past.isNotEmpty()) {
                            item("past_label") {
                                LxSectionLabel(
                                    "已结束 · ${partition.past.size}",
                                    Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 4.dp),
                                )
                            }
                            item("past_group") {
                                LxGroupCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                                    partition.past.forEachIndexed { index, item ->
                                        if (index > 0) LxGroupDivider(startIndent = 68.dp)
                                        ExamScheduleRow(item = item, onClick = { selectedExam = item })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
            if (!inDetailPane && isWide) {
                LxContentContainer { listContent() }
            } else {
                listContent()
            }
        }
    }

    selectedExam?.let { exam ->
        ExamDetailSheet(
            exam = exam,
            onDismiss = { selectedExam = null },
        )
    }

    if (state.showAuthSheet) {
        PortalReauthSheet(
            isSubmitting = state.isAuthenticating,
            error = state.authError,
            onSubmit = viewModel::syncWithPassword,
            onDismiss = viewModel::dismissAuthSheet,
        )
    }
}

@Composable
private fun NextExamFocusPanel(exam: ParsedExamItem) {
    val subLine = listOfNotNull(
        "${exam.dateMd} ${exam.weekday}".trim().takeIf { it.isNotBlank() },
        exam.timeRange.takeIf { it.isNotBlank() },
        exam.raw.campus.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    LxPanel(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp).fillMaxWidth(),
        padding = 20.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = listOf("下一场", exam.raw.examName).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = LxTextMuted,
            )
            val cd = exam.countdownLabel()
            if (cd.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(LxTint)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = cd,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = LxTextSecondary,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }

        Text(
            text = exam.raw.courseName,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            color = LxText,
            lineHeight = 25.sp,
            modifier = Modifier.padding(top = 10.dp),
        )
        if (subLine.isNotBlank()) {
            Text(
                text = subLine,
                fontSize = 13.sp,
                color = LxTextMuted,
                modifier = Modifier.padding(top = 5.dp),
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }

        Box(
            modifier = Modifier
                .padding(top = 16.dp)
                .fillMaxWidth()
                .height(0.5.dp)
                .background(LxHairline),
        )

        Row(
            modifier = Modifier.padding(top = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Text("考场地点", fontSize = 11.sp, color = LxTextMuted)
                Text(
                    text = exam.raw.room.ifBlank { "待定" },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (exam.raw.seatNumber.isNotBlank()) {
                Column(
                    modifier = Modifier.padding(start = 12.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text("座位号", fontSize = 11.sp, color = LxTextMuted)
                    Text(
                        text = exam.raw.seatNumber,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LxAccentText,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamScheduleRow(
    item: ParsedExamItem,
    onClick: () -> Unit,
) {
    val sub = listOfNotNull(
        item.timeRange.takeIf { it.isNotBlank() },
        item.raw.room.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (item.isPast) 0.52f else 1f)
            .lxPressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.width(40.dp).padding(top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = item.dateMd,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            if (item.weekday.isNotBlank()) {
                Text(
                    text = item.weekday,
                    fontSize = 11.sp,
                    color = LxTextMuted,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.raw.courseName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.raw.seatNumber.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(LxTint)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${item.raw.seatNumber}号",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = LxTextSecondary,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    fontSize = 12.5.sp,
                    color = LxTextMuted,
                    modifier = Modifier.padding(top = 4.dp),
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun ExamDetailSheet(
    exam: ParsedExamItem,
    onDismiss: () -> Unit,
) {
    LxBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(
                text = exam.raw.courseName,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
            )
            val sub = listOf(exam.raw.examName, exam.raw.campus).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    fontSize = 12.5.sp,
                    color = LxTextMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            LxDetailRow("考试时间", exam.raw.timeRaw.ifBlank { "--" })
            LxDetailRow("考场地点", exam.raw.room.ifBlank { "--" })
            LxDetailRow("座位号", exam.raw.seatNumber.takeIf { it.isNotBlank() }?.let { "$it 号" } ?: "--")
            if (exam.raw.classes.isNotBlank()) {
                LxDetailRow("参考班级", exam.raw.classes.replace(",", "、"))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PortalReauthSheet(
    isSubmitting: Boolean,
    error: String?,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    LxBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(
                text = "同步门户考试信息",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
            )
            Text(
                text = "输入一次统一身份认证密码重新获取排考，不额外保存明文。",
                fontSize = 12.5.sp,
                color = LxTextMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(14.dp))
            LxTextField(
                value = password,
                onValueChange = { password = it },
                label = "统一身份认证密码",
                enabled = !isSubmitting,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (password.isNotBlank() && !isSubmitting) onSubmit(password)
                }),
            )
            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    fontSize = 12.sp,
                    color = LxDanger,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            LxPrimaryButton(
                text = if (isSubmitting) "同步中…" else "确认并同步",
                enabled = password.isNotBlank() && !isSubmitting,
                onClick = { onSubmit(password) },
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
