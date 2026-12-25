package com.lightxin.core.designsystem.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxHairline
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxPaneContainer
import com.lightxin.core.designsystem.theme.LxRadiusPane
import com.lightxin.core.designsystem.theme.LxRadiusSheet
import com.lightxin.core.designsystem.theme.LxSurface
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.LxTintStrong

/**
 * 统一双栏工作台：左栏固定宽度，右栏异色大圆角容器锚定原地，仅在 [paneKey] 变化时淡切内部内容。
 */
@Composable
fun <K> LxTwoPaneScaffold(
    paneKey: K,
    leftPane: @Composable () -> Unit,
    rightPane: @Composable (K) -> Unit,
    modifier: Modifier = Modifier,
    leftPaneWidth: Dp = 340.dp,
) {
    val paneShape = RoundedCornerShape(LxRadiusPane)
    val sheetHost = remember { LxPaneSheetHost() }
    Row(
        modifier = modifier
            .fillMaxSize()
            .background(LxCanvas),
    ) {
        Box(
            modifier = Modifier
                .width(leftPaneWidth)
                .fillMaxHeight(),
        ) {
            leftPane()
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 12.dp, top = 12.dp, end = 16.dp, bottom = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(paneShape)
                    .background(LxPaneContainer)
                    .border(0.5.dp, LxHairline, paneShape),
            ) {
                CompositionLocalProvider(
                    LocalInDetailPane provides true,
                    LocalPaneSheetHost provides sheetHost,
                ) {
                    val paneShiftPx = with(LocalDensity.current) { LxMotion.PaneShiftDp.roundToPx() }
                    AnimatedContent(
                        targetState = paneKey,
                        transitionSpec = {
                            (fadeIn(LxMotion.enter(LxMotion.PaneEnterMs, delayMs = LxMotion.ContentDelayMs)) +
                                slideInVertically(LxMotion.enter(LxMotion.PaneEnterMs, delayMs = LxMotion.ContentDelayMs)) { paneShiftPx })
                                .togetherWith(fadeOut(LxMotion.exit(LxMotion.PaneExitMs)))
                        },
                        label = "lxTwoPaneRight",
                    ) { key ->
                        rightPane(key)
                    }
                }
                LxPaneSheetLayer(host = sheetHost)
            }
        }
    }
}

/** 承载双栏右卡内弹层的宿主：使详情页弹出的 Sheet 锚定在右栏中央而非全屏中央。 */
internal class LxPaneSheetEntry(
    val onDismiss: () -> Unit,
    val containerColor: Color,
    val content: @Composable (requestHide: (then: () -> Unit) -> Unit) -> Unit,
)

internal class LxPaneSheetHost {
    var entry by mutableStateOf<LxPaneSheetEntry?>(null)
}

internal val LocalPaneSheetHost = staticCompositionLocalOf<LxPaneSheetHost?> { null }

@Composable
private fun LxPaneSheetLayer(host: LxPaneSheetHost) {
    val activeEntry = host.entry
    var displayedEntry by remember { mutableStateOf<LxPaneSheetEntry?>(null) }
    val progress = remember { Animatable(0f) }
    val dragOffset = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 80.dp.toPx() }
    val fallbackHeightPx = with(density) { 360.dp.toPx() }

    LaunchedEffect(activeEntry) {
        if (activeEntry != null) {
            val isSwitch = displayedEntry !== activeEntry
            displayedEntry = activeEntry
            closing = false
            if (isSwitch) {
                dragOffset.snapTo(0f)
                progress.snapTo(0f)
            }
            progress.animateTo(1f, tween(LxMotion.OverlayEnterMs, easing = LxMotion.EaseEnter))
        } else if (displayedEntry != null) {
            if (!closing) {
                closing = true
                progress.animateTo(0f, tween(LxMotion.OverlayExitMs, easing = LxMotion.EaseExit))
                dragOffset.snapTo(0f)
                displayedEntry = null
                closing = false
            }
        }
    }

    val entry = displayedEntry ?: return

    fun animateDismiss(then: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            progress.animateTo(0f, tween(LxMotion.OverlayExitMs, easing = LxMotion.EaseExit))
            dragOffset.snapTo(0f)
            then()
            if (host.entry == null || host.entry === entry) {
                host.entry = null
                displayedEntry = null
            }
            closing = false
        }
    }

    BackHandler(enabled = activeEntry != null) {
        animateDismiss(entry.onDismiss)
    }

    val sheetShape = RoundedCornerShape(topStart = LxRadiusSheet, topEnd = LxRadiusSheet)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxSheetHeight = maxHeight * 0.94f

        // 仅遮罩右栏卡片内部，左侧导航与菜单保持清晰可交互
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f * progress.value))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { animateDismiss(entry.onDismiss) },
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    val h = if (sheetHeightPx > 0f) sheetHeightPx else fallbackHeightPx
                    translationY = ((1f - progress.value) * h + dragOffset.value).coerceAtLeast(0f)
                }
                .clip(sheetShape)
                .background(entry.containerColor)
                .border(0.5.dp, LxHairline, sheetShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {}
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        if (!closing) {
                            scope.launch {
                                dragOffset.snapTo((dragOffset.value + delta).coerceAtLeast(0f))
                            }
                        }
                    },
                    onDragStopped = { velocity ->
                        if (dragOffset.value > dismissThresholdPx || velocity > 700f) {
                            animateDismiss(entry.onDismiss)
                        } else {
                            scope.launch {
                                dragOffset.animateTo(0f, LxMotion.pagerSnap())
                            }
                        }
                    },
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 12.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(LxTintStrong),
                )
                entry.content(::animateDismiss)
            }
        }
    }
}

