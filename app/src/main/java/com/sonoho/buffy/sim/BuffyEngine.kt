package com.sonoho.buffy.sim

import com.sonoho.buffy.sim.Constants.AUDIO_FRAME_MS
import com.sonoho.buffy.sim.Constants.AUTO_SLEEP_SEC
import com.sonoho.buffy.sim.Constants.BALL_G
import com.sonoho.buffy.sim.Constants.BALL_STEP_PCT
import com.sonoho.buffy.sim.Constants.BASE_BR
import com.sonoho.buffy.sim.Constants.BUFFY_BODY_HALF_H
import com.sonoho.buffy.sim.Constants.BUFFY_BODY_HALF_W
import com.sonoho.buffy.sim.Constants.BUFFY_CENTER_X
import com.sonoho.buffy.sim.Constants.BUFFY_CENTER_Y
import com.sonoho.buffy.sim.Constants.BUFFY_MIN_SEP_Y
import com.sonoho.buffy.sim.Constants.BUFFY_STEP_PX
import com.sonoho.buffy.sim.Constants.DEFAULT_BALL_PCT
import com.sonoho.buffy.sim.Constants.DEFAULT_BUFFY_PX
import com.sonoho.buffy.sim.Constants.FLOOR_Y
import com.sonoho.buffy.sim.Constants.G
import com.sonoho.buffy.sim.Constants.IDLE_MESSAGES
import com.sonoho.buffy.sim.Constants.KICK_MESSAGES
import com.sonoho.buffy.sim.Constants.MAX_BALL_PCT
import com.sonoho.buffy.sim.Constants.MAX_BUFFY_PX
import com.sonoho.buffy.sim.Constants.MAX_DT
import com.sonoho.buffy.sim.Constants.MIN_BALL_PCT
import com.sonoho.buffy.sim.Constants.MIN_BUFFY_PX
import com.sonoho.buffy.sim.Constants.MSG_DANCE
import com.sonoho.buffy.sim.Constants.MSG_DUAL_BUMP
import com.sonoho.buffy.sim.Constants.MSG_DUAL_END
import com.sonoho.buffy.sim.Constants.MSG_DUAL_START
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
import com.sonoho.buffy.sim.Constants.POKE_MESSAGES
import com.sonoho.buffy.sim.Constants.RAD_TO_DEG
import com.sonoho.buffy.sim.Constants.SENSOR_COOLDOWN_SEC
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
    var lastSensorTriggerSec: Double = -10.0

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
        if (mode == Mode.TUMBLE) return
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
        if (mode == Mode.TUMBLE) return
        if (mode == Mode.LISTEN || mode == Mode.TALK) {
            uiBridge?.onStopVoiceRequested()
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
            sp2.sy.vel += 0.18f
            sp2.sx.vel -= 0.15f
            uiBridge?.onSay(MSG_DUAL_START, 4000L)
            pop("🎀", 3, 50f, b2.x)
            soundBridge?.playBeep(520f, 780f, 0.14f, SfxWave.TRIANGLE, 0.06f)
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
        if (mode == Mode.SLEEP) wake()
        if (b2.active && b2.y == 0f) {
            b2.vy = -jumpVelocity * 0.9f
            b2.boostT = 0.6f
            sp2.sy.vel += 0.16f
            sp2.sx.vel -= 0.14f
            sp2.bow.vel += 12f
            soundBridge?.playBeep(320f, 620f, 0.14f, SfxWave.SINE, 0.05f)
            pop("🎀", 2, 40f, b2.x)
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
        if (ball.active || mode == Mode.TUMBLE) return
        if (mode == Mode.SLEEP) wake()
        mode = Mode.LISTEN
        mt = 0f
        micLevel = 0f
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
        if (mode == Mode.LISTEN || mode == Mode.TALK) {
            uiBridge?.onStopVoiceRequested()
        }
        if (mode != Mode.TUMBLE) {
            prevMode = when (mode) {
                Mode.DANCE, Mode.WAVE, Mode.SLEEP -> mode
                else -> Mode.IDLE
            }
        }
        if (mode == Mode.SLEEP) {
            uiBridge?.onSleepChanged(false)
        }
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
            b2.vx += tumbleDir * 260f
            b2.vy = -260f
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

        var nextState = sensorState
        if (deg > TILT_HIGH_DEG) nextState = SensorOrientationState.LAND_RIGHT
        else if (deg < -TILT_HIGH_DEG) nextState = SensorOrientationState.LAND_LEFT
        else if (abs(deg) < TILT_LOW_DEG) nextState = SensorOrientationState.PORTRAIT

        if (nextState != sensorState && (nowSec - lastSensorTriggerSec) > SENSOR_COOLDOWN_SEC) {
            val prev = sensorState
            sensorState = nextState
            lastSensorTriggerSec = nowSec
            val dir = when (nextState) {
                SensorOrientationState.LAND_RIGHT -> 1
                SensorOrientationState.LAND_LEFT -> -1
                SensorOrientationState.PORTRAIT -> if (prev == SensorOrientationState.LAND_RIGHT) -1 else 1
            }
            triggerOrientationTumble(dir, nextState != SensorOrientationState.PORTRAIT)
        }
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

        mt += dt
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

        stepPhysics(dt)

        when (mode) {
            Mode.IDLE -> {
                if (y < 0f) {
                    y = min(0f, y + 180f * dt)
                    vy = 0f
                }
                val b = sin(t * 2.2f)
                val runSwing = sin(t * 12f) * clamp(abs(vxBuffy) / 180f, 0f, 1f)
                pt.sy = 1f + 0.02f * b
                pt.sx = 1f - 0.012f * b
                pt.rot = sin(t * 0.8f) * 1.1f
                pt.aL = 4f + 3f * sin(t * 1.5f) + runSwing * 26f
                pt.aR = 4f - 3f * sin(t * 1.5f) - runSwing * 26f
                pt.cheek = 0.35f
                pt.tail = b * 2f
            }
            Mode.SLEEP -> {
                if (y < 0f) {
                    y = min(0f, y + 220f * dt)
                    vy = 0f
                }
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
                pt.sy = 1f + min(0.06f, abs(vy) / 9000f)
                pt.sx = 2f - pt.sy
                val armDrag = clamp(92f + vy * 0.038f, 68f, 128f)
                pt.aL = armDrag
                pt.aR = armDrag
                pt.spread = 5f
                pt.mouth = MouthShape.OPEN_O
                if (y >= 0f) {
                    y = 0f
                    vy = 0f
                    hitCeil = false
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
                if (y >= 0f) {
                    y = 0f
                    vy = -(if (reducedMotion) 110f else 250f)
                    sp.sy.vel -= 0.11f
                    sp.sx.vel += 0.11f
                }
                vxBuffy += s * (if (reducedMotion) 55f else 190f) * dt
                pt.rot = s * (if (reducedMotion) 1.5f else 5.5f)
                pt.sy = 1f + min(0.05f, abs(vy) / 9000f)
                pt.sx = 2f - pt.sy
                pt.aL = 58f + 46f * s
                pt.aR = 58f - 46f * s
                pt.spread = 4f * abs(s)
                pt.mouth = MouthShape.OPEN_O
                pt.cheek = 0.55f
                if (random.nextFloat() < 0.04f) pop("✨")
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
            Mode.WAVE -> {
                val w = sin(t * 13f)
                pt.aR = 112f + 24f * w
                pt.aL = 16f - 4f * w
                pt.rot = -4.2f - 2.2f * w
                pt.sy = 1.015f + 0.015f * w
                pt.sx = 0.99f - 0.01f * w
                pt.tail = -w * 6f
                if (y < 0f) {
                    y = min(0f, y + 220f * dt)
                    vy = 0f
                }
                pt.mouth = MouthShape.OPEN_O
                if (mt > 2.2f) mode = Mode.IDLE
            }
            Mode.LISTEN -> {
                touchActivity(nowSec)
                if (micLevel > 0.14f) {
                    sp.sy.vel += micLevel * 0.09f
                    sp.sx.vel -= micLevel * 0.08f
                }
                pt.rot = 4.5f + sin(t * 2.8f) * 2f
                pt.aL = 26f + micLevel * 24f
                pt.aR = 26f + micLevel * 24f
                pt.sy = 1.02f + micLevel * 0.05f
                pt.sx = 0.98f - micLevel * 0.04f
                pt.cheek = 0.5f
                pt.tail = sin(t * 5f) * 5f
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
                if (y < 0f || vy < 0f) {
                    y += vy * dt
                    vy += G * dt
                    if (y >= 0f) {
                        y = 0f
                        vy = 0f
                        sp.sy.vel -= 0.1f
                        sp.sx.vel += 0.1f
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
                        val wob = sin(tumbleT * 28f) * 3f
                        pt.rot = tumbleDir * 8f + wob
                        pt.sx = 1.05f
                        pt.sy = 0.95f
                        pt.aL = 75f
                        pt.aR = 75f
                        pt.mouth = MouthShape.OPEN_O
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
                        pt.aL = 120f
                        pt.aR = 120f
                        pt.mouth = MouthShape.OPEN_O
                        pt.cheek = 0.55f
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
                        pt.aL = 45f
                        pt.aR = 45f
                        pt.mouth = MouthShape.OPEN_O
                        pt.cheek = 0.5f
                        if (tumbleT >= 0.42f) {
                            tumblePhase = TumblePhase.RECOVER
                            tumbleT = 0f
                            vy = -210f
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
                        pt.aL = 32f
                        pt.aR = 32f
                        pt.mouth = MouthShape.SMILE
                        if (tumbleT >= 0.48f && y == 0f) {
                            tumbleAng = 0f
                            tumbleAv = 0f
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
        }

        if (mode != Mode.TUMBLE && tumbleAng != 0f) {
            tumbleAng *= exp((-12f * dt).toDouble()).toFloat()
            if (abs(tumbleAng) < 0.005f) tumbleAng = 0f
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

    private fun stepPhysics(dt: Float) {
        val b = bounds
        val minBX = b.left + 74f - 120f
        val maxBX = b.right - 74f - 120f

        if (boost1T > 0f) boost1T = max(0f, boost1T - dt)
        if (bumpCd > 0f) bumpCd = max(0f, bumpCd - dt)

        if (ball.active && mode != Mode.SLEEP && mode != Mode.TUMBLE) {
            touchActivity()
            val targetX = clamp(ball.x - 120f, minBX, maxBX)
            val dx = targetX - bxBuffy
            val dist = abs(dx)
            val rally1 = when {
                b2.active && ball.lastKicker == 1 -> 0.82f
                b2.active && ball.lastKicker == 2 -> 1.18f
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
            val horizNear = abs(ball.x - bxCenter) < 62f
            if (mode == Mode.IDLE && horizNear && ball.y < 95f && ball.vy > 20f && ball.cd <= 0f) {
                jump(1, 0.88f)
            }
        } else if (mode != Mode.DANCE && mode != Mode.TUMBLE) {
            vxBuffy += (-bxBuffy * 9f) * dt
            vxBuffy *= exp((-6.2f * dt).toDouble()).toFloat()
            if (abs(bxBuffy) < 0.3f && abs(vxBuffy) < 1f) {
                bxBuffy = 0f
                vxBuffy = 0f
            }
        }

        val maxV1 = if (boost1T > 0f) 520f else 380f
        vxBuffy *= exp(((if (mode == Mode.AIR) -1.2f else -3.2f) * dt).toDouble()).toFloat()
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

        if (!ball.active) return

        if (ball.cd > 0f) ball.cd = max(0f, ball.cd - dt)
        if (!ball.drag.active) {
            if (sensorLive && abs(sensorTiltNorm) > 0.18f) {
                ball.vx += sensorTiltNorm * 340f * dt
            }
            if (ball.y < ballFloorY - 2f) {
                ball.vy += clamp(ball.av * ball.vx * 0.00022f, -220f, 220f) * dt
                ball.vx -= clamp(ball.av * ball.vy * 0.00014f, -160f, 160f) * dt
            }
            ball.vy += BALL_G * dt
            ball.vx *= exp((-0.18f * dt).toDouble()).toFloat()
            ball.vy *= exp((-0.08f * dt).toDouble()).toFloat()
            ball.av *= exp((-0.35f * dt).toDouble()).toFloat()
            ball.x += ball.vx * dt
            ball.y += ball.vy * dt
            ball.ang += ball.av * dt
        }

        // Floor
        if (ball.y >= ballFloorY) {
            ball.y = ballFloorY
            if (ball.vy > 55f) {
                val imp = ball.vy
                soundBridge?.playBounce(imp)
                ball.sq.vel += clamp(imp / 900f, 0.06f, 0.55f)
                ball.vy = -imp * 0.72f
                ball.vx *= 0.93f
                ball.av = ball.vx / ballRadius
            } else {
                ball.vy = 0f
                ball.vx *= exp((-1.7f * dt).toDouble()).toFloat()
                ball.av = ball.vx / ballRadius
            }
        }

        // Ceiling
        val ceilY = b.top + ballRadius + 2f
        if (ball.y <= ceilY) {
            ball.y = ceilY
            if (ball.vy < 0f) {
                val imp = abs(ball.vy)
                soundBridge?.playBounce(imp)
                ball.sq.vel += clamp(imp / 950f, 0.05f, 0.45f)
                ball.vy = imp * 0.62f
                ball.av *= 0.82f
            }
        }

        // Left / right walls
        val wallL = b.left + ballRadius + 2f
        val wallR = b.right - ballRadius - 2f
        if (ball.x <= wallL) {
            ball.x = wallL
            if (ball.vx < 0f) {
                val imp = abs(ball.vx)
                soundBridge?.playBounce(imp)
                ball.sq.vel -= clamp(imp / 950f, 0.05f, 0.45f)
                ball.vx = imp * 0.76f
                ball.av = ball.vx / ballRadius
            }
        } else if (ball.x >= wallR) {
            ball.x = wallR
            if (ball.vx > 0f) {
                val imp = abs(ball.vx)
                soundBridge?.playBounce(imp)
                ball.sq.vel -= clamp(imp / 950f, 0.05f, 0.45f)
                ball.vx = -imp * 0.76f
                ball.av = ball.vx / ballRadius
            }
        }

        // Buffy 1 <-> Ball collision
        val cx = BUFFY_CENTER_X + bxBuffy
        val cy = BUFFY_CENTER_Y + y
        val qx = clamp(ball.x, cx - BUFFY_BODY_HALF_W, cx + BUFFY_BODY_HALF_W)
        val qy = clamp(ball.y, cy - BUFFY_BODY_HALF_H, cy + BUFFY_BODY_HALF_H)
        val dx = ball.x - qx
        val dy = ball.y - qy
        val distSq = dx * dx + dy * dy
        if (distSq < ballRadius * ballRadius) {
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
            val pen = ballRadius - dist + 0.5f
            ball.x = clamp(ball.x + nx * pen, wallL, wallR)
            ball.y = clamp(ball.y + ny * pen, ceilY, ballFloorY)

            val rvx = ball.vx - vxBuffy
            val rvy = ball.vy - vy
            val vn = rvx * nx + rvy * ny
            if (vn < 0f) {
                val rest = 0.74f
                ball.vx -= (1f + rest) * vn * nx
                ball.vy -= (1f + rest) * vn * ny
            }

            if (mode != Mode.SLEEP && ball.cd <= 0f) {
                ball.cd = 0.22f
                val isHeader = ny < -0.45f || ball.y < cy - 15f
                var kickDir = if (ball.x >= cx) 1 else -1
                if (ball.x < b.left + 72f) kickDir = 1
                else if (ball.x > b.right - 72f) kickDir = -1
                val runSpd = abs(vxBuffy)
                val rawPow = clamp(
                    0.36f + (runSpd / 360f) * 0.72f + (if (boost1T > 0f) 0.32f else 0f) + (abs(vn) / 700f) * 0.22f,
                    0.34f,
                    1.38f
                )
                if (isHeader) {
                    val jumpPow = clamp(0.45f + abs(vy) / 700f + runSpd / 600f, 0.45f, 1.25f)
                    ball.vy = min(ball.vy, -(280f + jumpPow * 240f))
                    ball.vx += kickDir * (85f + jumpPow * 135f) + vxBuffy * 0.4f
                    ball.av = (ball.vx / ballRadius) * (0.9f + jumpPow * 0.35f)
                    ball.sq.vel += jumpPow * 0.36f
                    sp.sy.vel -= 0.12f * jumpPow
                    sp.sx.vel += 0.11f * jumpPow
                    soundBridge?.playKick(jumpPow * 0.85f)
                    if (jumpPow > 0.8f) pop("✨", 2, 40f)
                } else {
                    val isSoft = rawPow < 0.58f
                    ball.vx = kickDir * (145f + rawPow * 275f) + vxBuffy * 0.35f
                    ball.vy = min(ball.vy, -(if (isSoft) 210f + rawPow * 170f else 320f + rawPow * 245f))
                    ball.av = (ball.vx / ballRadius) * (1f + rawPow * 0.45f)
                    ball.sq.vel -= rawPow * 0.42f
                    ball.lastKicker = 1
                    vxBuffy -= kickDir * (22f + rawPow * 48f)
                    sp.sx.vel += 0.11f * rawPow
                    sp.sy.vel -= 0.1f * rawPow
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
        }

        // Buffy 2 (Dual mode)
        if (!b2.active) return
        if (b2.cd > 0f) b2.cd = max(0f, b2.cd - dt)
        if (b2.boostT > 0f) b2.boostT = max(0f, b2.boostT - dt)

        if (mode != Mode.SLEEP && mode != Mode.TUMBLE) {
            val b2Target = clamp(ball.x - 120f, minBX, maxBX)
            val dx2 = b2Target - b2.x
            val rally2 = when (ball.lastKicker) {
                1 -> 1.2f
                2 -> 0.82f
                else -> 1f
            }
            val sp2Mult = (if (b2.boostT > 0f) 1.65f else 1f) * rally2
            if (abs(dx2) > 22f) {
                b2.vx += clamp(dx2 * 6.6f * sp2Mult, -580f * sp2Mult, 580f * sp2Mult) * dt
            } else {
                b2.vx *= exp((-7f * dt).toDouble()).toFloat()
            }
            val b2Center = 120f + b2.x
            if (b2.y == 0f && abs(ball.x - b2Center) < 64f && ball.y < 98f && ball.vy > 20f && b2.cd <= 0f) {
                b2.vy = -jumpVelocity * 0.88f
                sp2.sy.vel += 0.14f
                sp2.sx.vel -= 0.12f
                soundBridge?.playBeep(310f, 580f, 0.13f, SfxWave.SINE, 0.04f)
            }
        } else {
            b2.vx *= exp((-6f * dt).toDouble()).toFloat()
        }

        if (b2.y < 0f || b2.vy < 0f) {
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
                b2.y = 0f
                b2.vy = 0f
                sp2.sy.vel -= 0.14f
                sp2.sx.vel += 0.13f
                soundBridge?.playBeep(175f, 90f, 0.09f, SfxWave.SINE, 0.035f)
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

        // Buffy 1 <-> Buffy 2 elastic collision
        val sepX = (120f + b2.x) - (120f + bxBuffy)
        val sepY = (134f + b2.y) - (134f + y)
        val minSepX = min(118f, max(84f, (maxBX - minBX) * 0.42f))
        if (abs(sepX) < minSepX && abs(sepY) < BUFFY_MIN_SEP_Y) {
            val dir = if (sepX >= 0f) 1f else -1f
            val overlap = minSepX - abs(sepX)
            bxBuffy -= dir * (overlap * 0.5f + 0.4f)
            b2.x += dir * (overlap * 0.5f + 0.4f)
            bxBuffy = clamp(bxBuffy, minBX, maxBX)
            b2.x = clamp(b2.x, minBX, maxBX)

            val relVx = (b2.vx - vxBuffy) * dir
            if (relVx < 0f) {
                val e = 0.75f
                val imp = -(1f + e) * relVx * 0.5f
                vxBuffy -= imp * dir
                b2.vx += imp * dir
                if (bumpCd <= 0f) {
                    bumpCd = 0.45f
                    val hitMag = abs(relVx)
                    sp.sx.vel -= 0.18f
                    sp.sy.vel += 0.18f
                    sp2.sx.vel -= 0.18f
                    sp2.sy.vel += 0.18f
                    sp2.bow.vel += dir * 12f
                    soundBridge?.playBounce(max(260f, hitMag * 1.8f))
                    pop("💥", 1, 36f)
                    boost1T = 0.75f
                    b2.boostT = 0.85f
                    if (hitMag > 160f && b2.y == 0f) b2.vy = -220f
                    if (random.nextFloat() < 0.4f) {
                        uiBridge?.onSay(MSG_DUAL_BUMP, 2000L)
                    }
                }
            }
        }

        // Buffy 2 <-> Ball collision
        val c2x = BUFFY_CENTER_X + b2.x
        val c2y = BUFFY_CENTER_Y + b2.y
        val q2x = clamp(ball.x, c2x - BUFFY_BODY_HALF_W, c2x + BUFFY_BODY_HALF_W)
        val q2y = clamp(ball.y, c2y - BUFFY_BODY_HALF_H, c2y + BUFFY_BODY_HALF_H)
        val d2x = ball.x - q2x
        val d2y = ball.y - q2y
        val d2Sq = d2x * d2x + d2y * d2y
        if (d2Sq < ballRadius * ballRadius) {
            val dist2 = sqrt(d2Sq)
            var n2x: Float
            var n2y: Float
            if (dist2 > 0.001f) {
                n2x = d2x / dist2
                n2y = d2y / dist2
            } else {
                n2x = if (ball.x >= c2x) 1f else -1f
                n2y = -0.6f
                val m2 = hypot(n2x, n2y)
                n2x /= m2
                n2y /= m2
            }
            val pen2 = ballRadius - dist2 + 0.5f
            ball.x = clamp(ball.x + n2x * pen2, wallL, wallR)
            ball.y = clamp(ball.y + n2y * pen2, ceilY, ballFloorY)

            val rv2x = ball.vx - b2.vx
            val rv2y = ball.vy - b2.vy
            val vn2 = rv2x * n2x + rv2y * n2y
            if (vn2 < 0f) {
                ball.vx -= 1.74f * vn2 * n2x
                ball.vy -= 1.74f * vn2 * n2y
            }
            if (mode != Mode.SLEEP && b2.cd <= 0f) {
                b2.cd = 0.22f
                val isH2 = n2y < -0.45f || ball.y < c2y - 15f
                var kDir2 = if (ball.x >= c2x) 1 else -1
                if (ball.x < b.left + 72f) kDir2 = 1
                else if (ball.x > b.right - 72f) kDir2 = -1
                ball.lastKicker = 2
                val runSpd2 = abs(b2.vx)
                val rawPow2 = clamp(
                    0.36f + (runSpd2 / 360f) * 0.72f + (if (b2.boostT > 0f) 0.34f else 0f) + (abs(vn2) / 700f) * 0.22f,
                    0.34f,
                    1.38f
                )
                if (isH2) {
                    val jp2 = clamp(0.45f + abs(b2.vy) / 700f + runSpd2 / 600f, 0.45f, 1.25f)
                    ball.vy = min(ball.vy, -(285f + jp2 * 240f))
                    ball.vx += kDir2 * (90f + jp2 * 135f) + b2.vx * 0.4f
                    ball.av = (ball.vx / ballRadius) * (0.9f + jp2 * 0.35f)
                    ball.sq.vel += jp2 * 0.36f
                    sp2.sy.vel -= 0.12f * jp2
                    sp2.sx.vel += 0.11f * jp2
                    sp2.bow.vel -= kDir2 * (6f + jp2 * 6f)
                    soundBridge?.playKick(jp2 * 0.85f)
                    if (jp2 > 0.8f) pop("✨", 2, 40f, b2.x)
                } else {
                    val isSoft2 = rawPow2 < 0.58f
                    ball.vx = kDir2 * (145f + rawPow2 * 275f) + b2.vx * 0.35f
                    ball.vy = min(ball.vy, -(if (isSoft2) 210f + rawPow2 * 170f else 325f + rawPow2 * 245f))
                    ball.av = (ball.vx / ballRadius) * (1f + rawPow2 * 0.45f)
                    ball.sq.vel -= rawPow2 * 0.42f
                    b2.vx -= kDir2 * (22f + rawPow2 * 48f)
                    sp2.sx.vel += 0.11f * rawPow2
                    sp2.sy.vel -= 0.1f * rawPow2
                    sp2.bow.vel -= kDir2 * (6f + rawPow2 * 8f)
                    b2.kickT = 0.16f + rawPow2 * 0.1f
                    b2.kickSide = kDir2
                    b2.kickPow = rawPow2
                    soundBridge?.playKick(rawPow2)
                    if (rawPow2 > 0.9f) pop("🎀", 1, 45f, b2.x)
                }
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
            var sx2T = 1f - 0.012f * b2b
            var sy2T = 1f + 0.02f * b2b
            if (b2.y < 0f) {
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
                if (b2.kickPow > 0.65f) m2 = MouthShape.OPEN_O
            }
            if (b2.boostT > 0f) m2 = MouthShape.OPEN_O

            val sx2v = sp2.sx.step(sx2T, k, d, dt)
            val sy2v = sp2.sy.step(sy2T, k, d, dt)
            val lean2 = clamp(b2.vx * 0.034f, -11f, 11f)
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

            val ssc2 = max(0.55f, 1f + (-b2.y) / 300f)
            pose.b2ShadowScale = ssc2
            pose.b2ShadowOpacity = clamp(0.95f * ssc2, 0.35f, 1f)

            val tx2 = clamp((ball.x - (120f + b2.x)) / 32f, -4.5f, 4.5f)
            val ty2 = clamp((ball.y - (138f + b2.y)) / 38f, -3.5f, 3.5f)
            b2.lx += (tx2 - b2.lx) * lk
            b2.ly += (ty2 - b2.ly) * lk
            pose.b2PupilX = b2.lx
            pose.b2PupilY = b2.ly

            if (nowSec > b2.nb) {
                b2.bl = nowSec + 0.11
                b2.nb = nowSec + 2.4 + random.nextDouble() * 3.2
            }
            b2.blink = mode == Mode.SLEEP || nowSec < b2.bl
            pose.b2Blink = b2.blink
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
