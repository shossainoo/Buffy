package com.sonoho.buffy.audio

import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class VadEngineTest {

    private val frameSamples = Constants.AUDIO_FRAME_SAMPLES // 882 (20 ms at 44100 Hz)

    private fun silenceFrame(): ShortArray = ShortArray(frameSamples)

    private fun noiseFrame(amp: Float, rng: Random): ShortArray =
        ShortArray(frameSamples) { ((rng.nextFloat() * 2f - 1f) * amp * 32767f).roundToInt().toShort() }

    private fun toneFrame(freqHz: Float, amp: Float, frameIdx: Int): ShortArray {
        val sr = Constants.AUDIO_SAMPLE_RATE
        val offset = frameIdx * frameSamples
        return ShortArray(frameSamples) { i ->
            val s = sin(2.0 * PI * freqHz * (offset + i) / sr) * amp
            (s * 32767.0).roundToInt().toShort()
        }
    }

    @Test
    fun `silence and noise-floor-level noise never trigger`() {
        val vad = VadEngine()
        // 4 seconds of pure silence
        repeat(200) {
            val res = vad.processFrame(silenceFrame())
            assertTrue("Silence must stay Listening, got $res", res is VadStepResult.Listening)
        }

        // Reset and feed steady noise floor (~0.01 RMS < 0.0255 min threshold and <= 3x floor)
        vad.reset()
        val rng = Random(123)
        repeat(200) {
            val res = vad.processFrame(noiseFrame(0.015f, rng))
            assertTrue("Noise-floor signal must not trigger utterance, got $res", res is VadStepResult.Listening)
        }
    }

    @Test
    fun `1s tone burst triggers exactly once with pre-roll included`() {
        val vad = VadEngine()
        var triggers = 0
        var captured: ShortArray? = null

        // 400 ms initial silence (includes 300 ms floor calibration + pre-roll)
        repeat(20) {
            val res = vad.processFrame(silenceFrame())
            if (res is VadStepResult.UtteranceReady) {
                triggers++
                captured = res.pcm
            }
        }
        // 1000 ms tone burst (50 frames of 20 ms)
        repeat(50) { idx ->
            val res = vad.processFrame(toneFrame(300f, 0.45f, idx))
            if (res is VadStepResult.UtteranceReady) {
                triggers++
                captured = res.pcm
            }
        }
        // 1200 ms trailing silence (> 1.05 s silence end)
        repeat(60) {
            val res = vad.processFrame(silenceFrame())
            if (res is VadStepResult.UtteranceReady) {
                triggers++
                captured = res.pcm
            }
        }

        assertEquals("Expected exactly 1 utterance trigger", 1, triggers)
        val pcm = captured!!
        // Should include 1.0s tone + 1.05s trailing silence + pre-roll (250ms = ~11025 samples)
        val preRollSamples = 12 * frameSamples
        val toneSamples = 50 * frameSamples
        assertTrue(
            "Captured length ${pcm.size} must include pre-roll + tone (${preRollSamples + toneSamples})",
            pcm.size >= preRollSamples + toneSamples
        )
        // Verify pre-roll begins with silence before the tone starts
        val headRms = VadEngine.computeRms(pcm.copyOfRange(0, frameSamples))
        assertTrue("Pre-roll head should be quiet ($headRms)", headRms < 0.01f)
    }

    @Test
    fun `8 second hard cap triggers even on continuous speech`() {
        val vad = VadEngine()
        // 300 ms floor calibration (15 frames)
        repeat(15) {
            vad.processFrame(silenceFrame())
        }
        var captured: ShortArray? = null
        // Feed 10 seconds of continuous tone (500 frames)
        for (i in 0 until 500) {
            val res = vad.processFrame(toneFrame(250f, 0.5f, i))
            if (res is VadStepResult.UtteranceReady) {
                captured = res.pcm
                break
            }
        }
        assertTrue("Expected 8s hard cap to fire", captured != null)
        val maxSamples = Constants.AUDIO_SAMPLE_RATE * 8
        assertTrue("Captured ${captured!!.size} must be <= $maxSamples", captured.size <= maxSamples)
        assertTrue("Captured ${captured.size} should be close to 8s", captured.size >= maxSamples - frameSamples)
    }

    @Test
    fun `envelope to mouth mapping is monotonic`() {
        val levels = floatArrayOf(0f, 0.15f, 0.35f, 0.6f, 0.85f, 1.0f)
        val openings = FloatArray(levels.size)

        for (idx in levels.indices) {
            val engine = BuffyEngine(random = Random(1)).apply {
                muted = false
                initClock(0.0)
                setVoiceSpeaking("test", isMuted = false)
                updateVoiceOutputAmplitude(levels[idx])
            }
            var t = 0.0
            repeat(25) {
                t += 0.016
                engine.step(0.016f, t)
            }
            openings[idx] = engine.pose.mouthOpen
        }

        for (i in 1 until openings.size) {
            assertTrue(
                "Mouth opening must increase monotonically: open[${i - 1}]=${openings[i - 1]} -> open[$i]=${openings[i]}",
                openings[i] >= openings[i - 1]
            )
        }
        assertTrue("Peak envelope should open mouth significantly (${openings.last()})", openings.last() > 0.7f)
    }

    @Test
    fun `dc biased mic silence never triggers false speech`() {
        val vad = VadEngine()
        // Simulate hardware mic with steady +0.05 DC offset (1638 PCM)
        val dcSilence = ShortArray(frameSamples) { 1638 }
        repeat(250) {
            val res = vad.processFrame(dcSilence)
            assertTrue("DC-biased silence must stay Listening, got $res", res is VadStepResult.Listening)
        }
    }

    @Test
    fun `immediate loud speech during calibration still triggers utterance`() {
        val vad = VadEngine()
        var captured: ShortArray? = null
        // Only 2 quiet frames, then immediate loud speech (50 frames = 1.0s), then 1.2s silence
        repeat(2) { vad.processFrame(silenceFrame()) }
        repeat(50) { idx ->
            val res = vad.processFrame(toneFrame(280f, 0.5f, idx))
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        repeat(60) {
            val res = vad.processFrame(silenceFrame())
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        val pcm = captured
        assertTrue("Expected immediate speech to be captured cleanly", pcm != null && pcm.size >= 40 * frameSamples)
    }

    @Test
    fun `short blip under 250ms recovers and captures subsequent real speech`() {
        val vad = VadEngine()
        var captured: ShortArray? = null
        // 300ms floor
        repeat(15) { vad.processFrame(silenceFrame()) }
        // 100ms short desk tap (< 250ms)
        repeat(5) { idx -> vad.processFrame(toneFrame(400f, 0.4f, idx)) }
        // 1.1s silence (blip ends and recovers instead of aborting session)
        repeat(55) {
            val res = vad.processFrame(silenceFrame())
            assertTrue("Short blip should recover to Listening, got $res", res is VadStepResult.Listening)
        }
        // Real 1s speech
        repeat(50) { idx -> vad.processFrame(toneFrame(300f, 0.45f, idx)) }
        repeat(60) {
            val res = vad.processFrame(silenceFrame())
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        assertTrue("Expected subsequent real utterance to trigger", captured != null)
    }

    @Test
    fun `speech crossing the 300ms calibration boundary triggers cleanly`() {
        val vad = VadEngine()
        var captured: ShortArray? = null
        // 13 quiet frames (260ms)
        repeat(13) { vad.processFrame(silenceFrame()) }
        // Speech starts on frame 14 & 15 (crossing 300ms boundary) and continues 1s
        repeat(52) { idx ->
            val res = vad.processFrame(toneFrame(280f, 0.45f, idx))
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        repeat(60) {
            val res = vad.processFrame(silenceFrame())
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        assertTrue("Speech crossing calibration boundary must trigger", captured != null && captured.size >= 50 * frameSamples)
    }

    @Test
    fun `soft conversational speech triggers capture and visible micLevel meter`() {
        val vad = VadEngine()
        var captured: ShortArray? = null
        var peakMeter = 0f
        // 300ms quiet calibration
        repeat(15) { vad.processFrame(silenceFrame()) }
        // Conversational mic tone (amp 0.024 -> RMS ~0.017) for 800ms
        repeat(40) { idx ->
            val res = vad.processFrame(toneFrame(320f, 0.024f, idx))
            if (res is VadStepResult.Listening && res.micLevel > peakMeter) {
                peakMeter = res.micLevel
            }
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        repeat(60) {
            val res = vad.processFrame(silenceFrame())
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        assertTrue("Soft conversational speech must animate micLevel ($peakMeter)", peakMeter > 0.30f)
        assertTrue("Soft conversational speech must trigger capture", captured != null)
    }

    @Test
    fun `manual stop flush captures active short phrase instead of dropping`() {
        val vad = VadEngine()
        repeat(15) { vad.processFrame(silenceFrame()) }
        repeat(12) { idx -> vad.processFrame(toneFrame(300f, 0.05f, idx)) }
        val flushed = vad.flushManualStop()
        assertTrue("Manual stop should preserve spoken phrase", flushed != null && flushed.size >= 10 * frameSamples)
    }

    @Test
    fun `no voice for 1 minute triggers TimeoutNoSpeech while staying Listening before 60s`() {
        val vad = VadEngine()
        val rng = Random(42)
        // 59.98s of ambient noise (2999 frames of 20ms) must remain Listening
        repeat(2999) {
            val res = vad.processFrame(noiseFrame(0.01f, rng))
            assertTrue("Should stay Listening before 60s (frame $it got $res)", res is VadStepResult.Listening)
        }
        // 60.00s frame triggers TimeoutNoSpeech
        val timeoutRes = vad.processFrame(noiseFrame(0.01f, rng))
        assertEquals("Expected TimeoutNoSpeech at 1 minute (60s)", VadStepResult.TimeoutNoSpeech, timeoutRes)
    }

    @Test
    fun `calibration rustle spike recovers downward so normal speech still triggers`() {
        val vad = VadEngine()
        val rng = Random(9)
        var captured: ShortArray? = null
        // Initial 300ms mic bump during tap (0.045 amp)
        repeat(15) { vad.processFrame(noiseFrame(0.045f, rng)) }
        // 1.5s quiet room allows adaptive downward floor recovery
        repeat(75) { vad.processFrame(noiseFrame(0.002f, rng)) }
        // Normal speech (0.055 amp -> RMS ~0.039) for 800ms + 1.2s silence
        repeat(40) { idx ->
            val res = vad.processFrame(toneFrame(300f, 0.055f, idx))
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        repeat(60) {
            val res = vad.processFrame(silenceFrame())
            if (res is VadStepResult.UtteranceReady) captured = res.pcm
        }
        assertTrue("Expected adaptive floor recovery to capture normal speech", captured != null)
    }

    @Test
    fun `vad ignores early silence auto-stop during first 700ms of recording`() {
        val vad = VadEngine()
        // Feed 160ms of noise burst then silence up to 660ms total: must NEVER cut off at 180-220ms
        repeat(8) { idx ->
            val res = vad.processFrame(toneFrame(320f, 0.08f, idx))
            assertTrue("Must keep Listening during burst ($res)", res is VadStepResult.Listening)
        }
        repeat(25) {
            val res = vad.processFrame(silenceFrame())
            assertTrue("Must not finalize/cut off before 700ms ($res)", res is VadStepResult.Listening)
        }
    }
}
