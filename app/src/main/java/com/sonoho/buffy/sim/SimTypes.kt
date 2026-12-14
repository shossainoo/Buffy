package com.sonoho.buffy.sim

import kotlin.math.exp

enum class Mode {
    IDLE,
    CROUCH,
    AIR,
    DANCE,
    WAVE,
    SLEEP,
    LISTEN,
    TALK,
    TUMBLE,
    CONFUSED,
    HELD,
    CRASH
}

enum class TumblePhase {
    NONE,
    DELAY,
    FALL,
    REST,
    RECOVER
}

enum class EyeVariant {
    OPEN,
    HAPPY,
    SLEEP,
    BLINK,
    DIZZY_SPIRAL,
    CRASH_X
}

enum class MouthShape {
    SMILE,
    OPEN_O,
    SLEEP_Z,
    SYNC,
    DIZZY_WAVY
}

enum class SensorOrientationState {
    PORTRAIT,
    LAND_RIGHT,
    LAND_LEFT
}

enum class ScreenOrientationMode {
    PORTRAIT,
    LANDSCAPE
}

enum class SfxWave {
    SINE,
    TRIANGLE
}

/**
 * Pure Kotlin harmonic damped spring matching Buffy.html's K(v) / stepS().
 */
class Spring(var v: Float, var vel: Float = 0f) {
    fun step(target: Float, k: Float, d: Float, dt: Float): Float {
        vel += (target - v) * k * dt
        vel *= exp((-d * dt).toDouble()).toFloat()
        v += vel * dt
        return v
    }

    fun reset(value: Float) {
        v = value
        vel = 0f
    }
}

interface BuffySprings {
    val sx: Spring
    val sy: Spring
    val rot: Spring
    val al: Spring
    val ar: Spring
    val kickL: Spring
    val kickR: Spring
}

class Springs1 : BuffySprings {
    override val sx = Spring(1f)
    override val sy = Spring(1f)
    override val rot = Spring(0f)
    override val al = Spring(0f)
    override val ar = Spring(0f)
    val spread = Spring(0f)
    val sh = Spring(1f)
    override val kickL = Spring(0f)
    override val kickR = Spring(0f)
    val mouth = Spring(0f)
}

class Springs2 : BuffySprings {
    override val sx = Spring(1f)
    override val sy = Spring(1f)
    override val rot = Spring(0f)
    override val al = Spring(0f)
    override val ar = Spring(0f)
    override val kickL = Spring(0f)
    override val kickR = Spring(0f)
    val bow = Spring(0f)
}

class PoseTargets {
    var y = 0f
    var sx = 1f
    var sy = 1f
    var rot = 0f
    var aL = 6f
    var aR = 6f
    var spread = 0f
    var sh = 1f
    var kickL = 0f
    var kickR = 0f
    var face = EyeVariant.OPEN
    var mouth = MouthShape.SMILE
    var cheek = 0.35f
    var tail = 0f

    fun reset() {
        y = 0f
        sx = 1f
        sy = 1f
        rot = 0f
        aL = 6f
        aR = 6f
        spread = 0f
        sh = 1f
        kickL = 0f
        kickR = 0f
        face = EyeVariant.OPEN
        mouth = MouthShape.SMILE
        cheek = 0.35f
        tail = 0f
    }
}

data class Bounds(
    val left: Float = -80f,
    val right: Float = 320f,
    val top: Float = -120f,
    val buffyCeilY: Float = -140f
)

class BallDragState {
    var active = false
    var pointerId = -1L
    var x0 = 0f
    var y0 = 0f
    var lx = 0f
    var ly = 0f
    var ltMs = 0.0
    var t0Ms = 0.0
    var vx = 0f
    var vy = 0f
    var moved = false

    fun clear() {
        active = false
        pointerId = -1L
        moved = false
    }
}

class BallState {
    var active = false
    var x = 120f
    var y = 20f
    var vx = 0f
    var vy = 0f
    var ang = 0f
    var av = 0f
    var cd = 0f
    var autoT = 0f
    var passReady = false
    var lastKicker = 0
    val sq = Spring(0f)
    val drag = BallDragState()
}

