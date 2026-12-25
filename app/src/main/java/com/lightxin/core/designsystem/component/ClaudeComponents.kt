package com.lightxin.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.YearMonth
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxAccentText
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxDanger
import com.lightxin.core.designsystem.theme.LxDangerFill
import com.lightxin.core.designsystem.theme.LxHairline
import com.lightxin.core.designsystem.theme.lxPressable
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxOnAccent
import com.lightxin.core.designsystem.theme.LxPaneContainer
import com.lightxin.core.designsystem.theme.LxRadiusControl
import com.lightxin.core.designsystem.theme.LxRadiusLg
import com.lightxin.core.designsystem.theme.LxRadiusMd
import com.lightxin.core.designsystem.theme.LxRadiusSm
import com.lightxin.core.designsystem.theme.LxStateSuccess
import com.lightxin.core.designsystem.theme.LxSurface
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextFaint
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.LxTextSecondary
import com.lightxin.core.designsystem.theme.LxTint
import com.lightxin.core.designsystem.theme.LxSkeleton
import com.lightxin.core.designsystem.theme.LxTintStrong
import com.lightxin.core.designsystem.theme.LxStateWarning
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

enum class LxTone { Neutral, Accent, Success, Warning, Danger }

@Composable
fun lxToneColor(tone: LxTone): Color = when (tone) {
    LxTone.Neutral -> LxTextMuted
    LxTone.Accent -> LxAccent
    LxTone.Success -> LxStateSuccess
    LxTone.Warning -> LxStateWarning
    LxTone.Danger -> LxDanger
}

/**
 * 顶栏：返回 + 右侧动作。页面大标题滚出视口后（[collapsed]），在返回键旁淡入小标题并显示底部细线，
 * 避免滚动后只剩一个箭头、不知道身在哪页。
 */
@Composable
fun LxNavBar(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    title: String? = null,
    collapsed: Boolean = false,
    backLabel: String? = null,
    showBackInDetailPane: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val inDetailPane = LocalInDetailPane.current
    val showBack = onBack != null && (!inDetailPane || showBackInDetailPane)
    val bgColor = when {
        inDetailPane && collapsed -> LxPaneContainer
        inDetailPane -> Color.Transparent
        else -> LxCanvas
    }
    val titleAlpha by animateFloatAsState(
        targetValue = if (collapsed && !title.isNullOrBlank()) 1f else 0f,
        animationSpec = tween(LxMotion.QuickFadeMs),
        label = "lxNavTitle",
    )
    val dividerAlpha by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = tween(LxMotion.QuickFadeMs),
        label = "lxNavDivider",
    )
    Column(modifier = modifier.fillMaxWidth().background(bgColor)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (inDetailPane) Modifier else Modifier.statusBarsPadding())
                .height(48.dp)
                .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack && onBack != null) {
                if (!backLabel.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .lxPressable(role = Role.Button, shape = RoundedCornerShape(10.dp), onClick = onBack)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = backLabel,
                            tint = LxTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = backLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = LxTextMuted,
                            maxLines = 1,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .lxPressable(role = Role.Button, shape = RoundedCornerShape(10.dp), onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = LxTextSecondary,
                        )
                    }
                }
            } else {
                Spacer(Modifier.width(18.dp))
            }
            Text(
                text = title.orEmpty(),
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp, end = 8.dp)
                    .alpha(titleAlpha),
            )
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .alpha(dividerAlpha)
                .background(LxHairline),
        )
    }
}

/** 第一个列表项（页面大标题）滚过一小段后即视为折叠。 */
@Composable
fun LazyListState.lxHeaderCollapsed(): Boolean {
    val threshold = with(LocalDensity.current) { 36.dp.roundToPx() }
    val collapsed by remember(this, threshold) {
        derivedStateOf { firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > threshold }
    }
    return collapsed
}

