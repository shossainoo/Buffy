package com.sonoho.buffy.sensors

import com.sonoho.buffy.sim.Constants
import kotlin.math.sqrt

/**
 * Pure Kotlin multi-peak shake detector with touch-debounce guard, protected-mode bypass,
 * cooldown gating, and accelerometer high-pass gravity filtering.
 */
class SafeShakeDetector(
    private val thresholdMs2: Float = Constants.SHAKE_THRESHOLD_MS2,
    private val minPeakGapMs: Long = Constants.SHAKE_MIN_PEAK_GAP_MS,
    private val peakWindowMs: Long = Constants.SHAKE_PEAK_WINDOW_MS,
    private val requiredPeaks: Int = Constants.SHAKE_REQUIRED_PEAKS,
    private val cooldownMs: Long = Constants.SHAKE_COOLDOWN_MS,
    private val touchGuardMs: Long = Constants.TOUCH_GUARD_MS,
    private val gravityAlpha: Float = Constants.SHAKE_GRAVITY_ALPHA
) {
    private var lastTouchMs: Long = -10_000L
    private var pointerDown: Boolean = false
    private var lastPeakMs: Long = -10_000L
    private var lastTriggerMs: Long = -10_000L
    private var peakCount: Int = 0
    private var windowPeakMag: Float = 0f

    private var hasGravityEstimate: Boolean = false
    private var gravX: Float = 0f
    private var gravY: Float = 0f
    private var gravZ: Float = 0f

    var lastConfirmedMag: Float = 0f
        private set

    fun reset() {
        lastPeakMs = -10_000L
        peakCount = 0
        windowPeakMag = 0f
        hasGravityEstimate = false
        gravX = 0f
        gravY = 0f
        gravZ = 0f
        lastConfirmedMag = 0f
    }

    fun resetPeakWindow() {
        lastPeakMs = -10_000L
        peakCount = 0
        windowPeakMag = 0f
    }

    fun notifyTouch(nowMs: Long, isPointerDown: Boolean? = null) {
        if (isPointerDown != null) {
            pointerDown = isPointerDown
        }
        lastTouchMs = nowMs
        resetPeakWindow()
    }

    fun isTouchBlocked(nowMs: Long): Boolean {
        return pointerDown || (nowMs - lastTouchMs) < touchGuardMs
    }

    /**
     * High-pass filter fallback when TYPE_LINEAR_ACCELERATION is absent.
     * Estimates gravity via alpha = 0.85 low-pass and subtracts it from raw acceleration.
     */
    fun extractLinearFromAccel(ax: Float, ay: Float, az: Float): Triple<Float, Float, Float> {
        if (!hasGravityEstimate) {
            gravX = ax
            gravY = ay
            gravZ = az
            hasGravityEstimate = true
            return Triple(0f, 0f, 0f)
        }
        val beta = 1f - gravityAlpha
        gravX = gravityAlpha * gravX + beta * ax
        gravY = gravityAlpha * gravY + beta * ay
        gravZ = gravityAlpha * gravZ + beta * az
        return Triple(ax - gravX, ay - gravY, az - gravZ)
    }

    /**
     * Processes one linear-acceleration sample (in m/s^2).
     * Returns true only when [requiredPeaks] intentional peaks >= [thresholdMs2] occur
     * within [peakWindowMs] outside touch-guard, cooldown, and protected voice modes.
     */
    fun onLinearSample(
        lx: Float,
        ly: Float,
        lz: Float,
        nowMs: Long,
        isProtectedMode: Boolean
    ): Boolean {
        if (isProtectedMode || isTouchBlocked(nowMs)) {
            resetPeakWindow()
            return false
        }
        if ((nowMs - lastTriggerMs) < cooldownMs) {
            return false
        }
        val mag = sqrt(lx * lx + ly * ly + lz * lz)
        if (mag < thresholdMs2) {
            return false
        }
        if ((nowMs - lastPeakMs) < minPeakGapMs) {
            return false
        }
        if ((nowMs - lastPeakMs) > peakWindowMs) {
            peakCount = 0
            windowPeakMag = 0f
        }
        peakCount++
        lastPeakMs = nowMs
        if (mag > windowPeakMag) {
            windowPeakMag = mag
        }
        if (peakCount >= requiredPeaks) {
            lastConfirmedMag = windowPeakMag
            lastTriggerMs = nowMs
            resetPeakWindow()
            return true
        }
        return false
    }
}
