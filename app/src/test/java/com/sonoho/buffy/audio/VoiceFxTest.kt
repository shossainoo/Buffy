package com.sonoho.buffy.audio

import com.sonoho.buffy.sim.Constants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class VoiceFxTest {

    @Test
    fun `process produces no NaN and peak within 0_65 to 0_80`() {
        val sampleRate = Constants.AUDIO_SAMPLE_RATE
        val n = sampleRate // 1.0 s voiced signal
        val input = ShortArray(n) { i ->
            val t = i.toDouble() / sampleRate
            val s = 0.6 * sin(2.0 * PI * 220.0 * t) + 0.3 * sin(2.0 * PI * 440.0 * t)
            (s * 16000.0).roundToInt().toShort()
        }

        val result = VoiceFx.process(input, sampleRate)
        assertTrue(result.pcm.isNotEmpty())
        assertTrue(result.envelope.isNotEmpty())

        var maxAbs = 0f
        for (sample in result.pcm) {
            val f = sample / 32768f
            assertFalse("PCM sample is NaN", f.isNaN())
            val a = abs(f)
            if (a > maxAbs) maxAbs = a
        }
        for (e in result.envelope) {
            assertFalse("Envelope value is NaN", e.isNaN())
            assertTrue("Envelope out of [0, 1]: $e", e in 0f..1f)
        }

        assertTrue(
            "Peak $maxAbs expected in [0.65, 0.80]",
            maxAbs in 0.65f..0.80f
        )
    }

    @Test
    fun `resample length matches input divided by ratio within 2 percent`() {
        val inputLen = 44100
        val input = FloatArray(inputLen) { i ->
            sin(2.0 * PI * 200.0 * i / 44100.0).toFloat()
        }
        val resampled = VoiceFx.resamplePitch(input, Constants.PITCH_RATIO)
        val expected = inputLen.toDouble() / Constants.PITCH_RATIO
        val errorRatio = abs(resampled.size - expected) / expected
        assertTrue(
            "Resampled len=${resampled.size} expected=${expected.roundToInt()} err=$errorRatio",
            errorRatio <= 0.02
        )

        // Also check full VoiceFx.process body sample count matches trimmed input / ratio +-2%
        val pcm = ShortArray(inputLen) { i -> (input[i] * 20000f).roundToInt().toShort() }
        val result = VoiceFx.process(pcm)
        val bodyErr = abs(result.bodySampleCount - expected) / expected
        assertTrue(
            "Body sample count=${result.bodySampleCount} expected=${expected.roundToInt()} err=$bodyErr",
            bodyErr <= 0.02
        )
    }

    @Test
    fun `200 Hz test tone ends with dominant FFT bin within 8 percent of 200 x PITCH_RATIO`() {
        val sampleRate = Constants.AUDIO_SAMPLE_RATE
        val durationSec = 1.0
        val input = ShortArray((sampleRate * durationSec).toInt()) { i ->
            (sin(2.0 * PI * 200.0 * i / sampleRate) * 20000.0).roundToInt().toShort()
        }

        val result = VoiceFx.process(input, sampleRate, Constants.PITCH_RATIO, Constants.RING_MOD_HZ)
        // Analyze core processed output with a radix-2 FFT
        val fftSize = 16384
        val startOffset = (sampleRate * (Constants.VOICE_CHIRP_MS / 1000.0)).toInt()
        val windowLen = minOf(fftSize, result.pcm.size - startOffset)
        val re = DoubleArray(fftSize)
        val im = DoubleArray(fftSize)
        for (i in 0 until windowLen) {
            val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (windowLen - 1)))
            re[i] = (result.pcm[startOffset + i] / 32768.0) * hann
        }

        fftInPlace(re, im)

        var bestBin = 1
        var bestMag = -1.0
        for (k in 1 until fftSize / 2) {
            val mag = sqrt(re[k] * re[k] + im[k] * im[k])
            if (mag > bestMag) {
                bestMag = mag
                bestBin = k
            }
        }
        val dominantHz = bestBin * sampleRate.toDouble() / fftSize
        val targetHz = 200.0 * Constants.PITCH_RATIO
        val relErr = abs(dominantHz - targetHz) / targetHz

        assertTrue(
            "Dominant FFT frequency $dominantHz Hz must be within 8% of $targetHz Hz (err=$relErr)",
            relErr <= 0.08
        )
    }

    @Test
    fun `babble synth and sfx synth obey peak and non-NaN bounds`() {
        val babble = BabbleSynth.synthesize()
        assertTrue(babble.pcm.isNotEmpty())
        val babblePeak = babble.pcm.maxOf { abs(it / 32768f) }
        assertTrue("Babble peak $babblePeak expected in [0.65, 0.80]", babblePeak in 0.65f..0.80f)

        val kick = SfxSynth.renderKickPcm(1.5f)
        val kickPeak = kick.maxOf { abs(it / 32768f) }
        assertTrue("Kick peak $kickPeak should exceed 0.15 and clamp <= 0.50", kickPeak in 0.15f..0.51f)
        assertEquals(0, babble.pcm.count { (it / 32768f).isNaN() })
    }

    private fun fftInPlace(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenRe = cos(ang)
            val wlenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val tRe = wRe * re[i + k + len / 2] - wIm * im[i + k + len / 2]
                    val tIm = wRe * im[i + k + len / 2] + wIm * re[i + k + len / 2]
                    re[i + k] = uRe + tRe
                    im[i + k] = uIm + tIm
                    re[i + k + len / 2] = uRe - tRe
                    im[i + k + len / 2] = uIm - tIm
                    val nextWRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
