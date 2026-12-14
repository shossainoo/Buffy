package com.sonoho.buffy.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sonoho.buffy.sim.Bounds
import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import com.sonoho.buffy.sim.EyeVariant
import com.sonoho.buffy.sim.Mode
import com.sonoho.buffy.sim.MouthShape
import com.sonoho.buffy.sim.RenderPose
import com.sonoho.buffy.ui.theme.BuffyPalette
import com.sonoho.buffy.ui.theme.LocalBuffyPalette
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Computed SVG-to-Canvas stage layout metrics.
 */
class StageMetrics {
    var canvasWidthPx: Float = 0f
    var canvasHeightPx: Float = 0f
    var wrapLeftPx: Float = 0f
    var wrapTopPx: Float = 0f
    var wrapSizePx: Float = Constants.DEFAULT_BUFFY_PX.toFloat()
    var scale: Float = 1f

    fun update(widthPx: Float, heightPx: Float, buffySizePx: Float, marginPx: Float): Bounds {
        canvasWidthPx = widthPx
        canvasHeightPx = heightPx
        val clampedSize = max(1f, min(buffySizePx, min(widthPx, heightPx)))
        wrapSizePx = clampedSize
        wrapLeftPx = (widthPx - clampedSize) * 0.5f
        wrapTopPx = max(0f, heightPx - clampedSize - marginPx * 0.2f)
        scale = clampedSize / Constants.SVG_VIEWBOX_SIZE

        val left = min(0f, (marginPx - wrapLeftPx) / scale)
        val right = max(Constants.SVG_VIEWBOX_SIZE, (widthPx - marginPx - wrapLeftPx) / scale)
        val top = min(-20f, (marginPx - wrapTopPx) / scale)
        val buffyCeilY = min(-40f, top - 60f)
        return Bounds(left = left, right = right, top = top, buffyCeilY = buffyCeilY)
    }

    fun screenToSvgX(xPx: Float): Float = (xPx - wrapLeftPx) / scale
    fun screenToSvgY(yPx: Float): Float = (yPx - wrapTopPx) / scale
}

