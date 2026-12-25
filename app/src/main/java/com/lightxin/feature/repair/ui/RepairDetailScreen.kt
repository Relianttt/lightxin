package com.lightxin.feature.repair.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import com.lightxin.core.designsystem.component.LxSnackbarHost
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.lightxin.core.designsystem.component.LocalInDetailPane
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxConfirmSheet
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxErrorState
import com.lightxin.core.designsystem.component.LxGhostButton
import com.lightxin.core.designsystem.component.LxGroupCard
import com.lightxin.core.designsystem.component.LxKeyValueGroupCard
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPanel
import com.lightxin.core.designsystem.component.LxSectionLabel
import com.lightxin.core.designsystem.component.LxSkeletonList
import com.lightxin.core.designsystem.component.LxTone
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxHeaderCollapsed
import com.lightxin.core.designsystem.component.lxScreenContainerColor
import com.lightxin.core.designsystem.component.lxScreenWindowInsets
import com.lightxin.core.designsystem.component.lxSharedBounds
import com.lightxin.core.designsystem.component.lxToneColor
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxDanger
import com.lightxin.core.designsystem.theme.LxHairline
import com.lightxin.core.designsystem.theme.LxRadiusLg
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextFaint
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.LxTextSecondary
import com.lightxin.core.designsystem.theme.LxTint
import com.lightxin.feature.repair.data.RepairDetail
import com.lightxin.feature.repair.data.RepairStep

@Composable
fun RepairDetailScreen(
    bxdh: String,
    onBack: () -> Unit,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RepairDetailViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var withdrawVisible by remember { mutableStateOf(false) }

    LaunchedEffect(bxdh) { viewModel.load(bxdh) }
    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    LaunchedEffect(uiState.withdrawn) {
        if (uiState.withdrawn) {
            viewModel.consumeWithdrawn()
            onChanged()
            onBack()
        }
    }

    val detail = uiState.detail
    // 已完工的单不能撤回：状态在仓库层已按 wcqk/fwpj 修正，不再单信详情里的 dqzt。
    val canWithdraw = detail != null && !detail.completed && (detail.dqzt == "1" || detail.dqzt == "9")
    val listState = rememberLazyListState()
    val collapsed = listState.lxHeaderCollapsed()
    val inDetailPane = LocalInDetailPane.current
    val isWide = LocalLxWindowWidthClass.current != LxWindowWidthClass.Compact

    Scaffold(
        modifier = modifier,
        containerColor = lxScreenContainerColor(),
        contentWindowInsets = lxScreenWindowInsets(),
        topBar = {
            LxNavBar(
                onBack = onBack,
                title = detail?.let { repairDetailTitle(it) },
                collapsed = collapsed,
            )
        },
        snackbarHost = { LxSnackbarHost(snackbarHostState) },
    ) { padding ->
        val content: @Composable () -> Unit = {
            when {
                uiState.isLoading -> LxSkeletonList(count = 5)
                uiState.error != null -> Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LxErrorState(message = uiState.error.orEmpty(), onRetry = viewModel::retry)
                }
                detail != null -> RepairDetailContent(
                    detail = detail,
                    padding = PaddingValues(0.dp),
                    listState = listState,
                    canWithdraw = canWithdraw,
                    isWorking = uiState.isWorking,
                    onWithdraw = { withdrawVisible = true },
                    sharedTransitionScope = if (inDetailPane) null else sharedTransitionScope,
                    animatedVisibilityScope = if (inDetailPane) null else animatedVisibilityScope,
                )
            }
        }
        if (!inDetailPane && isWide) {
            LxContentContainer(modifier = Modifier.padding(padding)) { content() }
        } else {
            Box(modifier = Modifier.padding(padding).fillMaxSize()) { content() }
        }
    }

    if (withdrawVisible) {
        LxConfirmSheet(
            title = "撤回这张报修单？",
            message = "撤回后维修流程会终止，需要重新发起。",
            confirmText = "撤回报修",
            destructive = true,
            onConfirm = {
                withdrawVisible = false
                viewModel.withdraw()
            },
            onDismiss = { withdrawVisible = false },
        )
    }
}

/** 描述够短就直接当标题（不再在下面重复一遍）；太长则用具体故障类型做标题。 */
private fun repairDetailTitle(detail: RepairDetail): String =
    if (detail.gzms.isNotBlank() && detail.gzms.length <= SHORT_DESCRIPTION) {
        detail.gzms
    } else {
        repairTypeLeaf(detail.bxlx).takeIf { it.isNotBlank() }?.let { "${it}报修" } ?: "报修详情"
    }

private const val SHORT_DESCRIPTION = 24

