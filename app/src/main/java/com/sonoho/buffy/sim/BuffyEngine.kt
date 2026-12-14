package com.sonoho.buffy.sim

import com.sonoho.buffy.sim.Constants.AUDIO_FRAME_MS
import com.sonoho.buffy.sim.Constants.AUTO_SLEEP_SEC
import com.sonoho.buffy.sim.Constants.BALL_G
import com.sonoho.buffy.sim.Constants.BALL_QUAD_AIR_DRAG
import com.sonoho.buffy.sim.Constants.BALL_RESTITUTION_BUFFY
import com.sonoho.buffy.sim.Constants.BALL_RESTITUTION_CEIL
import com.sonoho.buffy.sim.Constants.BALL_RESTITUTION_FLOOR
import com.sonoho.buffy.sim.Constants.BALL_RESTITUTION_WALL
import com.sonoho.buffy.sim.Constants.BALL_STEP_PCT
import com.sonoho.buffy.sim.Constants.BALL_SURFACE_FRICTION
import com.sonoho.buffy.sim.Constants.BASE_BR
import com.sonoho.buffy.sim.Constants.BUFFY_BODY_CORNER_RADIUS
import com.sonoho.buffy.sim.Constants.BUFFY_CENTER_X
import com.sonoho.buffy.sim.Constants.BUFFY_CENTER_Y
import com.sonoho.buffy.sim.Constants.BUFFY_CORE_HALF_H
import com.sonoho.buffy.sim.Constants.BUFFY_CORE_HALF_W
import com.sonoho.buffy.sim.Constants.BUFFY_MASS_RATIO_BASE
import com.sonoho.buffy.sim.Constants.BUFFY_MIN_SEP_Y
import com.sonoho.buffy.sim.Constants.BUFFY_STEP_PX
import com.sonoho.buffy.sim.Constants.DEFAULT_BALL_PCT
import com.sonoho.buffy.sim.Constants.DEFAULT_BUFFY_PX
import com.sonoho.buffy.sim.Constants.DROP_HURT_RATIO
import com.sonoho.buffy.sim.Constants.DROP_HURT_SPEED
import com.sonoho.buffy.sim.Constants.DROP_SAFE_RATIO
import com.sonoho.buffy.sim.Constants.FLOOR_Y
import com.sonoho.buffy.sim.Constants.G
import com.sonoho.buffy.sim.Constants.IDLE_MESSAGES
import com.sonoho.buffy.sim.Constants.KICK_MESSAGES
import com.sonoho.buffy.sim.Constants.MAX_BALL_PCT
import com.sonoho.buffy.sim.Constants.MAX_BUFFY_PX
import com.sonoho.buffy.sim.Constants.MAX_DT
import com.sonoho.buffy.sim.Constants.MIN_BALL_PCT
import com.sonoho.buffy.sim.Constants.MIN_BUFFY_PX
import com.sonoho.buffy.sim.Constants.MSG_CONFUSED
import com.sonoho.buffy.sim.Constants.MSG_CRASH
import com.sonoho.buffy.sim.Constants.MSG_DANCE
import com.sonoho.buffy.sim.Constants.MSG_DUAL_BUMP
import com.sonoho.buffy.sim.Constants.MSG_DUAL_END
import com.sonoho.buffy.sim.Constants.MSG_DUAL_START
import com.sonoho.buffy.sim.Constants.MSG_FLYING
import com.sonoho.buffy.sim.Constants.MSG_FOOTBALL_END
import com.sonoho.buffy.sim.Constants.MSG_FOOTBALL_IDLE
import com.sonoho.buffy.sim.Constants.MSG_FOOTBALL_START
import com.sonoho.buffy.sim.Constants.MSG_HARD_SHOT
import com.sonoho.buffy.sim.Constants.MSG_JUMP
import com.sonoho.buffy.sim.Constants.MSG_MUTE_OFF
import com.sonoho.buffy.sim.Constants.MSG_MUTE_ON
import com.sonoho.buffy.sim.Constants.MSG_SLEEP_AUTO
import com.sonoho.buffy.sim.Constants.MSG_SLEEP_DEFAULT
import com.sonoho.buffy.sim.Constants.MSG_SLEEP_RESUME
import com.sonoho.buffy.sim.Constants.MSG_SOFT_PASS
import com.sonoho.buffy.sim.Constants.MSG_TUMBLE_LAND
import com.sonoho.buffy.sim.Constants.MSG_TUMBLE_RECOVER
import com.sonoho.buffy.sim.Constants.MSG_TUMBLE_UPRIGHT
import com.sonoho.buffy.sim.Constants.MSG_WAKE
import com.sonoho.buffy.sim.Constants.MSG_WAVE
import com.sonoho.buffy.sim.Constants.PHYSICS_SUBSTEPS
import com.sonoho.buffy.sim.Constants.POKE_MESSAGES
import com.sonoho.buffy.sim.Constants.RAD_TO_DEG
import com.sonoho.buffy.sim.Constants.SENSOR_COOLDOWN_SEC
import com.sonoho.buffy.sim.Constants.SHAKE_COOLDOWN_MS
import com.sonoho.buffy.sim.Constants.SHAKE_THRESHOLD_MS2
import com.sonoho.buffy.sim.Constants.SPRING_D_BALL_SQ
import com.sonoho.buffy.sim.Constants.SPRING_D_BOW
import com.sonoho.buffy.sim.Constants.SPRING_D_KICK
import com.sonoho.buffy.sim.Constants.SPRING_D_MAIN
import com.sonoho.buffy.sim.Constants.SPRING_D_MOUTH_IDLE
import com.sonoho.buffy.sim.Constants.SPRING_D_MOUTH_TALK
import com.sonoho.buffy.sim.Constants.SPRING_K_BALL_SQ
import com.sonoho.buffy.sim.Constants.SPRING_K_BOW
import com.sonoho.buffy.sim.Constants.SPRING_K_KICK
import com.sonoho.buffy.sim.Constants.SPRING_K_MOUTH_IDLE
import com.sonoho.buffy.sim.Constants.SPRING_K_MOUTH_TALK
import com.sonoho.buffy.sim.Constants.SPRING_K_NORMAL
import com.sonoho.buffy.sim.Constants.SPRING_K_REDUCED
import com.sonoho.buffy.sim.Constants.SYLLABLE_PULSE_MIN_GAP_SEC
import com.sonoho.buffy.sim.Constants.SYLLABLE_PULSE_THRESH
import com.sonoho.buffy.sim.Constants.TILT_HIGH_DEG
import com.sonoho.buffy.sim.Constants.TILT_HOLD_SEC
import com.sonoho.buffy.sim.Constants.TILT_LOW_DEG
import com.sonoho.buffy.sim.Constants.TILT_NORM_MAX_DEG
import com.sonoho.buffy.sim.Constants.VOCAL_HOP_PROB
import com.sonoho.buffy.sim.Constants.VOCAL_HOP_THRESH
import com.sonoho.buffy.sim.Constants.VOCAL_HOP_VY
import com.sonoho.buffy.sim.Constants.VOICE_MUTED_ANIM_SEC
import com.sonoho.buffy.sim.Constants.V_NORMAL
import com.sonoho.buffy.sim.Constants.V_REDUCED
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure Kotlin 2D simulation and animation engine ported verbatim from Buffy.html.
 * Designed for zero per-frame heap allocations.
 */
