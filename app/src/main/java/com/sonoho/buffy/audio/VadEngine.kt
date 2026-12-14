package com.sonoho.buffy.audio

import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

sealed interface VadStepResult {
    data class Listening(val micLevel: Float, val rms: Float) : VadStepResult
    data class UtteranceReady(val pcm: ShortArray) : VadStepResult
    data object TimeoutNoSpeech : VadStepResult
    data object ShortUtteranceIgnored : VadStepResult
}

/**
 * Pure Kotlin Voice Activity Detector matching Section 6.3, hardened for real hardware mics:
 * - DC-offset removal in RMS computation
 * - Lower-half noise floor calibration from first 300 ms (resistant to immediate speech onset)
 * - Speech starts when RMS > max(0.0255, 3 * floor) for >= 80 ms
 * - Keeps 250 ms pre-roll
 * - Ends after 1.05 s below threshold
 * - Hard cap 8 s
 * - Ignores short noise blips < 250 ms and continues listening until timeout
 * - Listen timeout 5.5 s if no valid speech started
 */
class VadEngine(
    private val sampleRate: Int = Constants.AUDIO_SAMPLE_RATE,
    private val frameMs: Int = Constants.AUDIO_FRAME_MS,
    private val listenTimeoutMs: Int = (Constants.VAD_LISTEN_TIMEOUT_SEC * 1000f).toInt(),
    private val earlyIgnoreMs: Int = Constants.VAD_EARLY_IGNORE_MS
) {
    private val noiseFloorFrames = Constants.VAD_NOISE_FLOOR_MS / frameMs // 15
    private val startHoldFrames = Constants.VAD_START_HOLD_MS / frameMs // 3
    private val preRollFrames = (Constants.VAD_PRE_ROLL_MS + frameMs - 1) / frameMs // 13
    private val silenceEndMs = (Constants.VAD_SILENCE_END_SEC * 1000f).toInt() // 1050
    private val hardCapSamples = (sampleRate * (Constants.VAD_HARD_CAP_MS / 1000f)).toInt()
    private val minUtteranceSamples = (sampleRate * (Constants.VAD_MIN_UTTERANCE_MS / 1000f)).toInt()

    private val preRoll = ArrayDeque<ShortArray>(preRollFrames + 2)
    private val pendingStartFrames = ArrayList<ShortArray>(startHoldFrames + 1)
    private val capturedSamples = ArrayList<Short>(hardCapSamples)
    private val floorSamples = FloatArray(noiseFloorFrames)

    private var frameCount = 0
    private var noiseFloor = 0f
    private var floorReady = false

    private var speechStarted = false
    private var triggerCount = 0
    private var silenceElapsedMs = 0
    private var listenElapsedMs = 0
    private var totalElapsedMs = 0
    private var activeSpeechSamples = 0
    private var micLevel = 0f
    private var completed = false

    fun reset() {
        preRoll.clear()
        pendingStartFrames.clear()
        capturedSamples.clear()
        floorSamples.fill(0f)
        frameCount = 0
        noiseFloor = 0f
        floorReady = false
        speechStarted = false
        triggerCount = 0
        silenceElapsedMs = 0
        listenElapsedMs = 0
        totalElapsedMs = 0
        activeSpeechSamples = 0
        micLevel = 0f
        completed = false
    }

    fun processFrame(frame: ShortArray): VadStepResult {
        if (completed || frame.isEmpty()) {
            return VadStepResult.Listening(micLevel, 0f)
        }
        totalElapsedMs += frameMs

        val rms = computeRms(frame)
        micLevel = updateMicLevel(micLevel, rms)

        if (!floorReady) {
            floorSamples[frameCount] = rms
            frameCount++
            listenElapsedMs += frameMs

            // Early speech onset guard if user starts talking right away
            if (rms > 0.032f) {
                pendingStartFrames.add(frame.copyOf())
                if (pendingStartFrames.size >= startHoldFrames) {
                    val quietCount = (frameCount - pendingStartFrames.size).coerceAtLeast(0)
                    noiseFloor = if (quietCount > 0) {
                        val copy = floorSamples.copyOf(quietCount)
                        copy.sort()
                        val take = ((quietCount + 1) / 2).coerceAtLeast(1)
                        var sum = 0f
                        for (i in 0 until take) sum += copy[i]
                        sum / take
                    } else {
                        0.01f
                    }
                    floorReady = true
                    beginSpeechFromPending()
                    return VadStepResult.Listening(micLevel, rms)
                }
            } else {
                for (pending in pendingStartFrames) {
                    pushPreRoll(pending)
                }
                pendingStartFrames.clear()
                pushPreRoll(frame)
            }

            if (frameCount >= noiseFloorFrames) {
                val sorted = floorSamples.copyOf()
                sorted.sort()
                val take = ((noiseFloorFrames + 1) / 2).coerceAtLeast(1)
                var sum = 0f
                for (i in 0 until take) sum += sorted[i]
                noiseFloor = sum / take
                floorReady = true
                // If loud speech onset just started on the last calibration frame(s), keep pendingStartFrames
                val threshold = maxOf(Constants.VAD_MIN_RMS, Constants.VAD_FLOOR_MULTIPLIER * noiseFloor)
                if (rms <= threshold && pendingStartFrames.isNotEmpty()) {
                    for (pending in pendingStartFrames) {
                        pushPreRoll(pending)
                    }
                    pendingStartFrames.clear()
                }
            }
            return VadStepResult.Listening(micLevel, rms)
        }

        val threshold = maxOf(Constants.VAD_MIN_RMS, Constants.VAD_FLOOR_MULTIPLIER * noiseFloor)

        if (!speechStarted) {
            listenElapsedMs += frameMs
            if (rms > threshold) {
                pendingStartFrames.add(frame.copyOf())
                if (pendingStartFrames.size >= startHoldFrames) {
                    beginSpeechFromPending()
                    if (capturedSamples.size >= hardCapSamples) {
                        return finishCapture()
                    }
                }
            } else {
                for (pending in pendingStartFrames) {
                    pushPreRoll(pending)
                }
                pendingStartFrames.clear()
                pushPreRoll(frame)
                // Slowly adapt floor downward (or track very quiet ambient noise) during 60s continuous listening
                if (rms < noiseFloor) {
                    noiseFloor = noiseFloor * 0.94f + rms * 0.06f
                } else if (rms < threshold * 0.55f) {
                    noiseFloor = noiseFloor * 0.992f + rms * 0.008f
                }
                if (listenElapsedMs >= listenTimeoutMs) {
                    completed = true
                    return VadStepResult.TimeoutNoSpeech
                }
            }
            return VadStepResult.Listening(micLevel, rms)
        }

        // Speech already active
        appendCaptured(frame)
        if (rms > threshold) {
            silenceElapsedMs = 0
            activeSpeechSamples += frame.size
        } else {
            silenceElapsedMs += frameMs
            listenElapsedMs += frameMs
        }

        if (capturedSamples.size >= hardCapSamples) {
            return finishCapture()
        }
        if (silenceElapsedMs >= silenceEndMs && totalElapsedMs >= earlyIgnoreMs) {
            // If only a tiny transient (< 180ms) triggered and listening time remains, recover and keep listening
            if (activeSpeechSamples < minUtteranceSamples &&
                listenElapsedMs < listenTimeoutMs
            ) {
                speechStarted = false
                capturedSamples.clear()
                pendingStartFrames.clear()
                activeSpeechSamples = 0
                silenceElapsedMs = 0
                pushPreRoll(frame)
                return VadStepResult.Listening(micLevel, rms)
            }
            return finishCapture()
        }
        return VadStepResult.Listening(micLevel, rms)
    }

    private fun beginSpeechFromPending() {
        speechStarted = true
        triggerCount++
        // Exclude pendingStartFrames already pushed to preRoll during calibration if needed
        for (pre in preRoll) {
            appendCaptured(pre)
        }
        preRoll.clear()
        for (pending in pendingStartFrames) {
            appendCaptured(pending)
            activeSpeechSamples += pending.size
        }
        pendingStartFrames.clear()
        silenceElapsedMs = 0
    }

    /**
     * Flushes currently captured audio when user taps Audio to stop early.
     * Returns null if nothing meaningful was captured.
     */
    fun flushManualStop(): ShortArray? {
        if (!speechStarted) {
            val threshold = maxOf(0.008f, Constants.VAD_FLOOR_MULTIPLIER * noiseFloor * 0.7f)
            var voicedFrames = 0
            for (pre in preRoll) {
                if (computeRms(pre) > threshold) voicedFrames++
            }
            for (pending in pendingStartFrames) {
                if (computeRms(pending) > threshold) voicedFrames++
            }
            if (pendingStartFrames.isEmpty() && voicedFrames < 3) return null
            for (pre in preRoll) appendCaptured(pre)
            for (pending in pendingStartFrames) {
                appendCaptured(pending)
                activeSpeechSamples += pending.size
            }
            pendingStartFrames.clear()
            completed = true
            val minManualSamples = (sampleRate * 0.06f).toInt()
            return if (capturedSamples.size >= minManualSamples && (activeSpeechSamples >= minUtteranceSamples || voicedFrames >= 3)) {
                capturedSamples.toShortArray()
            } else {
                null
            }
        }
        completed = true
        return if (activeSpeechSamples >= minUtteranceSamples && capturedSamples.isNotEmpty()) {
            capturedSamples.toShortArray()
        } else {
            null
        }
    }

    private fun finishCapture(): VadStepResult {
        completed = true
        if (activeSpeechSamples < minUtteranceSamples || capturedSamples.isEmpty()) {
            return if (listenElapsedMs >= listenTimeoutMs) {
                VadStepResult.TimeoutNoSpeech
            } else {
                VadStepResult.ShortUtteranceIgnored
            }
        }
        return VadStepResult.UtteranceReady(capturedSamples.toShortArray())
    }

    private fun pushPreRoll(frame: ShortArray) {
        if (preRoll.size >= preRollFrames) {
            preRoll.removeFirst()
        }
        preRoll.addLast(frame.copyOf())
    }

    private fun appendCaptured(frame: ShortArray) {
        val remaining = hardCapSamples - capturedSamples.size
        if (remaining <= 0) return
        val take = min(remaining, frame.size)
        for (i in 0 until take) {
            capturedSamples.add(frame[i])
        }
    }

    companion object {
        /**
         * Computes DC-removed RMS of a PCM16 frame in [0, 1].
         */
        fun computeRms(frame: ShortArray): Float {
            if (frame.isEmpty()) return 0f
            var sum = 0.0
            for (s in frame) {
                sum += s / 32768.0
            }
            val mean = sum / frame.size
            var sumSq = 0.0
            for (s in frame) {
                val d = (s / 32768.0) - mean
                sumSq += d * d
            }
            return sqrt(sumSq / frame.size).toFloat()
        }

        fun updateMicLevel(prev: Float, rms: Float): Float {
            val effective = max(0f, rms - 0.0025f)
            val boosted = sqrt(BuffyEngine.clamp(effective * 16f, 0f, 1f))
            val alpha = if (boosted > prev) 0.55f else 0.25f
            return prev * (1f - alpha) + boosted * alpha
        }

        fun updateVoiceAmp(prev: Float, envAmp: Float): Float {
            return prev * 0.4f + BuffyEngine.clamp(envAmp, 0f, 1f) * 0.6f
        }
    }
}
