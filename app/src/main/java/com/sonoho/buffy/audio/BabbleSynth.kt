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
import kotlin.random.Random

/**
 * Ports Buffy.html's formant babble synth to PCM while fixing D2:
 * bandpass runs in parallel with dry signal, normalised to -3 dBFS,
 * and passed through the VoiceFx robot FX + chirps.
 */
object BabbleSynth {
    private val notes = floatArrayOf(520f, 620f, 700f, 780f, 860f, 660f, 920f, 580f)

    fun synthesize(
        sampleRate: Int = Constants.AUDIO_SAMPLE_RATE,
        random: Random = Random.Default
    ): VoiceFxResult {
        val count = 5 + random.nextInt(4)
        val syllableDurs = FloatArray(count) { 0.11f + random.nextFloat() * 0.09f }
        val gaps = FloatArray(count) { 0.045f + random.nextFloat() * 0.055f }
        var totalSec = 0.03f
        for (i in 0 until count) {
            totalSec += syllableDurs[i] + gaps[i]
        }
        val totalSamples = max(1, (totalSec * sampleRate).roundToInt())
        val mix = FloatArray(totalSamples)

        var cursor = (0.03f * sampleRate).roundToInt()
        for (i in 0 until count) {
            val durSec = syllableDurs[i]
            val durSamples = max(1, (durSec * sampleRate).roundToInt())
            val f0 = notes[random.nextInt(notes.size)] * (0.94f + random.nextFloat() * 0.14f)
            val f1 = f0 * if (random.nextFloat() < 0.5f) 1.24f else 0.84f
            val modFreq = 26f + random.nextFloat() * 14f
            val formantHz = 950f + random.nextFloat() * 650f
            val isTri = (i % 2 == 0)

            val dryBuf = FloatArray(durSamples)
            var phase = 0.0
            var modPhase = 0.0
            val attackSamples = max(1, (0.025f * sampleRate).roundToInt())

            for (s in 0 until durSamples) {
                val frac = s.toDouble() / durSamples
                val baseFreq = f0 * (f1 / f0.toDouble()).pow(frac)
                modPhase += 2.0 * PI * modFreq / sampleRate
                val instFreq = max(40.0, baseFreq + 22.0 * sin(modPhase))
                phase += instFreq / sampleRate
                val cyc = phase - kotlin.math.floor(phase)
                val sineWave = sin(2.0 * PI * cyc).toFloat()
                val warmWave = if (isTri) {
                    (4.0 * abs(cyc - 0.5) - 1.0).toFloat()
                } else {
                    sineWave
                }
                val wave = sineWave * 0.7f + warmWave * 0.3f
                val env = if (s < attackSamples) {
                    s.toFloat() / attackSamples
                } else {
                    val rem = (s - attackSamples).toDouble() / max(1, durSamples - attackSamples)
                    10.0.pow(-3.0 * rem).toFloat()
                }
                dryBuf[s] = wave * env
            }

            // Formant bandpass (Q=2.6) IN PARALLEL with dry signal
            val bpBuf = bandpass(dryBuf, sampleRate, formantHz, 2.6)
            for (s in 0 until durSamples) {
                val idx = cursor + s
                if (idx < mix.size) {
                    mix[idx] += dryBuf[s] * 0.45f + bpBuf[s] * 0.85f
                }
            }
            cursor += durSamples + (gaps[i] * sampleRate).roundToInt()
        }

        return VoiceFx.applyRobotAndChirps(mix, sampleRate, Constants.RING_MOD_HZ)
    }

    /**
     * Generates a deterministic voiced synthetic sample (~0.9 s) for the Section 6.6c debug self-test.
     */
    fun generateDebugVoicedSample(sampleRate: Int = Constants.AUDIO_SAMPLE_RATE): ShortArray {
        val durSec = 0.9f
        val n = (durSec * sampleRate).roundToInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            // Natural voiced pitch contour around 185-230 Hz + 2nd & 3rd harmonics
            val f0 = 195f + 25f * sin(2f * PI.toFloat() * 2.5f * t)
            phase += 2.0 * PI * f0 / sampleRate
            val env = sin(PI * min(1f, t / durSec)).toFloat() * (0.65f + 0.35f * sin(2f * PI.toFloat() * 4.5f * t))
            val sample = (0.6 * sin(phase) + 0.28 * sin(2.0 * phase) + 0.12 * sin(3.0 * phase)) * env
            out[i] = (sample.coerceIn(-1.0, 1.0) * 18000.0).roundToInt().toShort()
        }
        return out
    }

    private fun bandpass(input: FloatArray, sampleRate: Int, centerHz: Float, q: Double): FloatArray {
        val w0 = 2.0 * PI * centerHz / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = alpha / a0
        val b1 = 0.0
        val b2 = -alpha / a0
        val a1 = (-2.0 * cos(w0)) / a0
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
}