@Composable
fun BuffyCanvas(
    engine: BuffyEngine,
    frameTickProvider: () -> Long,
    buffyPx: Int,
    metrics: StageMetrics,
    modifier: Modifier = Modifier
) {
    val palette = LocalBuffyPalette.current
    val paths = remember { BuffySvgPaths() }
    val density = LocalDensity.current
    val marginPx = with(density) { 10.dp.toPx() }
    val buffyPxTarget = with(density) { buffyPx.dp.toPx() }
    val bottomClearPx = with(density) { 4.dp.toPx() }

    val faceStroke55 = remember { Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val faceStroke48 = remember { Stroke(width = 4.8f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val dizzyStroke = remember { Stroke(width = 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val ballStroke = remember { Stroke(width = 1.6f) }
    val ballSeamStroke = remember { Stroke(width = 1.4f, cap = StrokeCap.Round) }
    val ribbonStroke = remember { Stroke(width = 1.2f) }

    val bandHiBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.22f),
            1f to Color.Transparent,
            startY = 60f,
            endY = 82f
        )
    }
    val bodyShadeBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.12f),
            0.48f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.16f),
            startY = 60f,
            endY = 208f
        )
    }
    val ballBrush = remember(palette) {
        Brush.radialGradient(
            0f to palette.ballGrad0,
            0.68f to palette.ballGrad1,
            1f to palette.ballGrad2,
            center = Offset(-5.7f, -7.6f),
            radius = 26.6f
        )
    }
    val buffyShadowBrush = remember {
        Brush.radialGradient(
            0f to Color.Black.copy(alpha = 0.26f),
            1f to Color.Transparent,
            center = Offset.Zero,
            radius = 64f
        )
    }
    val ballShadowBrush = remember {
        Brush.radialGradient(
            0f to Color.Black.copy(alpha = 0.26f),
            1f to Color.Transparent,
            center = Offset.Zero,
            radius = 22f
        )
    }
    val particlePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Observe frameTick inside DrawScope to redraw at 60fps without recomposing Compose trees
        val unusedTick = frameTickProvider()
        if (unusedTick < 0L) return@Canvas

        val newBounds = metrics.update(size.width, size.height - bottomClearPx, buffyPxTarget, marginPx)
        engine.bounds = newBounds

        val pose = engine.pose
        val mode = engine.mode
        val listenLevel = engine.micLevel
        val talkLevel = engine.voiceAmp
        withTransform({
            translate(metrics.wrapLeftPx, metrics.wrapTopPx)
            scale(metrics.scale, metrics.scale, pivot = Offset.Zero)
        }) {
            // Voice input/output wave animation strictly on Buffy's sides (never on the button)
            if (mode == Mode.LISTEN) {
                drawVoiceSideIndicator(
                    cx = Constants.BUFFY_CENTER_X + pose.bx,
                    cy = Constants.BUFFY_CENTER_Y + pose.by,
                    tick = unusedTick,
                    level = listenLevel,
                    color = palette.listeningRed,
                    isInput = true
                )
            } else if (mode == Mode.TALK) {
                drawVoiceSideIndicator(
                    cx = Constants.BUFFY_CENTER_X + pose.bx,
                    cy = Constants.BUFFY_CENTER_Y + pose.by,
                    tick = unusedTick,
                    level = talkLevel,
                    color = palette.body,
                    isInput = false
                )
            }
            // Floor shadows
            drawEllipticalShadow(
                brush = buffyShadowBrush,
                cx = Constants.BUFFY_CENTER_X + pose.bx,
                cy = Constants.FLOOR_Y,
                rx = 64f,
                ry = 10f,
                scaleX = pose.shadowScale,
                opacity = pose.shadowOpacity
            )
            if (pose.b2Active) {
                drawEllipticalShadow(
                    brush = buffyShadowBrush,
                    cx = Constants.BUFFY_CENTER_X + pose.b2x,
                    cy = Constants.FLOOR_Y,
                    rx = 64f,
                    ry = 10f,
                    scaleX = pose.b2ShadowScale,
                    opacity = pose.b2ShadowOpacity
                )
            }
            if (pose.ballActive) {
                drawEllipticalShadow(
                    brush = ballShadowBrush,
                    cx = pose.ballX,
                    cy = Constants.FLOOR_Y,
                    rx = 22f,
                    ry = 5.5f,
                    scaleX = pose.ballShadowScale,
                    opacity = pose.ballShadowOpacity
                )
            }

            // Second Buffy (Dual mode)
            if (pose.b2Active) {
                drawBuffy2(
                    pose = pose,
                    palette = palette,
                    paths = paths,
                    faceStroke55 = faceStroke55,
                    faceStroke48 = faceStroke48,
                    dizzyStroke = dizzyStroke,
                    ribbonStroke = ribbonStroke,
                    bandHiBrush = bandHiBrush,
                    bodyShadeBrush = bodyShadeBrush
                )
            }

            // Primary Buffy
            drawBuffy1(
                pose = pose,
                palette = palette,
                paths = paths,
                faceStroke55 = faceStroke55,
                faceStroke48 = faceStroke48,
                dizzyStroke = dizzyStroke,
                bandHiBrush = bandHiBrush,
                bodyShadeBrush = bodyShadeBrush
            )

            // Football
            if (pose.ballActive) {
                drawFootball(
                    pose = pose,
                    palette = palette,
                    paths = paths,
                    ballBrush = ballBrush,
                    ballStroke = ballStroke,
                    ballSeamStroke = ballSeamStroke
                )
            }
        }

        // Floating emoji particles drawn in screen coordinates over #wrap
        val particleSizePx = BuffyEngine.clamp(
            metrics.wrapSizePx * 0.15f,
            with(density) { 9.dp.toPx() },
            with(density) { 22.dp.toPx() }
        )
        val riseMaxPx = BuffyEngine.clamp(
            metrics.wrapSizePx * 0.65f,
            with(density) { 34.dp.toPx() },
            with(density) { 105.dp.toPx() }
        )
        for (slot in engine.particles) {
            if (!slot.active) continue
            val progress = BuffyEngine.clamp(slot.age / slot.duration, 0f, 1f)
            // ease-out curve roughly matching CSS ease-out
            val ease = 1f - (1f - progress) * (1f - progress)
            val alpha = (1f - progress).coerceIn(0f, 1f)
            val scaleFactor = 0.65f + (1.15f - 0.65f) * ease
            val px = metrics.wrapLeftPx + slot.xSvg * metrics.scale + slot.dxPx * ease * density.density
            val py = metrics.wrapTopPx + slot.yPct * metrics.wrapSizePx - riseMaxPx * ease
            particlePaint.textSize = particleSizePx * scaleFactor
            particlePaint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(slot.emoji, px, py, particlePaint)
            }
        }
    }
}

