package com.sonoho.buffy.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.OrientationEventListener
import android.view.Surface
import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import com.sonoho.buffy.sim.ScreenOrientationMode
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Wraps SensorManager + OrientationEventListener for:
 * 1. Gimbal-lock-free 3D gravity projection from rotation matrix into screen coordinates
 * 2. Display-rotation-compensated accelerometer fallback
 * 3. Linear acceleration shake/jolt impulses for real 2D physics
 * 4. Automatic physical Portrait / Landscape detection with hysteresis
 */
class BuffySensorController(
    context: Context,
    private val engine: BuffyEngine,
    private val onSensorStateChanged: (enabled: Boolean, live: Boolean) -> Unit,
    private val onPhysicalOrientationChanged: (ScreenOrientationMode) -> Unit = {},
    private val isProtectedMode: () -> Boolean = { engine.isVoiceModeActive() }
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gravitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val linearAccelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)

    private var userEnabled = true
    private var registered = false
    private var smoothGamma = 0f
    private var smoothGx = 0f
    private var smoothGy = 9.80665f
    private var smoothGz = 0f
    private var displayRotation = Surface.ROTATION_0
    private var hasRotationSample = false
    private var hasGravitySample = false
    private var lastGyroNs = 0L
    private var lastDevUpX = 0f
    private var lastDevUpY = 1f
    private var physicalOrientation = ScreenOrientationMode.PORTRAIT
    private val shakeDetector = SafeShakeDetector()

    private val rotMatrix = FloatArray(9)

    private val orientationListener = object : OrientationEventListener(appContext) {
        override fun onOrientationChanged(orientation: Int) {
            if (orientation == ORIENTATION_UNKNOWN) return
            val next = detectPhysicalOrientation(orientation, physicalOrientation)
            if (next != physicalOrientation) {
                physicalOrientation = next
                onPhysicalOrientationChanged(next)
            }
        }
    }

    val hasAnySensor: Boolean
        get() = rotSensor != null || gravitySensor != null || accelSensor != null || linearAccelSensor != null || gyroSensor != null

    val isEnabled: Boolean
        get() = userEnabled && hasAnySensor

    fun notifyUserTouch(pointerDown: Boolean? = null, nowMs: Long = currentMs()) {
        shakeDetector.notifyTouch(nowMs, pointerDown)
        engine.clearPendingTilt()
    }

    fun setInitialPhysicalOrientation(mode: ScreenOrientationMode) {
        physicalOrientation = mode
    }

    fun setDisplayRotation(rotation: Int) {
        if (displayRotation != rotation) {
            displayRotation = rotation
            // Reset filtered tilt & engine baseline so OS auto-rotation does not bounce back,
            // without overwriting lastSensorTriggerSec so pending config-change tumble can still fire.
            smoothGamma = 0f
            smoothGx = 0f
            smoothGy = 9.80665f
            smoothGz = 0f
            lastGyroNs = 0L
            engine.syncSensorStateToNeutral(nowSec(), applyCooldown = false)
        }
    }

    fun start() {
        if (!userEnabled || registered || sensorManager == null || !hasAnySensor) return
        var attached = false
        rotSensor?.let {
            attached = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) || attached
        }
        gravitySensor?.let {
            attached = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) || attached
        }
        gyroSensor?.let {
            attached = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) || attached
        }
        accelSensor?.let {
            attached = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) || attached
        }
        linearAccelSensor?.let {
            attached = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) || attached
        }
        if (orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        }
        registered = attached
        if (registered) {
            onSensorStateChanged(true, engine.sensorLive)
        }
    }

    fun stop() {
        orientationListener.disable()
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
        hasRotationSample = false
        hasGravitySample = false
        lastGyroNs = 0L
        shakeDetector.reset()
        engine.clearPendingTilt()
    }

    fun onGyroButtonClick(
        onSay: (String, Long) -> Unit,
        onBeep: () -> Unit
    ) {
        if (!hasAnySensor) {
            onSay(Constants.MSG_GYRO_DENIED, 2800L)
            return
        }
        if (userEnabled && registered) {
            userEnabled = false
            stop()
            engine.resetSensors()
            smoothGamma = 0f
            onSensorStateChanged(false, false)
            onSay(Constants.MSG_GYRO_OFF, 2400L)
            return
        }

        userEnabled = true
        smoothGamma = 0f
        smoothGx = 0f
        smoothGy = 9.80665f
        smoothGz = 0f
        hasRotationSample = false
        hasGravitySample = false
        lastGyroNs = 0L
        shakeDetector.reset()
        engine.syncSensorStateToNeutral(nowSec(), applyCooldown = true)
        start()
        onSensorStateChanged(true, engine.sensorLive)
        val msg = if (engine.sensorLive) Constants.MSG_GYRO_LIVE else Constants.MSG_GYRO_ENABLED
        onSay(msg, 3000L)
        onBeep()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!userEnabled) return
        val now = nowSec()
        val nowMs = currentMs()
        val protectedMode = isProtectedMode()
        val touchBlocked = shakeDetector.isTouchBlocked(nowMs)
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_ROTATION_VECTOR -> {
                if (event.values.size < 3) return
                for (i in 0 until minOf(3, event.values.size)) {
                    if (event.values[i].isNaN()) return
                }
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                // World Up (0,0,1) expressed in device coordinates = 3rd row of rotMatrix
                val devUpX = rotMatrix[6]
                val devUpY = rotMatrix[7]
                val devUpZ = rotMatrix[8]
                if (devUpX.isNaN() || devUpY.isNaN() || devUpZ.isNaN()) return
                lastDevUpX = devUpX
                lastDevUpY = devUpY

                val (scrUpX, scrUpY) = toScreenAxes(devUpX, devUpY, displayRotation)
                val deg = computeTiltDegFromScreenUp(scrUpX, scrUpY, devUpZ)
                hasRotationSample = true
                markLive()
                smoothGamma += (deg - smoothGamma) * 0.32f
                if (!protectedMode && !touchBlocked) {
                    engine.evaluateSensorState(smoothGamma, null, null, now)
                } else {
                    engine.clearPendingTilt()
                }
            }
            Sensor.TYPE_GRAVITY -> {
                if (event.values.size < 3) return
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                if (gx.isNaN() || gy.isNaN() || gz.isNaN()) return
                hasGravitySample = true
                markLive()
                val (scrGx, scrGy) = toScreenAxes(gx, gy, displayRotation)
                lastDevUpX = gx / 9.80665f
                lastDevUpY = gy / 9.80665f
                if (!hasRotationSample) {
                    val gNorm = max(1f, sqrt(scrGx * scrGx + scrGy * scrGy + gz * gz))
                    val deg = computeTiltDegFromScreenUp(scrGx / gNorm, scrGy / gNorm, gz / gNorm)
                    smoothGamma += (deg - smoothGamma) * 0.32f
                    if (!protectedMode && !touchBlocked) {
                        engine.evaluateSensorState(smoothGamma, null, null, now)
                    } else {
                        engine.clearPendingTilt()
                    }
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (event.values.size < 3) return
                val wz = event.values[2]
                if (wz.isNaN()) return
                markLive()
                val dt = if (lastGyroNs > 0L) {
                    BuffyEngine.clamp(((event.timestamp - lastGyroNs) / 1_000_000_000.0).toFloat(), 0.002f, 0.05f)
                } else {
                    0.016f
                }
                lastGyroNs = event.timestamp
                if (!protectedMode && !touchBlocked) {
                    engine.applyGyroRotationRate(wz, dt)
                }
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                if (event.values.size < 2) return
                val lx = event.values[0]
                val ly = event.values[1]
                val lz = if (event.values.size >= 3 && !event.values[2].isNaN()) event.values[2] else 0f
                if (lx.isNaN() || ly.isNaN()) return
                markLive()
                val (scrLx, scrLy) = toScreenAxes(lx, ly, displayRotation)
                // Screen +X is right, sensor +Y is up -> SVG +Y is down
                if (shakeDetector.onLinearSample(-scrLx, scrLy, lz, nowMs, protectedMode)) {
                    engine.onConfirmedShake(-scrLx, scrLy, lz, now)
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (event.values.size < 2) return
                val ax = event.values[0]
                val ay = event.values[1]
                if (ax.isNaN() || ay.isNaN()) return
                if (abs(ax) < 0.01f && abs(ay) < 0.01f) return
                markLive()

                val (scrAx, scrAy) = toScreenAxes(ax, ay, displayRotation)
                val az = if (event.values.size >= 3 && !event.values[2].isNaN()) event.values[2] else 0f
                smoothGx += (scrAx - smoothGx) * 0.24f
                smoothGy += (scrAy - smoothGy) * 0.24f
                smoothGz += (az - smoothGz) * 0.24f

                if (!hasRotationSample && !hasGravitySample) {
                    val gNorm = max(1f, sqrt(smoothGx * smoothGx + smoothGy * smoothGy + smoothGz * smoothGz))
                    val deg = computeTiltDegFromScreenUp(smoothGx / gNorm, smoothGy / gNorm, smoothGz / gNorm)
                    if (!protectedMode && !touchBlocked) {
                        engine.evaluateSensorState(deg, null, null, now)
                    } else {
                        engine.clearPendingTilt()
                    }
                }
                if (linearAccelSensor == null) {
                    val (linX, linY, linZ) = shakeDetector.extractLinearFromAccel(scrAx, scrAy, az)
                    if (shakeDetector.onLinearSample(-linX, linY, linZ, nowMs, protectedMode)) {
                        engine.onConfirmedShake(-linX, linY, linZ, now)
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun markLive() {
        if (!engine.sensorLive) {
            engine.sensorLive = true
            onSensorStateChanged(userEnabled, true)
        }
    }

    private fun nowSec(): Double = System.nanoTime() / 1_000_000_000.0

    private fun currentMs(): Long = System.nanoTime() / 1_000_000L

    companion object {
        fun toScreenAxes(dx: Float, dy: Float, displayRotation: Int): Pair<Float, Float> = when (displayRotation) {
            Surface.ROTATION_90 -> -dy to dx
            Surface.ROTATION_180 -> -dx to -dy
            Surface.ROTATION_270 -> dy to -dx
            else -> dx to dy
        }

        fun computeTiltDegFromScreenUp(
            scrUpX: Float,
            scrUpY: Float,
            scrUpZ: Float = 0f
        ): Float {
            val deg = atan2(-scrUpX, max(0.35f, hypot(scrUpY, scrUpZ))) * Constants.RAD_TO_DEG
            return BuffyEngine.clamp(deg, -90f, 90f)
        }

        /**
         * Hysteretic detection of physical device Portrait vs Landscape from OrientationEventListener angle [0..359].
         */
        fun detectPhysicalOrientation(
            angleDeg: Int,
            current: ScreenOrientationMode
        ): ScreenOrientationMode {
            val a = ((angleDeg % 360) + 360) % 360
            val isPortraitBand = a <= 35 || a >= 325 || a in 145..215
            val isLandscapeBand = a in 55..125 || a in 235..305
            return when {
                isPortraitBand -> ScreenOrientationMode.PORTRAIT
                isLandscapeBand -> ScreenOrientationMode.LANDSCAPE
                else -> current
            }
        }
    }
}