@Composable
fun LxTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = LxAccentText,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val active = pressed && enabled
    val textAlpha by animateFloatAsState(
        targetValue = if (active) 0.6f else 1f,
        animationSpec = tween(if (active) LxMotion.PressInMs else LxMotion.PressOutMs, easing = LxMotion.EaseInOut),
        label = "lxTextActionAlpha",
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(LxRadiusSm))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            modifier = Modifier.alpha(textAlpha),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) color else LxTextFaint,
        )
    }
}

@Composable
fun LxPageHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
    ) {
        Text(
            text = title,
            fontSize = 24.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = LxText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = LxTextMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
fun LxSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.5.sp,
        color = LxTextMuted,
        modifier = modifier,
    )
}

/** 按月分组的组头；日期块只显示日 + 周几，月份交给这里，避免把日读成序号。 */
@Composable
fun LxMonthHeader(month: YearMonth, modifier: Modifier = Modifier) {
    Text(
        text = "${month.year} 年 ${month.monthValue} 月",
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        color = LxTextMuted,
        modifier = modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 2.dp),
    )
}

private val LxWeekLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 列表行左侧 44dp 日期块：日 + 周几；解析失败时显示占位符。 */
@Composable
fun LxDateBlock(parsed: LocalDateTime?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.width(44.dp).padding(top = 1.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = parsed?.dayOfMonth?.toString()?.padStart(2, '0') ?: "—",
            fontSize = 20.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
            color = LxTextSecondary,
        )
        Text(
            text = parsed?.let { LxWeekLabels[it.dayOfWeek.value - 1] } ?: "",
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            color = LxTextFaint,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
fun LxSegmentLegend(segments: List<LxSegment>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        segments.chunked(2).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { segment ->
                    LxSegmentLegendItem(segment = segment, modifier = Modifier.weight(1f))
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LxSegmentLegendItem(segment: LxSegment, modifier: Modifier = Modifier) {
    val empty = segment.value <= 0.0
    Row(
        modifier = modifier.padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (empty) LxTextFaint else segment.color),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = segment.label,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = if (empty) LxTextFaint else LxTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "%.1f".format(segment.value),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (empty) LxTextFaint else LxText,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

data class LxSegment(val label: String, val value: Double, val color: Color)

/**
 * 分段占比条：只画 value > 0 的段，宽度按占比分配，首段左侧 / 末段右侧圆角。
 * [fill] 是入场填充进度 0..1（由调用方用计数动画驱动）。
 */
@Composable
fun LxSegmentBar(
    segments: List<LxSegment>,
    modifier: Modifier = Modifier,
    fill: Float = 1f,
) {
    val visible = remember(segments) { segments.filter { it.value > 0.0 } }
    val total = visible.sumOf { it.value }
    val emptyColor = LxTint
    Canvas(modifier = modifier.fillMaxWidth().height(8.dp)) {
        val radius = CornerRadius(4.dp.toPx())
        val gap = 2.dp.toPx()
        val progress = fill.coerceIn(0f, 1f)
        if (total <= 0.0 || progress <= 0f) {
            drawRoundRect(color = emptyColor, cornerRadius = radius)
            return@Canvas
        }
        val usable = size.width - gap * (visible.size - 1)
        var x = 0f
        visible.forEachIndexed { index, segment ->
            val width = usable * (segment.value / total).toFloat() * progress
            if (width <= 0f) return@forEachIndexed
            val first = index == 0
            val last = index == visible.lastIndex
            val roundRect = RoundRect(
                left = x,
                top = 0f,
                right = x + width,
                bottom = size.height,
                topLeftCornerRadius = if (first) radius else CornerRadius.Zero,
                topRightCornerRadius = if (last) radius else CornerRadius.Zero,
                bottomRightCornerRadius = if (last) radius else CornerRadius.Zero,
                bottomLeftCornerRadius = if (first) radius else CornerRadius.Zero,
            )
            drawPath(Path().apply { addRoundRect(roundRect) }, color = segment.color)
            x += width + gap
        }
    }
}

@Composable
fun LxStatus(text: String, tone: LxTone, modifier: Modifier = Modifier) {
    val color = lxToneColor(tone)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(color))
        Text(
            text = text.ifBlank { "处理中" },
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * 状态 + 元信息合成一行：状态放最前，保证不会被省略号吃掉；标题因此能占满整行宽度。
 * 需要处理的状态（Accent/Warning/Danger）文字着色；已结束的状态只保留彩色圆点，文字退回灰色。
 */
@Composable
fun LxStatusLine(
    status: String,
    tone: LxTone,
    meta: String,
    modifier: Modifier = Modifier,
) {
    val dotColor = lxToneColor(tone)
    val emphasize = tone == LxTone.Accent || tone == LxTone.Warning || tone == LxTone.Danger
    val statusColor = if (emphasize) dotColor else LxTextMuted
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = statusColor, fontWeight = if (emphasize) FontWeight.Medium else FontWeight.Normal)) {
                    append(status.ifBlank { "处理中" })
                }
                if (meta.isNotBlank()) {
                    withStyle(SpanStyle(color = LxTextMuted)) { append("  ·  $meta") }
                }
            },
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 7.dp),
        )
    }
}