private fun DrawScope.drawEllipticalShadow(
    brush: Brush,
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    scaleX: Float,
    opacity: Float
) {
    withTransform({
        translate(cx, cy)
        scale(scaleX, ry / rx, pivot = Offset.Zero)
    }) {
        drawCircle(brush = brush, radius = rx, center = Offset.Zero, alpha = opacity.coerceIn(0f, 1f))
    }
}

private fun DrawScope.drawBuffy1(
    pose: RenderPose,
    palette: BuffyPalette,
    paths: BuffySvgPaths,
    faceStroke55: Stroke,
    faceStroke48: Stroke,
    dizzyStroke: Stroke,
    bandHiBrush: Brush,
    bodyShadeBrush: Brush
) {
    withTransform({
        translate(pose.bx + pose.shakeJitterX, pose.by + pose.shakeJitterY)
        rotate(pose.rotDeg, pivot = Offset(120f, 222f))
        rotate(pose.tumbleDeg, pivot = Offset(120f, 140f))
        scale(pose.sx, pose.sy, pivot = Offset(120f, 222f))
    }) {
        if (pose.shakeActive) {
            drawShakeVibrationArcs(palette.face)
        }

        // Tail
        withTransform({ rotate(pose.tailDeg, pivot = Offset(188f, 94f)) }) {
            drawPath(paths.tail, color = palette.band2, style = faceStroke55)
        }

        // Feet
        drawOval(
            color = palette.hand,
            topLeft = Offset(92f - 19f + pose.footLOffsetX, 212f - 9f + pose.footLOffsetY),
            size = Size(38f, 18f)
        )
        drawOval(
            color = palette.hand,
            topLeft = Offset(148f - 19f + pose.footROffsetX, 212f - 9f + pose.footROffsetY),
            size = Size(38f, 18f)
        )

        // Body
        drawRoundRect(
            color = palette.body,
            topLeft = Offset(48f, 60f),
            size = Size(144f, 148f),
            cornerRadius = CornerRadius(40f, 40f)
        )
        clipPath(paths.bodyClip) {
            drawRect(color = palette.band, topLeft = Offset(48f, 60f), size = Size(144f, 42f))
            drawRect(brush = bandHiBrush, topLeft = Offset(48f, 60f), size = Size(144f, 22f))
            drawRect(color = palette.band2, topLeft = Offset(48f, 99f), size = Size(144f, 4f))
            drawRect(brush = bodyShadeBrush, topLeft = Offset(48f, 60f), size = Size(144f, 148f))
        }

        // Cheeks
        val cheekColor = palette.cheek.copy(alpha = pose.cheekAlpha)
        drawOval(color = cheekColor, topLeft = Offset(68f - 11f, 157f - 6f), size = Size(22f, 12f))
        drawOval(color = cheekColor, topLeft = Offset(172f - 11f, 157f - 6f), size = Size(22f, 12f))

        drawBuffyEyes(
            eye = pose.eye,
            pupilX = pose.pupilX,
            pupilY = pose.pupilY,
            dizzySpinDeg = pose.dizzySpinDeg,
            palette = palette,
            paths = paths,
            faceStroke55 = faceStroke55,
            faceStroke48 = faceStroke48,
            dizzyStroke = dizzyStroke
        )

        drawBuffyMouth(
            mouth = pose.mouth,
            mouthOpen = pose.mouthOpen,
            palette = palette,
            paths = paths,
            faceStroke48 = faceStroke48
        )

        // Hands
        withTransform({ rotate(pose.armLDeg, pivot = Offset(54f, 150f)) }) {
            drawOval(color = palette.hand, topLeft = Offset(44f - 10.5f, 166f - 12.5f), size = Size(21f, 25f))
        }
        withTransform({ rotate(pose.armRDeg, pivot = Offset(186f, 150f)) }) {
            drawOval(color = palette.hand, topLeft = Offset(196f - 10.5f, 166f - 12.5f), size = Size(21f, 25f))
        }
    }
}

