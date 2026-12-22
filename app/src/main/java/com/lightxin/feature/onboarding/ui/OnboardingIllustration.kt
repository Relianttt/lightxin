package com.lightxin.feature.onboarding.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.core.graphics.PathParser
import com.lightxin.R
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// ── 动画节奏（秒，与 prototype/欢迎动画/demo_v4.html 一致）──
private const val T_SPLASH_HOLD = 0.16f       // 衔接系统 Splash 放行首帧后的短暂停留
private const val T_RISE_DUR = 0.72f          // 上移 + 缩小(2.4x→1.0x) + 变色 + 化丝 全部在此段完成
private const val T_RISE_END = T_SPLASH_HOLD + T_RISE_DUR
private const val T_TOP_HOLD = 0.34f          // 抵达顶部后纯净静止停留（无颜色/形态变化）
private const val T_PULL = T_RISE_END + T_TOP_HOLD

// ── 抽丝与描边速度（场景坐标系 390×255，px/s）──
private const val V_PULL = 210f
private const val V_DRAW = 680f
private const val ACC = 1020f
private const val DEC = 680f
private const val V_MIN = 45f
private const val DT = 1f / 120f
private const val H_STEP = 0.25f
private const val L_BLEND = 56f               // 实时剥离点到过渡弧线的衔接长度（消除直线横穿字形）

private const val VB_W = 390f
private const val LOGO_TARGET_Y = 134f
private const val LOGO_BASE_SCALE = 0.0086f
private const val SCALE_SPLASH = 2.4f         // 真实 Android 12+ Splash 视觉比例

// ── 色板（与 ClaudeTokens / colors.xml 严格对齐，底色统一为 LxCanvas 无分界线）──
private val BuildingFillLight = Color(0xFFFFFFFF)
private val BuildingFillDark = Color(0xFF30302E)
private val PlaqueFillLight = Color(0xFFF5F4ED)
private val PlaqueFillDark = Color(0xFF2C2C2A)
private val InkLight = Color(0xFF2B3A3F)
private val InkDark = Color(0xFFE6E1D6)
private val TerraSplash = Color(0xFFC4704B)

/**
 * 欢迎页全屏 Splash 衔接 + 抽丝剥茧教学楼插画动效。
 *
 * 首帧与系统 Splash（全屏居中裸陶土 AIIT 字形、无方底）无缝衔接：
 * 上移过程同步缩小、变色、化丝 → 顶部纯净停顿 → 抽丝勾勒教学楼 → 填色、径向墨线晕开与门牌揭示。
 */