data class LxTabItem(val text: String, val count: Int? = null)

/** 分段控件：同一条底轨里切换，选中项是白块，避免“一个像按钮、一个像文字”。 */
@Composable
fun LxFilterTabs(
    items: List<LxTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    indicatorFraction: Float? = null,
    /** 二选一这类少量选项铺满整行、等分宽度。 */
    equalWidth: Boolean = false,
    /** 选中块高度；圆角随高度等比放大（34dp 时为 10/8dp）。 */
    itemHeight: Dp = 34.dp,
) {
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = LxMotion.pagerSnap(),
        label = "lxFilterTabPos",
    )
    val position = indicatorFraction ?: animatedIndex
    val tabBounds = remember(items.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val pillColor = LxSurface
    val itemCornerRadius = itemHeight * 8f / 34f
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(itemHeight * 10f / 34f))
            .background(LxTintStrong)
            .padding(3.dp)
            .drawBehind {
                if (items.isEmpty()) return@drawBehind
                val clamped = position.coerceIn(0f, (items.size - 1).toFloat())
                val lo = floor(clamped).toInt().coerceIn(0, items.lastIndex)
                val hi = ceil(clamped).toInt().coerceIn(0, items.lastIndex)
                val frac = clamped - lo
                val loRect = tabBounds[lo]
                val hiRect = tabBounds[hi]
                if (loRect != null && hiRect != null) {
                    val left = loRect.first + (hiRect.first - loRect.first) * frac
                    val width = loRect.second + (hiRect.second - loRect.second) * frac
                    val r = itemCornerRadius.toPx()
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(left, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(r, r),
                    )
                }
            }
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, item ->
            val weight = tabSelectionWeight(index, position)
            val selected = weight >= 0.5f
            val shape = RoundedCornerShape(itemCornerRadius)
            val interaction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .then(if (equalWidth) Modifier.weight(1f) else Modifier)
                    .height(itemHeight)
                    .onPlaced { coords ->
                        tabBounds[index] = coords.positionInParent().x to coords.size.width.toFloat()
                    }
                    .clip(shape)
                    // 选中块改由外层 Row 的 drawBehind 绘制实体滑块并跟手/弹簧平移，
                    // 单项不再单独叠透明底，也不使用默认黑色 ripple。
                    .selectable(
                        selected = selected,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                Text(
                    text = item.text,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = lerp(LxTextMuted, LxText, weight),
                )
                if (item.count != null) {
                    Text(
                        text = item.count.toString(),
                        fontSize = 12.sp,
                        color = lerp(LxTextFaint, LxTextMuted, weight),
                    )
                }
            }
        }
    }
}

/**
 * 指示器权重：位置落在某 tab 上时为 1，距离越远越低，到相邻 tab 时降为 0。
 * [position] 取 `currentPage + currentPageOffsetFraction`，让选中态跟着手指走。
 */