private fun DrawScope.drawBuffy2(
    pose: RenderPose,
    palette: BuffyPalette,
    paths: BuffySvgPaths,
    faceStroke55: Stroke,
    faceStroke48: Stroke,
    dizzyStroke: Stroke,
    ribbonStroke: Stroke,
    bandHiBrush: Brush,
    bodyShadeBrush: Brush
) {
    withTransform({
        translate(pose.b2x + pose.b2ShakeJitterX, pose.b2y + pose.b2ShakeJitterY)
        rotate(pose.b2RotDeg, pivot = Offset(120f, 222f))
        rotate(pose.b2TumbleDeg, pivot = Offset(120f, 140f))
        scale(pose.b2sx, pose.b2sy, pivot = Offset(120f, 222f))
    }) {
        if (pose.b2ShakeActive) {
            drawShakeVibrationArcs(palette.face)
        }

        withTransform({ rotate(pose.b2TailDeg, pivot = Offset(188f, 94f)) }) {
            drawPath(paths.tail, color = palette.b2Band2, style = faceStroke55)
        }

        drawOval(
            color = palette.b2Hand,
            topLeft = Offset(92f - 19f + pose.b2FootLOffsetX, 212f - 9f + pose.b2FootLOffsetY),
            size = Size(38f, 18f)
        )
        drawOval(
            color = palette.b2Hand,
            topLeft = Offset(148f - 19f + pose.b2FootROffsetX, 212f - 9f + pose.b2FootROffsetY),
            size = Size(38f, 18f)
        )

        drawRoundRect(
            color = palette.b2Body,
            topLeft = Offset(48f, 60f),
            size = Size(144f, 148f),
            cornerRadius = CornerRadius(40f, 40f)
        )
        clipPath(paths.bodyClip) {
            drawRect(color = palette.b2Band, topLeft = Offset(48f, 60f), size = Size(144f, 42f))
            drawRect(brush = bandHiBrush, topLeft = Offset(48f, 60f), size = Size(144f, 22f))
            drawRect(color = palette.b2Band2, topLeft = Offset(48f, 99f), size = Size(144f, 4f))
            drawRect(brush = bodyShadeBrush, topLeft = Offset(48f, 60f), size = Size(144f, 148f))
        }

        // Stylish head ribbon / bow
        withTransform({ rotate(pose.b2BowDeg, pivot = Offset(120f, 60f)) }) {
            drawPath(paths.ribbonTailL, color = palette.ribbonDk)
            drawPath(paths.ribbonTailR, color = palette.ribbonDk)
            drawPath(paths.ribbonLoopL, color = palette.ribbon)
            drawPath(paths.ribbonLoopL, color = palette.ribbonDk, style = ribbonStroke)
            drawPath(paths.ribbonLoopR, color = palette.ribbon)
            drawPath(paths.ribbonLoopR, color = palette.ribbonDk, style = ribbonStroke)
            val bowHi = palette.ribbonHi.copy(alpha = 0.65f)
            withTransform({ rotate(-16f, pivot = Offset(101f, 57f)) }) {
                drawOval(color = bowHi, topLeft = Offset(101f - 7f, 57f - 3.4f), size = Size(14f, 6.8f))
            }
            withTransform({ rotate(16f, pivot = Offset(139f, 57f)) }) {
                drawOval(color = bowHi, topLeft = Offset(139f - 7f, 57f - 3.4f), size = Size(14f, 6.8f))
            }
            drawRoundRect(
                color = palette.ribbonDk,
                topLeft = Offset(113f, 54f),
                size = Size(14f, 13f),
                cornerRadius = CornerRadius(5.5f, 5.5f)
            )
            drawRoundRect(
                color = palette.ribbonHi.copy(alpha = 0.45f),
                topLeft = Offset(115f, 55.5f),
                size = Size(10f, 5f),
                cornerRadius = CornerRadius(2.5f, 2.5f)
            )
        }

        // Cheeks
        val cheekColor = palette.cheek.copy(alpha = 0.4f)
        drawOval(color = cheekColor, topLeft = Offset(68f - 11f, 157f - 6f), size = Size(22f, 12f))
        drawOval(color = cheekColor, topLeft = Offset(172f - 11f, 157f - 6f), size = Size(22f, 12f))

        drawBuffyEyes(
            eye = pose.b2Eye,
            pupilX = pose.b2PupilX,
            pupilY = pose.b2PupilY,
            dizzySpinDeg = pose.dizzySpinDeg,
            palette = palette,
            paths = paths,
            faceStroke55 = faceStroke55,
            faceStroke48 = faceStroke48,
            dizzyStroke = dizzyStroke
        )

        drawBuffyMouth(
            mouth = pose.b2Mouth,
            mouthOpen = 0f,
            palette = palette,
            paths = paths,
            faceStroke48 = faceStroke48
        )

        // Hands
        withTransform({ rotate(pose.b2ArmLDeg, pivot = Offset(54f, 150f)) }) {
            drawOval(color = palette.b2Hand, topLeft = Offset(44f - 10.5f, 166f - 12.5f), size = Size(21f, 25f))
        }
        withTransform({ rotate(pose.b2ArmRDeg, pivot = Offset(186f, 150f)) }) {
            drawOval(color = palette.b2Hand, topLeft = Offset(196f - 10.5f, 166f - 12.5f), size = Size(21f, 25f))
        }
    }
}

