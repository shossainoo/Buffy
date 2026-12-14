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
    var wrapSizePx: Float = 60f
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
            // Audio listening / speaking stage aura & wave bars behind/above Buffy
            if (mode == Mode.LISTEN) {
                drawListeningIndicator(
                    cx = Constants.BUFFY_CENTER_X + pose.bx,
                    cy = Constants.BUFFY_CENTER_Y + pose.by,
                    tick = unusedTick,
                    micLevel = listenLevel,
                    ringColor = palette.listeningRed
                )
            } else if (mode == Mode.TALK) {
                drawSpeakingIndicator(
                    cx = Constants.BUFFY_CENTER_X + pose.bx,
                    cy = Constants.BUFFY_CENTER_Y + pose.by,
                    tick = unusedTick,
                    voiceAmp = talkLevel,
                    ringColor = palette.body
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
    bandHiBrush: Brush,
    bodyShadeBrush: Brush
) {
    withTransform({
        translate(pose.bx, pose.by)
        rotate(pose.rotDeg, pivot = Offset(120f, 222f))
        rotate(pose.tumbleDeg, pivot = Offset(120f, 140f))
        scale(pose.sx, pose.sy, pivot = Offset(120f, 222f))
    }) {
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

        // Eyes
        when (pose.eye) {
            EyeVariant.HAPPY -> drawPath(paths.eyeHappy, color = palette.face, style = faceStroke55)
            EyeVariant.SLEEP -> drawPath(paths.eyeSleep, color = palette.face, style = faceStroke55)
            EyeVariant.BLINK -> drawPath(paths.eyeBlink, color = palette.face, style = faceStroke48)
            EyeVariant.OPEN -> {
                withTransform({ translate(pose.pupilX, pose.pupilY) }) {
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

        // Mouth
        when (pose.mouth) {
            MouthShape.SMILE -> drawPath(paths.mouthSmile, color = palette.face, style = faceStroke48)
            MouthShape.SLEEP_Z -> drawPath(paths.mouthSleepZ, color = palette.face, style = faceStroke48)
            MouthShape.OPEN_O -> {
                drawPath(paths.mouthOpenO, color = palette.face)
                drawPath(paths.mouthOpenO, color = palette.face, style = faceStroke48)
            }
            MouthShape.SYNC -> {
                val p = paths.syncMouthScratch
                p.reset()
                if (pose.mouthOpen > 0.08f) {
                    val dLow = 152f + pose.mouthOpen * 24f
                    val dTop = 152f + pose.mouthOpen * 4f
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
    ribbonStroke: Stroke,
    bandHiBrush: Brush,
    bodyShadeBrush: Brush
) {
    withTransform({
        translate(pose.b2x, pose.b2y)
        rotate(pose.b2RotDeg, pivot = Offset(120f, 222f))
        rotate(pose.b2TumbleDeg, pivot = Offset(120f, 140f))
        scale(pose.b2sx, pose.b2sy, pivot = Offset(120f, 222f))
    }) {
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

        // Eyes
        if (pose.b2Blink) {
            drawPath(paths.eyeBlink, color = palette.face, style = faceStroke48)
        } else {
            withTransform({ translate(pose.b2PupilX, pose.b2PupilY) }) {
                drawOval(color = palette.face, topLeft = Offset(80f - 7.5f, 138f - 9.5f), size = Size(15f, 19f))
                drawCircle(color = Color.White, radius = 2.7f, center = Offset(83f, 134.5f))
                drawOval(color = palette.face, topLeft = Offset(160f - 7.5f, 138f - 9.5f), size = Size(15f, 19f))
                drawCircle(color = Color.White, radius = 2.7f, center = Offset(163f, 134.5f))
            }
        }

        // Mouth
        if (pose.b2Mouth == MouthShape.OPEN_O) {
            drawPath(paths.mouthOpenO, color = palette.face)
            drawPath(paths.mouthOpenO, color = palette.face, style = faceStroke48)
        } else {
            drawPath(paths.mouthSmile, color = palette.face, style = faceStroke48)
        }

        // Hands
        withTransform({ rotate(pose.b2ArmLDeg, pivot = Offset(54f, 150f)) }) {
            drawOval(color = palette.b2Hand, topLeft = Offset(44f - 10.5f, 166f - 12.5f), size = Size(21f, 25f))
        }
        withTransform({ rotate(pose.b2ArmRDeg, pivot = Offset(186f, 150f)) }) {
            drawOval(color = palette.b2Hand, topLeft = Offset(196f - 10.5f, 166f - 12.5f), size = Size(21f, 25f))
        }
    }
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

private fun DrawScope.drawListeningIndicator(
    cx: Float,
    cy: Float,
    tick: Long,
    micLevel: Float,
    ringColor: Color
) {
    val phase = ((tick % 120L) / 120f)
    val level = micLevel.coerceIn(0f, 1f)
    for (ringIdx in 0..1) {
        val p = (phase + ringIdx * 0.5f) % 1f
        val radius = 84f + p * 34f + level * 18f
        val alpha = (1f - p) * (0.28f + level * 0.42f)
        drawCircle(
            color = ringColor.copy(alpha = alpha.coerceIn(0f, 0.75f)),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 2.6f + level * 2.4f)
        )
    }

    // 5 animated sound-input bars floating cleanly above Buffy
    val barCount = 5
    val barWidth = 5.5f
    val gap = 5.5f
    val totalW = barCount * barWidth + (barCount - 1) * gap
    val startX = cx - totalW * 0.5f
    val baseY = cy - 92f
    val t = (tick % 10000L) * 0.13f
    for (i in 0 until barCount) {
        val distCenter = kotlin.math.abs(i - 2)
        val centerWeight = 1f - distCenter * 0.18f
        val wave = 0.55f + 0.45f * sin(t + i * 1.15f)
        val amp = (0.18f + level * 0.82f) * centerWeight * wave
        val h = 7f + amp * 22f
        val x = startX + i * (barWidth + gap)
        drawRoundRect(
            color = ringColor.copy(alpha = (0.55f + level * 0.4f).coerceIn(0f, 0.95f)),
            topLeft = Offset(x, baseY - h * 0.5f),
            size = Size(barWidth, h),
            cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
        )
    }
}

private fun DrawScope.drawSpeakingIndicator(
    cx: Float,
    cy: Float,
    tick: Long,
    voiceAmp: Float,
    ringColor: Color
) {
    val level = voiceAmp.coerceIn(0f, 1f)
    val phase = ((tick % 90L) / 90f)
    val radius = 84f + phase * 26f + level * 14f
    val alpha = (1f - phase) * (0.22f + level * 0.35f)
    drawCircle(
        color = ringColor.copy(alpha = alpha.coerceIn(0f, 0.7f)),
        radius = radius,
        center = Offset(cx, cy),
        style = Stroke(width = 2.4f + level * 2f)
    )
}
