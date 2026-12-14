package com.sonoho.buffy.sensors

import android.view.Surface
import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.ScreenOrientationMode
import com.sonoho.buffy.sim.SensorOrientationState
import com.sonoho.buffy.ui.theme.ChildButtonTone
import com.sonoho.buffy.ui.theme.ThemeMode
import com.sonoho.buffy.ui.theme.childDockButtonColors
import com.sonoho.buffy.ui.theme.resolveDarkThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SensorAndThemeTest {

    @Test
    fun `toScreenAxes keeps upright gravity along +Y across all display rotations`() {
        // Portrait ROTATION_0: world Up is device (0, +1) -> screen (0, +1)
        val (x0, y0) = BuffySensorController.toScreenAxes(0f, 1f, Surface.ROTATION_0)
        assertEquals(0f, x0, 0.001f)
        assertEquals(1f, y0, 0.001f)

        // Landscape ROTATION_90: world Up is device (+1, 0) -> screen (0, +1)
        val (x90, y90) = BuffySensorController.toScreenAxes(1f, 0f, Surface.ROTATION_90)
        assertEquals(0f, x90, 0.001f)
        assertEquals(1f, y90, 0.001f)

        // Reverse Portrait ROTATION_180: world Up is device (0, -1) -> screen (0, +1)
        val (x180, y180) = BuffySensorController.toScreenAxes(0f, -1f, Surface.ROTATION_180)
        assertEquals(0f, x180, 0.001f)
        assertEquals(1f, y180, 0.001f)

        // Landscape ROTATION_270: world Up is device (-1, 0) -> screen (0, +1)
        val (x270, y270) = BuffySensorController.toScreenAxes(-1f, 0f, Surface.ROTATION_270)
        assertEquals(0f, x270, 0.001f)
        assertEquals(1f, y270, 0.001f)
    }

    @Test
    fun `computeTiltDegFromScreenUp produces clean +-45 deg tilt without gimbal lock or desk false trigger`() {
        assertEquals(0f, BuffySensorController.computeTiltDegFromScreenUp(0f, 1f), 0.01f)
        // Tilted clockwise right -> screenUpX < 0
        assertEquals(45f, BuffySensorController.computeTiltDegFromScreenUp(-0.7071f, 0.7071f), 0.2f)
        // Tilted counter-clockwise left -> screenUpX > 0
        assertEquals(-45f, BuffySensorController.computeTiltDegFromScreenUp(0.7071f, 0.7071f), 0.2f)
        // Pitched 45 deg back + rolled 45 deg right -> true lateral angle stays 45 deg
        assertEquals(45f, BuffySensorController.computeTiltDegFromScreenUp(-0.7071f, 0.5f, 0.5f), 0.2f)
        // Lying nearly flat on a desk tilted only 20 deg -> stays below 40 deg tumble threshold
        val flatDeskDeg = BuffySensorController.computeTiltDegFromScreenUp(-0.342f, 0f, 0.940f)
        assertTrue("Flat desk 20 deg tilt should stay < 25 deg (got $flatDeskDeg)", flatDeskDeg in 18f..22f)
    }

    @Test
    fun `syncSensorStateToNeutral with applyCooldown=false preserves lastSensorTriggerSec`() {
        val engine = BuffyEngine(random = Random(4))
        engine.initClock(0.0)
        engine.evaluateSensorState(55f, null, null, 1.0)
        assertEquals(SensorOrientationState.LAND_RIGHT, engine.sensorState)
        assertEquals(1.0, engine.lastSensorTriggerSec, 0.001)

        engine.syncSensorStateToNeutral(nowSec = 5.0, applyCooldown = false)
        assertEquals(SensorOrientationState.PORTRAIT, engine.sensorState)
        assertEquals(1.0, engine.lastSensorTriggerSec, 0.001)
    }

    @Test
    fun `detectPhysicalOrientation applies hysteresis across portrait and landscape`() {
        var current = ScreenOrientationMode.PORTRAIT
        // Inside 35..55 deg hysteresis deadband -> stays PORTRAIT
        current = BuffySensorController.detectPhysicalOrientation(45, current)
        assertEquals(ScreenOrientationMode.PORTRAIT, current)

        // Crosses into landscape band (90 deg)
        current = BuffySensorController.detectPhysicalOrientation(85, current)
        assertEquals(ScreenOrientationMode.LANDSCAPE, current)

        // Inside 35..55 deg hysteresis deadband -> stays LANDSCAPE
        current = BuffySensorController.detectPhysicalOrientation(45, current)
        assertEquals(ScreenOrientationMode.LANDSCAPE, current)

        // Returns to portrait (10 deg)
        current = BuffySensorController.detectPhysicalOrientation(10, current)
        assertEquals(ScreenOrientationMode.PORTRAIT, current)
    }

    @Test
    fun `resolveDarkThemeMode handles auto and manual modes`() {
        assertFalse(resolveDarkThemeMode(ThemeMode.AUTO, systemDark = false))
        assertTrue(resolveDarkThemeMode(ThemeMode.AUTO, systemDark = true))

        assertFalse(resolveDarkThemeMode(ThemeMode.LIGHT, systemDark = false))
        assertFalse(resolveDarkThemeMode(ThemeMode.LIGHT, systemDark = true))

        assertTrue(resolveDarkThemeMode(ThemeMode.DARK, systemDark = false))
        assertTrue(resolveDarkThemeMode(ThemeMode.DARK, systemDark = true))
    }

    @Test
    fun `gyro rotation rate nudges football and updates angular velocity`() {
        val engine = BuffyEngine(random = Random(9))
        engine.initClock(0.0)
        engine.sensorLive = true
        engine.toggleFootball()
        engine.ball.vx = 0f
        engine.ball.av = 0f
        engine.applyGyroRotationRate(4.5f, 0.02f)
        assertTrue("Gyro Z rotation should nudge ball horizontally (${engine.ball.vx})", engine.ball.vx < 0f)
        assertTrue("Gyro Z rotation should impart angular spin (${engine.ball.av})", engine.ball.av < 0f)
    }

    @Test
    fun `child dock colors provide distinct minimal red green blue yellow palettes`() {
        val lightColors = ChildButtonTone.entries.map { childDockButtonColors(it, darkTheme = false) }
        val darkColors = ChildButtonTone.entries.map { childDockButtonColors(it, darkTheme = true) }
        assertEquals(4, lightColors.map { it.border }.toSet().size)
        assertEquals(4, darkColors.map { it.border }.toSet().size)
        assertEquals(4, lightColors.map { it.activeBg }.toSet().size)
    }
}