internal fun tabSelectionWeight(index: Int, position: Float): Float =
    (1f - abs(index - position)).coerceIn(0f, 1f)

/**
 * 单选组：两三个短选项时等宽平铺；选项多或文字长时按内容宽度换行，
 * 避免固定三列把“IT（智能电子设备）”折成两行、或只有两项时空出一格。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LxChoiceGroup(
    options: List<Pair<String, String>>,
    selectedValue: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val equalWidth = options.size <= 3 && options.all { it.first.length <= 4 }
    if (equalWidth) {
        Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (label, value) ->
                LxPill(
                    text = label,
                    selected = selectedValue == value,
                    onClick = { onSelect(value) },
                    enabled = enabled,
                    height = 40.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    } else {
        FlowRow(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (label, value) ->
                LxPill(
                    text = label,
                    selected = selectedValue == value,
                    onClick = { onSelect(value) },
                    enabled = enabled,
                    height = 40.dp,
                    modifier = Modifier.widthIn(min = 64.dp),
                    horizontalPadding = 14.dp,
                )
            }
        }
    }
}

@Composable
fun LxPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 38.dp,
    maxLines: Int = 1,
    horizontalPadding: Dp = 10.dp,
) {
    val shape = RoundedCornerShape(LxRadiusSm)
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(
                when {
                    !enabled -> LxTint.copy(alpha = 0.5f)
                    selected -> LxText
                    else -> LxTint
                },
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = when {
                !enabled -> LxTextFaint
                selected -> LxCanvas
                else -> LxTextSecondary
            },
            maxLines = maxLines,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = horizontalPadding),
        )
    }
}

@Composable
fun LxPanel(
    modifier: Modifier = Modifier,
    radius: Dp = LxRadiusLg,
    padding: Dp = 16.dp,
    shadow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier = modifier
            .then(if (shadow) Modifier.shadow(10.dp, shape, clip = false) else Modifier)
            .clip(shape)
            .background(LxSurface)
            .border(0.5.dp, LxHairline, shape)
            .padding(padding),
        content = content,
    )
}

@Composable
fun LxCallout(
    tone: LxTone,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LxRadiusMd))
            .background(LxTintStrong)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(lxToneColor(tone)))
            Text(
                text = title,
                fontSize = 15.5.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = lxToneColor(tone),
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = LxTextSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        content()
    }
}

enum class LxStepState { Done, Current, Todo }

data class LxStepItem(val label: String, val state: LxStepState)

@Composable
fun LxStepBar(steps: List<LxStepItem>, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth()) {
        steps.forEachIndexed { index, step ->
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dotColor = when (step.state) {
                        LxStepState.Done -> LxTextMuted
                        LxStepState.Current -> LxAccent
                        LxStepState.Todo -> Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .then(
                                if (step.state == LxStepState.Todo) {
                                    Modifier.border(1.5.dp, LxTextFaint, CircleShape)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                    if (index != steps.lastIndex) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(1.5.dp)
                                .background(if (step.state == LxStepState.Done) LxTextMuted else LxHairline),
                        )
                    }
                }
                Text(
                    text = step.label,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = if (step.state == LxStepState.Current) FontWeight.Medium else FontWeight.Normal,
                    color = if (step.state == LxStepState.Current) LxTextSecondary else LxTextFaint,
                    modifier = Modifier.padding(top = 6.dp, end = 6.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun LxFlowStep(
    title: String,
    time: String? = null,
    state: LxStepState,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        val dotColor = when (state) {
            LxStepState.Done -> LxTextMuted
            LxStepState.Current -> LxAccent
            LxStepState.Todo -> Color.Transparent
        }
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
                .then(
                    if (state == LxStepState.Todo) {
                        Modifier.border(1.dp, LxTextFaint, CircleShape)
                    } else {
                        Modifier
                    },
                ),
        )
        Row(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                fontWeight = if (state == LxStepState.Current) FontWeight.SemiBold else FontWeight.Medium,
                color = if (state == LxStepState.Todo) LxTextMuted else LxText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!time.isNullOrBlank()) {
                Text(
                    text = time,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                    color = LxTextMuted,
                    modifier = Modifier.padding(start = 7.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 归卡键值列表：用于详情页信息区，收进 `LxGroupCard` 内，左弱右强并配细分隔线，
 * 避免无卡片双列网格在奇数项落单和宽屏下显得松散。
 */
