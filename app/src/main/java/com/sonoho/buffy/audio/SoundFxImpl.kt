package com.sonoho.buffy.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import android.util.Log
import com.sonoho.buffy.sim.Constants
import com.sonoho.buffy.sim.SfxWave
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Low-latency (<50 ms) SFX playback engine pre-rendering all Buffy.html waveforms
 * to PCM/WAV on a background dispatcher and playing via SoundPool.
 */
class SoundFxImpl(private val context: Context) : SoundFx {

    private data class BeepKey(val f0: Int, val f1: Int, val wave: SfxWave)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val beepIds = ConcurrentHashMap<BeepKey, Int>()
    private val kickIds = ConcurrentHashMap<Int, Int>() // quantized tier 0..3
    private val bounceIds = ConcurrentHashMap<Int, Int>() // quantized tier 0..2
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()
    private val activeFallbackTracks = ConcurrentHashMap.newKeySet<AudioTrack>()

    @Volatile
    private var muted: Boolean = false

    @Volatile
    private var paused: Boolean = false

    @Volatile
    private var released: Boolean = false

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds.add(sampleId)
            } else {
                Log.e(TAG, "SoundPool load failed for id=$sampleId status=$status")
            }
        }
        preRenderAllAsync()
    }

    private fun preRenderAllAsync() {
        scope.launch {
            runCatching {
                val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
                val knownBeeps = listOf(
                    BeepSpec(260f, 520f, 0.15f, SfxWave.SINE, 0.05f),
                    BeepSpec(360f, 220f, 0.08f, SfxWave.SINE, 0.03f),
                    BeepSpec(160f, 85f, 0.10f, SfxWave.SINE, 0.04f),
                    BeepSpec(310f, 540f, 0.14f, SfxWave.SINE, 0.05f),
                    BeepSpec(280f, 480f, 0.12f, SfxWave.SINE, 0.04f),
                    BeepSpec(310f, 580f, 0.13f, SfxWave.SINE, 0.04f),
                    BeepSpec(175f, 90f, 0.09f, SfxWave.SINE, 0.035f),
                    BeepSpec(320f, 620f, 0.14f, SfxWave.SINE, 0.05f),
                    BeepSpec(440f, 660f, 0.14f, SfxWave.TRIANGLE, 0.06f),
                    BeepSpec(420f, 260f, 0.12f, SfxWave.SINE, 0.04f),
                    BeepSpec(520f, 780f, 0.14f, SfxWave.TRIANGLE, 0.06f),
                    BeepSpec(420f, 280f, 0.10f, SfxWave.SINE, 0.04f),
                    BeepSpec(480f, 620f, 0.10f, SfxWave.SINE, 0.04f),
                    BeepSpec(880f, 1320f, 0.12f, SfxWave.TRIANGLE, 0.06f),
                    BeepSpec(420f, 640f, 0.10f, SfxWave.SINE, 0.04f),
                    BeepSpec(520f, 760f, 0.12f, SfxWave.TRIANGLE, 0.05f),
                    BeepSpec(320f, 680f, 0.14f, SfxWave.SINE, 0.045f),
                    BeepSpec(440f, 290f, 0.22f, SfxWave.TRIANGLE, 0.05f)
                )
                for (spec in knownBeeps) {
                    if (released) return@launch
                    val pcm = SfxSynth.renderBeepPcm(spec.f0, spec.f1, spec.dur, spec.wave, spec.vol)
                    val file = File(dir, "beep_${spec.f0.toInt()}_${spec.f1.toInt()}_${spec.wave.name}.wav")
                    file.writeBytes(SfxSynth.encodeWav(pcm))
                    val id = soundPool.load(file.absolutePath, 1)
                    beepIds[BeepKey(spec.f0.roundToInt(), spec.f1.roundToInt(), spec.wave)] = id
                }

                val kickPowers = floatArrayOf(0.35f, 0.65f, 0.95f, 1.30f)
                kickPowers.forEachIndexed { tier, pow ->
                    if (released) return@launch
                    val pcm = SfxSynth.renderKickPcm(pow)
                    val file = File(dir, "kick_$tier.wav")
                    file.writeBytes(SfxSynth.encodeWav(pcm))
                    kickIds[tier] = soundPool.load(file.absolutePath, 1)
                }

                val bounceSpeeds = floatArrayOf(220f, 520f, 900f)
                bounceSpeeds.forEachIndexed { tier, spd ->
                    if (released) return@launch
                    val pcm = SfxSynth.renderBouncePcm(spd)
                    val file = File(dir, "bounce_$tier.wav")
                    file.writeBytes(SfxSynth.encodeWav(pcm))
                    bounceIds[tier] = soundPool.load(file.absolutePath, 1)
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed pre-rendering SFX", err)
            }
        }
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
    }

    override fun playBeep(f0: Float, f1: Float, durSec: Float, wave: SfxWave, vol: Float) {
        if (muted || paused || released) return
        val key = BeepKey(f0.roundToInt(), f1.roundToInt(), wave)
        val id = beepIds[key]
        if (id != null && loadedIds.contains(id)) {
            playLoaded(id, 1f)
            return
        }
        // Fallback when SoundPool is still warming up or an uncached beep is requested
        scope.launch {
            if (muted || released) return@launch
            val pcm = SfxSynth.renderBeepPcm(f0, f1, durSec, wave, vol)
            playPcmOneShot(pcm, 1f)
        }
    }

    override fun playKick(power: Float) {
        if (muted || paused || released) return
        val p = power.coerceIn(0.2f, 1.5f)
        val tier = when {
            p < 0.50f -> 0
            p < 0.80f -> 1
            p < 1.10f -> 2
            else -> 3
        }
        val volScale = (0.75f + (p / 1.5f) * 0.25f).coerceIn(0.6f, 1f)
        val id = kickIds[tier]
        if (id != null && loadedIds.contains(id)) {
            playLoaded(id, volScale)
            return
        }
        scope.launch {
            if (muted || released) return@launch
            playPcmOneShot(SfxSynth.renderKickPcm(p), volScale)
        }
    }

    override fun playBounce(speed: Float) {
        if (muted || paused || released) return
        val tier = when {
            speed < 360f -> 0
            speed < 720f -> 1
            else -> 2
        }
        val volScale = (0.55f + (speed / 1200f) * 0.45f).coerceIn(0.45f, 1f)
        val id = bounceIds[tier]
        if (id != null && loadedIds.contains(id)) {
            playLoaded(id, volScale)
            return
        }
        scope.launch {
            if (muted || released) return@launch
            playPcmOneShot(SfxSynth.renderBouncePcm(speed), volScale)
        }
    }

    private fun playLoaded(id: Int, gain: Float) {
        if (!loadedIds.contains(id) || paused || released) return
        runCatching {
            soundPool.play(id, gain, gain, 1, 0, 1f)
        }.onFailure { Log.e(TAG, "SoundPool.play failed", it) }
    }

    private fun playPcmOneShot(pcm: ShortArray, gain: Float) {
        if (pcm.isEmpty() || muted || paused || released) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return
        var track: AudioTrack? = null
        runCatching {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(Constants.AUDIO_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            val t = track
            if (t.state == AudioTrack.STATE_INITIALIZED) {
                activeFallbackTracks.add(t)
                t.write(pcm, 0, pcm.size)
                t.setVolume(gain.coerceIn(0f, 1f))
                t.play()
                val durMs = ((pcm.size.toFloat() / Constants.AUDIO_SAMPLE_RATE) * 1000f).toLong() + 40L
                val deadline = System.nanoTime() / 1_000_000L + durMs
                while (!paused && !released) {
                    val remaining = deadline - (System.nanoTime() / 1_000_000L)
                    if (remaining <= 0L) break
                    Thread.sleep(minOf(remaining, 25L))
                }
            }
        }.onFailure { Log.e(TAG, "SFX fallback AudioTrack error", it) }
        track?.let { t ->
            activeFallbackTracks.remove(t)
            runCatching {
                if (t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    t.pause()
                    t.flush()
                }
                if (t.playState != AudioTrack.PLAYSTATE_STOPPED) {
                    t.stop()
                }
                t.release()
            }
        }
    }

    override fun onPause() {
        paused = true
        runCatching { soundPool.autoPause() }.onFailure { Log.e(TAG, "SoundPool autoPause error", it) }
        stopFallbackTracks()
    }

    override fun onResume() {
        if (released) return
        paused = false
        runCatching { soundPool.autoResume() }.onFailure { Log.e(TAG, "SoundPool autoResume error", it) }
    }

    private fun stopFallbackTracks() {
        val snapshot = activeFallbackTracks.toList()
        for (t in snapshot) {
            activeFallbackTracks.remove(t)
            runCatching {
                if (t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    t.pause()
                    t.flush()
                }
                if (t.playState != AudioTrack.PLAYSTATE_STOPPED) {
                    t.stop()
                }
            }
        }
    }

    override fun release() {
        released = true
        paused = true
        stopFallbackTracks()
        scope.cancel()
        runCatching { soundPool.autoPause() }
        runCatching { soundPool.release() }.onFailure { Log.e(TAG, "SoundPool release error", it) }
    }

    private data class BeepSpec(
        val f0: Float,
        val f1: Float,
        val dur: Float,
        val wave: SfxWave,
        val vol: Float
    )

    companion object {
        private const val TAG = "BuffyAudio"
    }
}
