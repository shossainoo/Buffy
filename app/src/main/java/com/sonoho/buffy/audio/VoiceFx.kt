package com.sonoho.buffy.audio

import com.sonoho.buffy.sim.Constants
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class VoiceFxResult(
    val pcm: ShortArray,
    val envelope: FloatArray,
    val peakDbfs: Float,
    val bodySampleCount: Int
)

/**
 * Pure Kotlin DSP pipeline implementing Section 6.3:
 * 1. High-pass 80 Hz -> trim silence -> normalise to -3 dBFS
 * 2. Pitch up by PITCH_RATIO with interpolating resampler (output gets shorter)
 * 3. Robot FX: ring-mod 70 Hz (wet 35%) + 8-bit crush with sample-hold x2 (wet 30%)
 *    + band-limit 300-3800 Hz + tanh soft-clip
 * 4. Re-normalise to -3 dBFS; add 60 ms chirp (700 -> 1100 Hz) before and after
 * 5. Compute 20 ms RMS envelope (0..1 normalised to its own peak) for lip-sync
 */
object VoiceFx {

    val targetPeakLinear: Float = 10.0.pow((Constants.VOICE_TARGET_DBFS / 20.0)).toFloat() // ~0.7079458f

    fun process(
        pcm: ShortArray,
        sampleRate: Int = Constants.AUDIO_SAMPLE_RATE,
        pitchRatio: Float = Constants.PITCH_RATIO,
        ringModHz: Float = Constants.RING_MOD_HZ
    ): VoiceFxResult {
        if (pcm.isEmpty()) {
            return VoiceFxResult(ShortArray(0), FloatArray(0), -96f, 0)
        }

        val floatIn = FloatArray(pcm.size) { i -> pcm[i] / 32768f }
        val hp = highPass80(floatIn, sampleRate)
        val trimmed = trimSilence(hp, sampleRate)
        val normalizedIn = normalizeToPeak(trimmed, targetPeakLinear)
        val pitched = resamplePitch(normalizedIn, pitchRatio)
        val robot = applyRobotFx(pitched, sampleRate, ringModHz)
        val normalizedBody = normalizeToPeak(robot, targetPeakLinear)

        val chirp = generateChirp(
            durationMs = Constants.VOICE_CHIRP_MS,
            f0Hz = Constants.VOICE_CHIRP_F0_HZ,
            f1Hz = Constants.VOICE_CHIRP_F1_HZ,
            sampleRate = sampleRate,
            amplitude = targetPeakLinear * 0.22f
        )

        val totalLen = chirp.size + normalizedBody.size + chirp.size
        val combined = FloatArray(totalLen)
        chirp.copyInto(combined, 0)
        normalizedBody.copyInto(combined, chirp.size)
        chirp.copyInto(combined, chirp.size + normalizedBody.size)

        var maxAbs = 0f
        val outShort = ShortArray(totalLen)
        for (i in 0 until totalLen) {
            val s = combined[i]
            val clean = if (s.isFinite()) s.coerceIn(-1f, 1f) else 0f
            val a = abs(clean)
            if (a > maxAbs) maxAbs = a
            outShort[i] = (clean * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }

        val peakDbfs = if (maxAbs > 1e-6f) (20.0 * kotlin.math.log10(maxAbs.toDouble())).toFloat() else -96f
        val envelope = computeEnvelope(outShort, sampleRate, Constants.AUDIO_FRAME_MS)
        return VoiceFxResult(
            pcm = outShort,
            envelope = envelope,
            peakDbfs = peakDbfs,
            bodySampleCount = normalizedBody.size
        )
    }

    /**
     * Applies robot FX (step 3 & 4) to already-pitched baby vocal PCM (used by BabbleSynth).
     */
    fun applyRobotAndChirps(
        samples: FloatArray,
        sampleRate: Int = Constants.AUDIO_SAMPLE_RATE,
        ringModHz: Float = Constants.RING_MOD_HZ
    ): VoiceFxResult {
        val norm = normalizeToPeak(samples, targetPeakLinear)
        val robot = applyRobotFx(norm, sampleRate, ringModHz)
        val body = normalizeToPeak(robot, targetPeakLinear)
        val chirp = generateChirp(
            durationMs = Constants.VOICE_CHIRP_MS,
            f0Hz = Constants.VOICE_CHIRP_F0_HZ,
            f1Hz = Constants.VOICE_CHIRP_F1_HZ,
            sampleRate = sampleRate,
            amplitude = targetPeakLinear * 0.22f
        )
        val combined = FloatArray(chirp.size + body.size + chirp.size)
        chirp.copyInto(combined, 0)
        body.copyInto(combined, chirp.size)
        chirp.copyInto(combined, chirp.size + body.size)

        var maxAbs = 0f
        val outShort = ShortArray(combined.size)
        for (i in combined.indices) {
            val clean = if (combined[i].isFinite()) combined[i].coerceIn(-1f, 1f) else 0f
            val a = abs(clean)
            if (a > maxAbs) maxAbs = a
            outShort[i] = (clean * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        val peakDbfs = if (maxAbs > 1e-6f) (20.0 * kotlin.math.log10(maxAbs.toDouble())).toFloat() else -96f
        val envelope = computeEnvelope(outShort, sampleRate, Constants.AUDIO_FRAME_MS)
        return VoiceFxResult(outShort, envelope, peakDbfs, body.size)
    }

    fun highPass80(input: FloatArray, sampleRate: Int): FloatArray {
        if (input.isEmpty()) return FloatArray(0)
        val out = FloatArray(input.size)
        val rc = 1.0 / (2.0 * PI * Constants.VOICE_HP_HZ)
        val dt = 1.0 / sampleRate
        val alpha = (rc / (rc + dt)).toFloat()
        var prevX = input[0]
        var prevY = 0f
        out[0] = 0f
        for (i in 1 until input.size) {
            val x = input[i]
            val y = alpha * (prevY + x - prevX)
            out[i] = if (y.isFinite()) y else 0f
            prevX = x
            prevY = out[i]
        }
        return out
    }

    fun trimSilence(input: FloatArray, sampleRate: Int): FloatArray {
        if (input.isEmpty()) return input
        var peak = 0f
        for (s in input) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        if (peak < 1e-5f) return input
        val thresh = max(0.008f, peak * 0.03f)
        val pad = (sampleRate * 0.02f).roundToInt()

        var start = -1
        for (i in input.indices) {
            if (abs(input[i]) >= thresh) {
                start = max(0, i - pad)
                break
            }
        }
        var end = -1
        for (i in input.indices.reversed()) {
            if (abs(input[i]) >= thresh) {
                end = min(input.size - 1, i + pad)
                break
            }
        }
        if (start < 0 || end <= start) return input
        return input.copyOfRange(start, end + 1)
    }

    fun normalizeToPeak(input: FloatArray, targetPeak: Float): FloatArray {
        if (input.isEmpty()) return FloatArray(0)
        var peak = 0f
        for (s in input) {
            if (s.isFinite()) {
                val a = abs(s)
                if (a > peak) peak = a
            }
        }
        val out = FloatArray(input.size)
        if (peak < 1e-6f) return out
        val scale = targetPeak / peak
        for (i in input.indices) {
            val v = input[i] * scale
            out[i] = if (v.isFinite()) v else 0f
        }
        return out
    }

    /**
     * Cubic Catmull-Rom interpolating resampler producing length = round(input.size / ratio).
     */
    fun resamplePitch(input: FloatArray, ratio: Float): FloatArray {
        if (input.isEmpty() || ratio <= 0f) return FloatArray(0)
        val outLen = max(1, (input.size / ratio).roundToInt())
        val out = FloatArray(outLen)
        val lastIdx = input.size - 1
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, lastIdx)
            val frac = (pos - idx).coerceIn(0f, 1f)
            val y0 = input[(idx - 1).coerceAtLeast(0)]
            val y1 = input[idx]
            val y2 = input[(idx + 1).coerceAtMost(lastIdx)]
            val y3 = input[(idx + 2).coerceAtMost(lastIdx)]
            val a0 = -0.5f * y0 + 1.5f * y1 - 1.5f * y2 + 0.5f * y3
            val a1 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
            val a2 = -0.5f * y0 + 0.5f * y2
            val a3 = y1
            val v = ((a0 * frac + a1) * frac + a2) * frac + a3
            out[i] = if (v.isFinite()) v else 0f
        }
        return out
    }

    fun applyRobotFx(
        input: FloatArray,
        sampleRate: Int,
        ringModHz: Float
    ): FloatArray {
        if (input.isEmpty()) return FloatArray(0)
        val ringDry = 1f - Constants.VOICE_RING_MOD_WET
        val ringWet = Constants.VOICE_RING_MOD_WET
        val crushDry = 1f - Constants.VOICE_CRUSH_WET
        val crushWet = Constants.VOICE_CRUSH_WET

        val stage1 = FloatArray(input.size)
        var held = 0f
        val twoPiOverSr = (2.0 * PI / sampleRate)
        for (i in input.indices) {
            val x = input[i]
            val ringed = if (ringWet > 0.001f) {
                val carrier = sin(twoPiOverSr * ringModHz * i).toFloat()
                x * ringDry + (x * carrier) * ringWet
            } else {
                x
            }
            if (crushWet > 0.001f) {
                if (i % 2 == 0) {
                    held = (ringed.coerceIn(-1f, 1f) * 127f).roundToInt() / 127f
                }
                stage1[i] = ringed * crushDry + held * crushWet
            } else {
                stage1[i] = ringed
            }
        }

        // Clean wide vocal bandpass (120..7500 Hz) + gentle soft-limiting
        val hp = biquadFilter(stage1, sampleRate, Constants.VOICE_BP_LOW_HZ, isHighPass = true)
        val bp = biquadFilter(hp, sampleRate, Constants.VOICE_BP_HIGH_HZ, isHighPass = false)

        val out = FloatArray(bp.size)
        for (i in bp.indices) {
            val s = (tanh(bp[i] * 0.72) / 0.72).toFloat()
            out[i] = if (s.isFinite()) s else 0f
        }
        return out
    }

    private fun biquadFilter(
        input: FloatArray,
        sampleRate: Int,
        cutoffHz: Float,
        isHighPass: Boolean
    ): FloatArray {
        val w0 = 2.0 * PI * cutoffHz.toDouble() / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val q = 0.70710678 // Butterworth Q
        val alpha = sinW0 / (2.0 * q)

        val a0 = 1.0 + alpha
        val b0: Double
        val b1: Double
        val b2: Double
        if (isHighPass) {
            b0 = (1.0 + cosW0) / 2.0 / a0
            b1 = -(1.0 + cosW0) / a0
            b2 = (1.0 + cosW0) / 2.0 / a0
        } else {
            b0 = (1.0 - cosW0) / 2.0 / a0
            b1 = (1.0 - cosW0) / a0
            b2 = (1.0 - cosW0) / 2.0 / a0
        }
        val a1 = (-2.0 * cosW0) / a0
        val a2 = (1.0 - alpha) / a0

        val out = FloatArray(input.size)
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        for (i in input.indices) {
            val x0 = input[i].toDouble()
            val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            out[i] = if (y0.isFinite()) y0.toFloat() else 0f
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = if (y0.isFinite()) y0 else 0.0
        }
        return out
    }

    fun generateChirp(
        durationMs: Int,
        f0Hz: Float,
        f1Hz: Float,
        sampleRate: Int,
        amplitude: Float
    ): FloatArray {
        val len = max(1, (sampleRate * durationMs) / 1000)
        val out = FloatArray(len)
        val fadeSamples = min(len / 3, (sampleRate * 0.008f).roundToInt())
        val durSec = len.toDouble() / sampleRate
        var phase = 0.0
        for (i in 0 until len) {
            val frac = i.toDouble() / len
            val freq = f0Hz + (f1Hz - f0Hz) * frac
            phase += 2.0 * PI * freq / sampleRate
            var env = 1.0
            if (i < fadeSamples) env = i.toDouble() / max(1, fadeSamples)
            else if (i >= len - fadeSamples) env = (len - 1 - i).toDouble() / max(1, fadeSamples)
            out[i] = (sin(phase) * amplitude * env).toFloat()
        }
        return out
    }

    fun computeEnvelope(
        pcm: ShortArray,
        sampleRate: Int = Constants.AUDIO_SAMPLE_RATE,
        frameMs: Int = Constants.AUDIO_FRAME_MS
    ): FloatArray {
        if (pcm.isEmpty()) return FloatArray(0)
        val frameLen = max(1, (sampleRate * frameMs) / 1000)
        val frameCount = (pcm.size + frameLen - 1) / frameLen
        val env = FloatArray(frameCount)
        var maxRms = 0f
        for (f in 0 until frameCount) {
            val start = f * frameLen
            val end = min(pcm.size, start + frameLen)
            var sumSq = 0.0
            for (i in start until end) {
                val s = pcm[i] / 32768.0
                sumSq += s * s
            }
            val rms = sqrt(sumSq / max(1, end - start)).toFloat()
            env[f] = rms
            if (rms > maxRms) maxRms = rms
        }
        if (maxRms > 1e-6f) {
            for (f in env.indices) {
                env[f] = (env[f] / maxRms).coerceIn(0f, 1f)
            }
        }
        return env
    }
}