@Composable
fun LxKeyValueGroupCard(
    items: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    LxGroupCard(modifier = modifier) {
        items.forEachIndexed { index, (label, value) ->
            if (index > 0) LxGroupDivider(startIndent = 18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = LxTextMuted,
                )
                Text(
                    text = value.ifBlank { "—" },
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = LxText,
                    textAlign = TextAlign.End,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 键值网格：短值两两并排，长值（编号、地址、学院全称）独占一行，避免两列互相挤压。
 * 值用常规字重——一页八个粗值等于没有重点，重点交给状态块和标题。
 */
@Composable
fun LxMetaGrid(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val rows = remember(items) { lxMetaRows(items) }
    Column(modifier = modifier.fillMaxWidth()) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                row.forEach { (label, value) ->
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = label, fontSize = 12.sp, lineHeight = 17.sp, color = LxTextFaint)
                        Text(
                            text = value.ifBlank { "—" },
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            color = LxText,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
                if (row.size == 1 && !lxMetaIsWide(row.first().second)) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

/** 半宽列在 393dp 屏上大约放得下 10 个汉字宽度；超过就独占一行。 */
internal fun lxMetaIsWide(value: String): Boolean =
    value.sumOf { if (it.code > 0x2E80) 1.0 else 0.58 } > 10.0

internal fun lxMetaRows(items: List<Pair<String, String>>): List<List<Pair<String, String>>> {
    val rows = mutableListOf<List<Pair<String, String>>>()
    var pending: Pair<String, String>? = null
    items.forEach { item ->
        if (lxMetaIsWide(item.second)) {
            rows += listOf(item)
        } else {
            val held = pending
            if (held == null) {
                pending = item
            } else {
                rows += listOf(held, item)
                pending = null
            }
        }
    }
    pending?.let { rows += listOf(it) }
    return rows
}

@Composable
fun LxMetaRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tone: LxTone? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, fontSize = 13.5.sp, color = LxTextMuted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (tone != null) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(lxToneColor(tone)))
            }
            Text(
                text = value,
                fontSize = 14.sp,
                color = LxText,
            )
        }
    }
}

@Composable
fun LxPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(LxRadiusControl)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(if (enabled) LxAccent else LxAccent.copy(alpha = 0.4f))
            .lxPressable(enabled = enabled, onClick = onClick, pressedScale = LxMotion.PressedScaleButton, shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) LxOnAccent else LxOnAccent.copy(alpha = 0.75f),
        )
    }
}

@Composable
fun LxGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = Color.Unspecified,
) {
    val shape = RoundedCornerShape(LxRadiusControl)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(LxSurface)
            .border(0.5.dp, LxHairline, shape)
            .lxPressable(enabled = enabled, onClick = onClick, pressedScale = LxMotion.PressedScaleButton, shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            color = when {
                !enabled -> LxTextFaint
                contentColor != Color.Unspecified -> contentColor
                else -> LxText
            },
        )
    }
}

/**
 * 吸底操作栏：表单的提交按钮固定在拇指区，不必滚到最底才看见。
 * 上沿一条细线把它和滚动内容分开。
 */
@Composable
fun LxBottomBar(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val inDetailPane = LocalInDetailPane.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (inDetailPane) LxPaneContainer else LxCanvas)
            .then(if (inDetailPane) Modifier else Modifier.navigationBarsPadding())
            .imePadding(),
    ) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(LxHairline))
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            content = content,
        )
    }
}