private fun DrawScope.drawBuffyEyes(
    eye: EyeVariant,
    pupilX: Float,
    pupilY: Float,
    dizzySpinDeg: Float,
    palette: BuffyPalette,
    paths: BuffySvgPaths,
    faceStroke55: Stroke,
    faceStroke48: Stroke,
    dizzyStroke: Stroke
) {
    when (eye) {
        EyeVariant.HAPPY -> drawPath(paths.eyeHappy, color = palette.face, style = faceStroke55)
        EyeVariant.SLEEP -> drawPath(paths.eyeSleep, color = palette.face, style = faceStroke55)
        EyeVariant.BLINK -> drawPath(paths.eyeBlink, color = palette.face, style = faceStroke48)
        EyeVariant.DIZZY_SPIRAL -> {
            withTransform({
                translate(80f, 138f)
                rotate(dizzySpinDeg, pivot = Offset.Zero)
            }) {
                drawPath(paths.eyeDizzySpiral, color = palette.face, style = dizzyStroke)
            }
            withTransform({
                translate(160f, 138f)
                rotate(-dizzySpinDeg, pivot = Offset.Zero)
            }) {
                drawPath(paths.eyeDizzySpiral, color = palette.face, style = dizzyStroke)
            }
        }
        EyeVariant.CRASH_X -> {
            val r = 8.5f
            drawLine(palette.face, Offset(80f - r, 138f - r), Offset(80f + r, 138f + r), strokeWidth = 5.2f, cap = StrokeCap.Round)
            drawLine(palette.face, Offset(80f + r, 138f - r), Offset(80f - r, 138f + r), strokeWidth = 5.2f, cap = StrokeCap.Round)
            drawLine(palette.face, Offset(160f - r, 138f - r), Offset(160f + r, 138f + r), strokeWidth = 5.2f, cap = StrokeCap.Round)
            drawLine(palette.face, Offset(160f + r, 138f - r), Offset(160f - r, 138f + r), strokeWidth = 5.2f, cap = StrokeCap.Round)
        }
        EyeVariant.OPEN -> {
            withTransform({ translate(pupilX, pupilY) }) {
                drawOval(
                    color = palette.face,
                    topLeft = Offset(80f - 7.5f, 138f - 9.5f),
                    size = Size(15f, 19f)
                )
                drawCircle(color = Color.White, radius = 2.7f, center = Offset(83f, 134.5f))
                drawOval(
                    color = palette.face,
                    topLeft = Offset(160f - 7.5f, 138f - 9.5f),
                    size = Size(15f, 19f)
                )
                drawCircle(color = Color.White, radius = 2.7f, center = Offset(163f, 134.5f))
            }
        }
    }
}

