package com.sonoho.buffy.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import kotlin.math.abs

/**
 * Wraps SensorManager for tilt-based tumble & football roll physics,
 * matching Buffy.html's gamma orientation + accelerometer atan2 fallback.
 */
class BuffySensorController(
    context: Context,
    private val engine: BuffyEngine,
    private val onSensorStateChanged: (enabled: Boolean, live: Boolean) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var registered = false
    private var smoothGamma = 0f
    private var smoothGx = 0f
    private var smoothGy = 9.8f
    private var displayRotation = Surface.ROTATION_0
    private var hasRotationSample = false

    private val rotMatrix = FloatArray(9)
    private val orientAngles = FloatArray(3)

    val hasAnySensor: Boolean
        get() = rotSensor != null || accelSensor != null

    fun setDisplayRotation(rotation: Int) {
        displayRotation = rotation
    }

    fun start() {
        if (registered || sensorManager == null || !hasAnySensor) return
        var attached = false
        rotSensor?.let {
            attached = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) || attached
        }
        accelSensor?.let {
            attached = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) || attached
        }
        registered = attached
        if (registered) {
            onSensorStateChanged(true, engine.sensorLive)
        }
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
    }

    fun onGyroButtonClick(
        onSay: (String, Long) -> Unit,
        onBeep: () -> Unit
    ) {
        if (!hasAnySensor) {
            onSay(Constants.MSG_GYRO_DENIED, 2800L)
            return
        }
        start()
        onSensorStateChanged(true, engine.sensorLive)
        val msg = if (engine.sensorLive) Constants.MSG_GYRO_LIVE else Constants.MSG_GYRO_ENABLED
        onSay(msg, 3000L)
        onBeep()
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orientAngles)
                // orientAngles[1] = pitch, orientAngles[2] = roll (left/right tilt)
                val rollDeg = orientAngles[2] * Constants.RAD_TO_DEG
                val pitchDeg = orientAngles[1] * Constants.RAD_TO_DEG
                var g = when (displayRotation) {
                    Surface.ROTATION_90 -> pitchDeg
                    Surface.ROTATION_270 -> -pitchDeg
                    Surface.ROTATION_180 -> -rollDeg
                    else -> rollDeg
                }
                if (g.isNaN()) return
                g = BuffyEngine.clamp(g, -90f, 90f)
                hasRotationSample = true
                markLive()
                smoothGamma += (g - smoothGamma) * 0.22f
                engine.evaluateSensorState(smoothGamma, null, null, nowSec())
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                if (abs(ax) < 0.01f && abs(ay) < 0.01f) return
                markLive()
                smoothGx += (ax - smoothGx) * 0.2f
                smoothGy += (ay - smoothGy) * 0.2f
                if (!hasRotationSample || abs(smoothGamma) < 1f) {
                    engine.evaluateSensorState(null, smoothGx, smoothGy, nowSec())
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun markLive() {
        if (!engine.sensorLive) {
            engine.sensorLive = true
            onSensorStateChanged(true, true)
        }
    }

    private fun nowSec(): Double = System.nanoTime() / 1_000_000_000.0
}