/** 列表页的主动作：右下角悬浮，替代右上角难够到的小字。 */
@Composable
fun LxFloatingAction(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .shadow(8.dp, shape, ambientColor = LxAccent, spotColor = LxAccent)
            .clip(shape)
            .background(LxAccent)
            .lxPressable(onClick = onClick, pressedScale = LxMotion.PressedScaleButton, shape = shape)
            .height(52.dp)
            .padding(start = 18.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = LxOnAccent, modifier = Modifier.size(20.dp))
        Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = LxOnAccent)
    }
}

@Composable
fun LxDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(LxRadiusControl)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(if (enabled) LxDangerFill else LxDangerFill.copy(alpha = 0.45f))
            .lxPressable(enabled = enabled, onClick = onClick, pressedScale = LxMotion.PressedScaleButton, shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
        )
    }
}

@Composable
fun LxField(
    label: String,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    error: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, fontSize = 13.sp, lineHeight = 18.sp, color = LxTextSecondary)
            if (required) {
                Text(text = " *", fontSize = 13.sp, color = LxAccent)
            }
        }
        Spacer(modifier = Modifier.height(9.dp))
        content()
        if (!error.isNullOrBlank()) {
            Text(
                text = error,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = LxDanger,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
fun LxInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(LxRadiusControl)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        textStyle = androidx.compose.ui.text.TextStyle(
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = if (enabled) LxText else LxTextFaint,
        ),
        cursorBrush = SolidColor(LxAccent),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (singleLine) Modifier.height(50.dp) else Modifier.heightIn(min = 96.dp))
                    .clip(shape)
                    .background(if (enabled) LxSurface else LxTint)
                    .border(
                        width = if (focused) 1.dp else 0.5.dp,
                        color = when {
                            !enabled -> LxHairline
                            focused -> LxAccent
                            else -> LxHairline
                        },
                        shape = shape,
                    )
                    .padding(horizontal = 14.dp, vertical = if (singleLine) 0.dp else 13.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = LxTextFaint,
                            maxLines = if (singleLine) 1 else 3,
                        )
                    }
                    inner()
                }
            }
        },
    )
}

@Composable
fun LxSelectRow(
    value: String,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingIcon: ImageVector = Icons.Outlined.KeyboardArrowDown,
) {
    val shape = RoundedCornerShape(LxRadiusControl)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(if (enabled) LxSurface else LxTint)
            .border(0.5.dp, LxHairline, shape)
            .lxPressable(enabled = enabled, onClick = onClick, shape = shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = value.ifBlank { placeholder },
            fontSize = 15.sp,
            color = if (value.isBlank()) LxTextFaint else LxText,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = LxTextFaint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun LxGroupDivider(
    startIndent: Dp = 16.dp,
    endIndent: Dp = 16.dp,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = endIndent)
            .height(0.5.dp)
            .background(LxHairline),
    )
}

@Composable
fun LxGroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(LxRadiusLg)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LxSurface)
            .border(0.5.dp, LxHairline, shape),
        content = content,
    )
}

@Composable
fun LxActionRow(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
) {
    Row(
        modifier = modifier.fillMaxWidth().lxPressable(onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (tint == Color.Unspecified) LxTextSecondary else tint)
        Spacer(Modifier.width(12.dp))
        Text(text, modifier = Modifier.weight(1f), fontSize = 15.sp,
            color = if (tint == Color.Unspecified) LxText else tint)
        Icon(Icons.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = LxTextFaint)
    }
}