@Composable
fun OnboardingIllustration(
    modifier: Modifier = Modifier,
    onTextReveal: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()

    val splashBg = LxCanvas
    val buildingFill = if (isDark) BuildingFillDark else BuildingFillLight
    val plaqueFill = if (isDark) PlaqueFillDark else PlaqueFillLight
    val inkColor = if (isDark) InkDark else InkLight
    val terraTarget = LxAccent

    val splashPainter = painterResource(R.drawable.splash_logo)
    var scene by remember { mutableStateOf<OnboardingSceneData?>(null) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        scene = withContext(Dispatchers.Default) {
            OnboardingSceneData.load(context)
        }
    }

    LaunchedEffect(scene) {
        val data = scene ?: return@LaunchedEffect
        val endSec = data.tDone + 2.2f
        var startNanos = -1L
        var textNotified = false
        while (true) {
            val now = withFrameNanos { it }
            if (startNanos < 0L) startNanos = now
            val t = (now - startNanos) / 1_000_000_000f
            elapsedSec = t
            if (!textNotified && t - data.tDone >= 1.35f) {
                textNotified = true
                onTextReveal()
            }
            if (t >= endSec) break
        }
    }

    // 复用绘制对象，避免帧内 GC
    val fillPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    val strokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val maskPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
    }
    val ropePath = remember { Path() }
    val outlineSegPath = remember { Path() }
    val workMatrix = remember { Matrix() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val data = scene
        if (data == null) {
            // 资产后台解析期间（~15ms）保持完整 Splash 首帧（底色 + 居中 Logo），零闪烁
            drawRect(color = splashBg, size = size)
            val iconBox = SCALE_SPLASH * LOGO_BASE_SCALE * (8192f / 0.7f) * (w / VB_W)
            translate(left = (w - iconBox) / 2f, top = (h - iconBox) / 2f) {
                with(splashPainter) {
                    draw(size = Size(iconBox, iconBox))
                }
            }
            return@Canvas
        }

        val t = elapsedSec
        val sceneScale = w / VB_W
        val illusTop = statusBarTopPx

        val riseP = easeInOut(prog(t, T_SPLASH_HOLD, T_RISE_DUR))
        val toLineP = easeInOut(prog(riseP, 0.35f, 0.63f))
        val activeTerra = lerp(TerraSplash, terraTarget, riseP)

        val s = data.headS(t)
        val td = t - data.tDone

        drawIntoCanvas { composeCanvas ->
            val nc = composeCanvas.nativeCanvas

            // ── 场景坐标系（映射 390×255 到屏幕顶部插画区）──
            nc.save()
            nc.translate(0f, illusTop)
            nc.scale(sceneScale, sceneScale)

            // 4a. 建筑底色 + 门牌底色
            val baseAlpha = easeOut(prog(td, 0f, 0.60f))
            if (baseAlpha > 0.001f) {
                nc.save()
                nc.translate(8f, 84f)
                nc.scale(0.15701f, 0.15701f)
                fillPaint.color = buildingFill.copy(alpha = baseAlpha).toArgb()
                nc.drawPath(data.baseBuildingPath, fillPaint)
                fillPaint.color = plaqueFill.copy(alpha = baseAlpha).toArgb()
                nc.drawRect(776f, 756f, 776f + 862f, 756f + 152f, fillPaint)
                nc.restore()
            }

            // 3. 教学楼外轮廓描边
            val drawn = (s - data.transitLen).coerceIn(0f, data.outlineTrajLen)
            val outlineOut = easeInOut(prog(td, 0.85f, 0.65f))
            val outlineAlpha = 1f - outlineOut
            if (drawn > 0f && outlineAlpha > 0.001f) {
                val segLen = data.outlineSvgLen * (drawn / data.outlineTrajLen)
                outlineSegPath.reset()
                data.outlineMeasure.getSegment(0f, segLen, outlineSegPath, true)
                strokePaint.color = terraTarget.copy(alpha = outlineAlpha).toArgb()
                strokePaint.strokeWidth = 1.15f
                nc.drawPath(outlineSegPath, strokePaint)
            }

            // 4b. 建筑墨线（由主楼中心 (1190, 470) 向外径向晕开）+ 门牌文字
            val inkRadius = 1900f * easeInOut(prog(td, 0.15f, 1.25f))
            if (inkRadius > 1f) {
                nc.save()
                nc.translate(8f, 84f)
                nc.scale(0.15701f, 0.15701f)

                if (inkRadius < 1895f) {
                    val layerId = nc.saveLayer(0f, 0f, 2400f, 1000f, null)
                    fillPaint.color = inkColor.toArgb()
                    nc.drawPath(data.inkMainPath, fillPaint)
                    maskPaint.shader = RadialGradient(
                        1190f,
                        470f,
                        inkRadius,
                        intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF),
                        floatArrayOf(0f, 0.72f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    nc.drawRect(0f, 0f, 2400f, 1000f, maskPaint)
                    nc.restoreToCount(layerId)
                } else {
                    fillPaint.color = inkColor.toArgb()
                    nc.drawPath(data.inkMainPath, fillPaint)
                }

                // 门牌中文（从左到右揭示）
                val zhW = 660f * easeInOut(prog(td, 1.15f, 0.58f))
                if (zhW > 0.5f) {
                    nc.save()
                    nc.clipRect(890f, 750f, 890f + zhW, 910f)
                    fillPaint.color = inkColor.toArgb()
                    nc.drawPath(data.zhPath, fillPaint)
                    nc.restore()
                }

                // 门牌英文（轻淡入）
                val enAlpha = 0.92f * easeOut(prog(td, 1.45f, 0.45f))
                if (enAlpha > 0.001f) {
                    fillPaint.color = inkColor.copy(alpha = enAlpha).toArgb()
                    nc.drawPath(data.enPath, fillPaint)
                }

                nc.restore()
            }

            nc.restore()

            // ── 屏幕像素坐标系：Splash Logo 居中上移缩小 + 抽丝细线同步衔接 ──
            val startCenterY = h / 2f
            val targetCenterY = illusTop + LOGO_TARGET_Y * sceneScale
            val curCenterY = startCenterY + (targetCenterY - startCenterY) * riseP
            val curScale = SCALE_SPLASH + (1f - SCALE_SPLASH) * riseP

            // 1. Splash 实心陶土字形（上移段内同步缩小、变色并柔和褪去）
            val solidAlpha = 1f - toLineP
            if (solidAlpha > 0.001f) {
                nc.save()
                nc.translate(w / 2f, curCenterY)
                val glyphScale = curScale * LOGO_BASE_SCALE * sceneScale
                nc.scale(glyphScale, glyphScale)
                nc.translate(-4150f, -3863f)
                fillPaint.color = activeTerra.copy(alpha = solidAlpha).toArgb()
                nc.drawPath(data.logoPath, fillPaint)
                nc.restore()
            }

            // 2. 抽丝细线：上移期随 Logo 同步缩放显影（恒定细线宽），抵达后稳稳停顿，再顺滑抽丝
            if (toLineP > 0.001f && data.buildRopePath(s, ropePath)) {
                nc.save()
                if (riseP < 1f) {
                    // 映射到屏幕中心坐标，与实心 Logo 像素级对齐，同时保持视觉线宽恒定
                    workMatrix.reset()
                    workMatrix.postTranslate(-195f, -LOGO_TARGET_Y)
                    workMatrix.postScale(curScale * sceneScale, curScale * sceneScale)
                    workMatrix.postTranslate(w / 2f, curCenterY)
                    ropePath.transform(workMatrix)
                    strokePaint.strokeWidth = 1.15f * sceneScale
                } else {
                    nc.translate(0f, illusTop)
                    nc.scale(sceneScale, sceneScale)
                    strokePaint.strokeWidth = 1.15f
                }
                strokePaint.color = activeTerra.copy(alpha = toLineP).toArgb()
                nc.drawPath(ropePath, strokePaint)
                nc.restore()
            }
        }
    }
}

