package com.sonoho.buffy.audio

import com.sonoho.buffy.sim.Constants
import com.sonoho.buffy.sim.SfxWave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin SFX synthesizer porting Buffy.html's beep / kickSnd / bounceSnd waveforms
 * with SFX_GAIN = 3.0 and peak clamp 0.5 (Section 6.4).
 */
object SfxSynth {

    fun renderBeepPcm(
        f0: Float,
        f1: Float,
        durSec: Float,
        wave: SfxWave,
        vol: Float,
        sampleRate: Int = Constants.AUDIO_SAMPLE_RATE
    ): ShortArray {
        val totalSamples = max(1, ((durSec + 0.015f) * sampleRate).roundToInt())
        val durSamples = max(1, (durSec * sampleRate).roundToInt())
        val attackSamples = max(1, (0.003f * sampleRate).roundToInt())
        val out = ShortArray(totalSamples)
        val startF = max(20f, f0).toDouble()
        val endF = max(20f, f1).toDouble()
        val scaledVol = (vol * Constants.SFX_GAIN).coerceIn(0f, Constants.SFX_PEAK_CLAMP)

        var phase = 0.0
        for (i in 0 until totalSamples) {
            val frac = min(1.0, i.toDouble() / durSamples)
            val freq = startF * (endF / startF).pow(frac)
            phase += freq / sampleRate
            val cyc = phase - floor(phase)
            val rawWave = when (wave) {
                SfxWave.SINE -> sin(2.0 * PI * cyc).toFloat()
                SfxWave.TRIANGLE -> (4.0 * abs(cyc - 0.5) - 1.0).toFloat()
            }
            val decayGain = if (i < durSamples) {
                scaledVol * (0.0001 / max(0.0001, scaledVol.toDouble())).pow(frac).toFloat()
            } else {
                0f
            }
            val attackEnv = if (i < attackSamples) i.toFloat() / attackSamples else 1f
            val sample = (rawWave * decayGain * attackEnv).coerceIn(-Constants.SFX_PEAK_CLAMP, Constants.SFX_PEAK_CLAMP)
            out[i] = (sample * 32767f).roundToInt().toShort()
        }
        return out
    }

    fun renderKickPcm(
        power: Float,
        sampleRate: Int = Constants.AUDIO_SAMPLE_RATE
    ): ShortArray {
        val p = power.coerceIn(0.2f, 1.5f)
        val v = (p * 0.075f).coerceIn(0.018f, 0.11f)
        val f0 = 150f + p * 65f
        val primary = renderBeepPcm(f0, 52f, 0.07f + p * 0.05f, SfxWave.SINE, v, sampleRate)
        if (p <= 0.55f) return primary
        val overtone = renderBeepPcm(340f + p * 140f, 140f, 0.05f + p * 0.02f, SfxWave.TRIANGLE, v * 0.48f, sampleRate)
        val len = max(primary.size, overtone.size)
        val mixed = ShortArray(len)
        val clampInt = (Constants.SFX_PEAK_CLAMP * 32767f).roundToInt()
        for (i in 0 until len) {
            val a = if (i < primary.size) primary[i].toInt() else 0
            val b = if (i < overtone.size) overtone[i].toInt() else 0
            mixed[i] = (a + b).coerceIn(-clampInt, clampInt).toShort()
        }
        return mixed
    }

    fun renderBouncePcm(
        speed: Float,
        sampleRate: Int = Constants.AUDIO_SAMPLE_RATE
    ): ShortArray {
        val v = (speed / 14000f).coerceIn(0.015f, 0.06f)
        return renderBeepPcm(260f, 110f, 0.08f, SfxWave.SINE, v, sampleRate)
    }

    fun encodeWav(pcm: ShortArray, sampleRate: Int = Constants.AUDIO_SAMPLE_RATE): ByteArray {
        val dataSize = pcm.size * 2
        val totalSize = 44 + dataSize
        val wav = ByteArray(totalSize)
        // RIFF header
        wav[0] = 'R'.code.toByte(); wav[1] = 'I'.code.toByte(); wav[2] = 'F'.code.toByte(); wav[3] = 'F'.code.toByte()
        writeIntLE(wav, 4, 36 + dataSize)
        wav[8] = 'W'.code.toByte(); wav[9] = 'A'.code.toByte(); wav[10] = 'V'.code.toByte(); wav[11] = 'E'.code.toByte()
        wav[12] = 'f'.code.toByte(); wav[13] = 'm'.code.toByte(); wav[14] = 't'.code.toByte(); wav[15] = ' '.code.toByte()
        writeIntLE(wav, 16, 16) // PCM chunk size
        writeShortLE(wav, 20, 1) // PCM format
        writeShortLE(wav, 22, 1) // mono
        writeIntLE(wav, 24, sampleRate)
        writeIntLE(wav, 28, sampleRate * 2)
        writeShortLE(wav, 32, 2)
        writeShortLE(wav, 34, 16)
        wav[36] = 'd'.code.toByte(); wav[37] = 'a'.code.toByte(); wav[38] = 't'.code.toByte(); wav[39] = 'a'.code.toByte()
        writeIntLE(wav, 40, dataSize)
        var offset = 44
        for (s in pcm) {
            val v = s.toInt()
            wav[offset++] = (v and 0xFF).toByte()
            wav[offset++] = ((v ushr 8) and 0xFF).toByte()
        }
        return wav
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
