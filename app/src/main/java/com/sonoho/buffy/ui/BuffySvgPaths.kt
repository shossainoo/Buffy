package com.sonoho.buffy.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import com.sonoho.buffy.sim.Constants

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Parses all SVG vector paths from Buffy.html once via PathParser so geometry
 * is bit-for-bit identical to the HTML SVG rig.
 */
class BuffySvgPaths {
    val tail: Path = parse(Constants.PATH_TAIL)
    val eyeHappy: Path = parse(Constants.PATH_EYE_HAPPY)
    val eyeSleep: Path = parse(Constants.PATH_EYE_SLEEP)
    val eyeBlink: Path = parse(Constants.PATH_EYE_BLINK)
    val eyeDizzySpiral: Path = buildDizzySpiralPath()
    val mouthSmile: Path = parse(Constants.PATH_MOUTH_SMILE)
    val mouthOpenO: Path = parse(Constants.PATH_MOUTH_OPEN_O)
    val mouthSleepZ: Path = parse(Constants.PATH_MOUTH_SLEEP_Z)
    val mouthDizzyWavy: Path = parse(Constants.PATH_MOUTH_DIZZY_WAVY)

    val ribbonTailL: Path = parse(Constants.PATH_RIBBON_TAIL_L)
    val ribbonTailR: Path = parse(Constants.PATH_RIBBON_TAIL_R)
    val ribbonLoopL: Path = parse(Constants.PATH_RIBBON_LOOP_L)
    val ribbonLoopR: Path = parse(Constants.PATH_RIBBON_LOOP_R)

    val ballPentagon: Path = parse(Constants.PATH_BALL_PENTAGON)
    val ballSeams: Path = parse(Constants.PATH_BALL_SEAMS)
    val ballPatchTop: Path = parse(Constants.PATH_BALL_PATCH_TOP)
    val ballPatchUR: Path = parse(Constants.PATH_BALL_PATCH_UR)
    val ballPatchUL: Path = parse(Constants.PATH_BALL_PATCH_UL)
    val ballPatchLR: Path = parse(Constants.PATH_BALL_PATCH_LR)
    val ballPatchLL: Path = parse(Constants.PATH_BALL_PATCH_LL)

    val bodyClip: Path = Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(48f, 60f, 192f, 208f),
                cornerRadius = CornerRadius(40f, 40f)
            )
        )
    }

    val ballClip: Path = Path().apply {
        addOval(Rect(-18.5f, -18.5f, 18.5f, 18.5f))
    }

    // Reusable path for real-time lip-sync mouth deformation (zero per-frame allocations)
    val syncMouthScratch: Path = Path()

    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

    private fun buildDizzySpiralPath(): Path = Path().apply {
        val turns = 2.35f
        val maxTheta = turns * 2f * PI.toFloat()
        val maxRadius = 11.5f
        val steps = 52
        moveTo(0f, 0f)
        for (i in 1..steps) {
            val frac = i.toFloat() / steps
            val theta = frac * maxTheta
            val r = maxRadius * frac
            lineTo(r * cos(theta), r * sin(theta))
        }
    }
}