private class OnboardingSceneData(
    val logoPath: Path,
    val baseBuildingPath: Path,
    val inkMainPath: Path,
    val zhPath: Path,
    val enPath: Path,
    val outlineMeasure: PathMeasure,
    val outlineSvgLen: Float,
    private val ropeX: FloatArray,
    private val ropeY: FloatArray,
    private val trajX: FloatArray,
    private val trajY: FloatArray,
    val transitLen: Float,
    val outlineTrajLen: Float,
    private val sTable: FloatArray,
    val tDone: Float,
) {
    private val ropeCount: Int = ropeX.size

    fun headS(t: Float): Float {
        if (t <= T_PULL) return 0f
        val f = ((t - T_PULL) / DT).coerceIn(0f, (sTable.size - 1).toFloat())
        val i = floor(f).toInt()
        val j = min(i + 1, sTable.size - 1)
        return sTable[i] + (sTable[j] - sTable[i]) * (f - i)
    }

    /** 构建抽丝路径；完全抽完并全部铺入外轮廓后返回 false。 */
    fun buildRopePath(s: Float, out: Path): Boolean {
        out.reset()
        if (s <= 0f) {
            out.moveTo(ropeX[0], ropeY[0])
            for (i in 1 until ropeCount) {
                out.lineTo(ropeX[i], ropeY[i])
            }
            return true
        }
        val k = min(ropeCount - 1, floor(s).toInt())
        val start = if (s > transitLen) min(ropeCount - 1, floor(s - transitLen).toInt()) else 0
        if (start >= ropeCount - 1) return false

        val peelIdx = min((ropeCount - 1).toFloat(), s)
        val pi = floor(peelIdx).toInt()
        val pf = peelIdx - pi
        val pj = min(pi + 1, ropeCount - 1)
        val peelX = ropeX[pi] + (ropeX[pj] - ropeX[pi]) * pf
        val peelY = ropeY[pi] + (ropeY[pj] - ropeY[pi]) * pf
        val dx = peelX - ropeX[0]
        val dy = peelY - ropeY[0]

        for (i in start..k) {
            val dist = s - i
            val w = 1f - smooth(0f, L_BLEND, dist)
            val tf = (dist / H_STEP).coerceIn(0f, (trajX.size - 1).toFloat())
            val ti = floor(tf).toInt()
            val tk = tf - ti
            val tj = min(ti + 1, trajX.size - 1)
            val px = trajX[ti] + (trajX[tj] - trajX[ti]) * tk + dx * w
            val py = trajY[ti] + (trajY[tj] - trajY[ti]) * tk + dy * w
            if (i == start) out.moveTo(px, py) else out.lineTo(px, py)
        }
        if (s < ropeCount - 1) {
            out.lineTo(peelX, peelY)
            for (i in (k + 1) until ropeCount) {
                out.lineTo(ropeX[i], ropeY[i])
            }
        }
        return true
    }

    companion object {
        fun load(context: Context): OnboardingSceneData {
            val raw = context.assets.open("onboarding_scene.json").bufferedReader().use { it.readText() }
            val json = JSONObject(raw)

            val logoPath = parseEvenOddPath(json.getString("logoPath"))
            val baseBuildingPath = parseEvenOddPath(json.getString("baseBuildingPath"))
            val inkMainPath = mergeEvenOddPaths(json.getJSONArray("inkMainPaths"))
            val zhPath = mergeEvenOddPaths(json.getJSONArray("zhPaths"))
            val enPath = mergeEvenOddPaths(json.getJSONArray("enPaths"))

            val ropeArr = json.getJSONArray("ropePoints")
            val ropeX = FloatArray(ropeArr.length())
            val ropeY = FloatArray(ropeArr.length())
            for (i in 0 until ropeArr.length()) {
                val p = ropeArr.getJSONArray(i)
                ropeX[i] = p.getDouble(0).toFloat()
                ropeY[i] = p.getDouble(1).toFloat()
            }

            val olArr = json.getJSONArray("outlinePoints")
            val olCount = olArr.length()
            val olX = FloatArray(olCount + 1)
            val olY = FloatArray(olCount + 1)
            val outlinePath = Path()
            for (i in 0 until olCount) {
                val p = olArr.getJSONArray(i)
                val x = p.getDouble(0).toFloat()
                val y = p.getDouble(1).toFloat()
                olX[i] = x
                olY[i] = y
                if (i == 0) outlinePath.moveTo(x, y) else outlinePath.lineTo(x, y)
            }
            olX[olCount] = olX[0]
            olY[olCount] = olY[0]
            outlinePath.close()

            val outlineMeasure = PathMeasure(outlinePath, false)
            val outlineSvgLen = outlineMeasure.length

            // 过渡弧线（出线点 → 建筑左下角）
            val sx = ropeX[0]
            val sy = ropeY[0]
            val cx = olX[0]
            val cy = olY[0]
            val p1x = sx - 4f
            val p1y = sy + 68f
            val p2x = cx
            val p2y = cy + 30f
            val trRawX = FloatArray(241)
            val trRawY = FloatArray(241)
            for (i in 0..240) {
                val t = i / 240f
                val u = 1f - t
                val u2 = u * u
                val t2 = t * t
                trRawX[i] = u2 * u * sx + 3f * u2 * t * p1x + 3f * u * t2 * p2x + t2 * t * cx
                trRawY[i] = u2 * u * sy + 3f * u2 * t * p1y + 3f * u * t2 * p2y + t2 * t * cy
            }

            val (trAX, trAY) = resample(trRawX, trRawY, H_STEP)
            val (trBX, trBY) = resample(olX, olY, H_STEP)
            val transitLen = (trAX.size - 1) * H_STEP
            val outlineTrajLen = (trBX.size - 1) * H_STEP

            val totalTraj = trAX.size + trBX.size - 1
            val trajX = FloatArray(totalTraj)
            val trajY = FloatArray(totalTraj)
            System.arraycopy(trAX, 0, trajX, 0, trAX.size)
            System.arraycopy(trAY, 0, trajY, 0, trAY.size)
            System.arraycopy(trBX, 1, trajX, trAX.size, trBX.size - 1)
            System.arraycopy(trBY, 1, trajY, trAY.size, trBY.size - 1)
            val totalLen = (totalTraj - 1) * H_STEP

            // 预计算线头距离表 s(t)
            val sList = ArrayList<Float>(1024)
            sList.add(0f)
            var s = 0f
            var v = 0f
            while (s < totalLen && sList.size < 7200) {
                var target = V_PULL + (V_DRAW - V_PULL) * smooth(transitLen - 40f, transitLen + 70f, s)
                target = min(target, V_MIN + sqrt(2f * DEC * max(0f, totalLen - s)))
                v += (target - v).coerceIn(-ACC * DT, ACC * DT)
                s = min(totalLen, s + v * DT)
                sList.add(s)
            }
            val sTable = FloatArray(sList.size) { sList[it] }
            val tDone = T_PULL + (sTable.size - 1) * DT

            return OnboardingSceneData(
                logoPath = logoPath,
                baseBuildingPath = baseBuildingPath,
                inkMainPath = inkMainPath,
                zhPath = zhPath,
                enPath = enPath,
                outlineMeasure = outlineMeasure,
                outlineSvgLen = outlineSvgLen,
                ropeX = ropeX,
                ropeY = ropeY,
                trajX = trajX,
                trajY = trajY,
                transitLen = transitLen,
                outlineTrajLen = outlineTrajLen,
                sTable = sTable,
                tDone = tDone,
            )
        }

        private fun parseEvenOddPath(d: String): Path {
            val path = PathParser.createPathFromPathData(d) ?: Path()
            path.fillType = Path.FillType.EVEN_ODD
            return path
        }

        private fun mergeEvenOddPaths(arr: org.json.JSONArray): Path {
            val merged = Path().apply { fillType = Path.FillType.EVEN_ODD }
            for (i in 0 until arr.length()) {
                val sub = PathParser.createPathFromPathData(arr.getString(i)) ?: continue
                merged.addPath(sub)
            }
            return merged
        }

        private fun resample(xs: FloatArray, ys: FloatArray, h: Float): Pair<FloatArray, FloatArray> {
            val outX = ArrayList<Float>(xs.size * 2)
            val outY = ArrayList<Float>(ys.size * 2)
            outX.add(xs[0])
            outY.add(ys[0])
            var carry = 0f
            for (i in 1 until xs.size) {
                val ax = xs[i - 1]
                val ay = ys[i - 1]
                val bx = xs[i]
                val by = ys[i]
                val len = hypot((bx - ax).toDouble(), (by - ay).toDouble()).toFloat()
                if (len <= 1e-6f) continue
                var pos = h - carry
                while (pos <= len) {
                    val k = pos / len
                    outX.add(ax + (bx - ax) * k)
                    outY.add(ay + (by - ay) * k)
                    pos += h
                }
                carry = len - (pos - h)
            }
            return FloatArray(outX.size) { outX[it] } to FloatArray(outY.size) { outY[it] }
        }
    }
}

private fun prog(t: Float, t0: Float, dur: Float): Float = ((t - t0) / dur).coerceIn(0f, 1f)
private fun smooth(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
private fun easeOut(t: Float): Float = 1f - (1f - t).pow(3)
private fun easeInOut(t: Float): Float =
    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f