class Buffy2State {
    var active = false
    var x = 0f
    var vx = 0f
    var y = 0f
    var vy = 0f
    var kickT = 0f
    var kickSide = 1
    var kickPow = 1f
    var cd = 0f
    var boostT = 0f
    var lx = 0f
    var ly = 0f
    var bl = 0.0
    var nb = 2.6
    var blink = false
    var eye = EyeVariant.OPEN
    var mouth = MouthShape.SMILE
    var tumbleAng = 0f
    var tumbleAv = 0f

    // Hold-fly, crash, and dizzy states for Dual mode
    var held = false
    var holdPointerId = -1L
    var holdOffsetX = 0f
    var holdOffsetY = 0f
    var holdLiftY = 0f
    var holdTargetX = 0f
    var holdTargetY = 0f
    var holdLastMs = 0.0
    var holdVx = 0f
    var holdVy = 0f
    var holdPeakY = 0f
    var crashArmed = false
    var crashT = 0f
    var crashDir = 1
    var confusedT = 0f
    var shakeJitterX = 0f
    var shakeJitterY = 0f
}

/**
 * Pre-allocated floating emoji particle slot to keep zero allocations per frame.
 */
class ParticleSlot {
    var active = false
    var emoji = ""
    var xSvg = 120f
    var yPct = 0.15f
    var dxPx = 0f
    var age = 0f
    var duration = 1.15f
}

/**
 * Snapshot of render values updated inside simulation step without allocations.
 */
class RenderPose {
    var bx = 0f
    var by = 0f
    var rotDeg = 0f
    var tumbleDeg = 0f
    var sx = 1f
    var sy = 1f
    var armLDeg = 0f
    var armRDeg = 0f
    var footLOffsetX = 0f
    var footLOffsetY = 0f
    var footROffsetX = 0f
    var footROffsetY = 0f
    var shadowScale = 1f
    var shadowOpacity = 0.95f
    var cheekAlpha = 0.35f
    var tailDeg = 0f
    var pupilX = 0f
    var pupilY = 0f
    var eye = EyeVariant.OPEN
    var mouth = MouthShape.SMILE
    var mouthOpen = 0f
    var dizzySpinDeg = 0f
    var shakeJitterX = 0f
    var shakeJitterY = 0f
    var shakeActive = false

    // Buffy 2
    var b2Active = false
    var b2x = 0f
    var b2y = 0f
    var b2RotDeg = 0f
    var b2TumbleDeg = 0f
    var b2sx = 1f
    var b2sy = 1f
    var b2ArmLDeg = 0f
    var b2ArmRDeg = 0f
    var b2FootLOffsetX = 0f
    var b2FootLOffsetY = 0f
    var b2FootROffsetX = 0f
    var b2FootROffsetY = 0f
    var b2BowDeg = 0f
    var b2TailDeg = 0f
    var b2ShadowScale = 1f
    var b2ShadowOpacity = 0.95f
    var b2PupilX = 0f
    var b2PupilY = 0f
    var b2Blink = false
    var b2Eye = EyeVariant.OPEN
    var b2Mouth = MouthShape.SMILE
    var b2ShakeJitterX = 0f
    var b2ShakeJitterY = 0f
    var b2ShakeActive = false

    // Ball
    var ballActive = false
    var ballX = 120f
    var ballY = 20f
    var ballScaleX = 1f
    var ballScaleY = 1f
    var ballRotDeg = 0f
    var ballShadowScale = 1f
    var ballShadowOpacity = 0.95f
}

interface SimSoundBridge {
    fun playBeep(f0: Float, f1: Float, durSec: Float, wave: SfxWave = SfxWave.SINE, vol: Float = 0.1f)
    fun playKick(power: Float)
    fun playBounce(speed: Float)
}

interface SimUiBridge {
    fun onSay(text: String, durationMs: Long = 4000L)
    fun onSleepChanged(asleep: Boolean)
    fun onFootballChanged(active: Boolean)
    fun onDualChanged(active: Boolean)
    fun onStopVoiceRequested()
}