private fun DrawScope.drawBuffyMouth(
    mouth: MouthShape,
    mouthOpen: Float,
    palette: BuffyPalette,
    paths: BuffySvgPaths,
    faceStroke48: Stroke
) {
    when (mouth) {
        MouthShape.SMILE -> drawPath(paths.mouthSmile, color = palette.face, style = faceStroke48)
        MouthShape.SLEEP_Z -> drawPath(paths.mouthSleepZ, color = palette.face, style = faceStroke48)
        MouthShape.DIZZY_WAVY -> drawPath(paths.mouthDizzyWavy, color = palette.face, style = faceStroke48)
        MouthShape.OPEN_O -> {
            drawPath(paths.mouthOpenO, color = palette.face)
            drawPath(paths.mouthOpenO, color = palette.face, style = faceStroke48)
        }
        MouthShape.SYNC -> {
            val p = paths.syncMouthScratch
            p.reset()
            if (mouthOpen > 0.08f) {
                val dLow = 152f + mouthOpen * 24f
                val dTop = 152f + mouthOpen * 4f
                p.moveTo(107f, 152f)
                p.quadraticTo(120f, dLow, 133f, 152f)
                p.quadraticTo(120f, dTop, 107f, 152f)
                p.close()
                drawPath(p, color = palette.face)
                drawPath(p, color = palette.face, style = faceStroke48)
            } else {
                p.moveTo(107f, 152f)
                p.quadraticTo(120f, 160f, 133f, 152f)
                drawPath(p, color = palette.face, style = faceStroke48)
            }
        }
    }
}

private fun DrawScope.drawShakeVibrationArcs(color: Color) {
    val arcColor = color.copy(alpha = 0.28f)
    val st = Stroke(width = 3.2f, cap = StrokeCap.Round)
    // Left and right vibration lines (🫨 style)
    drawArc(
        color = arcColor,
        startAngle = 148f,
        sweepAngle = 64f,
        useCenter = false,
        topLeft = Offset(26f, 84f),
        size = Size(28f, 68f),
        style = st
    )
    drawArc(
        color = arcColor,
        startAngle = 152f,
        sweepAngle = 56f,
        useCenter = false,
        topLeft = Offset(16f, 92f),
        size = Size(24f, 52f),
        style = st
    )
    drawArc(
        color = arcColor,
        startAngle = -32f,
        sweepAngle = 64f,
        useCenter = false,
        topLeft = Offset(186f, 84f),
        size = Size(28f, 68f),
        style = st
    )
    drawArc(
        color = arcColor,
        startAngle = -28f,
        sweepAngle = 56f,
        useCenter = false,
        topLeft = Offset(200f, 92f),
        size = Size(24f, 52f),
        style = st
    )
}