/** 双栏右侧异色卡片的默认引导空态。 */
@Composable
fun LxPaneEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(LxAccent.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LxAccent,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = LxText,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = LxTextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 280.dp),
            )
        }
    }
}

/** 标记外层已由 [LxSelectableGroupCard] 统一绘制滑移选中底色与竖条，单行不再重复绘制。 */
internal val LocalInSlidingSelectionHost = staticCompositionLocalOf { false }

/** 为 [LxSelectableGroupCard] 内的菜单行登记几何位置，驱动选中底色阴影与竖条一体平滑滑移。 */
interface LxSlidingSelectionScope : ColumnScope {
    fun Modifier.slidingSelectionItem(key: Any): Modifier
}

/**
 * 带平滑滑移选中态的分组卡：选中底色阴影 + 左侧 3×20dp 陶土竖条作为一个整体，
 * 在同卡内切换选项时沿垂直方向临界阻尼滑移，避免瞬切并自然裁切于卡片 16dp 圆角内。
 */
@Composable
fun LxSelectableGroupCard(
    selectedKey: Any?,
    modifier: Modifier = Modifier,
    content: @Composable LxSlidingSelectionScope.() -> Unit,
) {
    val itemBounds = remember { mutableStateMapOf<Any, Pair<Float, Float>>() }
    val bgAlpha = if (isSystemInDarkTheme()) 0.15f else 0.09f
    val accent = LxAccent
    val topAnim = remember { Animatable(0f) }
    val heightAnim = remember { Animatable(0f) }
    val alphaAnim = remember { Animatable(0f) }
    var hasPosition by remember { mutableStateOf(false) }

    val targetBounds = selectedKey?.let { itemBounds[it] }
    LaunchedEffect(selectedKey, targetBounds) {
        if (selectedKey == null) {
            alphaAnim.animateTo(0f, LxMotion.exit(LxMotion.PaneExitMs))
            hasPosition = false
            return@LaunchedEffect
        }
        val (targetTop, targetHeight) = targetBounds ?: return@LaunchedEffect
        if (!hasPosition || alphaAnim.value <= 0.01f) {
            topAnim.snapTo(targetTop)
            heightAnim.snapTo(targetHeight)
            hasPosition = true
            alphaAnim.animateTo(1f, LxMotion.enter(LxMotion.StateMs))
        } else {
            val moveSpec = spring<Float>(dampingRatio = 1f, stiffness = LxMotion.MoveStiffness)
            launch { topAnim.animateTo(targetTop, moveSpec) }
            launch { heightAnim.animateTo(targetHeight, moveSpec) }
            if (alphaAnim.value < 1f) {
                launch { alphaAnim.animateTo(1f, LxMotion.enter(LxMotion.QuickFadeMs)) }
            }
        }
    }

    LxGroupCard(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val alpha = alphaAnim.value
                    val rowHeight = heightAnim.value
                    if (alpha <= 0.005f || rowHeight <= 0f) return@drawBehind
                    val top = topAnim.value
                    drawRect(
                        color = accent.copy(alpha = bgAlpha * alpha),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, rowHeight),
                    )
                    val barWidth = 3.dp.toPx()
                    val startInset = 4.dp.toPx()
                    val maxBarHeight = 20.dp.toPx()
                    val minVerticalInset = 8.dp.toPx()
                    val barHeight = (rowHeight - minVerticalInset * 2f).coerceIn(0f, maxBarHeight)
                    if (barHeight > 0f) {
                        val barTop = top + (rowHeight - barHeight) / 2f
                        drawRoundRect(
                            color = accent.copy(alpha = alpha),
                            topLeft = Offset(startInset, barTop),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                        )
                    }
                },
        ) {
            CompositionLocalProvider(LocalInSlidingSelectionHost provides true) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val scope = remember(this) {
                        object : LxSlidingSelectionScope, ColumnScope by this {
                            override fun Modifier.slidingSelectionItem(key: Any): Modifier =
                                this.onPlaced { coords ->
                                    itemBounds[key] = coords.positionInParent().y to coords.size.height.toFloat()
                                }
                        }
                    }
                    scope.content()
                }
            }
        }
    }
}

/** 双栏左栏选中项背景高亮与左侧陶土细竖条（内缩 4dp、居中 3×20dp 胶囊，避免被 16dp 圆角裁切）。 */
@Composable
fun Modifier.lxPaneSelectedBackground(selected: Boolean): Modifier {
    if (LocalInSlidingSelectionHost.current) return this
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = LxMotion.MoveStiffness),
        label = "lxPaneSelectedProgress",
    )
    if (progress <= 0.005f) return this
    val bgAlpha = if (isSystemInDarkTheme()) 0.15f else 0.09f
    val accent = LxAccent
    return this
        .background(accent.copy(alpha = bgAlpha * progress))
        .drawBehind {
            val barWidth = 3.dp.toPx()
            val startInset = 4.dp.toPx()
            val maxBarHeight = 20.dp.toPx()
            val minVerticalInset = 8.dp.toPx()
            val fullHeight = (size.height - minVerticalInset * 2f).coerceIn(0f, maxBarHeight)
            val barHeight = fullHeight * (0.4f + 0.6f * progress)
            if (barHeight > 0f) {
                val top = (size.height - barHeight) / 2f
                val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
                drawRoundRect(
                    color = accent.copy(alpha = progress),
                    topLeft = Offset(startInset, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = radius,
                )
            }
        }
}