@Composable
private fun RepairDetailContent(
    detail: RepairDetail,
    padding: PaddingValues,
    listState: LazyListState,
    canWithdraw: Boolean,
    isWorking: Boolean,
    onWithdraw: () -> Unit,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
) {
    val tone = repairTone(detail.dqzt, detail.dqztMc)
    val toneColor = lxToneColor(tone)
    val descriptionIsTitle = detail.gzms.isNotBlank() && detail.gzms.length <= SHORT_DESCRIPTION
    val statusSub = listOf(
        detail.wxr.takeIf { it.isNotBlank() }?.let { "维修员 $it" }.orEmpty(),
        detail.wxySjh,
    ).filter { it.isNotBlank() }.joinToString(" · ")
    val infoItems = listOf(
        "地点" to repairLocation(detail.bxdd, detail.xxdz),
        "类型" to repairTypeLeaf(detail.bxlx),
        "报修时间" to formatRepairDate(detail.bxsj),
        "报修人" to detail.xm,
        "联系电话" to detail.sjh,
    ).filter { it.second.isNotBlank() }

    LazyColumn(
        state = listState,
        modifier = Modifier.padding(padding).fillMaxSize(),
        contentPadding = PaddingValues(top = 2.dp, bottom = 32.dp),
    ) {
        item(key = "header") {
            LxPageHeader(
                title = repairDetailTitle(detail),
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(14.dp))
            LxPanel(
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                radius = LxRadiusLg,
                padding = 18.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(toneColor))
                        Text(
                            text = detail.dqztMc.ifBlank { "处理中" },
                            fontSize = 15.5.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = toneColor,
                        )
                    }
                    if (detail.bxsj.isNotBlank()) {
                        Text(
                            text = formatRepairDate(detail.bxsj),
                            fontSize = 12.sp,
                            color = LxTextFaint,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                if (statusSub.isNotBlank()) {
                    Text(
                        text = statusSub,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = LxTextSecondary,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(top = 7.dp),
                    )
                }
            }
        }

        if (detail.photoUrls.isNotEmpty()) {
            item(key = "photos") {
                LxSectionLabel(
                    text = "现场图片",
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 8.dp),
                )
                LxGroupCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(detail.photoUrls) { index, url ->
                            val shared = if (index == 0) {
                                Modifier.lxSharedBounds(
                                    key = "repair-photo-${detail.bxdh}",
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                )
                            } else {
                                Modifier
                            }
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = shared
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LxTint),
                            )
                        }
                    }
                }
            }
        }

        if (!descriptionIsTitle && detail.gzms.isNotBlank()) {
            item(key = "description") {
                LxSectionLabel(
                    text = "故障描述",
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 8.dp),
                )
                LxPanel(
                    modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    radius = LxRadiusLg,
                    padding = 18.dp,
                ) {
                    Text(
                        text = detail.gzms,
                        fontSize = 14.5.sp,
                        lineHeight = 24.sp,
                        color = LxText,
                    )
                }
            }
        }

        if (infoItems.isNotEmpty()) {
            item(key = "info") {
                LxSectionLabel(
                    text = "报修信息",
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 8.dp),
                )
                LxKeyValueGroupCard(
                    items = infoItems,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        item(key = "steps") {
            LxSectionLabel(
                text = "处理流程",
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 8.dp),
            )
            LxGroupCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                RepairSteps(
                    steps = detail.steps,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                )
            }
        }

        if (detail.yjfk.isNotBlank()) {
            item(key = "feedback") {
                LxSectionLabel(
                    text = "我的评价",
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 8.dp),
                )
                LxPanel(
                    modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    radius = LxRadiusLg,
                    padding = 18.dp,
                ) {
                    Text(
                        text = detail.yjfk,
                        fontSize = 14.sp,
                        lineHeight = 23.sp,
                        color = LxText,
                    )
                }
            }
        }

        if (canWithdraw) {
            item(key = "withdraw") {
                LxGhostButton(
                    text = "撤回报修",
                    onClick = onWithdraw,
                    enabled = !isWorking,
                    contentColor = LxDanger,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp),
                )
            }
        }
    }
}

/** 时间顺序展示，节点间以细竖线相连，最后一步为当前进度（陶土圆点 + 加粗）。 */
@Composable
private fun RepairSteps(
    steps: List<RepairStep>,
    modifier: Modifier = Modifier,
) {
    if (steps.isEmpty()) {
        Text(text = "暂无流程记录", fontSize = 13.sp, color = LxTextMuted, modifier = modifier)
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        steps.forEachIndexed { index, step ->
            val current = index == steps.lastIndex
            val hasNext = index < steps.lastIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier
                        .width(14.dp)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(if (current) 5.dp else 6.dp))
                    Box(
                        modifier = Modifier
                            .size(if (current) 9.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (current) LxAccent else LxTextFaint),
                    )
                    if (hasNext) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .width(1.dp)
                                .weight(1f)
                                .background(LxHairline),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp, bottom = if (hasNext) 14.dp else 2.dp),
                ) {
                    Text(
                        text = step.clms.trim().ifBlank { "处理中" },
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (current) LxText else LxTextSecondary,
                    )
                    if (step.sj.isNotBlank()) {
                        Text(
                            text = formatStepTime(step.sj),
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = LxTextMuted,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatRepairDate(raw: String): String = formatStepTime(raw)

private fun formatStepTime(raw: String): String {
    Regex("""(\d{4})[-/](\d{2})[-/](\d{2})[ T](\d{2}):(\d{2})""").find(raw)?.let { match ->
        val year = match.groupValues[1]
        val prefix = if (year == java.time.LocalDate.now().year.toString()) "" else "$year/"
        return "$prefix${match.groupValues[2]}/${match.groupValues[3]} ${match.groupValues[4]}:${match.groupValues[5]}"
    }
    Regex("""(\d{4})年(\d{1,2})月(\d{1,2})日\s*(\d{1,2}):(\d{2})""").find(raw)?.let { match ->
        val month = match.groupValues[2].padStart(2, '0')
        val day = match.groupValues[3].padStart(2, '0')
        return "$month/$day ${match.groupValues[4]}:${match.groupValues[5]}"
    }
    return raw
}

private fun repairTone(code: String, status: String): LxTone = when {
    code == "4" || status.contains("完工") || status.contains("完成") -> LxTone.Success
    code == "10" || code == "11" || code == "12" ||
        status.contains("取消") || status.contains("废单") -> LxTone.Neutral
    status.contains("待") || code == "1" || code == "2" || code == "3" || code == "9" -> LxTone.Warning
    else -> LxTone.Accent
}