private fun DrawScope.drawFootball(
    pose: RenderPose,
    palette: BuffyPalette,
    paths: BuffySvgPaths,
    ballBrush: Brush,
    ballStroke: Stroke,
    ballSeamStroke: Stroke
) {
    withTransform({
        translate(pose.ballX, pose.ballY)
        scale(pose.ballScaleX, pose.ballScaleY, pivot = Offset.Zero)
    }) {
        drawCircle(brush = ballBrush, radius = 19f, center = Offset.Zero)
        drawCircle(color = palette.ballStroke, radius = 19f, center = Offset.Zero, style = ballStroke)

        clipPath(paths.ballClip) {
            withTransform({ rotate(pose.ballRotDeg, pivot = Offset.Zero) }) {
                drawPath(paths.ballPentagon, color = palette.ballStroke)
                drawPath(paths.ballSeams, color = palette.ballStroke, style = ballSeamStroke)
                drawPath(paths.ballPatchTop, color = palette.ballStroke)
                drawPath(paths.ballPatchUR, color = palette.ballStroke)
                drawPath(paths.ballPatchUL, color = palette.ballStroke)
                drawPath(paths.ballPatchLR, color = palette.ballStroke)
                drawPath(paths.ballPatchLL, color = palette.ballStroke)
            }
        }

        withTransform({ rotate(-28f, pivot = Offset(-6f, -7f)) }) {
            drawOval(
                color = Color.White.copy(alpha = 0.55f),
                topLeft = Offset(-6f - 5.5f, -7f - 3.2f),
                size = Size(11f, 6.4f)
            )
        }
    }
}

private fun DrawScope.drawVoiceSideIndicator(
    cx: Float,
    cy: Float,
    tick: Long,
    level: Float,
    color: Color,
    isInput: Boolean
) {
    val lvl = level.coerceIn(0f, 1f)
    val centerY = cy - 10f
    val t = (tick % 10000L) * 0.14f
    val rawPhase = (tick % 75L) / 75f
    val phase = if (isInput) (1f - rawPhase) else rawPhase

    val barCount = 4
    val barWidth = 4.6f
    val gap = 3.8f
    val innerOffset = 88f

    for (side in intArrayOf(-1, 1)) {
        for (i in 0 until barCount) {
            val profile = when (i) {
                0 -> 1.0f
                1 -> 0.85f
                2 -> 0.65f
                else -> 0.45f
            }
            val wavePhase = if (isInput) (t + i * 0.95f) else (t - i * 0.95f)
            val wave = 0.56f + 0.44f * sin(wavePhase)
            val activity = (if (isInput) 0.20f else 0.16f) + lvl * 0.82f
            val h = 8f + 38f * activity * profile * wave
            val xCenter = cx + side * (innerOffset + i * (barWidth + gap) + barWidth * 0.5f)
            val barAlpha = (0.48f + lvl * 0.46f).coerceIn(0.35f, 0.95f)
            drawRoundRect(
                color = color.copy(alpha = barAlpha),
                topLeft = Offset(xCenter - barWidth * 0.5f, centerY - h * 0.5f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
            )
        }

        val arcRadius = 30f + phase * 5.5f + lvl * 4f
        val arcCx = cx + side * 90f
        val arcAlpha = (1f - rawPhase) * (0.28f + lvl * 0.55f)
        drawArc(
            color = color.copy(alpha = arcAlpha.coerceIn(0f, 0.85f)),
            startAngle = if (side > 0) -36f else 144f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(arcCx - arcRadius, centerY - arcRadius),
            size = Size(arcRadius * 2f, arcRadius * 2f),
            style = Stroke(width = 2.5f + lvl * 1.4f, cap = StrokeCap.Round)
        )
    }
}
