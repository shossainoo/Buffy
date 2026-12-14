package com.sonoho.buffy.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class BuffyEngineTest {

    @Test
    fun `jump enters crouch then air then lands back to idle`() {
        val engine = BuffyEngine(random = Random(42))
        engine.initClock(0.0)
        engine.act("jump", fromUser = true)
        assertEquals(Mode.CROUCH, engine.mode)

        var t = 0.0
        var sawAir = false
        var minY = 0f
        repeat(180) {
            t += 0.016
            engine.step(0.016f, t)
            if (engine.mode == Mode.AIR) sawAir = true
            if (engine.y < minY) minY = engine.y
        }

        assertTrue("Expected jump to enter AIR mode", sawAir)
        assertTrue("Expected Buffy to jump high (minY=$minY)", minY < -100f)
        assertEquals(Mode.IDLE, engine.mode)
        assertEquals(0f, engine.y, 0.001f)
    }

    @Test
    fun `reduced motion reduces jump velocity`() {
        val normal = BuffyEngine(random = Random(1)).apply {
            reducedMotion = false
            initClock(0.0)
            jump(1, 1f)
        }
        val reduced = BuffyEngine(random = Random(1)).apply {
            reducedMotion = true
            initClock(0.0)
            jump(1, 1f)
        }
        var t = 0.0
        var normalPeak = 0f
        var reducedPeak = 0f
        repeat(100) {
            t += 0.016
            normal.step(0.016f, t)
            reduced.step(0.016f, t)
            normalPeak = minOf(normalPeak, normal.y)
            reducedPeak = minOf(reducedPeak, reduced.y)
        }
        assertTrue("Normal jump ($normalPeak) should go higher than reduced ($reducedPeak)", normalPeak < reducedPeak)
    }

    @Test
    fun `auto sleep triggers after 10 seconds without touch`() {
        val engine = BuffyEngine(random = Random(7))
        engine.initClock(0.0)
        var t = 0.0
        repeat(600) { // 9.6s
            t += 0.016
            engine.step(0.016f, t)
        }
        assertEquals(Mode.IDLE, engine.mode)

        repeat(40) { // cross 10s
            t += 0.016
            engine.step(0.016f, t)
        }
        assertEquals(Mode.SLEEP, engine.mode)
    }

    @Test
    fun `football and dual mode simulate collisions within bounds`() {
        val engine = BuffyEngine(random = Random(99))
        engine.initClock(0.0)
        engine.bounds = Bounds(left = -100f, right = 340f, top = -120f, buffyCeilY = -140f)
        engine.toggleFootball()
        assertTrue(engine.ball.active)

        engine.toggleDual()
        assertTrue(engine.b2.active)

        var t = 0.0
        repeat(400) {
            t += 0.016
            engine.step(0.016f, t)
            assertTrue(engine.ball.x >= engine.bounds.left + engine.ballRadius)
            assertTrue(engine.ball.x <= engine.bounds.right - engine.ballRadius)
            assertTrue(engine.ball.y <= engine.ballFloorY + 0.01f)
            assertFalse(engine.bxBuffy.isNaN())
            assertFalse(engine.b2.x.isNaN())
        }
    }

    @Test
    fun `sensor tilt thresholds hysteresis and accelerometer atan2 trigger tumble`() {
        val engine = BuffyEngine(random = Random(5))
        engine.initClock(1.0)

        // Small tilt (30 deg) must NOT trigger (< 40 deg)
        engine.evaluateSensorState(30f, null, null, 2.0)
        assertEquals(SensorOrientationState.PORTRAIT, engine.sensorState)
        assertEquals(Mode.IDLE, engine.mode)

        // Large tilt right via accelerometer (-accelX / abs(accelY) -> > 40 deg)
        engine.evaluateSensorState(null, -9.8f, 0.5f, 3.0)
        assertEquals(SensorOrientationState.LAND_RIGHT, engine.sensorState)
        assertEquals(Mode.TUMBLE, engine.mode)

        // Hysteresis keeps LAND_RIGHT at 25 deg (> 20 deg)
        engine.evaluateSensorState(25f, null, null, 4.0)
        assertEquals(SensorOrientationState.LAND_RIGHT, engine.sensorState)

        // Cooldown blocks reset within 0.7s
        engine.evaluateSensorState(5f, null, null, 4.1)
        //Wait: lastSensorTriggerSec was 3.0, so 4.1 > 3.7 succeeds; test 0.7s cooldown explicitly:
        engine.evaluateSensorState(-50f, null, null, 4.3)
        assertEquals(SensorOrientationState.PORTRAIT, engine.sensorState) // blocked by 0.7s cooldown

        // After cooldown (>0.7s), -50 deg triggers LAND_LEFT
        engine.evaluateSensorState(-50f, null, null, 5.0)
        assertEquals(SensorOrientationState.LAND_LEFT, engine.sensorState)
        assertTrue(abs(engine.sensorTiltNorm) > 0.7f)
    }

    @Test
    fun `applySizes clamps and updates ball radius and floor`() {
        val engine = BuffyEngine()
        engine.applySizes(500, 20)
        assertEquals(Constants.MAX_BUFFY_PX, engine.curBuffyPx)
        assertEquals(Constants.MIN_BALL_PCT, engine.curBallPct)
        assertEquals(Constants.BASE_BR * 0.6f, engine.ballRadius, 0.001f)
        assertEquals(Constants.FLOOR_Y - engine.ballRadius, engine.ballFloorY, 0.001f)
    }

    @Test
    fun `topspin and wall friction couple linear velocity and angular spin`() {
        val engine = BuffyEngine(random = Random(3))
        engine.initClock(0.0)
        engine.bounds = Bounds(left = -120f, right = 360f, top = -160f, buffyCeilY = -180f)
        engine.toggleFootball()
        // Move Buffy away and drop ball straight down with strong clockwise topspin
        engine.ball.x = 260f
        engine.ball.y = engine.ballFloorY - 25f
        engine.ball.vx = 0f
        engine.ball.vy = 450f
        engine.ball.av = 28f // clockwise topspin

        var t = 0.0
        repeat(20) {
            t += 0.016
            engine.step(0.016f, t)
        }
        assertTrue("Topspin bounce should accelerate ball rightward (vx=${engine.ball.vx})", engine.ball.vx > 40f)
        assertTrue("Ball must bounce upward after floor hit (vy=${engine.ball.vy})", engine.ball.vy < 0f)
    }

    @Test
    fun `vertical dual buffy collision bounces cleanly instead of horizontal teleport`() {
        val engine = BuffyEngine(random = Random(11))
        engine.initClock(0.0)
        engine.bounds = Bounds(left = -160f, right = 400f, top = -200f, buffyCeilY = -220f)
        engine.toggleFootball()
        engine.toggleDual()
        // Place ball far away and drop Buffy 2 directly onto Buffy 1's head
        engine.ball.x = 340f
        engine.ball.vx = 0f
        engine.b2.x = engine.bxBuffy + 5f
        engine.b2.y = -115f // overlapping vertically (< 128) with smaller overlap than horizontal (< 118)
        engine.b2.vy = 260f

        var t = 0.0
        repeat(10) {
            t += 0.016
            engine.step(0.016f, t)
        }
        assertTrue("Buffy 2 falling on Buffy 1 should rebound upward or clear separation", engine.b2.y <= -80f || engine.b2.vy < 0f)
    }

    @Test
    fun `gravity settles airborne buffy smoothly when returning to idle mid-hop`() {
        val engine = BuffyEngine(random = Random(8))
        engine.initClock(1.0)
        engine.setVoiceSpeaking("hi", isMuted = false)
        engine.updateVoiceOutputAmplitude(1.0f)

        var t = 1.0
        var hopped = false
        for (i in 0 until 100) {
            t += 0.016
            engine.step(0.016f, t)
            if (engine.y < -4f && engine.vy > 0f) {
                hopped = true
                break
            }
        }
        assertTrue("Expected vocal hop during speech", hopped)
        engine.endVoiceSession()
        assertEquals(Mode.IDLE, engine.mode)
        val yBefore = engine.y
        repeat(5) {
            t += 0.016
            engine.step(0.016f, t)
        }
        assertTrue("Buffy should fall toward ground under gravity", engine.y > yBefore)
        repeat(40) {
            t += 0.016
            engine.step(0.016f, t)
        }
        assertEquals(0f, engine.y, 0.001f)
    }

    @Test
    fun `linear shake impulse moves ball and triggers hop`() {
        val engine = BuffyEngine(random = Random(15))
        engine.initClock(1.0)
        engine.sensorLive = true
        engine.toggleFootball()
        engine.ball.vx = 0f
        engine.ball.vy = 0f
        engine.applyLinearAcceleration(12f, -10f, 2.0)
        assertTrue("Shake X should impart horizontal velocity (vx=${engine.ball.vx})", engine.ball.vx > 50f)
        assertTrue("Downward phone jerk should lift ball up (vy=${engine.ball.vy})", engine.ball.vy < -50f)
        assertEquals("Strong jolt should hop Buffy", Mode.CROUCH, engine.mode)
    }

    @Test
    fun `syncSensorStateToNeutral prevents spurious bounce-back tumble after display rotation`() {
        val engine = BuffyEngine(random = Random(2))
        engine.initClock(0.0)
        engine.evaluateSensorState(55f, null, null, 1.0)
        assertEquals(SensorOrientationState.LAND_RIGHT, engine.sensorState)
        engine.syncSensorStateToNeutral(1.2)
        assertEquals(SensorOrientationState.PORTRAIT, engine.sensorState)
        // Settling at 0 deg after screen rotated must NOT trigger another tumble
        engine.evaluateSensorState(0f, null, null, 2.5)
        assertEquals(SensorOrientationState.PORTRAIT, engine.sensorState)
    }

    @Test
    fun `gravity settles airborne buffy with increasing downward velocity when interrupted to sleep`() {
        val engine = BuffyEngine(random = Random(8))
        engine.initClock(0.0)
        engine.jump(1, 1f)
        var t = 0.0
        // Advance past ceiling/apex (~0.56s) so y < -40f and descending
        repeat(35) {
            t += 0.016
            engine.step(0.016f, t)
        }
        assertTrue("Buffy should be high in air (y=${engine.y})", engine.y < -40f)
        assertTrue("Buffy should be descending past apex (vy=${engine.vy})", engine.vy > 0f)

        engine.enterSleep()
        assertEquals(Mode.SLEEP, engine.mode)

        val y0 = engine.y
        repeat(5) {
            t += 0.016
            engine.step(0.016f, t)
        }
        val y1 = engine.y
        repeat(5) {
            t += 0.016
            engine.step(0.016f, t)
        }
        val y2 = engine.y

        val d1 = y1 - y0
        val d2 = y2 - y1
        assertTrue("Downward displacement must accelerate under gravity (d1=$d1, d2=$d2)", d1 > 0f && d2 > d1)

        repeat(60) {
            t += 0.016
            engine.step(0.016f, t)
        }
        assertEquals(0f, engine.y, 0.001f)
    }

    @Test
    fun `coulomb floor friction converts pure spin into rolling velocity`() {
        val engine = BuffyEngine(random = Random(17))
        engine.initClock(0.0)
        engine.bounds = Bounds(left = -160f, right = 400f, top = -160f, buffyCeilY = -180f)
        engine.toggleFootball()
        engine.ball.x = 320f
        engine.ball.y = engine.ballFloorY
        engine.ball.vx = 0f
        engine.ball.vy = 0f
        engine.ball.av = 22f // clockwise topspin

        var t = 0.0
        repeat(25) {
            t += 0.016
            engine.step(0.016f, t)
        }
        assertTrue("Spinning ball on floor should roll rightward (vx=${engine.ball.vx})", engine.ball.vx > 20f)
        val slip = abs(engine.ball.vx - engine.ball.av * engine.ballRadius)
        assertTrue("Rolling slip should converge near 0 (slip=$slip)", slip < 5f)
    }

    @Test
    fun `ball bounce during tumble does not override tumble mode or emit kick text`() {
        var lastSaid: String? = null
        val ui = object : SimUiBridge {
            override fun onSay(text: String, durationMs: Long) { lastSaid = text }
            override fun onSleepChanged(asleep: Boolean) = Unit
            override fun onFootballChanged(active: Boolean) = Unit
            override fun onDualChanged(active: Boolean) = Unit
            override fun onStopVoiceRequested() = Unit
        }
        val engine = BuffyEngine(uiBridge = ui, random = Random(19))
        engine.initClock(0.0)
        engine.bounds = Bounds(left = -160f, right = 400f, top = -160f, buffyCeilY = -180f)
        engine.toggleFootball()
        engine.triggerOrientationTumble(1, toLandscape = true)
        assertEquals(Mode.TUMBLE, engine.mode)
        assertEquals(Constants.MSG_TUMBLE_LAND, lastSaid)

        engine.ball.x = Constants.BUFFY_CENTER_X + engine.bxBuffy + 50f
        engine.ball.y = Constants.BUFFY_CENTER_Y + engine.y
        engine.ball.vx = -300f
        engine.ball.vy = 0f
        engine.step(0.016f, 0.016)

        assertEquals(Mode.TUMBLE, engine.mode)
        assertEquals(Constants.MSG_TUMBLE_LAND, lastSaid)
    }

    @Test
    fun `zero dt dance step does not apply duplicate spring impulses`() {
        val engine = BuffyEngine(random = Random(23))
        engine.initClock(0.0)
        engine.act("dance", fromUser = true)
        val initialVy = engine.vy
        engine.step(0f, 0.0)
        assertEquals(initialVy, engine.vy, 0.001f)
    }

    @Test
    fun `buffy landing directly on floor ball ejects ball sideways instead of trapping`() {
        var bounceCalls = 0
        val sound = object : SimSoundBridge {
            override fun playBeep(f0: Float, f1: Float, durSec: Float, wave: SfxWave, vol: Float) = Unit
            override fun playKick(power: Float) = Unit
            override fun playBounce(speed: Float) { bounceCalls++ }
        }
        val engine = BuffyEngine(soundBridge = sound, random = Random(31))
        engine.initClock(0.0)
        engine.bounds = Bounds(left = -160f, right = 400f, top = -200f, buffyCeilY = -220f)
        engine.toggleFootball()

        // Park ball on floor directly under Buffy 1 while Buffy falls onto it
        engine.ball.x = Constants.BUFFY_CENTER_X + engine.bxBuffy
        engine.ball.y = engine.ballFloorY
        engine.ball.vx = 0f
        engine.ball.vy = 0f
        engine.jump(1, 1f)
        var t = 0.0
        // Step through crouch -> jump apex -> fall down onto the ball
        repeat(90) {
            t += 0.016
            engine.step(0.016f, t)
        }

        val sep = abs(engine.ball.x - (Constants.BUFFY_CENTER_X + engine.bxBuffy))
        assertTrue(
            "Ball must escape sideways from under Buffy (sep=$sep, vx=${engine.ball.vx})",
            sep > engine.ballRadius || abs(engine.ball.vx) > 80f
        )
        assertTrue("Bounce SFX should be rate-limited cleanly (bounceCalls=$bounceCalls)", bounceCalls <= 12)
    }

    @Test
    fun `dual buffy landing on floor ball ejects ball and stacked buffys separate cleanly`() {
        val engine = BuffyEngine(random = Random(37))
        engine.initClock(0.0)
        engine.bounds = Bounds(left = -180f, right = 420f, top = -220f, buffyCeilY = -240f)
        engine.toggleFootball()
        engine.toggleDual()

        // Drop Buffy 2 directly onto ball on floor
        engine.ball.x = Constants.BUFFY_CENTER_X + engine.b2.x
        engine.ball.y = engine.ballFloorY
        engine.ball.vx = 0f
        engine.ball.vy = 0f
        engine.b2.y = -32f
        engine.b2.vy = 320f

        var t = 0.0
        repeat(35) {
            t += 0.016
            engine.step(0.016f, t)
        }
        val b2Dist = abs(engine.ball.x - (Constants.BUFFY_CENTER_X + engine.b2.x))
        assertTrue(
            "Ball must not remain trapped under Buffy 2 (dist=$b2Dist, vx=${engine.ball.vx})",
            b2Dist > engine.ballRadius || abs(engine.ball.vx) > 80f
        )

        // Stack Buffy 1 directly over Buffy 2 with zero relative velocity -> must slide off & rebound
        engine.ball.x = 360f
        engine.ball.vx = 0f
        engine.b2.x = 0f
        engine.b2.y = 0f
        engine.b2.vy = 0f
        engine.b2.vx = 0f
        // Place Buffy 1 via step setup: move Buffy 2 close and jump Buffy 1 onto Buffy 2
        engine.jump(1, 0.7f)
        repeat(60) {
            t += 0.016
            engine.step(0.016f, t)
        }
        val buffySep = abs(engine.b2.x - engine.bxBuffy) + abs(engine.b2.y - engine.y)
        assertTrue("Stacked Dual Buffys must separate cleanly (sep=$buffySep)", buffySep >= 60f)
    }

    @Test
    fun `default buffy size is 200px and max size clamps to 250px`() {
        val engine = BuffyEngine()
        assertEquals(200, Constants.DEFAULT_BUFFY_PX)
        assertEquals(250, Constants.MAX_BUFFY_PX)
        assertEquals(200, engine.curBuffyPx)

        engine.applySizes(300, 100)
        assertEquals(250, engine.curBuffyPx)

        engine.applySizes(20, 100)
        assertEquals(40, engine.curBuffyPx)
    }

    @Test
    fun `continuous voice mode re-enters listen and prevents auto-sleep while active`() {
        val engine = BuffyEngine(random = Random(51))
        engine.initClock(0.0)
        engine.setVoiceListening()
        assertEquals(Mode.LISTEN, engine.mode)

        var t = 0.0
        repeat(940) { // > 15s while listening
            t += 0.016
            engine.step(0.016f, t)
        }
        assertEquals(Mode.LISTEN, engine.mode)

        engine.setVoiceSpeaking("echo", isMuted = false)
        assertEquals(Mode.TALK, engine.mode)
        engine.updateVoiceOutputAmplitude(0.8f)
        t += 0.016
        engine.step(0.016f, t)
        assertTrue(engine.voiceAmp > 0f)

        engine.setVoiceListening()
        assertEquals(Mode.LISTEN, engine.mode)
        assertEquals(0f, engine.voiceAmp, 0.001f)

        engine.endVoiceSession()
        assertEquals(Mode.IDLE, engine.mode)

        repeat(650) { // > 10s idle -> auto-sleep resumes
            t += 0.016
            engine.step(0.016f, t)
        }
        assertEquals(Mode.SLEEP, engine.mode)
    }
}
