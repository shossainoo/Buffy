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
}