class BuffyEngine(
    private val soundBridge: SimSoundBridge? = null,
    private val uiBridge: SimUiBridge? = null,
    private val random: Random = Random.Default
) {
    var reducedMotion: Boolean = false
    var muted: Boolean = false

    var curBuffyPx: Int = DEFAULT_BUFFY_PX
        private set
    var curBallPct: Int = DEFAULT_BALL_PCT
        private set
    var ballScale: Float = 1f
        private set
    var ballRadius: Float = BASE_BR
        private set
    var ballFloorY: Float = FLOOR_Y - BASE_BR
        private set

    var mode: Mode = Mode.IDLE
        private set
    var mt: Float = 0f
        private set
    var hops: Int = 0
        private set
    var hopHeightMult: Float = 1f
        private set

    var bxBuffy: Float = 0f
        private set
    var vxBuffy: Float = 0f
        private set
    var y: Float = 0f
        private set
    var vy: Float = 0f
        private set
    private var hitCeil: Boolean = false
    private var kickT: Float = 0f
    private var kickSide: Int = 1
    private var kickPow: Float = 1f

    private var tumbleAng: Float = 0f
    private var tumbleAv: Float = 0f
    private var tumbleDir: Int = 1
    private var tumblePhase: TumblePhase = TumblePhase.NONE
    private var tumbleT: Float = 0f
    private var tumbleBumped: Boolean = false
    private var prevMode: Mode = Mode.IDLE

    // Hold-fly, floor crash, and phone-shake confused state
    private var holdPointerId: Long = -1L
    private var holdOffsetX: Float = 0f
    private var holdOffsetY: Float = 0f
    private var holdLiftY: Float = 0f
    private var holdTargetX: Float = 0f
    private var holdTargetY: Float = 0f
    private var holdLastMs: Double = 0.0
    private var holdVx: Float = 0f
    private var holdVy: Float = 0f
    private var holdPeakY: Float = 0f
    private var crashArmed: Boolean = false
    private var crashT: Float = 0f
    private var crashDir: Int = 1
    private var confusedT: Float = 0f
    private var shakeEnergy: Float = 0f
    private var lastShakeAx: Float = 0f
    private var lastShakeAy: Float = 0f
    private var lastConfusedTriggerSec: Double = -10.0

    private var seenSec: Double = -9.0
    var lastTouchSec: Double = 0.0
        private set
    private var bl: Double = 0.0
    private var nb: Double = 2.0
    private var na: Double = 6.0
    private var nz: Double = 0.0
    private var ng: Double = 0.0

    private var tx: Float = 0f
    private var ty: Float = 0f
    private var lx: Float = 0f
    private var ly: Float = 0f

    private var boost1T: Float = 0f
    private var bumpCd: Float = 0f
    private var lastBounceSfxSec: Double = -1.0

    // Voice visual driving state (fed by BuffyVoice or muted timer)
    var micLevel: Float = 0f
    var voiceAmp: Float = 0f
    private var externalVoiceAmp: Float = 0f
    private var mutedTalkEndSec: Double = 0.0
    private var lastSylPulseSec: Double = 0.0

    // Sensor state
    var sensorLive: Boolean = false
    var sensorState: SensorOrientationState = SensorOrientationState.PORTRAIT
        private set
    var sensorTiltNorm: Float = 0f
        private set
    var sensorGravityX: Float = 0f
        private set
    var sensorGravityY: Float = 1f
        private set
    var sensorAngVelZ: Float = 0f
        private set
    var lastSensorTriggerSec: Double = -10.0
    private var lastShakeHopSec: Double = -10.0
    private var lastLinearAccelSec: Double = -1.0
    private var pendingTiltState: SensorOrientationState? = null
    private var pendingTiltStartSec: Double = -1.0

    fun isVoiceModeActive(): Boolean = mode == Mode.LISTEN || mode == Mode.TALK

    fun clearPendingTilt() {
        pendingTiltState = null
        pendingTiltStartSec = -1.0
    }

    var bounds: Bounds = Bounds()

    val pt = PoseTargets()
    val sp = Springs1()
    val sp2 = Springs2()
    val ball = BallState()
    val b2 = Buffy2State()
    val pose = RenderPose()

    // Fixed-size pool of 32 floating emoji particles to avoid per-frame allocations
    val particles: Array<ParticleSlot> = Array(32) { ParticleSlot() }
    private var nextParticleIdx = 0

    private var currentNowSec: Double = 0.0
    private var initializedClock: Boolean = false

    private val jumpVelocity: Float
        get() = if (reducedMotion) V_REDUCED else V_NORMAL

    private val mainSpringK: Float
        get() = if (reducedMotion) SPRING_K_REDUCED else SPRING_K_NORMAL

    fun initClock(nowSec: Double) {
        if (!initializedClock) {
            initializedClock = true
            currentNowSec = nowSec
            lastTouchSec = nowSec
            na = nowSec + 6.0
            nb = nowSec + 2.0
            b2.nb = nowSec + 2.6
        }
    }

    fun touchActivity(nowSec: Double = currentNowSec) {
        lastTouchSec = nowSec
    }

    fun applySizes(buffyPx: Int, ballPct: Int) {
        val steppedBuffy = MIN_BUFFY_PX + (((buffyPx - MIN_BUFFY_PX) + BUFFY_STEP_PX / 2) / BUFFY_STEP_PX) * BUFFY_STEP_PX
        val steppedBall = MIN_BALL_PCT + (((ballPct - MIN_BALL_PCT) + BALL_STEP_PCT / 2) / BALL_STEP_PCT) * BALL_STEP_PCT
        curBuffyPx = clampInt(steppedBuffy, MIN_BUFFY_PX, MAX_BUFFY_PX)
        curBallPct = clampInt(steppedBall, MIN_BALL_PCT, MAX_BALL_PCT)
        ballScale = curBallPct / 100f
        ballRadius = BASE_BR * ballScale
        ballFloorY = FLOOR_Y - ballRadius
        if (ball.active && ball.y > ballFloorY) {
            ball.y = ballFloorY
        }
    }

    fun toggleMute(): Boolean {
        touchActivity()
        muted = !muted
        if (!muted) {
            soundBridge?.playBeep(880f, 1320f, 0.12f, SfxWave.TRIANGLE, 0.06f)
        }
        uiBridge?.onSay(if (muted) MSG_MUTE_OFF else MSG_MUTE_ON, 2200L)
        return muted
    }

    fun enterSleep(msg: String = MSG_SLEEP_DEFAULT) {
        if (mode == Mode.SLEEP) return
        uiBridge?.onStopVoiceRequested()
        holdPointerId = -1L
        crashArmed = false
        crashT = 0f
        confusedT = 0f
        tumbleAng = 0f
        mode = Mode.SLEEP
        ball.autoT = 0f
        mt = 0f
        nz = currentNowSec + 0.8
        uiBridge?.onSleepChanged(true)
        uiBridge?.onSay(msg, 5000L)
    }

    fun wake() {
        if (mode == Mode.SLEEP) {
            mode = Mode.IDLE
            mt = 0f
            touchActivity()
            uiBridge?.onSleepChanged(false)
            uiBridge?.onSay(MSG_WAKE, 4000L)
        }
    }

    fun jump(hopCount: Int = 1, heightMult: Float = 1f) {
        if (mode == Mode.TUMBLE || mode == Mode.HELD) return
        if (mode == Mode.CRASH || mode == Mode.CONFUSED) {
            tumbleAng = 0f
            crashT = 0f
            confusedT = 0f
            crashArmed = false
        }
        if (mode == Mode.SLEEP) wake()
        hopHeightMult = heightMult
        hops = hopCount
        hitCeil = false
        if (mode == Mode.AIR || y < -1f) {
            mode = Mode.AIR
            mt = 0f
            vy = -jumpVelocity * hopHeightMult
            soundBridge?.playBeep(260f, 520f, 0.15f, SfxWave.SINE, 0.05f)
            return
        }
        mode = Mode.CROUCH
        mt = 0f
    }

    fun act(action: String, fromUser: Boolean) {
        if (fromUser) touchActivity()
        if (mode == Mode.TUMBLE || mode == Mode.HELD) return
        if (mode == Mode.LISTEN || mode == Mode.TALK) {
            uiBridge?.onStopVoiceRequested()
        }
        if (mode == Mode.CRASH || mode == Mode.CONFUSED) {
            tumbleAng = 0f
            crashT = 0f
            confusedT = 0f
            crashArmed = false
        }
        when (action) {
            "jump" -> {
                jump(1, 1f)
                uiBridge?.onSay(MSG_JUMP, 4000L)
                return
            }
            "dance" -> {
                if (mode == Mode.AIR || mode == Mode.CROUCH) return
                wake()
                mode = Mode.DANCE
                mt = 0f
                vy = -(if (reducedMotion) 110f else 240f)
                sp.sy.vel += 0.14f
                sp.sx.vel -= 0.12f
                uiBridge?.onSay(MSG_DANCE, 4000L)
                pop("🎵", 4)
            }
            "wave" -> {
                if (mode == Mode.AIR || mode == Mode.CROUCH) return
                wake()
                mode = Mode.WAVE
                mt = 0f
                sp.sy.vel += 0.18f
                sp.sx.vel -= 0.14f
                uiBridge?.onSay(MSG_WAVE, 4000L)
            }
            "sleep" -> {
                if (mode == Mode.AIR || mode == Mode.CROUCH) return
                if (mode == Mode.SLEEP) wake() else enterSleep(MSG_SLEEP_DEFAULT)
            }
        }
    }

    fun toggleFootball() {
        touchActivity()
        ball.active = !ball.active
        ball.drag.clear()
        ball.sq.reset(0f)
        uiBridge?.onFootballChanged(ball.active)
        if (ball.active) {
            uiBridge?.onStopVoiceRequested()
            if (mode == Mode.SLEEP) wake()
            val b = bounds
            val sideOffset = if (random.nextFloat() < 0.5f) -75f else 75f
            ball.x = clamp(120f + sideOffset, b.left + ballRadius + 10f, b.right - ballRadius - 10f)
            ball.y = max(b.top + ballRadius + 8f, -20f)
            ball.vx = (if (ball.x < 120f) 1f else -1f) * (110f + random.nextFloat() * 70f)
            ball.vy = -60f
            ball.ang = 0f
            ball.av = ball.vx / ballRadius
            ball.cd = 0f
            ball.lastKicker = 0
            uiBridge?.onSay(MSG_FOOTBALL_START, 4000L)
            pop("⚽", 2, 50f)
            soundBridge?.playBeep(440f, 660f, 0.14f, SfxWave.TRIANGLE, 0.06f)
        } else {
            if (b2.active) setDual(false)
            ball.autoT = 0f
            ball.passReady = false
            uiBridge?.onSay(MSG_FOOTBALL_END, 4000L)
            soundBridge?.playBeep(420f, 260f, 0.12f, SfxWave.SINE, 0.04f)
        }
    }

    fun setDual(on: Boolean) {
        b2.active = on
        uiBridge?.onDualChanged(b2.active)
        if (b2.active) {
            val b = bounds
            val side = if (bxBuffy <= 0f) 1f else -1f
            b2.x = clamp(side * 95f, b.left + 74f - 120f, b.right - 74f - 120f)
            b2.vx = -side * 130f
            b2.y = -85f
            b2.vy = -140f
            b2.kickT = 0f
            b2.cd = 0f
            b2.boostT = 0.4f
            b2.tumbleAng = 0f
            b2.tumbleAv = 0f
            sp2.sy.vel += 0.18f
            sp2.sx.vel -= 0.15f
            uiBridge?.onSay(MSG_DUAL_START, 4000L)
            pop("🎀", 3, 50f, b2.x)
        } else {
            b2.tumbleAng = 0f
            b2.tumbleAv = 0f
            b2.kickT = 0f
            b2.boostT = 0f
            b2.held = false
            b2.holdPointerId = -1L
            b2.crashArmed = false
            b2.crashT = 0f
            b2.confusedT = 0f
            b2.shakeJitterX = 0f
            b2.shakeJitterY = 0f
        }
    }

    fun toggleDual() {
        if (!ball.active) return
        touchActivity()
        setDual(!b2.active)
        if (!b2.active) {
            uiBridge?.onSay(MSG_DUAL_END, 4000L)
            soundBridge?.playBeep(420f, 280f, 0.1f, SfxWave.SINE, 0.04f)
        }
    }

    fun tapBuffy() {
        touchActivity()
        seenSec = currentNowSec
        if (mode == Mode.LISTEN || mode == Mode.TALK) {
            uiBridge?.onStopVoiceRequested()
        }
        val wasSleep = mode == Mode.SLEEP
        if (mode == Mode.TUMBLE || mode == Mode.HELD) return
        if (mode == Mode.CRASH || mode == Mode.CONFUSED) {
            tumbleAng = 0f
            crashT = 0f
            confusedT = 0f
            crashArmed = false
            mode = Mode.IDLE
        }
        if (ball.active && !wasSleep) {
            val cx = 120f + bxBuffy
            val dist = hypot(ball.x - cx, ball.y - (160f + y))
            if (dist < 125f) {
                val b = bounds
                var dir = if (ball.x >= cx) 1 else -1
                if (ball.x < b.left + 72f) dir = 1
                else if (ball.x > b.right - 72f) dir = -1
                ball.vx = dir * (280f + random.nextFloat() * 150f)
                ball.vy = -480f - random.nextFloat() * 140f
                ball.av = (ball.vx / ballRadius) * 1.35f
                ball.passReady = true
                vxBuffy -= dir * 45f
                kickT = 0.24f
                kickSide = dir
                kickPow = 1f
                sp.sx.vel += 0.15f
                sp.sy.vel -= 0.13f
                soundBridge?.playKick(1f)
                pop("⚽", 2, 45f)
                uiBridge?.onSay(pick(KICK_MESSAGES), 2200L)
                return
            }
        }
        jump(1, 1f)
        pop(if (wasSleep) "✨" else "💗", 3)
        uiBridge?.onSay(if (wasSleep) MSG_WAKE else pick(POKE_MESSAGES), 4000L)
    }

    fun tapBuffy2() {
        touchActivity()
        if (mode == Mode.TUMBLE) return
        if (mode == Mode.SLEEP) wake()
        if (!b2.active || b2.held) return
        if (b2.crashT > 0f || b2.confusedT > 0f) {
            b2.tumbleAng = 0f
            b2.crashT = 0f
            b2.confusedT = 0f
            b2.crashArmed = false
        }
        if (ball.active && mode != Mode.SLEEP) {
            val c2x = BUFFY_CENTER_X + b2.x
            val dist = hypot(ball.x - c2x, ball.y - (160f + b2.y))
            if (dist < 125f) {
                val b = bounds
                var dir = if (ball.x >= c2x) 1 else -1
                if (ball.x < b.left + 72f) dir = 1
                else if (ball.x > b.right - 72f) dir = -1
                ball.vx = dir * (280f + random.nextFloat() * 150f)
                ball.vy = -480f - random.nextFloat() * 140f
                ball.av = (ball.vx / ballRadius) * 1.35f
                ball.passReady = true
                ball.lastKicker = 2
                b2.vx -= dir * 45f
                b2.kickT = 0.24f
                b2.kickSide = dir
                b2.kickPow = 1f
                sp2.sx.vel += 0.15f
                sp2.sy.vel -= 0.13f
                sp2.bow.vel -= dir * 10f
                soundBridge?.playKick(1f)
                pop("🎀", 2, 45f, b2.x)
                uiBridge?.onSay(pick(KICK_MESSAGES), 2200L)
                return
            }
        }
        if (b2.y >= -4f) {
            b2.y = 0f
            b2.vy = -jumpVelocity * 0.9f
            b2.boostT = 0.6f
            sp2.sy.vel += 0.16f
            sp2.sx.vel -= 0.14f
            sp2.bow.vel += 12f
            soundBridge?.playBeep(320f, 620f, 0.14f, SfxWave.SINE, 0.05f)
            pop("🎀", 2, 40f, b2.x)
        }
    }

    private fun buffyHorizontalLimits(): Pair<Float, Float> {
        val b = bounds
        return (b.left + 74f - 120f) to (b.right - 74f - 120f)
    }

    fun onBuffyHoldStart(pointerId: Long, svgX: Float, svgY: Float, nowMs: Double) {
        touchActivity()
        seenSec = currentNowSec
        if (mode == Mode.LISTEN || mode == Mode.TALK) {
            uiBridge?.onStopVoiceRequested()
        }
        if (mode == Mode.SLEEP) {
            mode = Mode.IDLE
            uiBridge?.onSleepChanged(false)
        }
        if (mode == Mode.TUMBLE) return
        crashArmed = false
        crashT = 0f
        confusedT = 0f
        tumbleAng = 0f
        tumbleAv = 0f
        hops = 0
        mode = Mode.HELD
        mt = 0f
        holdPointerId = pointerId
        holdOffsetX = bxBuffy - svgX
        holdOffsetY = y - svgY
        holdLiftY = -48f
        val (minBX, maxBX) = buffyHorizontalLimits()
        holdTargetX = clamp(bxBuffy, minBX, maxBX)
        holdTargetY = clamp(y + holdLiftY, bounds.buffyCeilY, 0f)
        holdLastMs = nowMs
        holdVx = 0f
        holdVy = 0f
        holdPeakY = min(y, holdTargetY)
        sp.sy.vel += 0.16f
        sp.sx.vel -= 0.14f
        soundBridge?.playBeep(320f, 680f, 0.14f, SfxWave.SINE, 0.045f)
        pop("✨", 2, 42f)
        uiBridge?.onSay(MSG_FLYING, 3000L)
    }

    fun onBuffyHoldMove(pointerId: Long, svgX: Float, svgY: Float, nowMs: Double) {
        if (mode != Mode.HELD || holdPointerId != pointerId) return
        touchActivity()
        val dtS = max(0.008f, ((nowMs - holdLastMs) / 1000.0).toFloat())
        val (minBX, maxBX) = buffyHorizontalLimits()
        val rawTargetX = clamp(svgX + holdOffsetX, minBX, maxBX)
        var rawTargetY = svgY + holdOffsetY + holdLiftY
        if (rawTargetY > 0f) {
            holdLiftY = min(0f, holdLiftY - rawTargetY)
            rawTargetY = 0f
        }
        rawTargetY = clamp(rawTargetY, bounds.buffyCeilY, 0f)
        val ivx = (rawTargetX - holdTargetX) / dtS
        val ivy = (rawTargetY - holdTargetY) / dtS
        holdVx = holdVx * 0.4f + ivx * 0.6f
        holdVy = when {
            rawTargetY >= 0f && holdTargetY >= 0f && holdVy > 0f ->
                holdVy * exp((-6f * dtS).toDouble()).toFloat()
            holdVy * ivy < 0f -> holdVy * 0.2f + ivy * 0.8f
            else -> holdVy * 0.4f + ivy * 0.6f
        }
        holdTargetX = rawTargetX
        holdTargetY = rawTargetY
        holdPeakY = min(holdPeakY, holdTargetY)
        holdLastMs = nowMs
    }

    fun onBuffyHoldRelease(pointerId: Long, nowMs: Double) {
        if (mode != Mode.HELD || holdPointerId != pointerId) return
        holdPointerId = -1L
        touchActivity()
        vxBuffy = clamp(holdVx * 0.72f, -680f, 680f)
        val releaseVy = clamp(holdVy * (if (holdVy > 0f) 0.85f else 0.72f), -680f, 920f)
        vy = releaseVy
        val wasElevatedOrThrown = holdPeakY < -4f || releaseVy > 140f || abs(vxBuffy) > 180f
        crashArmed = wasElevatedOrThrown
        crashDir = if (abs(vxBuffy) > 40f) {
            if (vxBuffy >= 0f) 1 else -1
        } else {
            if (bxBuffy >= 0f) 1 else -1
        }
        hops = 0
        mt = 0f
        hitCeil = false
        if (y >= 0f) {
            handleFloorReleaseDrop(isBuffy2 = false, floorImpact = abs(releaseVy))
        } else {
            mode = Mode.AIR
        }
    }

    fun onBuffy2HoldStart(pointerId: Long, svgX: Float, svgY: Float, nowMs: Double) {
        if (!b2.active || mode == Mode.TUMBLE) return
        touchActivity()
        if (mode == Mode.SLEEP) wake()
        b2.held = true
        b2.holdPointerId = pointerId
        b2.crashArmed = false
        b2.crashT = 0f
        b2.confusedT = 0f
        b2.tumbleAng = 0f
        b2.tumbleAv = 0f
        b2.holdOffsetX = b2.x - svgX
        b2.holdOffsetY = b2.y - svgY
        b2.holdLiftY = -48f
        val (minBX, maxBX) = buffyHorizontalLimits()
        b2.holdTargetX = clamp(b2.x, minBX, maxBX)
        b2.holdTargetY = clamp(b2.y + b2.holdLiftY, bounds.buffyCeilY, 0f)
        b2.holdLastMs = nowMs
        b2.holdVx = 0f
        b2.holdVy = 0f
        b2.holdPeakY = min(b2.y, b2.holdTargetY)
        sp2.sy.vel += 0.16f
        sp2.sx.vel -= 0.14f
        sp2.bow.vel += 14f
        soundBridge?.playBeep(320f, 680f, 0.14f, SfxWave.SINE, 0.045f)
        pop("🎀", 2, 42f, b2.x)
        uiBridge?.onSay(MSG_FLYING, 3000L)
    }

    fun onBuffy2HoldMove(pointerId: Long, svgX: Float, svgY: Float, nowMs: Double) {
        if (!b2.active || !b2.held || b2.holdPointerId != pointerId) return
        touchActivity()
        val dtS = max(0.008f, ((nowMs - b2.holdLastMs) / 1000.0).toFloat())
        val (minBX, maxBX) = buffyHorizontalLimits()
        val rawTargetX = clamp(svgX + b2.holdOffsetX, minBX, maxBX)
        var rawTargetY = svgY + b2.holdOffsetY + b2.holdLiftY
        if (rawTargetY > 0f) {
            b2.holdLiftY = min(0f, b2.holdLiftY - rawTargetY)
            rawTargetY = 0f
        }
        rawTargetY = clamp(rawTargetY, bounds.buffyCeilY, 0f)
        val ivx = (rawTargetX - b2.holdTargetX) / dtS
        val ivy = (rawTargetY - b2.holdTargetY) / dtS
        b2.holdVx = b2.holdVx * 0.4f + ivx * 0.6f
        b2.holdVy = when {
            rawTargetY >= 0f && b2.holdTargetY >= 0f && b2.holdVy > 0f ->
                b2.holdVy * exp((-6f * dtS).toDouble()).toFloat()
            b2.holdVy * ivy < 0f -> b2.holdVy * 0.2f + ivy * 0.8f
            else -> b2.holdVy * 0.4f + ivy * 0.6f
        }
        b2.holdTargetX = rawTargetX
        b2.holdTargetY = rawTargetY
        b2.holdPeakY = min(b2.holdPeakY, b2.holdTargetY)
        b2.holdLastMs = nowMs
    }

    fun onBuffy2HoldRelease(pointerId: Long, nowMs: Double) {
        if (!b2.active || !b2.held || b2.holdPointerId != pointerId) return
        b2.held = false
        b2.holdPointerId = -1L
        touchActivity()
        b2.vx = clamp(b2.holdVx * 0.72f, -680f, 680f)
        val releaseVy = clamp(b2.holdVy * (if (b2.holdVy > 0f) 0.85f else 0.72f), -680f, 920f)
        b2.vy = releaseVy
        b2.crashArmed = b2.holdPeakY < -4f || releaseVy > 140f || abs(b2.vx) > 180f
        b2.crashDir = if (abs(b2.vx) > 40f) {
            if (b2.vx >= 0f) 1 else -1
        } else {
            if (b2.x >= 0f) 1 else -1
        }
        if (b2.y >= 0f) {
            handleFloorReleaseDrop(isBuffy2 = true, floorImpact = abs(releaseVy))
        }
    }

    private enum class DropLandingOutcome { SAFE_LOW, MEDIUM_BUMP, CRASH }

    private fun classifyDropOutcome(
        armed: Boolean,
        peakY: Float,
        impactSpeed: Float
    ): DropLandingOutcome {
        if (!armed) return DropLandingOutcome.SAFE_LOW
        val maxLift = max(120f, abs(bounds.buffyCeilY))
        val dropHeightRatio = clamp(abs(peakY) / maxLift, 0f, 1f)
        return when {
            dropHeightRatio > DROP_HURT_RATIO || impactSpeed >= DROP_HURT_SPEED -> DropLandingOutcome.CRASH
            dropHeightRatio >= DROP_SAFE_RATIO -> DropLandingOutcome.MEDIUM_BUMP
            else -> DropLandingOutcome.SAFE_LOW
        }
    }

    private fun handleFloorReleaseDrop(isBuffy2: Boolean, floorImpact: Float) {
        val armed = if (isBuffy2) b2.crashArmed else crashArmed
        val peakY = if (isBuffy2) b2.holdPeakY else holdPeakY
        when (classifyDropOutcome(armed, peakY, floorImpact)) {
            DropLandingOutcome.CRASH -> {
                val hurtSpeed = max(DROP_HURT_SPEED, floorImpact)
                if (isBuffy2) enterCrash2(hurtSpeed) else enterCrash(hurtSpeed)
            }
            DropLandingOutcome.MEDIUM_BUMP -> applyMediumDropBump(isBuffy2, max(320f, floorImpact))
            DropLandingOutcome.SAFE_LOW -> {
                if (isBuffy2) {
                    b2.crashArmed = false
                    b2.vy = 0f
                } else {
                    crashArmed = false
                    vy = 0f
                    mode = Mode.IDLE
                }
            }
        }
    }

    private fun applyMediumDropBump(isBuffy2: Boolean, impactSpeed: Float) {
        val reboundVy = -min(155f, impactSpeed * 0.22f)
        val springs: BuffySprings = if (isBuffy2) sp2 else sp
        springs.sy.vel -= 0.22f
        springs.sx.vel += 0.20f
        soundBridge?.playBounce(max(180f, impactSpeed * 0.85f))
        if (isBuffy2) {
            b2.crashArmed = false
            b2.vy = reboundVy
        } else {
            crashArmed = false
            vy = reboundVy
            hops = 0
            mt = 0f
            mode = Mode.AIR
        }
    }

    private fun applyCommonCrashVisuals(isBuffy2: Boolean, impactSpeed: Float, xOffset: Float?) {
        val power = clamp(impactSpeed / 480f, 0.75f, 1.5f)
        val springs: BuffySprings = if (isBuffy2) sp2 else sp
        springs.sy.vel -= 0.42f * power
        springs.sx.vel += 0.44f * power
        soundBridge?.playBounce(max(460f, impactSpeed * 1.25f))
        soundBridge?.playKick(0.8f)
        pop("💥", 2, 48f, xOffset)
        pop("😵", 1, 28f, xOffset)
        pop("💫", 2, 42f, xOffset)
        uiBridge?.onSay(MSG_CRASH, 2800L)
        if (ball.active) {
            val cx = BUFFY_CENTER_X + (xOffset ?: bxBuffy)
            val dist = hypot(ball.x - cx, ball.y - FLOOR_Y)
            if (dist < 140f) {
                ball.vy = min(ball.vy, -190f * power)
                ball.sq.vel -= 0.25f
            }
        }
    }

    private fun enterCrash(impactSpeed: Float) {
        y = 0f
        val power = clamp(impactSpeed / 480f, 0.75f, 1.5f)
        vy = if (impactSpeed > 420f) -min(230f, impactSpeed * 0.34f) else 0f
        vxBuffy *= 0.45f
        crashArmed = false
        mode = Mode.CRASH
        mt = 0f
        crashT = 1.45f
        tumbleAng = crashDir * 0.36f
        applyCommonCrashVisuals(isBuffy2 = false, impactSpeed = impactSpeed, xOffset = null)
        if (b2.active && !b2.held && abs(b2.x - bxBuffy) < 145f && b2.y >= -4f) {
            b2.vy = min(b2.vy, -150f * power)
            b2.vx += (if (b2.x >= bxBuffy) 1f else -1f) * 90f
        }
    }

    private fun enterCrash2(impactSpeed: Float) {
        b2.y = 0f
        val power = clamp(impactSpeed / 480f, 0.75f, 1.5f)
        b2.vy = if (impactSpeed > 420f) -min(220f, impactSpeed * 0.34f) else 0f
        b2.vx *= 0.45f
        b2.crashArmed = false
        b2.crashT = 1.45f
        b2.tumbleAng = b2.crashDir * 0.36f
        sp2.bow.vel += b2.crashDir * 16f
        applyCommonCrashVisuals(isBuffy2 = true, impactSpeed = impactSpeed, xOffset = b2.x)
        if (mode != Mode.HELD && mode != Mode.SLEEP && mode != Mode.TUMBLE &&
            abs(b2.x - bxBuffy) < 145f && y >= -4f
        ) {
            vy = min(vy, -140f * power)
            vxBuffy += (if (bxBuffy >= b2.x) 1f else -1f) * 90f
        }
    }

    fun triggerConfused(nowSec: Double = currentNowSec) {
        // Hard guard: never cancel voice recording/playback on motion/shake events
        if (mode == Mode.HELD || mode == Mode.TUMBLE || mode == Mode.CRASH || isVoiceModeActive()) return
        if (mode == Mode.SLEEP) {
            mode = Mode.IDLE
            uiBridge?.onSleepChanged(false)
        }
        val alreadyConfused = mode == Mode.CONFUSED
        mode = Mode.CONFUSED
        confusedT = 2.4f
        touchActivity(nowSec)
        if (b2.active && !b2.held && b2.crashT <= 0f) {
            b2.confusedT = 2.4f
            if (!alreadyConfused) sp2.bow.vel += 14f
        }
        if (!alreadyConfused) {
            mt = 0f
            sp.rot.vel += 10f
            sp.sy.vel -= 0.12f
            sp.sx.vel += 0.12f
            soundBridge?.playBeep(440f, 290f, 0.22f, SfxWave.TRIANGLE, 0.05f)
            pop("😵‍💫", 2, 42f)
            pop("💫", 2, 45f)
            uiBridge?.onSay(MSG_CONFUSED, 2800L)
        }
    }

    fun onBallPointerDown(pointerId: Long, svgX: Float, svgY: Float, nowMs: Double) {
        touchActivity()
        if (mode == Mode.SLEEP) wake()
        ball.drag.active = true
        ball.drag.pointerId = pointerId
        ball.drag.x0 = svgX
        ball.drag.y0 = svgY
        ball.drag.lx = svgX
        ball.drag.ly = svgY
        ball.drag.ltMs = nowMs
        ball.drag.t0Ms = nowMs
        ball.drag.vx = 0f
        ball.drag.vy = 0f
        ball.drag.moved = false
        ball.vx *= 0.25f
        ball.vy *= 0.25f
    }

    fun onBallPointerMove(pointerId: Long, svgX: Float, svgY: Float, nowMs: Double) {
        if (!ball.drag.active || ball.drag.pointerId != pointerId) return
        val dtS = max(0.008f, ((nowMs - ball.drag.ltMs) / 1000.0).toFloat())
        val ivx = (svgX - ball.drag.lx) / dtS
        val ivy = (svgY - ball.drag.ly) / dtS
        ball.drag.vx = ball.drag.vx * 0.45f + ivx * 0.55f
        ball.drag.vy = ball.drag.vy * 0.45f + ivy * 0.55f
        if (hypot(svgX - ball.drag.x0, svgY - ball.drag.y0) > 8f) {
            ball.drag.moved = true
        }
        val b = bounds
        ball.x = clamp(svgX, b.left + ballRadius + 2f, b.right - ballRadius - 2f)
        ball.y = clamp(svgY, b.top + ballRadius + 2f, ballFloorY)
        ball.drag.lx = svgX
        ball.drag.ly = svgY
        ball.drag.ltMs = nowMs
    }

    fun onBallPointerUp(pointerId: Long, nowMs: Double) {
        if (!ball.drag.active || ball.drag.pointerId != pointerId) return
        val drag = ball.drag
        val moved = drag.moved
        val dvx = drag.vx
        val dvy = drag.vy
        val holdSec = ((nowMs - drag.t0Ms) / 1000.0).toFloat()
        drag.clear()

        val flickSpd = hypot(dvx, dvy)
        if (moved && flickSpd > 45f) {
            val scale = clamp(flickSpd / 900f, 0.35f, 1.45f)
            ball.vx = clamp(dvx * 0.72f, -780f, 780f)
            ball.vy = clamp(dvy * 0.72f, -780f, 520f)
            ball.av = (ball.vx / ballRadius) * (1f + scale * 0.4f)
            ball.sq.vel -= clamp(scale * 0.38f, 0.08f, 0.48f)
            soundBridge?.playKick(scale)
            if (scale > 0.9f) {
                pop("🔥", 1, 40f)
                uiBridge?.onSay(MSG_HARD_SHOT, 2000L)
            } else if (scale < 0.55f) {
                uiBridge?.onSay(MSG_SOFT_PASS, 1600L)
            }
        } else {
            val pow = clamp(0.42f + holdSec * 1.55f, 0.42f, 1.42f)
            val b = bounds
            val bxCenter = 120f + bxBuffy
            var dir = if (ball.x >= bxCenter) -1 else 1
            if (ball.x < b.left + 64f) dir = 1
            else if (ball.x > b.right - 64f) dir = -1
            ball.vx = dir * (130f + pow * 290f)
            ball.vy = -(240f + pow * 320f)
            ball.av = (ball.vx / ballRadius) * (1f + pow * 0.45f)
            ball.sq.vel -= pow * 0.38f
            soundBridge?.playKick(pow)
            if (pow > 0.95f) {
                pop("⚽", 2, 45f)
                uiBridge?.onSay(MSG_HARD_SHOT, 2200L)
            } else {
                pop("⚽", 1, 35f)
                uiBridge?.onSay(pick(KICK_MESSAGES), 1800L)
            }
        }
        ball.passReady = true
    }

    fun onPointerLook(normX: Float, normY: Float) {
        if (ball.active && mode != Mode.SLEEP) return
        tx = clamp(normX * 14f, -4f, 4f)
        ty = clamp(normY * 10f, -3f, 3f)
        seenSec = currentNowSec
    }

    fun setVoiceListening() {
        if (ball.active) return
        if (mode == Mode.SLEEP) wake()
        if (mode == Mode.TUMBLE) {
            tumbleAng = 0f
            tumbleAv = 0f
            tumblePhase = TumblePhase.NONE
            y = 0f
            vy = 0f
        }
        mode = Mode.LISTEN
        mt = 0f
        micLevel = 0f
        voiceAmp = 0f
        externalVoiceAmp = 0f
        touchActivity()
    }

    fun setVoiceSpeaking(bubbleLine: String, isMuted: Boolean) {
        if (mode == Mode.SLEEP) wake()
        mode = Mode.TALK
        mt = 0f
        voiceAmp = 0f
        externalVoiceAmp = 0f
        mutedTalkEndSec = if (isMuted) currentNowSec + VOICE_MUTED_ANIM_SEC else Double.MAX_VALUE
        touchActivity()
        uiBridge?.onSay(bubbleLine, 4200L)
        pop("🤖", 1, 40f)
    }

    fun updateMicLevel(level: Float) {
        micLevel = clamp(level, 0f, 1f)
    }

    fun updateVoiceOutputAmplitude(amp: Float) {
        externalVoiceAmp = clamp(amp, 0f, 1f)
    }

    fun endVoiceSession() {
        micLevel = 0f
        voiceAmp = 0f
        externalVoiceAmp = 0f
        mutedTalkEndSec = 0.0
        if (mode == Mode.LISTEN || mode == Mode.TALK) {
            mode = Mode.IDLE
            mt = 0f
        }
    }

    fun triggerOrientationTumble(dir: Int, toLandscape: Boolean) {
        // Hard guard: never interrupt active voice listening or speaking with orientation tumble
        if (isVoiceModeActive() || mode == Mode.HELD) return
        if (mode != Mode.TUMBLE) {
            prevMode = when (mode) {
                Mode.DANCE, Mode.WAVE, Mode.SLEEP -> mode
                else -> Mode.IDLE
            }
        }
        if (mode == Mode.SLEEP) {
            uiBridge?.onSleepChanged(false)
        }
        holdPointerId = -1L
        crashArmed = false
        crashT = 0f
        confusedT = 0f
        mode = Mode.TUMBLE
        tumblePhase = TumblePhase.DELAY
        tumbleT = 0f
        tumbleDir = if (dir >= 0) 1 else -1
        tumbleBumped = false
        mt = 0f
        touchActivity()
        uiBridge?.onSay(if (toLandscape) MSG_TUMBLE_LAND else MSG_TUMBLE_UPRIGHT, 2400L)
        if (ball.active) {
            ball.vx += tumbleDir * 290f
            ball.vy -= 210f
            ball.av = (ball.vx / ballRadius) * 1.2f
        }
        if (b2.active) {
            b2.held = false
            b2.holdPointerId = -1L
            b2.crashArmed = false
            b2.crashT = 0f
            b2.confusedT = 0f
            b2.vx += tumbleDir * 260f
            b2.vy = -260f
            b2.tumbleAv = tumbleDir * (if (reducedMotion) 3.0f else 5.0f)
            sp2.bow.vel += tumbleDir * 14f
        }
    }

    fun evaluateSensorState(
        tiltDeg: Float?,
        accelX: Float?,
        accelY: Float?,
        nowSec: Double = currentNowSec
    ) {
        var deg = tiltDeg
        if (deg == null && accelX != null && accelY != null) {
            deg = atan2(-accelX, max(0.5f, abs(accelY))) * RAD_TO_DEG
        }
        if (deg == null) return
        sensorTiltNorm = clamp(deg / TILT_NORM_MAX_DEG, -1f, 1f)
        val rad = deg / RAD_TO_DEG
        sensorGravityX = clamp(sin(rad), -1f, 1f)
        sensorGravityY = clamp(abs(cos(rad)), 0.35f, 1f)

        if (isVoiceModeActive() || mode == Mode.HELD) {
            clearPendingTilt()
            return
        }

        var nextState = sensorState
        if (deg > TILT_HIGH_DEG) nextState = SensorOrientationState.LAND_RIGHT
        else if (deg < -TILT_HIGH_DEG) nextState = SensorOrientationState.LAND_LEFT
        else if (abs(deg) < TILT_LOW_DEG) nextState = SensorOrientationState.PORTRAIT

        if (nextState == sensorState) {
            clearPendingTilt()
            return
        }
        if (pendingTiltState != nextState) {
            pendingTiltState = nextState
            pendingTiltStartSec = nowSec
            return
        }
        if ((nowSec - pendingTiltStartSec) < TILT_HOLD_SEC) {
            return
        }
        if ((nowSec - lastSensorTriggerSec) > SENSOR_COOLDOWN_SEC) {
            val prev = sensorState
            sensorState = nextState
            lastSensorTriggerSec = nowSec
            clearPendingTilt()
            val dir = when (nextState) {
                SensorOrientationState.LAND_RIGHT -> 1
                SensorOrientationState.LAND_LEFT -> -1
                SensorOrientationState.PORTRAIT -> if (prev == SensorOrientationState.LAND_RIGHT) -1 else 1
            }
            triggerOrientationTumble(dir, nextState != SensorOrientationState.PORTRAIT)
        }
    }

    /**
     * Applies angular velocity around screen Z-axis (gyroscope rad/s) so quick wrist twists
     * immediately rock Buffy and spin/nudge the football before full tumble threshold.
     */
    fun applyGyroRotationRate(omegaZRadPerSec: Float, dtSec: Float = 0.016f) {
        if (!sensorLive || mode == Mode.SLEEP || mode == Mode.TUMBLE || mode == Mode.HELD || isVoiceModeActive()) return
        val dt = clamp(dtSec, 0.002f, 0.05f)
        sensorAngVelZ = clamp(omegaZRadPerSec, -12f, 12f)
        if (abs(sensorAngVelZ) < 0.35f) return
        sp.rot.vel += clamp(-sensorAngVelZ * 24f * dt, -8f, 8f)
        if (ball.active && !ball.drag.active) {
            ball.vx = clamp(ball.vx - sensorAngVelZ * 55f * dt, -780f, 780f)
            ball.av = clamp(ball.av - sensorAngVelZ * 2.5f * dt, -40f, 40f)
        }
    }

    /**
     * Triggered only by SafeShakeDetector after 3 confirmed intentional peaks within 500 ms
     * outside touch guard, cooldown, and protected Voice modes.
     */
    fun onConfirmedShake(
        axSvgMps2: Float,
        aySvgMps2: Float,
        azMps2: Float = 0f,
        nowSec: Double = currentNowSec
    ) {
        if (!sensorLive || mode == Mode.TUMBLE || mode == Mode.HELD || mode == Mode.CRASH || isVoiceModeActive()) return
        val mag = sqrt(axSvgMps2 * axSvgMps2 + aySvgMps2 * aySvgMps2 + azMps2 * azMps2)
        val scale = clamp(0.75f + (mag - SHAKE_THRESHOLD_MS2) * 0.06f, 0.75f, 1.75f)
        val dirX = if (abs(axSvgMps2) > 0.5f) (axSvgMps2 / max(1f, abs(axSvgMps2))) else if (bxBuffy >= 0f) -1f else 1f
        if (ball.active && !ball.drag.active) {
            ball.vx = clamp(ball.vx + dirX * 190f * scale, -780f, 780f)
            ball.vy = clamp(ball.vy - 180f * scale, -680f, 450f)
            ball.av = (ball.vx / ballRadius) * 0.9f
        }
        vxBuffy = clamp(vxBuffy + dirX * 70f * scale, -420f, 420f)
        if (b2.active && !b2.held) {
            b2.vx = clamp(b2.vx + dirX * 70f * scale, -420f, 420f)
        }
        lastConfusedTriggerSec = nowSec
        triggerConfused(nowSec)
    }

    /**
     * Applies inertial pseudo-forces from linear device acceleration (unit-testable direct path).
     * Repeated strong shakes build shakeEnergy to trigger dizzy/confused Mode.CONFUSED (😵‍💫).
     * Inputs are in screen-aligned m/s^2 (+X right, +Y down in SVG coordinates).
     */
    fun applyLinearAcceleration(
        axSvgMps2: Float,
        aySvgMps2: Float,
        nowSec: Double = currentNowSec,
        azMps2: Float = 0f
    ) {
        if (!sensorLive || mode == Mode.TUMBLE || mode == Mode.HELD || isVoiceModeActive()) return
        val dt = if (lastLinearAccelSec > 0.0) {
            clamp((nowSec - lastLinearAccelSec).toFloat(), 0.004f, 0.04f)
        } else {
            0.016f
        }
        val rawElapsed = if (lastLinearAccelSec > 0.0) max(0.0, nowSec - lastLinearAccelSec) else 0.016
        lastLinearAccelSec = nowSec
        shakeEnergy *= exp((-2.8 * rawElapsed)).toFloat()

        val mag = sqrt(axSvgMps2 * axSvgMps2 + aySvgMps2 * aySvgMps2 + azMps2 * azMps2)
        if (mag < 3.4f) return

        val cooldownSec = SHAKE_COOLDOWN_MS / 1000.0
        if (mag >= SHAKE_THRESHOLD_MS2) {
            val dot = axSvgMps2 * lastShakeAx + aySvgMps2 * lastShakeAy
            val reversalBonus = if (dot < -25f) 0.35f else 0f
            lastShakeAx = axSvgMps2
            lastShakeAy = aySvgMps2
            shakeEnergy += min(0.85f, (mag - 8.5f) * dt * 4.5f) + reversalBonus

            if (shakeEnergy >= 1.0f && mode != Mode.CRASH && (nowSec - lastConfusedTriggerSec) > cooldownSec) {
                lastConfusedTriggerSec = nowSec
                shakeEnergy = 0.25f
                triggerConfused(nowSec)
                return
            }
        }

        if (mode == Mode.SLEEP || mode == Mode.CRASH) return
        touchActivity(nowSec)
        // Integrate acceleration over actual sample dt (normalized to 60Hz baseline) so 200Hz sensors don't overdrive
        val scale = dt * 60f
        val impX = clamp(axSvgMps2 * 13f * scale, -220f, 220f)
        val impY = clamp(aySvgMps2 * 13f * scale, -220f, 220f)

        if (ball.active && !ball.drag.active) {
            ball.vx = clamp(ball.vx + impX, -780f, 780f)
            if (aySvgMps2 < -4.0f || abs(azMps2) > 7.5f || ball.y < ballFloorY - 2f) {
                val liftY = if (abs(azMps2) > 7.5f && aySvgMps2 > -3f) -abs(azMps2) * 14f * scale else impY
                ball.vy = clamp(ball.vy + liftY, -680f, 450f)
            }
            ball.av = (ball.vx / ballRadius) * 0.9f
        }
        vxBuffy = clamp(vxBuffy + impX * 0.35f, -420f, 420f)
        if (b2.active && !b2.held) {
            b2.vx = clamp(b2.vx + impX * 0.35f, -420f, 420f)
        }
        if ((aySvgMps2 < -7.0f || abs(azMps2) > 12f) && (nowSec - lastShakeHopSec) > 0.35) {
            lastShakeHopSec = nowSec
            if (mode == Mode.IDLE && y == 0f) {
                jump(1, 0.78f)
            }
            if (b2.active && !b2.held && b2.crashT <= 0f && b2.y >= -2f) {
                b2.y = 0f
                b2.vy = -jumpVelocity * 0.72f
            }
        }
    }

    fun syncSensorStateToNeutral(nowSec: Double = currentNowSec, applyCooldown: Boolean = false) {
        sensorState = SensorOrientationState.PORTRAIT
        clearPendingTilt()
        sensorTiltNorm = 0f
        sensorGravityX = 0f
        sensorGravityY = 1f
        sensorAngVelZ = 0f
        if (applyCooldown) {
            lastSensorTriggerSec = nowSec
        }
    }

    fun resetSensors() {
        sensorLive = false
        sensorState = SensorOrientationState.PORTRAIT
        clearPendingTilt()
        sensorTiltNorm = 0f
        sensorGravityX = 0f
        sensorGravityY = 1f
        sensorAngVelZ = 0f
        lastLinearAccelSec = -1.0
        shakeEnergy = 0f
        lastShakeAx = 0f
        lastShakeAy = 0f
    }

    fun getDefaultIdleMessage(): String {
        return when {
            mode == Mode.SLEEP -> MSG_SLEEP_DEFAULT
            ball.active -> MSG_FOOTBALL_IDLE
            else -> pick(IDLE_MESSAGES)
        }
    }

    fun pop(emoji: String, count: Int = 1, widthPct: Float = 60f, xOff: Float? = null) {
        val baseX = BUFFY_CENTER_X + (xOff ?: bxBuffy)
        val drift = clamp(curBuffyPx * 0.42f, 18f, 70f)
        for (i in 0 until count) {
            val slot = particles[nextParticleIdx]
            nextParticleIdx = (nextParticleIdx + 1) % particles.size
            slot.active = true
            slot.emoji = emoji
            slot.xSvg = baseX + (random.nextFloat() - 0.5f) * (widthPct * 2.4f)
            slot.yPct = 0.08f + random.nextFloat() * 0.26f
            slot.dxPx = (random.nextFloat() - 0.5f) * drift
            slot.age = 0f
            slot.duration = 1.15f
        }
    }

    fun step(rawDt: Float, nowSec: Double, dragHoldNowMs: Double = nowSec * 1000.0) {
        initClock(nowSec)
        val dt = min(MAX_DT, max(0f, rawDt))
        currentNowSec = nowSec
        val t = nowSec.toFloat()

        pt.reset()

        // Update particles without allocations
        for (slot in particles) {
            if (slot.active) {
                slot.age += dt
                if (slot.age >= slot.duration) {
                    slot.active = false
                }
            }
        }

        // Auto-sleep after 10s without touch
        if (mode == Mode.IDLE && (nowSec - lastTouchSec) >= AUTO_SLEEP_SEC) {
            enterSleep(MSG_SLEEP_AUTO)
        }

        // Sub-stepped rigid-body physics & vertical integration to prevent tunneling
        if (dt > 0f) {
            val subDt = dt / PHYSICS_SUBSTEPS
            repeat(PHYSICS_SUBSTEPS) {
                stepVerticalMode(subDt, t, nowSec)
                stepPhysics(subDt)
            }
        }

        // Once-per-frame pose targets, autonomous behavior, and spring smoothing
        updatePoseTargetsForMode(dt, t, nowSec)

        if (mode != Mode.TUMBLE && mode != Mode.CRASH && tumbleAng != 0f) {
            tumbleAng *= exp((-12f * dt).toDouble()).toFloat()
            if (abs(tumbleAng) < 0.005f) tumbleAng = 0f
        }
        if (mode != Mode.TUMBLE && b2.crashT <= 0f && b2.tumbleAng != 0f) {
            b2.tumbleAng *= exp((-12f * dt).toDouble()).toFloat()
            if (abs(b2.tumbleAng) < 0.005f) b2.tumbleAng = 0f
        }

        if (kickT > 0f) {
            kickT = max(0f, kickT - dt)
            val kp = sin(clamp(kickT / 0.26f, 0f, 1f) * PI.toFloat()) * clamp(kickPow, 0.45f, 1.25f)
            if (kickSide < 0) pt.kickL = 20f * kp else pt.kickR = 20f * kp
            pt.aL += 30f * kp
            pt.aR += 30f * kp
            if (kickPow > 0.65f) pt.mouth = MouthShape.OPEN_O
        }

        if (mode != Mode.SLEEP && !ball.active && (nowSec - seenSec) > 1.5 && nowSec > ng) {
            ng = nowSec + 2.0 + random.nextDouble() * 2.6
            tx = (random.nextFloat() - 0.5f) * 7f
            ty = (random.nextFloat() - 0.5f) * 4f
        }

        applyPose(dt, nowSec, t, dragHoldNowMs)

        if (mode == Mode.IDLE && !ball.active && nowSec > na && !reducedMotion &&
            (nowSec - lastTouchSec) < (AUTO_SLEEP_SEC - 3.5f)
        ) {
            na = nowSec + 7.0 + random.nextDouble() * 5.0
            if (random.nextFloat() < 0.45f) {
                act("wave", false)
            } else {
                uiBridge?.onSay(pick(IDLE_MESSAGES), 4000L)
            }
        }
        if (nowSec > nb) {
            bl = nowSec + 0.11
            nb = nowSec + 2.2 + random.nextDouble() * 3.4
        }
    }

    private fun settleToGroundWithGravity(dt: Float) {
        if (y < 0f || vy != 0f) {
            y += vy * dt
            vy += G * dt
            val ceilY = bounds.buffyCeilY
            if (y <= ceilY) {
                y = ceilY
                if (vy < 0f) vy = 0f
            }
            if (y >= 0f) {
                val impact = vy
                y = 0f
                vy = 0f
                if (impact > 90f) {
                    sp.sy.vel -= clamp(impact / 2800f, 0.04f, 0.16f)
                    sp.sx.vel += clamp(impact / 3000f, 0.04f, 0.15f)
                    soundBridge?.playBeep(160f, 85f, 0.1f, SfxWave.SINE, 0.035f)
                }
            }
        }
    }

    private fun stepVerticalMode(dt: Float, t: Float, nowSec: Double) {
        mt += dt
        when (mode) {
            Mode.IDLE, Mode.SLEEP, Mode.WAVE, Mode.LISTEN -> {
                settleToGroundWithGravity(dt)
                if (mode == Mode.WAVE && mt > 2.2f) {
                    mode = Mode.IDLE
                    mt = 0f
                }
            }
            Mode.CROUCH -> {
                if (mt > 0.09f) {
                    mode = Mode.AIR
                    mt = 0f
                    vy = -jumpVelocity * hopHeightMult
                    hitCeil = false
                    soundBridge?.playBeep(260f, 520f, 0.15f, SfxWave.SINE, 0.05f)
                }
            }
            Mode.AIR -> {
                val ceilY = bounds.buffyCeilY
                y += vy * dt
                vy += G * dt
                if (y <= ceilY) {
                    y = ceilY
                    if (vy < 0f) {
                        vy = 0f
                        if (!hitCeil) {
                            hitCeil = true
                            sp.sy.vel -= 0.12f
                            sp.sx.vel += 0.12f
                            soundBridge?.playBeep(360f, 220f, 0.08f, SfxWave.SINE, 0.03f)
                        }
                    }
                }
                if (y >= 0f) {
                    val impactSpeed = abs(vy)
                    y = 0f
                    vy = 0f
                    hitCeil = false
                    when (classifyDropOutcome(crashArmed, holdPeakY, impactSpeed)) {
                        DropLandingOutcome.CRASH -> {
                            enterCrash(impactSpeed)
                            return
                        }
                        DropLandingOutcome.MEDIUM_BUMP -> {
                            applyMediumDropBump(isBuffy2 = false, impactSpeed = impactSpeed)
                            return
                        }
                        DropLandingOutcome.SAFE_LOW -> {
                            crashArmed = false
                        }
                    }
                    sp.sy.vel -= 0.14f
                    sp.sx.vel += 0.13f
                    hops--
                    soundBridge?.playBeep(160f, 85f, 0.1f, SfxWave.SINE, 0.04f)
                    mode = if (hops > 0) Mode.CROUCH else Mode.IDLE
                    mt = 0f
                }
            }
            Mode.DANCE -> {
                val s = sin(t * 8.5f)
                y += vy * dt
                vy += G * dt
                if (y >= 0f && vy >= 0f) {
                    y = 0f
                    vy = -(if (reducedMotion) 110f else 250f)
                    sp.sy.vel -= 0.11f
                    sp.sx.vel += 0.11f
                }
                vxBuffy += s * (if (reducedMotion) 55f else 190f) * dt
                if (mt > 3.2f) {
                    if (y < 0f) {
                        mode = Mode.AIR
                        hops = 0
                    } else {
                        mode = Mode.IDLE
                        y = 0f
                        vy = 0f
                    }
                }
            }
            Mode.TALK -> {
                if (y < 0f || vy < 0f) {
                    y += vy * dt
                    vy += G * dt
                    val ceilY = bounds.buffyCeilY
                    if (y <= ceilY) {
                        y = ceilY
                        if (vy < 0f) vy = 0f
                    }
                    if (y >= 0f) {
                        y = 0f
                        vy = 0f
                        sp.sy.vel -= 0.1f
                        sp.sx.vel += 0.1f
                    }
                }
                if (muted && nowSec >= mutedTalkEndSec && y == 0f) {
                    voiceAmp = 0f
                    mode = Mode.IDLE
                    mt = 0f
                }
            }
            Mode.TUMBLE -> {
                tumbleT += dt
                when (tumblePhase) {
                    TumblePhase.DELAY -> {
                        if (tumbleT >= 0.24f) {
                            tumblePhase = TumblePhase.FALL
                            tumbleT = 0f
                            vy = -(if (reducedMotion) 240f else 390f)
                            vxBuffy = tumbleDir * (if (reducedMotion) 180f else 330f)
                            tumbleAv = tumbleDir * (if (reducedMotion) 3.2f else 5.4f)
                            soundBridge?.playBeep(310f, 540f, 0.14f, SfxWave.SINE, 0.05f)
                        }
                    }
                    TumblePhase.FALL -> {
                        val ceilY = bounds.buffyCeilY
                        y += vy * dt
                        vy += G * dt
                        if (y <= ceilY) {
                            y = ceilY
                            if (vy < 0f) vy = 0f
                        }
                        tumbleAng += tumbleAv * dt
                        tumbleAng = clamp(tumbleAng, -1.52f, 1.52f)
                        tumbleAv *= exp((-1.4f * dt).toDouble()).toFloat()
                        if (b2.active) {
                            b2.tumbleAng += b2.tumbleAv * dt
                            b2.tumbleAng = clamp(b2.tumbleAng, -1.52f, 1.52f)
                            b2.tumbleAv *= exp((-1.4f * dt).toDouble()).toFloat()
                        }
                        if (y >= 0f) {
                            y = 0f
                            if (vy > 155f) {
                                soundBridge?.playBounce(vy * 1.6f)
                                vy = -vy * 0.32f
                                vxBuffy *= 0.72f
                                tumbleAv *= 0.5f
                                sp.sy.vel -= 0.18f
                                sp.sx.vel += 0.18f
                                if (!tumbleBumped) {
                                    tumbleBumped = true
                                    pop("💫", 2, 40f)
                                }
                            } else {
                                vy = 0f
                                tumblePhase = TumblePhase.REST
                                tumbleT = 0f
                                tumbleAv = 0f
                                soundBridge?.playBounce(240f)
                                sp.sy.vel -= 0.14f
                                sp.sx.vel += 0.14f
                            }
                        }
                    }
                    TumblePhase.REST -> {
                        vxBuffy *= exp((-5.5f * dt).toDouble()).toFloat()
                        val targetSide = tumbleDir * 1.38f
                        tumbleAng += (targetSide - tumbleAng) * min(1f, dt * 8f)
                        if (b2.active) {
                            b2.tumbleAng += (targetSide - b2.tumbleAng) * min(1f, dt * 8f)
                        }
                        if (tumbleT >= 0.42f) {
                            tumblePhase = TumblePhase.RECOVER
                            tumbleT = 0f
                            vy = -210f
                            if (b2.active && b2.y >= -2f) b2.vy = -190f
                            sp.sy.vel += 0.16f
                            sp.sx.vel -= 0.14f
                            soundBridge?.playBeep(280f, 480f, 0.12f, SfxWave.SINE, 0.04f)
                        }
                    }
                    TumblePhase.RECOVER -> {
                        y += vy * dt
                        vy += G * dt
                        if (y >= 0f) {
                            y = 0f
                            vy = 0f
                        }
                        tumbleAng *= exp((-10f * dt).toDouble()).toFloat()
                        if (b2.active) {
                            b2.tumbleAng *= exp((-10f * dt).toDouble()).toFloat()
                        }
                        if (tumbleT >= 0.48f && y == 0f) {
                            tumbleAng = 0f
                            tumbleAv = 0f
                            b2.tumbleAng = 0f
                            b2.tumbleAv = 0f
                            tumblePhase = TumblePhase.NONE
                            val resume = prevMode
                            mode = Mode.IDLE
                            mt = 0f
                            uiBridge?.onSleepChanged(false)
                            uiBridge?.onSay(MSG_TUMBLE_RECOVER, 2200L)
                            when (resume) {
                                Mode.DANCE -> act("dance", false)
                                Mode.WAVE -> act("wave", false)
                                Mode.SLEEP -> enterSleep(MSG_SLEEP_RESUME)
                                else -> Unit
                            }
                        }
                    }
                    TumblePhase.NONE -> {
                        mode = Mode.IDLE
                    }
                }
            }
            Mode.CONFUSED -> {
                settleToGroundWithGravity(dt)
                confusedT = max(0f, confusedT - dt)
                if (confusedT <= 0f) {
                    mode = Mode.IDLE
                    mt = 0f
                    uiBridge?.onSay(MSG_TUMBLE_RECOVER, 2000L)
                }
            }
            Mode.HELD -> {
                touchActivity(nowSec)
                holdPeakY = min(holdPeakY, y)
            }
            Mode.CRASH -> {
                if (y < 0f || vy != 0f) {
                    y += vy * dt
                    vy += G * dt
                    if (y >= 0f) {
                        y = 0f
                        vy = 0f
                    }
                }
                crashT = max(0f, crashT - dt)
                tumbleAng += (crashDir * 0.34f - tumbleAng) * min(1f, dt * 10f)
                if (crashT <= 0f && y == 0f) {
                    tumbleAng = 0f
                    vy = -170f
                    sp.sy.vel += 0.14f
                    sp.sx.vel -= 0.12f
                    soundBridge?.playBeep(280f, 480f, 0.12f, SfxWave.SINE, 0.04f)
                    mode = Mode.IDLE
                    mt = 0f
                    uiBridge?.onSay(MSG_TUMBLE_RECOVER, 2200L)
                }
            }
        }
    }

    private fun updatePoseTargetsForMode(dt: Float, t: Float, nowSec: Double) {
        when (mode) {
            Mode.IDLE -> {
                val b = sin(t * 2.2f)
                val runSwing = sin(t * 12f) * clamp(abs(vxBuffy) / 180f, 0f, 1f)
                pt.sy = 1f + 0.02f * b
                pt.sx = 1f - 0.012f * b
                pt.rot = sin(t * 0.8f) * 1.1f + if (sensorLive && !ball.active) sensorTiltNorm * 7f else 0f
                pt.aL = 4f + 3f * sin(t * 1.5f) + runSwing * 26f
                pt.aR = 4f - 3f * sin(t * 1.5f) - runSwing * 26f
                pt.cheek = 0.35f
                pt.tail = b * 2f
            }
            Mode.SLEEP -> {
                val s = sin(t * 1.2f)
                pt.sy = 1f + 0.032f * s
                pt.sx = 1f - 0.018f * s
                pt.rot = 2.8f
                pt.face = EyeVariant.SLEEP
                pt.mouth = MouthShape.SLEEP_Z
                if (nowSec > nz) {
                    nz = nowSec + 1.5
                    pop("💤", 1, 28f)
                }
            }
            Mode.CROUCH -> {
                pt.sx = 1.07f
                pt.sy = 0.92f
                pt.aL = -5f
                pt.aR = -5f
            }
            Mode.AIR -> {
                pt.sy = 1f + min(0.06f, abs(vy) / 9000f)
                pt.sx = 2f - pt.sy
                val armDrag = clamp(92f + vy * 0.038f, 68f, 128f)
                pt.aL = armDrag
                pt.aR = armDrag
                pt.spread = 5f
                pt.mouth = MouthShape.OPEN_O
            }
            Mode.DANCE -> {
                val s = sin(t * 8.5f)
                pt.rot = s * (if (reducedMotion) 1.5f else 5.5f)
                pt.sy = 1f + min(0.05f, abs(vy) / 9000f)
                pt.sx = 2f - pt.sy
                pt.aL = 58f + 46f * s
                pt.aR = 58f - 46f * s
                pt.spread = 4f * abs(s)
                pt.mouth = MouthShape.OPEN_O
                pt.cheek = 0.55f
                if (random.nextFloat() < 0.04f) pop("✨")
            }
            Mode.WAVE -> {
                val w = sin(t * 13f)
                pt.aR = 112f + 24f * w
                pt.aL = 16f - 4f * w
                pt.rot = -4.2f - 2.2f * w
                pt.sy = 1.015f + 0.015f * w
                pt.sx = 0.99f - 0.01f * w
                pt.tail = -w * 6f
                pt.mouth = MouthShape.OPEN_O
            }
            Mode.LISTEN -> {
                touchActivity(nowSec)
                if (micLevel > 0.06f) {
                    sp.sy.vel += micLevel * 0.14f
                    sp.sx.vel -= micLevel * 0.12f
                }
                pt.rot = 5.5f + sin(t * 3.4f) * (2.5f + micLevel * 5f)
                pt.aL = 28f + micLevel * 42f
                pt.aR = 28f + micLevel * 42f
                pt.sy = 1.02f + micLevel * 0.08f
                pt.sx = 0.98f - micLevel * 0.06f
                pt.cheek = 0.5f + micLevel * 0.25f
                pt.tail = sin(t * 6f) * (4f + micLevel * 8f)
                if (micLevel > 0.18f) {
                    pt.mouth = MouthShape.OPEN_O
                }
            }
            Mode.TALK -> {
                touchActivity(nowSec)
                val amp = if (muted) {
                    max(0f, sin(t * 22f) * 0.65f + 0.35f)
                } else {
                    externalVoiceAmp
                }
                voiceAmp = voiceAmp * 0.4f + amp * 0.6f
                if (voiceAmp > SYLLABLE_PULSE_THRESH && (nowSec - lastSylPulseSec) > SYLLABLE_PULSE_MIN_GAP_SEC) {
                    lastSylPulseSec = nowSec
                    sp.sy.vel += voiceAmp * 0.14f
                    sp.sx.vel -= voiceAmp * 0.12f
                    if (y == 0f && voiceAmp > VOCAL_HOP_THRESH && random.nextFloat() < VOCAL_HOP_PROB) {
                        vy = VOCAL_HOP_VY
                    }
                }
                val w = sin(t * 11f)
                pt.rot = w * 4.5f * voiceAmp
                pt.aL = 28f + voiceAmp * 58f + w * 12f
                pt.aR = 28f + voiceAmp * 58f - w * 12f
                pt.sy = 1f + voiceAmp * 0.05f
                pt.sx = 1f - voiceAmp * 0.04f
                pt.cheek = 0.55f
                pt.tail = w * 8f
            }
            Mode.TUMBLE -> {
                when (tumblePhase) {
                    TumblePhase.DELAY -> {
                        val wob = sin(tumbleT * 28f) * 3f
                        pt.rot = tumbleDir * 8f + wob
                        pt.sx = 1.05f
                        pt.sy = 0.95f
                        pt.aL = 75f
                        pt.aR = 75f
                        pt.mouth = MouthShape.OPEN_O
                    }
                    TumblePhase.FALL -> {
                        pt.aL = 120f
                        pt.aR = 120f
                        pt.mouth = MouthShape.OPEN_O
                        pt.cheek = 0.55f
                    }
                    TumblePhase.REST -> {
                        pt.aL = 45f
                        pt.aR = 45f
                        pt.mouth = MouthShape.OPEN_O
                        pt.cheek = 0.5f
                    }
                    TumblePhase.RECOVER, TumblePhase.NONE -> {
                        pt.aL = 32f
                        pt.aR = 32f
                        pt.mouth = MouthShape.SMILE
                    }
                }
            }
            Mode.CONFUSED -> {
                pt.rot = sin(t * 25f) * 8.5f + sin(t * 11f) * 4.5f
                pt.sx = 1f + sin(t * 20f) * 0.045f
                pt.sy = 1f - sin(t * 20f) * 0.045f
                pt.aL = 54f + sin(t * 19f) * 28f
                pt.aR = 54f - sin(t * 19f) * 28f
                pt.cheek = 0.62f
                pt.tail = sin(t * 24f) * 10f
                pt.face = EyeVariant.DIZZY_SPIRAL
                pt.mouth = MouthShape.DIZZY_WAVY
            }
            Mode.HELD -> {
                val flap = sin(t * 24f)
                pt.rot = clamp(vxBuffy * 0.042f, -22f, 22f)
                pt.sy = 1f + clamp(abs(vy) / 5500f, 0f, 0.08f)
                pt.sx = 2f - pt.sy
                pt.aL = 94f + flap * 34f
                pt.aR = 94f + flap * 34f
                pt.spread = 6f
                pt.mouth = MouthShape.OPEN_O
                pt.cheek = 0.52f
                pt.tail = clamp(-vxBuffy * 0.05f, -14f, 14f) + flap * 5f
                tx = clamp(vxBuffy / 110f, -4.5f, 4.5f)
                ty = clamp(vy / 130f, -3.5f, 3.5f)
                seenSec = nowSec
                if (hypot(vxBuffy, vy) > 180f && random.nextFloat() < 0.045f) {
                    pop("✨", 1, 26f)
                }
            }
            Mode.CRASH -> {
                pt.sx = 1.16f
                pt.sy = 0.84f
                pt.aL = 112f
                pt.aR = 112f
                pt.spread = 9f
                pt.face = EyeVariant.CRASH_X
                pt.mouth = MouthShape.OPEN_O
                pt.cheek = 0.65f
                pt.tail = -8f
            }
        }
    }

    private fun bounceBallOffSurface(nx: Float, ny: Float, restitution: Float, mu: Float): Float {
        val vn = ball.vx * nx + ball.vy * ny
        if (vn >= 0f) return 0f
        val impact = -vn
        val jn = (1f + restitution) * impact
        ball.vx += jn * nx
        ball.vy += jn * ny

        // Tangential Coulomb friction + angular spin coupling for a 2D solid disk (I = 0.5*m*R^2)
        val tx = -ny
        val ty = nx
        val vt = ball.vx * tx + ball.vy * ty
        val vContact = vt - ball.av * ballRadius
        val jt = clamp(-vContact / 3.0f, -mu * jn, mu * jn)
        ball.vx += jt * tx
        ball.vy += jt * ty
        ball.av -= (2.0f * jt) / ballRadius
        return impact
    }

    private fun emitBounceSfx(speed: Float) {
        if (speed <= 85f) return
        if ((currentNowSec - lastBounceSfxSec) < 0.08) return
        lastBounceSfxSec = currentNowSec
        soundBridge?.playBounce(speed)
    }

    private fun pickHorizontalEscapeDir(
        ballX: Float,
        cx: Float,
        buffyVx: Float,
        wallL: Float,
        wallR: Float,
        isBuffy2: Boolean
    ): Float {
        var dir = when {
            abs(ballX - cx) >= 1.5f -> if (ballX >= cx) 1f else -1f
            abs(buffyVx) > 12f -> if (buffyVx >= 0f) -1f else 1f
            b2.active -> {
                val otherCx = BUFFY_CENTER_X + (if (isBuffy2) bxBuffy else b2.x)
                if (cx <= otherCx) -1f else 1f
            }
            else -> if (isBuffy2) -1f else 1f
        }
        // Flip away from wall if escaping into a cramped corner while opposite side is open
        if (dir < 0f && (ballX - wallL) < 40f && (wallR - ballX) > 54f) {
            dir = 1f
        } else if (dir > 0f && (wallR - ballX) < 40f && (ballX - wallL) > 54f) {
            dir = -1f
        }
        return dir
    }

    private fun isPassiveBody(isBuffy2: Boolean): Boolean = if (isBuffy2) {
        mode == Mode.SLEEP || mode == Mode.TUMBLE || b2.crashT > 0f || b2.confusedT > 0f
    } else {
        mode == Mode.SLEEP || mode == Mode.TUMBLE || mode == Mode.CRASH || mode == Mode.CONFUSED
    }

    private fun isHeldBody(isBuffy2: Boolean): Boolean = if (isBuffy2) b2.held else mode == Mode.HELD

    private fun resolveDualHorizontalPair(
        a: Float,
        bVal: Float,
        delta: Float,
        minX: Float,
        maxX: Float,
        holdA: Boolean,
        holdB: Boolean
    ): Pair<Float, Float> {
        if (holdA && !holdB) {
            return a to clamp(bVal + delta, minX, maxX)
        }
        if (holdB && !holdA) {
            return clamp(a - delta, minX, maxX) to bVal
        }
        val rawA = a - delta * 0.5f
        val rawB = bVal + delta * 0.5f
        var outA = clamp(rawA, minX, maxX)
        var outB = clamp(rawB, minX, maxX)
        val resA = rawA - outA
        val resB = rawB - outB
        if (abs(resA) > 0.01f) outB = clamp(outB - resA, minX, maxX)
        if (abs(resB) > 0.01f) outA = clamp(outA - resB, minX, maxX)
        return outA to outB
    }

    private fun resolveBuffyBallCollision(
        isBuffy2: Boolean,
        b: Bounds,
        minBX: Float,
        maxBX: Float,
        wallL: Float,
        wallR: Float,
        ceilY: Float,
        allowKickAndSfx: Boolean = true
    ): Boolean {
        var buffyX = if (isBuffy2) b2.x else bxBuffy
        var buffyY = if (isBuffy2) b2.y else y
        var buffyVx = if (isBuffy2) b2.vx else vxBuffy
        var buffyVy = if (isBuffy2) b2.vy else vy
        val cx = BUFFY_CENTER_X + buffyX
        val cy = BUFFY_CENTER_Y + buffyY

        // Exact rounded-rectangle SDF matching Buffy's 144x148 rx=40 body
        val qx = clamp(ball.x, cx - BUFFY_CORE_HALF_W, cx + BUFFY_CORE_HALF_W)
        val qy = clamp(ball.y, cy - BUFFY_CORE_HALF_H, cy + BUFFY_CORE_HALF_H)
        val dx = ball.x - qx
        val dy = ball.y - qy
        val distSq = dx * dx + dy * dy
        val hitRadius = BUFFY_BODY_CORNER_RADIUS + ballRadius
        if (distSq >= hitRadius * hitRadius) return false

        val dist = sqrt(distSq)
        var nx: Float
        var ny: Float
        if (dist > 0.001f) {
            nx = dx / dist
            ny = dy / dist
        } else {
            nx = if (ball.x >= cx) 1f else -1f
            ny = -0.6f
            val m = hypot(nx, ny)
            nx /= m
            ny /= m
        }

        val pen = hitRadius - dist + 0.6f
        val rawBallX = ball.x + nx * pen
        val rawBallY = ball.y + ny * pen
        val pinchedUnderBuffy = ny > 0.35f && (ball.y >= ballFloorY - 8f || rawBallY >= ballFloorY - 2f)

        val passive = isPassiveBody(isBuffy2)
        val heldNow = isHeldBody(isBuffy2)

        if (pinchedUnderBuffy) {
            // Buffy landed on top of the ball near the floor: squirt the ball out sideways and bounce Buffy up!
            val escDir = pickHorizontalEscapeDir(ball.x, cx, buffyVx, wallL, wallR, isBuffy2)
            val horizPush = max(6.5f, pen * 1.15f)
            val targetBallX = clamp(ball.x + escDir * horizPush, wallL, wallR)
            val movedBallX = abs(targetBallX - ball.x)
            ball.x = targetBallX
            ball.y = clamp(ball.y, ceilY, ballFloorY)

            if (!heldNow) {
                val buffyPushX = max(2.5f, pen * 0.45f + (horizPush - movedBallX))
                buffyX = clamp(buffyX - escDir * buffyPushX, minBX, maxBX)
                buffyY = clamp(buffyY - max(2f, pen * 0.7f), b.buffyCeilY, 0f)
            }

            val minEscVx = 265f + (if (abs(buffyVx) > 80f) 75f else 0f)
            if (ball.vx * escDir < minEscVx) {
                ball.vx = escDir * minEscVx
            }
            // Keep vertical velocity mild/clearing instead of shooting straight up into Buffy's belly
            ball.vy = clamp(min(ball.vy, -135f), -220f, 0f)
            ball.av = (ball.vx / ballRadius) * 1.25f

            if (!heldNow) {
                val reboundVy = -max(230f, abs(buffyVy) * 0.45f + 185f)
                buffyVy = min(buffyVy, reboundVy)
                buffyVx = clamp(buffyVx - escDir * 115f, -420f, 420f)
                if (!isBuffy2 && !passive && mode != Mode.DANCE) {
                    mode = Mode.AIR
                    hops = 0
                    mt = 0f
                }
            }

            val cd = if (isBuffy2) b2.cd else ball.cd
            if (allowKickAndSfx && !passive && cd <= 0f) {
                if (isBuffy2) b2.cd = 0.22f else ball.cd = 0.22f
                ball.lastKicker = if (isBuffy2) 2 else 1
                ball.sq.vel -= 0.34f
                val springs: BuffySprings = if (isBuffy2) sp2 else sp
                springs.sy.vel -= 0.14f
                springs.sx.vel += 0.12f
                if (isBuffy2) {
                    b2.kickT = 0.20f
                    b2.kickSide = escDir.toInt()
                    b2.kickPow = 0.85f
                    sp2.bow.vel -= escDir * 10f
                } else {
                    kickT = 0.20f
                    kickSide = escDir.toInt()
                    kickPow = 0.85f
                }
                soundBridge?.playKick(0.85f)
                pop("⚽", 1, 40f, if (isBuffy2) buffyX else null)
            }
        } else {
            ball.x = clamp(rawBallX, wallL, wallR)
            ball.y = clamp(rawBallY, ceilY, ballFloorY)

            // Anti-pinch: if ball hit a wall/floor boundary, separate Buffy back instead of trapping ball
            if (!heldNow) {
                val unresolvedX = rawBallX - ball.x
                val unresolvedY = rawBallY - ball.y
                if (abs(unresolvedX) > 0.01f) {
                    buffyX = clamp(buffyX - unresolvedX, minBX, maxBX)
                }
                if (abs(unresolvedY) > 0.01f && (buffyY < 0f || unresolvedY > 0f)) {
                    buffyY = clamp(buffyY - unresolvedY, b.buffyCeilY, 0f)
                }
            }

            // Mass-weighted elastic + tangential spin impulse
            val ballMass = ballScale * ballScale
            val totalMass = BUFFY_MASS_RATIO_BASE + ballMass
            val reducedMassRatio = BUFFY_MASS_RATIO_BASE / totalMass
            val buffyRecoilRatio = ballMass / totalMass

            val rvx = ball.vx - buffyVx
            val rvy = ball.vy - buffyVy
            val vn = rvx * nx + rvy * ny
            if (vn < 0f) {
                val jn = (1f + BALL_RESTITUTION_BUFFY) * (-vn) * reducedMassRatio
                ball.vx += jn * nx
                ball.vy += jn * ny
                if (!passive && !heldNow) {
                    buffyVx -= (1f + BALL_RESTITUTION_BUFFY) * (-vn) * buffyRecoilRatio * nx
                    if (ny > 0.35f) {
                        buffyVy = min(buffyVy, -max(180f, abs(buffyVy) * 0.45f))
                    }
                }

                // Tangential spin coupling from relative motion along Buffy's surface
                val tx = -ny
                val ty = nx
                val vt = rvx * tx + rvy * ty
                val vContact = vt - ball.av * ballRadius
                val jt = clamp(-vContact / 3.0f, -0.25f * jn, 0.25f * jn)
                ball.vx += jt * tx
                ball.vy += jt * ty
                ball.av -= (2.0f * jt) / ballRadius
                if (!passive && !heldNow) {
                    buffyVx -= jt * (ballMass / BUFFY_MASS_RATIO_BASE) * tx
                }
            }

            val cd = if (isBuffy2) b2.cd else ball.cd
            if (allowKickAndSfx && !passive && cd <= 0f) {
                if (isBuffy2) b2.cd = 0.22f else ball.cd = 0.22f
                val isHeader = ny < -0.45f || ball.y < cy - 15f
                val isTopStomp = ny > 0.35f
                var kickDir = if (ball.x >= cx) 1 else -1
                if (ball.x < b.left + 72f) kickDir = 1
                else if (ball.x > b.right - 72f) kickDir = -1

                val runSpd = abs(buffyVx)
                val hasBoost = if (isBuffy2) b2.boostT > 0f else boost1T > 0f
                val rawPow = clamp(
                    0.36f + (runSpd / 360f) * 0.72f + (if (hasBoost) 0.33f else 0f) + (abs(vn) / 700f) * 0.22f,
                    0.34f,
                    1.38f
                )
                val massImpulseFactor = BUFFY_MASS_RATIO_BASE / (BUFFY_MASS_RATIO_BASE + 0.45f * ballMass)
                val springs: BuffySprings = if (isBuffy2) sp2 else sp

                if (isHeader) {
                    val jumpPow = clamp(0.45f + abs(buffyVy) / 700f + runSpd / 600f, 0.45f, 1.25f)
                    ball.vy = min(ball.vy, -(280f + jumpPow * 240f) * massImpulseFactor)
                    ball.vx += (kickDir * (85f + jumpPow * 135f) + buffyVx * 0.4f) * massImpulseFactor
                    ball.av = (ball.vx / ballRadius) * (0.9f + jumpPow * 0.35f)
                    ball.sq.vel += jumpPow * 0.36f
                    ball.lastKicker = if (isBuffy2) 2 else 1
                    springs.sy.vel -= 0.12f * jumpPow
                    springs.sx.vel += 0.11f * jumpPow
                    if (isBuffy2) sp2.bow.vel -= kickDir * (6f + jumpPow * 6f)
                    soundBridge?.playKick(jumpPow * 0.85f)
                    if (jumpPow > 0.8f) pop("✨", 2, 40f, if (isBuffy2) buffyX else null)
                } else if (isTopStomp) {
                    // Mid-air stomp onto ball: push ball sideways & downward, rebound Buffy up
                    val escDir = pickHorizontalEscapeDir(ball.x, cx, buffyVx, wallL, wallR, isBuffy2)
                    ball.vx = escDir * (225f + rawPow * 195f) * massImpulseFactor
                    ball.vy = max(ball.vy, 110f * massImpulseFactor)
                    ball.av = (ball.vx / ballRadius) * 1.1f
                    ball.sq.vel -= rawPow * 0.32f
                    ball.lastKicker = if (isBuffy2) 2 else 1
                    if (!heldNow) {
                        buffyVy = min(buffyVy, -240f)
                        buffyVx = clamp(buffyVx - escDir * 95f, -420f, 420f)
                    }
                    springs.sy.vel -= 0.12f
                    springs.sx.vel += 0.11f
                    soundBridge?.playKick(rawPow * 0.85f)
                } else {
                    val isSoft = rawPow < 0.58f
                    ball.vx = (kickDir * (145f + rawPow * 275f) + buffyVx * 0.35f) * massImpulseFactor
                    ball.vy = min(
                        ball.vy,
                        -(if (isSoft) 210f + rawPow * 170f else 320f + rawPow * 245f) * massImpulseFactor
                    )
                    ball.av = (ball.vx / ballRadius) * (1f + rawPow * 0.45f)
                    ball.sq.vel -= rawPow * 0.42f
                    ball.lastKicker = if (isBuffy2) 2 else 1

                    if (!heldNow) {
                        val recoilScale = 0.65f + 0.55f * ballMass
                        buffyVx -= kickDir * (22f + rawPow * 48f) * recoilScale
                    }
                    springs.sx.vel += 0.11f * rawPow
                    springs.sy.vel -= 0.1f * rawPow
                    if (isBuffy2) {
                        sp2.bow.vel -= kickDir * (6f + rawPow * 8f)
                        b2.kickT = 0.16f + rawPow * 0.1f
                        b2.kickSide = kickDir
                        b2.kickPow = rawPow
                        soundBridge?.playKick(rawPow)
                        if (rawPow > 0.9f) pop("🎀", 1, 45f, buffyX)
                    } else {
                        kickT = 0.16f + rawPow * 0.1f
                        kickSide = kickDir
                        kickPow = rawPow
                        soundBridge?.playKick(rawPow)
                        if (rawPow > 0.95f && random.nextFloat() < 0.55f) {
                            uiBridge?.onSay(pick(KICK_MESSAGES), 2200L)
                            pop("✨", 2, 45f)
                        } else if (!isSoft && random.nextFloat() < 0.3f) {
                            pop("✨", 1, 36f)
                        }
                    }
                }
            } else if (allowKickAndSfx && passive && abs(vn) > 60f) {
                emitBounceSfx(abs(vn))
                if (isBuffy2) {
                    sp2.sx.vel += 0.08f
                    sp2.sy.vel -= 0.08f
                } else {
                    sp.sx.vel += 0.08f
                    sp.sy.vel -= 0.08f
                }
            }
        }

        if (isBuffy2) {
            b2.x = buffyX
            b2.y = buffyY
            b2.vx = buffyVx
            b2.vy = buffyVy
        } else {
            bxBuffy = buffyX
            y = buffyY
            vxBuffy = buffyVx
            vy = buffyVy
        }
        return true
    }

    private fun stepPhysics(dt: Float) {
        val b = bounds
        val minBX = b.left + 74f - 120f
        val maxBX = b.right - 74f - 120f

        if (boost1T > 0f) boost1T = max(0f, boost1T - dt)
        if (bumpCd > 0f) bumpCd = max(0f, bumpCd - dt)

        if (mode == Mode.HELD) {
            val prevBx = bxBuffy
            val prevY = y
            val kTrack = min(1f, dt * 24f)
            bxBuffy = clamp(bxBuffy + (holdTargetX - bxBuffy) * kTrack, minBX, maxBX)
            y = clamp(y + (holdTargetY - y) * kTrack, b.buffyCeilY, 0f)
            if (dt > 0.0005f) {
                vxBuffy = clamp((bxBuffy - prevBx) / dt, -680f, 680f)
                vy = clamp((y - prevY) / dt, -680f, 680f)
            }
        } else {
            if (ball.active && !isPassiveBody(isBuffy2 = false)) {
                touchActivity()
                // Rally spacing in Dual mode: recent kicker yields a step so both Buffys don't dogpile the ball
                val yieldOffset = if (b2.active && ball.lastKicker == 1 && ball.cd > 0f) {
                    if (bxBuffy <= b2.x) -70f else 70f
                } else 0f
                val targetX = clamp(ball.x - 120f + yieldOffset, minBX, maxBX)
                val dx = targetX - bxBuffy
                val dist = abs(dx)
                val rally1 = when {
                    b2.active && ball.lastKicker == 1 -> 0.72f
                    b2.active && ball.lastKicker == 2 -> 1.22f
                    else -> 1f
                }
                val spMult = (if (boost1T > 0f) 1.55f else 1f) * rally1
                if (dist > 24f) {
                    val accel = clamp(dx * 6.4f * spMult, -560f * spMult, 560f * spMult)
                    vxBuffy += accel * dt
                } else {
                    vxBuffy *= exp((-7f * dt).toDouble()).toFloat()
                }
                val bxCenter = 120f + bxBuffy
                val horizDist = abs(ball.x - bxCenter)
                if (mode == Mode.IDLE && horizDist in 14f..66f && ball.y < 115f && ball.vy > 20f && ball.cd <= 0f) {
                    jump(1, 0.88f)
                }
            } else if (mode != Mode.DANCE && mode != Mode.TUMBLE && mode != Mode.CRASH && mode != Mode.CONFUSED) {
                val tiltEquilibriumX = if (sensorLive && abs(sensorTiltNorm) > 0.18f) {
                    clamp(sensorTiltNorm * 38f, minBX, maxBX)
                } else {
                    0f
                }
                vxBuffy += ((tiltEquilibriumX - bxBuffy) * 9f) * dt
                vxBuffy *= exp((-6.2f * dt).toDouble()).toFloat()
                if (tiltEquilibriumX == 0f && abs(bxBuffy) < 0.3f && abs(vxBuffy) < 1f) {
                    bxBuffy = 0f
                    vxBuffy = 0f
                }
            }

            val maxV1 = if (boost1T > 0f) 520f else 380f
            val damp1 = when (mode) {
                Mode.AIR -> -1.2f
                Mode.CRASH -> -6.5f
                else -> -3.2f
            }
            vxBuffy *= exp((damp1 * dt).toDouble()).toFloat()
            vxBuffy = clamp(vxBuffy, -maxV1, maxV1)
            bxBuffy += vxBuffy * dt

            if (bxBuffy < minBX) {
                val hitSpd = abs(vxBuffy)
                bxBuffy = minBX
                vxBuffy = hitSpd * (if (mode == Mode.TUMBLE) 0.48f else 0.35f)
                if (mode == Mode.TUMBLE && hitSpd > 70f && !tumbleBumped) {
                    tumbleBumped = true
                    tumbleAv = -tumbleAv * 0.45f
                    sp.sx.vel -= 0.2f
                    sp.sy.vel += 0.2f
                    soundBridge?.playBounce(hitSpd * 2f)
                    pop("💫", 2, 40f)
                }
            } else if (bxBuffy > maxBX) {
                val hitSpd = abs(vxBuffy)
                bxBuffy = maxBX
                vxBuffy = -hitSpd * (if (mode == Mode.TUMBLE) 0.48f else 0.35f)
                if (mode == Mode.TUMBLE && hitSpd > 70f && !tumbleBumped) {
                    tumbleBumped = true
                    tumbleAv = -tumbleAv * 0.45f
                    sp.sx.vel -= 0.2f
                    sp.sy.vel += 0.2f
                    soundBridge?.playBounce(hitSpd * 2f)
                    pop("💫", 2, 40f)
                }
            }
        }

        if (!ball.active) return

        if (ball.cd > 0f) ball.cd = max(0f, ball.cd - dt)
        if (!ball.drag.active) {
            // Real 2D gravity projection from sensor tilt + slope rolling force
            if (sensorLive && abs(sensorTiltNorm) > 0.14f) {
                ball.vx += sensorGravityX * BALL_G * 0.65f * dt
            }
            // Magnus aerodynamic curve force in flight: F_m proportional to (omega x v)
            if (ball.y < ballFloorY - 2f) {
                ball.vy += clamp(ball.av * ball.vx * 0.00024f, -240f, 240f) * dt
                ball.vx -= clamp(ball.av * ball.vy * 0.00018f, -180f, 180f) * dt
            }
            ball.vy += BALL_G * sensorGravityY * dt
            // Quadratic aerodynamic drag + viscous air damping
            val speed = hypot(ball.vx, ball.vy)
            val airDrag = exp((-(0.18f + BALL_QUAD_AIR_DRAG * speed) * dt).toDouble()).toFloat()
            ball.vx *= airDrag
            ball.vy *= exp((-(0.08f + BALL_QUAD_AIR_DRAG * 0.5f * speed) * dt).toDouble()).toFloat()
            ball.av *= exp((-0.35f * dt).toDouble()).toFloat()
            ball.x += ball.vx * dt
            ball.y += ball.vy * dt
            ball.ang += ball.av * dt
        }

        // Floor bounce & pure-rolling transition
        if (ball.y >= ballFloorY) {
            ball.y = ballFloorY
            if (ball.vy > 55f) {
                val imp = bounceBallOffSurface(0f, -1f, BALL_RESTITUTION_FLOOR, BALL_SURFACE_FRICTION)
                emitBounceSfx(imp)
                ball.sq.vel += clamp(imp / 900f, 0.06f, 0.55f)
            } else {
                ball.vy = 0f
                // Exact Coulomb sliding/rolling contact friction coupling translation & spin
                val slip = ball.vx - ball.av * ballRadius
                val maxFrictionImpulse = 0.35f * BALL_G * sensorGravityY * dt
                val jt = clamp(-slip / 3.0f, -maxFrictionImpulse, maxFrictionImpulse)
                ball.vx += jt
                ball.av -= (2.0f * jt) / ballRadius
                val rollDrag = exp((-1.4f * dt).toDouble()).toFloat()
                ball.vx *= rollDrag
                ball.av *= rollDrag
                if (abs(ball.vx) < 1.5f && abs(ball.av) < 0.12f && (!sensorLive || abs(sensorTiltNorm) <= 0.14f)) {
                    ball.vx = 0f
                    ball.av = 0f
                }
            }
        }

        // Ceiling
        val ceilY = b.top + ballRadius + 2f
        if (ball.y <= ceilY) {
            ball.y = ceilY
            if (ball.vy < 0f) {
                val imp = bounceBallOffSurface(0f, 1f, BALL_RESTITUTION_CEIL, 0.22f)
                emitBounceSfx(imp)
                ball.sq.vel += clamp(imp / 950f, 0.05f, 0.45f)
            }
        }

        // Left / right walls
        val wallL = b.left + ballRadius + 2f
        val wallR = b.right - ballRadius - 2f
        if (ball.x <= wallL) {
            ball.x = wallL
            if (ball.vx < 0f) {
                val imp = bounceBallOffSurface(1f, 0f, BALL_RESTITUTION_WALL, 0.25f)
                emitBounceSfx(imp)
                ball.sq.vel -= clamp(imp / 950f, 0.05f, 0.45f)
            }
        } else if (ball.x >= wallR) {
            ball.x = wallR
            if (ball.vx > 0f) {
                val imp = bounceBallOffSurface(-1f, 0f, BALL_RESTITUTION_WALL, 0.25f)
                emitBounceSfx(imp)
                ball.sq.vel -= clamp(imp / 950f, 0.05f, 0.45f)
            }
        }

        // Buffy 1 <-> Ball rounded-box collision
        resolveBuffyBallCollision(
            isBuffy2 = false,
            b = b,
            minBX = minBX,
            maxBX = maxBX,
            wallL = wallL,
            wallR = wallR,
            ceilY = ceilY
        )

        // Buffy 2 (Dual mode)
        if (!b2.active) return
        if (b2.cd > 0f) b2.cd = max(0f, b2.cd - dt)
        if (b2.boostT > 0f) b2.boostT = max(0f, b2.boostT - dt)
        if (b2.confusedT > 0f) b2.confusedT = max(0f, b2.confusedT - dt)

        if (b2.held) {
            val prevB2x = b2.x
            val prevB2y = b2.y
            val kTrack = min(1f, dt * 24f)
            b2.x = clamp(b2.x + (b2.holdTargetX - b2.x) * kTrack, minBX, maxBX)
            b2.y = clamp(b2.y + (b2.holdTargetY - b2.y) * kTrack, b.buffyCeilY, 0f)
            b2.holdPeakY = min(b2.holdPeakY, b2.y)
            if (dt > 0.0005f) {
                b2.vx = clamp((b2.x - prevB2x) / dt, -680f, 680f)
                b2.vy = clamp((b2.y - prevB2y) / dt, -680f, 680f)
            }
        } else {
            if (b2.crashT > 0f) {
                b2.crashT = max(0f, b2.crashT - dt)
                b2.tumbleAng += (b2.crashDir * 0.34f - b2.tumbleAng) * min(1f, dt * 10f)
                if (b2.crashT <= 0f && b2.y >= 0f) {
                    b2.tumbleAng = 0f
                    b2.vy = -170f
                    sp2.sy.vel += 0.14f
                    sp2.sx.vel -= 0.12f
                }
            }

            if (!isPassiveBody(isBuffy2 = true)) {
                val yieldOffset2 = if ((ball.lastKicker == 2 && b2.cd > 0f) || (ball.lastKicker == 0 && b2.x >= bxBuffy)) {
                    if (b2.x >= bxBuffy) 70f else -70f
                } else 0f
                val b2Target = clamp(ball.x - 120f + yieldOffset2, minBX, maxBX)
                val dx2 = b2Target - b2.x
                val rally2 = when (ball.lastKicker) {
                    1 -> 1.22f
                    2 -> 0.72f
                    else -> 1f
                }
                val sp2Mult = (if (b2.boostT > 0f) 1.65f else 1f) * rally2
                if (abs(dx2) > 22f) {
                    b2.vx += clamp(dx2 * 6.6f * sp2Mult, -580f * sp2Mult, 580f * sp2Mult) * dt
                } else {
                    b2.vx *= exp((-7f * dt).toDouble()).toFloat()
                }
                val b2Center = 120f + b2.x
                val horizDist2 = abs(ball.x - b2Center)
                if (b2.y == 0f && horizDist2 in 14f..68f && ball.y < 118f && ball.vy > 20f && b2.cd <= 0f) {
                    b2.vy = -jumpVelocity * 0.88f
                    sp2.sy.vel += 0.14f
                    sp2.sx.vel -= 0.12f
                    soundBridge?.playBeep(310f, 580f, 0.13f, SfxWave.SINE, 0.04f)
                }
            } else {
                b2.vx *= exp((-6.5f * dt).toDouble()).toFloat()
            }

            if (b2.y < 0f || b2.vy != 0f) {
                b2.y += b2.vy * dt
                b2.vy += G * dt
                if (b2.y <= b.buffyCeilY) {
                    b2.y = b.buffyCeilY
                    if (b2.vy < 0f) {
                        b2.vy = 0f
                        sp2.sy.vel -= 0.12f
                        sp2.sx.vel += 0.12f
                    }
                }
                if (b2.y >= 0f) {
                    val impact2 = abs(b2.vy)
                    b2.y = 0f
                    b2.vy = 0f
                    when (classifyDropOutcome(b2.crashArmed, b2.holdPeakY, impact2)) {
                        DropLandingOutcome.CRASH -> enterCrash2(impact2)
                        DropLandingOutcome.MEDIUM_BUMP -> applyMediumDropBump(isBuffy2 = true, impactSpeed = impact2)
                        DropLandingOutcome.SAFE_LOW -> {
                            b2.crashArmed = false
                            sp2.sy.vel -= 0.14f
                            sp2.sx.vel += 0.13f
                            soundBridge?.playBeep(175f, 90f, 0.09f, SfxWave.SINE, 0.035f)
                        }
                    }
                }
            }

            val maxV2 = if (b2.boostT > 0f) 540f else 390f
            b2.vx *= exp(((if (b2.y < 0f) -1.2f else -3.2f) * dt).toDouble()).toFloat()
            b2.vx = clamp(b2.vx, -maxV2, maxV2)
            b2.x += b2.vx * dt
            if (b2.x < minBX) {
                b2.x = minBX
                b2.vx = abs(b2.vx) * 0.4f
            } else if (b2.x > maxBX) {
                b2.x = maxBX
                b2.vx = -abs(b2.vx) * 0.4f
            }
        }

        // Buffy 1 <-> Buffy 2 true 2D elastic collision (horizontal + vertical)
        val sepX = b2.x - bxBuffy
        val sepY = b2.y - y
        val minSepX = min(118f, max(64f, (maxBX - minBX) * 0.45f))
        if (abs(sepX) < minSepX && abs(sepY) < BUFFY_MIN_SEP_Y) {
            val hold1 = mode == Mode.HELD
            val hold2 = b2.held
            val overlapX = minSepX - abs(sepX)
            val overlapY = BUFFY_MIN_SEP_Y - abs(sepY)
            if (overlapX <= overlapY) {
                val dir = if (sepX >= 0f) 1f else -1f
                val (nextBx, nextB2x) = resolveDualHorizontalPair(
                    bxBuffy,
                    b2.x,
                    dir * (overlapX + 0.8f),
                    minBX,
                    maxBX,
                    hold1,
                    hold2
                )
                bxBuffy = nextBx
                b2.x = nextB2x

                val relVx = (b2.vx - vxBuffy) * dir
                if (relVx < 0f) {
                    val e = 0.75f
                    val imp = -(1f + e) * relVx * 0.5f
                    if (!hold1) vxBuffy -= imp * dir
                    if (!hold2) b2.vx += imp * dir
                    if (bumpCd <= 0f) {
                        bumpCd = 0.45f
                        val hitMag = abs(relVx)
                        sp.sx.vel -= 0.18f
                        sp.sy.vel += 0.18f
                        sp2.sx.vel -= 0.18f
                        sp2.sy.vel += 0.18f
                        sp2.bow.vel += dir * 12f
                        emitBounceSfx(max(260f, hitMag * 1.8f))
                        pop("💥", 1, 36f)
                        boost1T = 0.75f
                        b2.boostT = 0.85f
                        if (!hold2 && b2.crashT <= 0f && hitMag > 160f && b2.y == 0f) b2.vy = -220f
                        if (random.nextFloat() < 0.4f) {
                            uiBridge?.onSay(MSG_DUAL_BUMP, 2000L)
                        }
                    }
                }
            } else {
                // Vertical bounce & guaranteed lateral slide-off so neither Buffy gets stuck on top of the other
                var slideDir = if (abs(sepX) >= 1.5f) {
                    if (sepX > 0f) 1f else -1f
                } else {
                    if (bxBuffy > (minBX + maxBX) * 0.5f) -1f else 1f
                }
                if (slideDir < 0f && (bxBuffy - minBX) > 30f && (maxBX - b2.x) < 16f) slideDir = -1f
                else if (slideDir > 0f && (bxBuffy - minBX) < 16f && (maxBX - b2.x) > 30f) slideDir = 1f

                val (nextBx, nextB2x) = resolveDualHorizontalPair(
                    bxBuffy,
                    b2.x,
                    slideDir * 12f,
                    minBX,
                    maxBX,
                    hold1,
                    hold2
                )
                bxBuffy = nextBx
                b2.x = nextB2x

                val b1OnTop = y < b2.y
                if (b1OnTop) {
                    if (!hold1) y = clamp(b2.y - BUFFY_MIN_SEP_Y, b.buffyCeilY, 0f)
                    else b2.y = clamp(y + BUFFY_MIN_SEP_Y, b.buffyCeilY, 0f)
                } else {
                    if (!hold2) b2.y = clamp(y - BUFFY_MIN_SEP_Y, b.buffyCeilY, 0f)
                    else y = clamp(b2.y + BUFFY_MIN_SEP_Y, b.buffyCeilY, 0f)
                }
                val vDir = if (b1OnTop) 1f else -1f
                val relVy = (b2.vy - vy) * vDir
                val reboundSpeed = max(230f, abs(relVy) * 0.65f + 140f)
                if (b1OnTop) {
                    if (!hold1) {
                        vy = min(vy, -reboundSpeed)
                        if (!isPassiveBody(false) && mode != Mode.DANCE) {
                            mode = Mode.AIR
                            hops = 0
                            mt = 0f
                        }
                        vxBuffy = clamp(vxBuffy - slideDir * 145f, -420f, 420f)
                    }
                    if (!hold2) b2.vx = clamp(b2.vx + slideDir * 110f, -420f, 420f)
                } else {
                    if (!hold2) {
                        b2.vy = min(b2.vy, -reboundSpeed)
                        b2.vx = clamp(b2.vx + slideDir * 145f, -420f, 420f)
                    }
                    if (!hold1) vxBuffy = clamp(vxBuffy - slideDir * 110f, -420f, 420f)
                }
                if (bumpCd <= 0f) {
                    bumpCd = 0.45f
                    sp.sy.vel -= 0.16f
                    sp.sx.vel += 0.16f
                    sp2.sy.vel -= 0.16f
                    sp2.sx.vel += 0.16f
                    emitBounceSfx(max(240f, abs(relVy)))
                    pop("💥", 1, 36f)
                }
            }
        }

        // Buffy 2 <-> Ball rounded-box collision
        val hitB2 = resolveBuffyBallCollision(
            isBuffy2 = true,
            b = b,
            minBX = minBX,
            maxBX = maxBX,
            wallL = wallL,
            wallR = wallR,
            ceilY = ceilY
        )

        // Dual pinch guard: if Buffy 2 pushed the ball into Buffy 1, separate cleanly & pop ball up
        if (hitB2) {
            if (resolveBuffyBallCollision(
                    isBuffy2 = false,
                    b = b,
                    minBX = minBX,
                    maxBX = maxBX,
                    wallL = wallL,
                    wallR = wallR,
                    ceilY = ceilY,
                    allowKickAndSfx = false
                )
            ) {
                ball.vy = min(ball.vy, -340f)
                ball.y = clamp(ball.y - 6f, ceilY, ballFloorY)
            }
        }
    }

    private fun applyPose(dt: Float, nowSec: Double, t: Float, dragHoldNowMs: Double) {
        val k = mainSpringK
        val d = SPRING_D_MAIN
        val sxv = sp.sx.step(pt.sx, k, d, dt)
        val syv = sp.sy.step(pt.sy, k, d, dt)
        val lean = clamp(vxBuffy * 0.032f, -10f, 10f)
        val rotv = sp.rot.step(pt.rot + lean, k * 0.7f, d, dt)
        val alv = sp.al.step(pt.aL, k * 0.9f, d, dt)
        val arv = sp.ar.step(pt.aR, k * 0.9f, d, dt)
        val spv = sp.spread.step(pt.spread, k, d, dt)
        val shv = sp.sh.step(pt.sh, k, d, dt)
        val klv = sp.kickL.step(pt.kickL, SPRING_K_KICK, SPRING_D_KICK, dt)
        val krv = sp.kickR.step(pt.kickR, SPRING_K_KICK, SPRING_D_KICK, dt)

        pose.bx = bxBuffy
        pose.by = y
        pose.rotDeg = rotv
        pose.tumbleDeg = tumbleAng * RAD_TO_DEG
        pose.sx = sxv
        pose.sy = syv
        pose.armLDeg = alv
        pose.armRDeg = -arv
        pose.footLOffsetX = -spv - klv * 0.6f
        pose.footLOffsetY = -klv * 0.45f
        pose.footROffsetX = spv + krv * 0.6f
        pose.footROffsetY = -krv * 0.45f
        pose.dizzySpinDeg = (t * 420f) % 360f
        if (mode == Mode.CONFUSED) {
            val fade = clamp(confusedT / 0.45f, 0f, 1f)
            pose.shakeActive = true
            pose.shakeJitterX = sin(t * 68f) * 4.5f * fade
            pose.shakeJitterY = cos(t * 53f) * 2.0f * fade
        } else {
            pose.shakeActive = false
            pose.shakeJitterX = 0f
            pose.shakeJitterY = 0f
        }

        val ssc = max(0.55f, 1f + (-y) / 300f) * (1f + (shv - 1f) * 0.6f)
        pose.shadowScale = ssc
        pose.shadowOpacity = clamp(0.95f * ssc, 0.35f, 1f)
        pose.cheekAlpha = pt.cheek
        pose.tailDeg = pt.tail - vxBuffy * 0.04f + sin(t * 2.2f) * 2.6f

        if (ball.active && mode != Mode.SLEEP) {
            tx = clamp((ball.x - (120f + bxBuffy)) / 32f, -4.5f, 4.5f)
            ty = clamp((ball.y - (138f + y)) / 38f, -3.5f, 3.5f)
        }
        val lk = min(1f, dt * 12f)
        lx += (tx - lx) * lk
        ly += (ty - ly) * lk
        pose.pupilX = lx
        pose.pupilY = ly

        // Buffy 2
        pose.b2Active = b2.active
        if (b2.active) {
            val b2b = sin(t * 2.4f + 1.2f)
            val run2 = sin(t * 12.5f) * clamp(abs(b2.vx) / 180f, 0f, 1f)
            var aL2 = 4f + 3f * sin(t * 1.6f + 1f) + run2 * 28f
            var aR2 = 4f - 3f * sin(t * 1.6f + 1f) - run2 * 28f
            var kL2 = 0f
            var kR2 = 0f
            var m2 = MouthShape.SMILE
            var e2 = EyeVariant.OPEN
            var rotExtra2 = 0f
            var sx2T = 1f - 0.012f * b2b
            var sy2T = 1f + 0.02f * b2b

            if (b2.held) {
                val flap2 = sin(t * 24f + 0.6f)
                rotExtra2 = clamp(b2.vx * 0.04f, -22f, 22f)
                sy2T = 1f + clamp(abs(b2.vy) / 5500f, 0f, 0.08f)
                sx2T = 2f - sy2T
                aL2 = 94f + flap2 * 34f
                aR2 = 94f + flap2 * 34f
                m2 = MouthShape.OPEN_O
            } else if (b2.crashT > 0f) {
                sx2T = 1.16f
                sy2T = 0.84f
                aL2 = 112f
                aR2 = 112f
                e2 = EyeVariant.CRASH_X
                m2 = MouthShape.OPEN_O
            } else if (b2.confusedT > 0f) {
                rotExtra2 = sin(t * 25f + 0.7f) * 8.5f + sin(t * 11f) * 4.5f
                sx2T = 1f + sin(t * 20f) * 0.045f
                sy2T = 1f - sin(t * 20f) * 0.045f
                aL2 = 54f + sin(t * 19f) * 28f
                aR2 = 54f - sin(t * 19f) * 28f
                e2 = EyeVariant.DIZZY_SPIRAL
                m2 = MouthShape.DIZZY_WAVY
            } else if (b2.y < 0f) {
                sy2T = 1f + min(0.06f, abs(b2.vy) / 9000f)
                sx2T = 2f - sy2T
                val arm2 = clamp(92f + b2.vy * 0.038f, 68f, 128f)
                aL2 = arm2
                aR2 = arm2
                m2 = MouthShape.OPEN_O
            }
            if (b2.kickT > 0f) {
                b2.kickT = max(0f, b2.kickT - dt)
                val kp2 = sin(clamp(b2.kickT / 0.26f, 0f, 1f) * PI.toFloat()) * clamp(b2.kickPow, 0.45f, 1.25f)
                if (b2.kickSide < 0) kL2 = 20f * kp2 else kR2 = 20f * kp2
                aL2 += 30f * kp2
                aR2 += 30f * kp2
                if (b2.kickPow > 0.65f && e2 == EyeVariant.OPEN) m2 = MouthShape.OPEN_O
            }
            if (b2.boostT > 0f && e2 == EyeVariant.OPEN) m2 = MouthShape.OPEN_O

            val sx2v = sp2.sx.step(sx2T, k, d, dt)
            val sy2v = sp2.sy.step(sy2T, k, d, dt)
            val lean2 = clamp(b2.vx * 0.034f, -11f, 11f) + rotExtra2
            val rot2v = sp2.rot.step(lean2, k * 0.7f, d, dt)
            val al2v = sp2.al.step(aL2, k * 0.9f, d, dt)
            val ar2v = sp2.ar.step(aR2, k * 0.9f, d, dt)
            val kl2v = sp2.kickL.step(kL2, SPRING_K_KICK, SPRING_D_KICK, dt)
            val kr2v = sp2.kickR.step(kR2, SPRING_K_KICK, SPRING_D_KICK, dt)
            val bowTarget = clamp(-b2.vx * 0.035f, -14f, 14f) + sin(t * 3.2f) * 2.2f
            val bowV = sp2.bow.step(bowTarget, SPRING_K_BOW, SPRING_D_BOW, dt)

            pose.b2x = b2.x
            pose.b2y = b2.y
            pose.b2RotDeg = rot2v
            pose.b2TumbleDeg = b2.tumbleAng * RAD_TO_DEG
            pose.b2sx = sx2v
            pose.b2sy = sy2v
            pose.b2ArmLDeg = al2v
            pose.b2ArmRDeg = -ar2v
            pose.b2FootLOffsetX = -kl2v * 0.6f
            pose.b2FootLOffsetY = -kl2v * 0.45f
            pose.b2FootROffsetX = kr2v * 0.6f
            pose.b2FootROffsetY = -kr2v * 0.45f
            pose.b2BowDeg = bowV
            pose.b2TailDeg = -b2.vx * 0.04f + sin(t * 2.4f + 1f) * 2.6f
            if (b2.confusedT > 0f) {
                val fade2 = clamp(b2.confusedT / 0.45f, 0f, 1f)
                pose.b2ShakeActive = true
                pose.b2ShakeJitterX = sin(t * 68f + 1.1f) * 4.5f * fade2
                pose.b2ShakeJitterY = cos(t * 53f + 0.5f) * 2.0f * fade2
            } else {
                pose.b2ShakeActive = false
                pose.b2ShakeJitterX = 0f
                pose.b2ShakeJitterY = 0f
            }

            val ssc2 = max(0.55f, 1f + (-b2.y) / 300f)
            pose.b2ShadowScale = ssc2
            pose.b2ShadowOpacity = clamp(0.95f * ssc2, 0.35f, 1f)

            val tx2 = if (b2.held) clamp(b2.vx / 110f, -4.5f, 4.5f) else clamp((ball.x - (120f + b2.x)) / 32f, -4.5f, 4.5f)
            val ty2 = if (b2.held) clamp(b2.vy / 130f, -3.5f, 3.5f) else clamp((ball.y - (138f + b2.y)) / 38f, -3.5f, 3.5f)
            b2.lx += (tx2 - b2.lx) * lk
            b2.ly += (ty2 - b2.ly) * lk
            pose.b2PupilX = b2.lx
            pose.b2PupilY = b2.ly

            if (nowSec > b2.nb) {
                b2.bl = nowSec + 0.11
                b2.nb = nowSec + 2.4 + random.nextDouble() * 3.2
            }
            b2.blink = mode == Mode.SLEEP || nowSec < b2.bl
            if (e2 == EyeVariant.OPEN && b2.blink) {
                e2 = EyeVariant.BLINK
            }
            b2.eye = e2
            pose.b2Eye = e2
            b2.mouth = m2
            pose.b2Mouth = m2
        }

        // Football render state
        pose.ballActive = ball.active
        if (ball.active) {
            val sqTarget = if (ball.drag.active) {
                clamp(((dragHoldNowMs - ball.drag.t0Ms) / 1200.0).toFloat(), 0f, 0.16f)
            } else {
                0f
            }
            val bsq = clamp(ball.sq.step(sqTarget, SPRING_K_BALL_SQ, SPRING_D_BALL_SQ, dt), -0.22f, 0.22f)
            pose.ballX = ball.x
            pose.ballY = ball.y
            pose.ballScaleX = (1f + bsq) * ballScale
            pose.ballScaleY = (1f - bsq) * ballScale
            pose.ballRotDeg = ball.ang * RAD_TO_DEG
            val bAlt = max(0f, ballFloorY - ball.y)
            val bsc = clamp(1f - bAlt / 360f, 0.35f, 1f) * ballScale
            pose.ballShadowScale = bsc
            pose.ballShadowOpacity = clamp(0.95f * bsc, 0.25f, 1f)
        }

        // Face & Mouth
        var f = pt.face
        val m = pt.mouth
        if (mode == Mode.SLEEP) {
            f = EyeVariant.SLEEP
        } else if (nowSec < bl && f == EyeVariant.OPEN) {
            f = EyeVariant.BLINK
        }
        pose.eye = f
        if (mode == Mode.TALK) {
            val open = clamp(sp.mouth.step(voiceAmp, SPRING_K_MOUTH_TALK, SPRING_D_MOUTH_TALK, dt), 0f, 1f)
            pose.mouth = MouthShape.SYNC
            pose.mouthOpen = open
        } else {
            sp.mouth.step(0f, SPRING_K_MOUTH_IDLE, SPRING_D_MOUTH_IDLE, dt)
            pose.mouth = if (mode == Mode.SLEEP) MouthShape.SLEEP_Z else m
            pose.mouthOpen = 0f
        }
    }

    private fun <T> pick(list: List<T>): T = list[random.nextInt(list.size)]

    companion object {
        fun clamp(v: Float, a: Float, b: Float): Float = if (v < a) a else if (v > b) b else v
        fun clampInt(v: Int, a: Int, b: Int): Int = if (v < a) a else if (v > b) b else v
    }
}