@Composable
fun LxGroupRow(
    label: String,
    value: String,
    placeholder: String = "请选择",
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.lxPressable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, fontSize = 14.sp, color = LxTextMuted)
        Row(
            modifier = Modifier.weight(1f, fill = false).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = value.ifBlank { placeholder },
                fontSize = 15.sp,
                color = if (value.isBlank() || !enabled) LxTextFaint else LxText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onClick != null) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = LxTextFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun LxEmptyState(
    title: String,
    body: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            fontSize = 17.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.SemiBold,
            color = LxText,
            textAlign = TextAlign.Center,
        )
        if (body.isNotBlank()) {
            Text(
                text = body,
                fontSize = 13.5.sp,
                lineHeight = 22.sp,
                color = LxTextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (actionText != null && onAction != null) {
            LxTextAction(
                text = actionText,
                onClick = onAction,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
fun LxErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            fontSize = 13.5.sp,
            lineHeight = 22.sp,
            color = LxTextMuted,
            textAlign = TextAlign.Center,
        )
        LxGhostButton(
            text = "重试",
            onClick = onRetry,
            modifier = Modifier.padding(top = 16.dp).fillMaxWidth(0.5f),
        )
    }
}

@Composable
fun LxSkeletonBlock(
    height: Dp,
    modifier: Modifier = Modifier,
    widthFraction: Float = 1f,
) {
    val transition = rememberInfiniteTransition(label = "lxSkeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(LxMotion.SkeletonMs), RepeatMode.Reverse),
        label = "lxSkeletonAlpha",
    )
    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(4.dp))
            .background(LxSkeleton.copy(alpha = alpha)),
    )
}

@Composable
fun LxSkeletonList(
    count: Int = 5,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        LxSkeletonBlock(height = 10.dp, modifier = Modifier.padding(top = 22.dp, bottom = 14.dp), widthFraction = 0.24f)
        repeat(count) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 15.dp)) {
                LxSkeletonBlock(height = 14.dp, widthFraction = 0.62f)
                Spacer(Modifier.height(9.dp))
                LxSkeletonBlock(height = 10.dp, widthFraction = 0.82f)
                Spacer(Modifier.height(7.dp))
                LxSkeletonBlock(height = 10.dp, widthFraction = 0.46f)
            }
        }
    }
}

@Composable
fun LxLoadMoreFooter(
    loading: Boolean,
    hasMore: Boolean,
    error: String?,
    onRetry: () -> Unit,
    showEnd: Boolean,
) {
    val text = when {
        error != null -> "加载失败，点此重试"
        loading -> "正在加载…"
        !hasMore && showEnd -> "没有更多了"
        else -> return
    }
    val isEnd = error == null && !loading && !hasMore
    Box(
        modifier = Modifier.fillMaxWidth()
            .then(
                if (error != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onRetry,
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = if (isEnd) 24.dp else 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = if (isEnd) 11.5.sp else 12.sp, color = if (isEnd) LxTextFaint else LxTextMuted)
    }
}

/**
 * L1 轻提示：12dp 圆角、暖深墨底（浅 #232220 / 深 #3D3D3A）+ 暖白字 + 陶土操作文字。
 */
@Composable
fun LxSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()
    val containerColor = if (isDark) Color(0xFF3D3D3A) else Color(0xFF232220)
    val contentColor = Color(0xFFFAF9F5)
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    ) { data ->
        val actionLabel = data.visuals.actionLabel
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LxRadiusMd))
                .background(containerColor)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = data.visuals.message,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
            if (!actionLabel.isNullOrBlank()) {
                Text(
                    text = actionLabel,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(LxRadiusSm))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { data.performAction() },
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * 统一开关控件，替代原生 M3 Switch。
 */
@Composable
fun LxSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled && checked -> LxAccent.copy(alpha = 0.4f)
            !enabled -> LxTintStrong.copy(alpha = 0.6f)
            checked -> LxAccent
            else -> LxTintStrong
        },
        animationSpec = LxMotion.ColorSpring,
        label = "lxSwitchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = tween(LxMotion.StateMs, easing = LxMotion.EaseInOut),
        label = "lxSwitchThumb",
    )
    Box(
        modifier = modifier
            .size(width = 46.dp, height = 28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = if (checked) 0.dp else 0.5.dp,
                color = if (checked) Color.Transparent else LxHairline,
                shape = CircleShape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (enabled) Color.White else Color.White.copy(alpha = 0.8f)),
        )
    }
}
