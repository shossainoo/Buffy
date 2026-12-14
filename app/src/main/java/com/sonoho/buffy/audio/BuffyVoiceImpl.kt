package com.sonoho.buffy.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.sonoho.buffy.R
import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import com.sonoho.buffy.sim.SfxWave
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Single owner class managing the Buffy voice lifecycle:
 * IDLE -> LISTENING -> SPEAKING -> IDLE
 *
 * Implements Mode A "Echo" (required, offline) and optional Mode B "Speech"
 * with automatic fallback to Mode A on any recognizer/TTS failure.
 */
class BuffyVoiceImpl(
    context: Context,
    private val engine: BuffyEngine,
    private val soundFx: SoundFx,
    private val onSay: (String, Long) -> Unit,
    private val onPermissionEvent: (PermissionRequestEvent) -> Unit,
    private val onMarkPermissionAsked: () -> Unit = {}
) : BuffyVoice {

    private data class RecordHandle(
        val record: AudioRecord,
        val sampleRate: Int,
        val source: Int,
        val noiseSuppressor: NoiseSuppressor?,
        val isRecording: AtomicBoolean = AtomicBoolean(false),
        val released: AtomicBoolean = AtomicBoolean(false)
    )

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(VoiceState.IDLE)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    @Volatile
    override var micLevel: Float = 0f
        private set

    @Volatile
    override var voiceAmp: Float = 0f
        private set

    @Volatile
    private var muted: Boolean = false

    @Volatile
    private var voiceMode: VoiceMode = VoiceMode.ECHO

    @Volatile
    var askedPermissionBefore: Boolean = false

    private val sessionCounter = AtomicLong(0L)
    private val stopping = AtomicBoolean(false)
    private val hardwareLock = Any()

    @Volatile
    private var activeJob: Job? = null
    @Volatile
    private var activeRecordHandle: RecordHandle? = null
    @Volatile
    private var activeTrack: AudioTrack? = null
    @Volatile
    private var focusRequest: AudioFocusRequest? = null
    @Volatile
    private var speechRecognizer: SpeechRecognizer? = null
    @Volatile
    private var textToSpeech: TextToSpeech? = null
    @Volatile
    private var noisyReceiverRegistered = false

    private val vad = VadEngine(Constants.AUDIO_SAMPLE_RATE, Constants.AUDIO_FRAME_MS)

    private val focusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            Log.i(TAG, "Audio focus lost ($focusChange), stopping voice")
            stop()
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                Log.i(TAG, "ACTION_AUDIO_BECOMING_NOISY received, stopping voice")
                stop()
            }
        }
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        runCatching {
            activeTrack?.setVolume(if (muted) 0f else 1.0f)
        }.onFailure { Log.e(TAG, "Failed updating activeTrack volume", it) }
    }

    override fun setVoiceMode(mode: VoiceMode) {
        this.voiceMode = mode
    }

    override fun onAudioButtonClick() {
        Log.i(
            TAG,
            "onAudioButtonClick state=${_state.value} ballActive=${engine.ball.active} " +
                "mode=${engine.mode} voiceMode=$voiceMode hasPerm=${hasMicPermission()}"
        )
        if (engine.ball.active) {
            onSay(Constants.MSG_FOOTBALL_IDLE, 2000L)
            return
        }
        engine.touchActivity()

        when (_state.value) {
            VoiceState.LISTENING,
            VoiceState.SPEAKING -> {
                stop()
                soundFx.playBeep(480f, 300f, 0.08f, SfxWave.SINE, 0.03f)
                onSay(Constants.MSG_VOICE_OFF, 2200L)
                return
            }
            VoiceState.IDLE -> {
                if (!hasMicPermission()) {
                    if (askedPermissionBefore) {
                        onPermissionEvent(PermissionRequestEvent.RequestMicPermission)
                    } else {
                        onPermissionEvent(PermissionRequestEvent.ShowMicRationale)
                    }
                    return
                }
                startVoiceSession()
            }
        }
    }

    override fun onPermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        onPermissionResult(granted, shouldShowRationale, autoSuppressed = false)
    }

    fun onPermissionResult(granted: Boolean, shouldShowRationale: Boolean, autoSuppressed: Boolean) {
        Log.i(TAG, "onPermissionResult granted=$granted shouldShowRationale=$shouldShowRationale autoSuppressed=$autoSuppressed")
        if (granted) {
            askedPermissionBefore = false
            startVoiceSession()
        } else {
            onSay(Constants.MSG_MIC_DENIED, 4000L)
            if ((askedPermissionBefore || autoSuppressed) && !shouldShowRationale) {
                onPermissionEvent(PermissionRequestEvent.ShowAppSettingsPrompt)
            }
            askedPermissionBefore = true
            onMarkPermissionAsked()
        }
    }

    override fun onDebugSelfTest() {
        if (engine.ball.active || engine.mode == com.sonoho.buffy.sim.Mode.TUMBLE) return
        val prevJob = activeJob
        stop()
        val mySession = sessionCounter.incrementAndGet()
        _state.value = VoiceState.LISTENING
        activeJob = scope.launch {
            prevJob?.cancelAndJoin()
            runCatching {
                Log.i(TAG, "Starting debug self-test (no mic)")
                withContext(Dispatchers.Main) {
                    if (sessionCounter.get() != mySession) return@withContext
                    engine.setVoiceListening()
                    onSay(appContext.getString(R.string.msg_self_test_running), 3000L)
                }
                val synthetic = BabbleSynth.generateDebugVoicedSample()
                val fxResult = VoiceFx.process(synthetic)
                Log.i(TAG, "Self-test VoiceFx peakDbfs=${"%.2f".format(fxResult.peakDbfs)} samples=${fxResult.pcm.size}")
                playVoiceResult(fxResult, Constants.MSG_ECHO_SPEAKING, mySession)
            }.onFailure { err ->
                if (err is CancellationException) return@onFailure
                Log.e(TAG, "Debug self-test failed", err)
                withContext(Dispatchers.Main) {
                    onSay(appContext.getString(R.string.msg_playback_error), 3500L)
                    resetToIdleIfSession(mySession)
                }
            }
        }
    }

    private fun startVoiceSession() {
        val prevJob = activeJob
        stop()
        if (voiceMode == VoiceMode.SPEECH) {
            startModeBSpeechSession(prevJob)
        } else {
            startModeAEchoSession(prevJob)
        }
    }

    private fun startModeAEchoSession(prevJob: Job? = null) {
        val mySession = sessionCounter.incrementAndGet()
        _state.value = VoiceState.LISTENING
        micLevel = 0f
        voiceAmp = 0f
        registerNoisyReceiver()
        engine.setVoiceListening()
        onSay(Constants.MSG_LISTENING, 6000L)

        activeJob = scope.launch(Dispatchers.IO) {
            prevJob?.cancelAndJoin()
            runModeALoop(mySession, initialTurn = true)
        }
    }

    private suspend fun runModeALoop(mySession: Long, initialTurn: Boolean) {
        var isInitialTurn = initialTurn
        while (currentCoroutineContext().isActive && sessionCounter.get() == mySession) {
            _state.value = VoiceState.LISTENING
            micLevel = 0f
            voiceAmp = 0f
            vad.reset()
            registerNoisyReceiver()
            withContext(Dispatchers.Main) {
                if (sessionCounter.get() == mySession) {
                    engine.setVoiceListening()
                    onSay(Constants.MSG_LISTENING, 6000L)
                }
            }
            if (isInitialTurn) {
                soundFx.playBeep(420f, 640f, 0.08f, SfxWave.SINE, 0.03f)
                // Wait for the UI tap chime to finish cleanly before opening the mic so capture stays unclipped
                delay(Constants.VOICE_BEEP_WAIT_MS)
                isInitialTurn = false
            } else {
                // Brief acoustic drain after Buffy finishes speaking so speaker tail doesn't re-trigger mic
                delay(180L)
            }
            if (!currentCoroutineContext().isActive || sessionCounter.get() != mySession || _state.value != VoiceState.LISTENING) {
                break
            }

            val triedSources = HashSet<Int>()
            val handle = openAudioRecord(triedSources)
            if (handle == null) {
                Log.e(TAG, "Failed to initialize AudioRecord")
                withContext(Dispatchers.Main) {
                    if (sessionCounter.get() == mySession) {
                        resetToIdleIfSession(mySession)
                        onSay(appContext.getString(R.string.msg_mic_unavailable), 3500L)
                    }
                }
                break
            }
            if (!currentCoroutineContext().isActive || sessionCounter.get() != mySession) {
                releaseHandle(handle)
                break
            }
            synchronized(hardwareLock) {
                activeRecordHandle = handle
            }
            triedSources.add(handle.source)

            var activeHandle: RecordHandle = handle
            var capturedForEcho: ShortArray? = null
            var timedOutNoVoice = false
            var consecutiveZeroFrames = 0
            var sawNonZeroSample = false

            try {
                var srcRate = activeHandle.sampleRate
                var rawFrame = ShortArray(max(1, (srcRate * Constants.AUDIO_FRAME_MS) / 1000))

                activeHandle.record.startRecording()
                if (activeHandle.record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IllegalStateException("AudioRecord did not enter RECORDSTATE_RECORDING")
                }
                activeHandle.isRecording.set(true)
                Log.i(TAG, "AudioRecord started session=$mySession source=${activeHandle.source} rate=${activeHandle.sampleRate}")

                while (currentCoroutineContext().isActive && sessionCounter.get() == mySession && _state.value == VoiceState.LISTENING) {
                    val read = activeHandle.record.read(rawFrame, 0, rawFrame.size, AudioRecord.READ_BLOCKING)
                    if (read < 0) {
                        Log.e(TAG, "AudioRecord.read error code=$read")
                        releaseAudioRecord()
                        withContext(Dispatchers.Main) {
                            if (sessionCounter.get() == mySession) {
                                resetToIdleIfSession(mySession)
                                onSay(appContext.getString(R.string.msg_mic_read_error), 3500L)
                            }
                        }
                        return
                    }
                    if (read == 0) continue

                    val sliceRaw = if (read == rawFrame.size) rawFrame else rawFrame.copyOf(read)
                    var allZero = true
                    for (s in sliceRaw) {
                        if (s.toInt() != 0) {
                            allZero = false
                            break
                        }
                    }
                    if (allZero) {
                        consecutiveZeroFrames++
                        // Release current handle before trying fallback source so single-client HALs succeed
                        if (!sawNonZeroSample && consecutiveZeroFrames >= 25 && triedSources.size < 3) {
                            val prevSource = activeHandle.source
                            releaseAudioRecord()
                            val fallback = openAudioRecord(triedSources)
                            if (fallback != null) {
                                Log.w(TAG, "Source $prevSource produced zeros; switching to source=${fallback.source}")
                                activeHandle = fallback
                                synchronized(hardwareLock) {
                                    activeRecordHandle = fallback
                                }
                                triedSources.add(fallback.source)
                                srcRate = fallback.sampleRate
                                rawFrame = ShortArray(max(1, (srcRate * Constants.AUDIO_FRAME_MS) / 1000))
                                consecutiveZeroFrames = 0
                                vad.reset()
                                fallback.record.startRecording()
                                if (fallback.record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                                    fallback.isRecording.set(true)
                                }
                                continue
                            } else {
                                consecutiveZeroFrames = 90
                            }
                        }
                        if (consecutiveZeroFrames >= 90) { // ~1.8s of literal bit-exact zeros (privacy mute / dead HAL)
                            Log.w(TAG, "AudioRecord delivered $consecutiveZeroFrames consecutive all-zero frames")
                            releaseAudioRecord()
                            withContext(Dispatchers.Main) {
                                if (sessionCounter.get() == mySession) {
                                    resetToIdleIfSession(mySession)
                                    onSay(Constants.MSG_AUDIO_ZERO_INPUT, 3500L)
                                }
                            }
                            return
                        }
                    } else {
                        sawNonZeroSample = true
                        consecutiveZeroFrames = 0
                    }

                    val frame44k = if (srcRate == Constants.AUDIO_SAMPLE_RATE) {
                        sliceRaw
                    } else {
                        resamplePcmToTarget(sliceRaw, srcRate, Constants.AUDIO_SAMPLE_RATE)
                    }

                    when (val res = vad.processFrame(frame44k)) {
                        is VadStepResult.Listening -> {
                            micLevel = res.micLevel
                            engine.updateMicLevel(res.micLevel)
                        }
                        is VadStepResult.UtteranceReady -> {
                            Log.i(TAG, "VAD UtteranceReady samples=${res.pcm.size}")
                            capturedForEcho = res.pcm
                            break
                        }
                        VadStepResult.TimeoutNoSpeech,
                        VadStepResult.ShortUtteranceIgnored -> {
                            Log.i(TAG, "No voice detected within 1 minute timeout ($res); turning voice mode off")
                            timedOutNoVoice = true
                            break
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                Log.e(TAG, "AudioRecord capture error", e)
                releaseAudioRecord()
                withContext(Dispatchers.Main) {
                    if (sessionCounter.get() == mySession) {
                        resetToIdleIfSession(mySession)
                        onSay(appContext.getString(R.string.msg_mic_read_error), 3500L)
                    }
                }
                return
            } finally {
                // Always release AudioRecord BEFORE playing!
                if (sessionCounter.get() == mySession || activeRecordHandle === activeHandle) {
                    releaseAudioRecord()
                }
            }

            if (!currentCoroutineContext().isActive || sessionCounter.get() != mySession) {
                break
            }
            if (timedOutNoVoice) {
                soundFx.playBeep(480f, 300f, 0.08f, SfxWave.SINE, 0.03f)
                withContext(Dispatchers.Main) {
                    if (sessionCounter.get() == mySession) {
                        resetToIdleIfSession(mySession)
                        onSay(Constants.MSG_VOICE_TIMEOUT, 3500L)
                    }
                }
                break
            }

            val pcm = capturedForEcho ?: break
            val fx = VoiceFx.process(pcm)
            val keepListening = playVoiceResult(
                fx = fx,
                bubbleLine = Constants.MSG_ECHO_SPEAKING,
                sessionId = mySession,
                continueListeningAfter = true
            )
            if (!keepListening) break
        }
    }

    private suspend fun playVoiceResult(
        fx: VoiceFxResult,
        bubbleLine: String,
        sessionId: Long,
        continueListeningAfter: Boolean = false
    ): Boolean {
        if (sessionCounter.get() != sessionId) return false
        if (fx.pcm.isEmpty()) {
            if (!continueListeningAfter) {
                withContext(Dispatchers.Main) { resetToIdleIfSession(sessionId) }
            }
            return continueListeningAfter && sessionCounter.get() == sessionId
        }
        _state.value = VoiceState.SPEAKING
        micLevel = 0f
        engine.updateMicLevel(0f)

        val streamVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (!muted && streamVol == 0) {
            withContext(Dispatchers.Main) {
                if (sessionCounter.get() == sessionId) {
                    engine.setVoiceSpeaking(Constants.MSG_VOLUME_ZERO, isMuted = true)
                }
            }
            delay((Constants.VOICE_MUTED_ANIM_SEC * 1000L).toLong())
            if (continueListeningAfter && sessionCounter.get() == sessionId && _state.value == VoiceState.SPEAKING) {
                voiceAmp = 0f
                return true
            }
            withContext(Dispatchers.Main) { resetToIdleIfSession(sessionId) }
            return false
        }

        if (muted) {
            withContext(Dispatchers.Main) {
                if (sessionCounter.get() == sessionId) {
                    engine.setVoiceSpeaking(bubbleLine, isMuted = true)
                }
            }
            delay((Constants.VOICE_MUTED_ANIM_SEC * 1000L).toLong())
            if (continueListeningAfter && sessionCounter.get() == sessionId && _state.value == VoiceState.SPEAKING) {
                voiceAmp = 0f
                return true
            }
            withContext(Dispatchers.Main) { resetToIdleIfSession(sessionId) }
            return false
        }

        val focusResult = requestTransientFocus()
        if (focusResult != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Log.e(TAG, "AudioFocus request denied result=$focusResult")
            withContext(Dispatchers.Main) {
                if (sessionCounter.get() == sessionId) {
                    resetToIdleIfSession(sessionId)
                    onSay(appContext.getString(R.string.msg_audio_focus_denied), 3500L)
                }
            }
            return false
        }

        withContext(Dispatchers.Main) {
            if (sessionCounter.get() == sessionId) {
                engine.setVoiceSpeaking(bubbleLine, isMuted = false)
            }
        }

        return withContext(Dispatchers.IO) {
            var completedNormally = false
            try {
                if (sessionCounter.get() != sessionId) return@withContext false
                val pcmBytes = fx.pcm.size * 2
                var track = if (pcmBytes <= MAX_STATIC_TRACK_BYTES) {
                    buildStaticTrack(pcmBytes)
                } else {
                    null
                }
                if (track != null) {
                    playStaticTrack(track, fx, focusResult, sessionId)
                } else {
                    track = buildStreamTrack()
                    if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
                        throw IllegalStateException("AudioTrack initialization failed in both STATIC and STREAM modes")
                    }
                    playStreamTrack(track, fx, focusResult, sessionId)
                }
                completedNormally = isActive && sessionCounter.get() == sessionId && _state.value == VoiceState.SPEAKING
                completedNormally
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                Log.e(TAG, "AudioTrack playback failed", e)
                withContext(Dispatchers.Main) {
                    if (sessionCounter.get() == sessionId) {
                        resetToIdleIfSession(sessionId)
                        onSay(appContext.getString(R.string.msg_playback_error), 3500L)
                    }
                }
                false
            } finally {
                releaseAudioTrack(forceInterrupt = !completedNormally)
                abandonFocus()
                if (completedNormally && continueListeningAfter && sessionCounter.get() == sessionId) {
                    voiceAmp = 0f
                } else {
                    withContext(Dispatchers.Main) {
                        resetToIdleIfSession(sessionId)
                    }
                }
            }
        }
    }

    private fun buildStaticTrack(pcmBytes: Int): AudioTrack? {
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(Constants.AUDIO_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcmBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull()
        if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
            return track
        }
        runCatching { track?.release() }
        return null
    }

    private fun buildStreamTrack(): AudioTrack? {
        val minBuf = AudioTrack.getMinBufferSize(
            Constants.AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(Constants.AUDIO_FRAME_SAMPLES * 2 * 4)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(Constants.AUDIO_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
        if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
            return track
        }
        runCatching { track?.release() }
        return null
    }

    private suspend fun playStaticTrack(
        track: AudioTrack,
        fx: VoiceFxResult,
        focusResult: Int,
        sessionId: Long
    ) {
        synchronized(hardwareLock) {
            activeTrack = track
        }
        var writtenTotal = 0
        while (writtenTotal < fx.pcm.size) {
            val w = track.write(fx.pcm, writtenTotal, fx.pcm.size - writtenTotal)
            if (w <= 0) {
                throw IllegalStateException("AudioTrack.write failed code=$w at $writtenTotal/${fx.pcm.size}")
            }
            writtenTotal += w
        }
        track.setVolume(if (muted) 0f else 1.0f)
        track.play()

        Log.i(
            TAG,
            "peakDbfs=${"%.2f".format(fx.peakDbfs)} audioTrackState=${track.state} " +
                "playState=${track.playState} focusResult=$focusResult frames=${fx.pcm.size} mode=STATIC"
        )

        val totalFrames = fx.pcm.size
        val durationMs = ((totalFrames.toFloat() / Constants.AUDIO_SAMPLE_RATE) * 1000f).toLong()
        val maxWaitMs = durationMs + 350L
        val startMs = System.currentTimeMillis()
        var lastHead = -1
        var lastAdvanceMs = 0L

        while (sessionCounter.get() == sessionId && _state.value == VoiceState.SPEAKING) {
            val head = track.playbackHeadPosition
            val elapsedMs = System.currentTimeMillis() - startMs
            if (head != lastHead) {
                lastHead = head
                lastAdvanceMs = elapsedMs
            }
            val elapsedFrames = ((elapsedMs * Constants.AUDIO_SAMPLE_RATE) / 1000L).toInt()
            val effectiveHead = if (head > 0) head else elapsedFrames
            if (head >= totalFrames ||
                elapsedMs > maxWaitMs ||
                (elapsedMs >= durationMs + 90L && head > 0 && (elapsedMs - lastAdvanceMs) >= 100L)
            ) {
                break
            }
            val envIdx = (effectiveHead / Constants.AUDIO_FRAME_SAMPLES)
                .coerceIn(0, max(0, fx.envelope.lastIndex))
            val envVal = if (fx.envelope.isNotEmpty()) fx.envelope[envIdx] else 0f
            voiceAmp = VadEngine.updateVoiceAmp(voiceAmp, envVal)
            engine.updateVoiceOutputAmplitude(envVal)
            delay(16L)
        }
        if (sessionCounter.get() == sessionId && _state.value == VoiceState.SPEAKING) {
            // Allow hardware mixer buffer to finish draining the exit chirp cleanly
            delay(65L)
        }
    }

    private suspend fun playStreamTrack(
        track: AudioTrack,
        fx: VoiceFxResult,
        focusResult: Int,
        sessionId: Long
    ) {
        synchronized(hardwareLock) {
            activeTrack = track
        }
        track.setVolume(if (muted) 0f else 1.0f)
        track.play()

        Log.i(
            TAG,
            "peakDbfs=${"%.2f".format(fx.peakDbfs)} audioTrackState=${track.state} " +
                "playState=${track.playState} focusResult=$focusResult frames=${fx.pcm.size} mode=STREAM"
        )

        val chunk = Constants.AUDIO_FRAME_SAMPLES
        var offset = 0
        while (offset < fx.pcm.size && sessionCounter.get() == sessionId && _state.value == VoiceState.SPEAKING) {
            val toWrite = min(chunk, fx.pcm.size - offset)
            val w = track.write(fx.pcm, offset, toWrite, AudioTrack.WRITE_BLOCKING)
            if (w < 0) {
                throw IllegalStateException("AudioTrack stream write failed code=$w")
            }
            val head = track.playbackHeadPosition
            val posFrames = if (head > 0) head else offset
            val envIdx = (posFrames / chunk).coerceIn(0, max(0, fx.envelope.lastIndex))
            val envVal = if (fx.envelope.isNotEmpty()) fx.envelope[envIdx] else 0f
            voiceAmp = VadEngine.updateVoiceAmp(voiceAmp, envVal)
            engine.updateVoiceOutputAmplitude(envVal)
            offset += w
        }
        val drainStartMs = System.currentTimeMillis()
        val maxDrainMs = (((fx.pcm.size - track.playbackHeadPosition).coerceAtLeast(0).toFloat() / Constants.AUDIO_SAMPLE_RATE) * 1000f).toLong() + 450L
        while (sessionCounter.get() == sessionId && _state.value == VoiceState.SPEAKING) {
            val head = track.playbackHeadPosition
            if (head >= fx.pcm.size || (System.currentTimeMillis() - drainStartMs) > maxDrainMs) {
                break
            }
            val envIdx = (head / chunk).coerceIn(0, max(0, fx.envelope.lastIndex))
            val envVal = if (fx.envelope.isNotEmpty()) fx.envelope[envIdx] else 0f
            voiceAmp = VadEngine.updateVoiceAmp(voiceAmp, envVal)
            engine.updateVoiceOutputAmplitude(envVal)
            delay(16L)
        }
    }

    /**
     * Optional Mode B "Speech": SpeechRecognizer (prefer on-device on API 33+)
     * -> bubble transcript -> TTS synthesizeToFile -> VoiceFx -> AudioTrack.
     * Remains active across turns and turns off after 1 minute of no voice;
     * falls back automatically to Mode A Echo on recognizer failure.
     */
    private fun startModeBSpeechSession(prevJob: Job? = null) {
        val mySession = sessionCounter.incrementAndGet()
        _state.value = VoiceState.LISTENING
        micLevel = 0f
        voiceAmp = 0f
        registerNoisyReceiver()
        engine.setVoiceListening()
        onSay(Constants.MSG_LISTENING, 6000L)
        soundFx.playBeep(420f, 640f, 0.08f, SfxWave.SINE, 0.03f)

        activeJob = scope.launch {
            prevJob?.cancelAndJoin()
            delay(115L)
            var lastVoiceAtMs = System.nanoTime() / 1_000_000L
            var consecutiveEmptyTurns = 0

            while (isActive && sessionCounter.get() == mySession) {
                val nowMs = System.nanoTime() / 1_000_000L
                if (nowMs - lastVoiceAtMs >= Constants.VOICE_INACTIVITY_TIMEOUT_MS) {
                    soundFx.playBeep(480f, 300f, 0.08f, SfxWave.SINE, 0.03f)
                    withContext(Dispatchers.Main) {
                        if (sessionCounter.get() == mySession) {
                            resetToIdleIfSession(mySession)
                            onSay(Constants.MSG_VOICE_TIMEOUT, 3500L)
                        }
                    }
                    break
                }

                _state.value = VoiceState.LISTENING
                micLevel = 0f
                voiceAmp = 0f
                withContext(Dispatchers.Main) {
                    if (sessionCounter.get() == mySession) {
                        engine.setVoiceListening()
                        onSay(Constants.MSG_LISTENING, 6000L)
                    }
                }

                val useOnDevice = Build.VERSION.SDK_INT >= 33 &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
                if (!useOnDevice && !SpeechRecognizer.isRecognitionAvailable(appContext)) {
                    Log.w(TAG, "Mode B SpeechRecognizer unavailable; switching to Mode A Echo")
                    withContext(Dispatchers.IO) {
                        runModeALoop(mySession, initialTurn = false)
                    }
                    break
                }

                val defaultTag = Locale.getDefault().toLanguageTag()
                var lastPartial: String? = null
                var transcript = recognizeSpeechSuspend("bn-BD") { partial ->
                    lastPartial = partial
                    lastVoiceAtMs = System.nanoTime() / 1_000_000L
                    if (sessionCounter.get() == mySession) {
                        onSay(partial, 3000L)
                    }
                }
                if (transcript.isNullOrBlank() &&
                    lastPartial.isNullOrBlank() &&
                    sessionCounter.get() == mySession &&
                    _state.value == VoiceState.LISTENING &&
                    defaultTag != "bn-BD"
                ) {
                    destroySpeechRecognizerOnMain()
                    transcript = recognizeSpeechSuspend(defaultTag) { partial ->
                        lastPartial = partial
                        lastVoiceAtMs = System.nanoTime() / 1_000_000L
                        if (sessionCounter.get() == mySession) {
                            onSay(partial, 3000L)
                        }
                    }
                }
                destroySpeechRecognizerOnMain()

                if (!isActive || sessionCounter.get() != mySession || _state.value != VoiceState.LISTENING) {
                    break
                }
                if (transcript.isNullOrBlank()) {
                    transcript = lastPartial
                }
                if (transcript.isNullOrBlank()) {
                    consecutiveEmptyTurns++
                    val elapsedSinceVoice = (System.nanoTime() / 1_000_000L) - lastVoiceAtMs
                    if (elapsedSinceVoice >= Constants.VOICE_INACTIVITY_TIMEOUT_MS) {
                        soundFx.playBeep(480f, 300f, 0.08f, SfxWave.SINE, 0.03f)
                        withContext(Dispatchers.Main) {
                            if (sessionCounter.get() == mySession) {
                                resetToIdleIfSession(mySession)
                                onSay(Constants.MSG_VOICE_TIMEOUT, 3500L)
                            }
                        }
                        break
                    }
                    if (consecutiveEmptyTurns >= 2) {
                        Log.w(TAG, "Mode B SpeechRecognizer unavailable or repeatedly empty; falling back to Mode A Echo")
                        withContext(Dispatchers.IO) {
                            runModeALoop(mySession, initialTurn = false)
                        }
                        break
                    }
                    delay(150L)
                    continue
                }

                consecutiveEmptyTurns = 0
                lastVoiceAtMs = System.nanoTime() / 1_000_000L
                withContext(Dispatchers.Main) {
                    if (sessionCounter.get() == mySession) {
                        onSay(transcript, 4500L)
                    }
                }

                val ttsPcm = synthesizeTtsToPcm(transcript)
                val fx = if (ttsPcm != null && ttsPcm.isNotEmpty()) {
                    VoiceFx.process(ttsPcm)
                } else {
                    Log.w(TAG, "Mode B TTS synth failed; falling back to babble")
                    BabbleSynth.synthesize()
                }
                val keepListening = playVoiceResult(
                    fx = fx,
                    bubbleLine = transcript,
                    sessionId = mySession,
                    continueListeningAfter = true
                )
                lastVoiceAtMs = System.nanoTime() / 1_000_000L
                if (!keepListening) break
            }
        }
    }

    private suspend fun recognizeSpeechSuspend(
        languageTag: String,
        onPartial: (String) -> Unit
    ): String? = withContext(Dispatchers.Main) {
        val useOnDevice = Build.VERSION.SDK_INT >= 33 &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        if (!useOnDevice && !SpeechRecognizer.isRecognitionAvailable(appContext)) {
            return@withContext null
        }

        suspendCancellableCoroutine { cont ->
            val recognizer = if (Build.VERSION.SDK_INT >= 33 && useOnDevice) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
            speechRecognizer = recognizer

            fun finishOnce(value: String?) {
                if (cont.isActive) cont.resume(value)
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    micLevel = norm
                    engine.updateMicLevel(norm)
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onError(error: Int) {
                    Log.e(TAG, "SpeechRecognizer error=$error")
                    finishOnce(null)
                }
                override fun onResults(results: Bundle?) {
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    finishOnce(list?.firstOrNull())
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!partial.isNullOrBlank()) {
                        onPartial(partial)
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            runCatching { recognizer.startListening(intent) }.onFailure { err ->
                Log.e(TAG, "SpeechRecognizer.startListening failed", err)
                finishOnce(null)
            }

            cont.invokeOnCancellation {
                runOnMain {
                    runCatching {
                        recognizer.cancel()
                        recognizer.destroy()
                    }
                    if (speechRecognizer === recognizer) {
                        speechRecognizer = null
                    }
                }
            }
        }
    }

    private suspend fun synthesizeTtsToPcm(text: String): ShortArray? = withContext(Dispatchers.IO) {
        val wavFile = File(appContext.cacheDir, "tts_${UUID.randomUUID()}.wav")
        try {
            val ok = withTimeoutOrNull(8000L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    var tts: TextToSpeech? = null
                    tts = TextToSpeech(appContext) { status ->
                        val engineRef = tts
                        if (status != TextToSpeech.SUCCESS || engineRef == null) {
                            Log.e(TAG, "TTS init failed status=$status")
                            if (cont.isActive) cont.resume(false)
                            return@TextToSpeech
                        }
                        textToSpeech = engineRef
                        val bnLocale = Locale.forLanguageTag("bn-BD")
                        val langRes = engineRef.setLanguage(bnLocale)
                        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                            engineRef.setLanguage(Locale.getDefault())
                        }
                        engineRef.setPitch(1.05f)
                        engineRef.setSpeechRate(1.0f)
                        val uttId = UUID.randomUUID().toString()
                        engineRef.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit
                            override fun onDone(utteranceId: String?) {
                                if (cont.isActive) cont.resume(true)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                if (cont.isActive) cont.resume(false)
                            }
                            override fun onError(utteranceId: String?, errorCode: Int) {
                                Log.e(TAG, "TTS utterance errorCode=$errorCode")
                                if (cont.isActive) cont.resume(false)
                            }
                        })
                        val res = engineRef.synthesizeToFile(text, Bundle(), wavFile, uttId)
                        if (res != TextToSpeech.SUCCESS && cont.isActive) {
                            cont.resume(false)
                        }
                    }
                    cont.invokeOnCancellation {
                        runCatching { tts.stop(); tts.shutdown() }
                    }
                }
            } ?: false
            if (!ok || !wavFile.exists()) return@withContext null
            decodeWavToPcm16(wavFile.readBytes())
        } catch (e: Throwable) {
            Log.e(TAG, "TTS synthesis error", e)
            null
        } finally {
            runCatching { wavFile.delete() }
            runCatching { textToSpeech?.shutdown(); textToSpeech = null }
        }
    }

    private fun decodeWavToPcm16(bytes: ByteArray): ShortArray? {
        if (bytes.size < 44) return null
        var pos = 12
        var audioFormat = 1
        var channels = 1
        var bitsPerSample = 16
        var srcRate = Constants.AUDIO_SAMPLE_RATE
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = (bytes[pos + 4].toInt() and 0xFF) or
                ((bytes[pos + 5].toInt() and 0xFF) shl 8) or
                ((bytes[pos + 6].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 7].toInt() and 0xFF) shl 24)
            if (id == "fmt " && pos + 24 <= bytes.size) {
                audioFormat = (bytes[pos + 8].toInt() and 0xFF) or ((bytes[pos + 9].toInt() and 0xFF) shl 8)
                channels = (bytes[pos + 10].toInt() and 0xFF) or ((bytes[pos + 11].toInt() and 0xFF) shl 8)
                srcRate = (bytes[pos + 12].toInt() and 0xFF) or
                    ((bytes[pos + 13].toInt() and 0xFF) shl 8) or
                    ((bytes[pos + 14].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 15].toInt() and 0xFF) shl 24)
                bitsPerSample = (bytes[pos + 22].toInt() and 0xFF) or ((bytes[pos + 23].toInt() and 0xFF) shl 8)
            } else if (id == "data") {
                val dataStart = pos + 8
                val dataEnd = minOf(bytes.size, dataStart + max(0, size))
                val chCount = max(1, channels)
                val bytesPerSample = max(1, bitsPerSample / 8)
                val samplePairs = (dataEnd - dataStart) / (bytesPerSample * chCount)
                val mono = FloatArray(samplePairs)
                val bb = ByteBuffer.wrap(bytes, dataStart, dataEnd - dataStart).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until samplePairs) {
                    var sumCh = 0f
                    for (c in 0 until chCount) {
                        val v = when {
                            audioFormat == 3 && bitsPerSample == 32 && bb.remaining() >= 4 -> bb.float
                            bitsPerSample == 16 && bb.remaining() >= 2 -> bb.short / 32768f
                            bitsPerSample == 8 && bb.remaining() >= 1 -> ((bb.get().toInt() and 0xFF) - 128) / 128f
                            else -> 0f
                        }
                        sumCh += if (v.isFinite()) v else 0f
                    }
                    mono[i] = sumCh / chCount
                }
                val resampled = if (srcRate != Constants.AUDIO_SAMPLE_RATE && srcRate > 0) {
                    VoiceFx.resamplePitch(mono, srcRate.toFloat() / Constants.AUDIO_SAMPLE_RATE)
                } else {
                    mono
                }
                return ShortArray(resampled.size) { i ->
                    (resampled[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                }
            }
            val chunkAdvance = max(0, size) + (if (size % 2 != 0) 1 else 0)
            pos += 8 + chunkAdvance
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun openAudioRecord(excludeSources: Set<Int> = emptySet()): RecordHandle? {
        val rates = intArrayOf(Constants.AUDIO_SAMPLE_RATE, 48000, 16000)
        val sources = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.DEFAULT
        )
        for (src in sources) {
            if (src in excludeSources) continue
            for (rate in rates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                val frameBytes = ((rate * Constants.AUDIO_FRAME_MS) / 1000) * 2
                val bufSize = maxOf(minBuf, frameBytes * 4)
                val rec = runCatching {
                    AudioRecord(
                        src,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufSize
                    )
                }.getOrNull()
                if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                    val ns = if (src != MediaRecorder.AudioSource.VOICE_RECOGNITION && NoiseSuppressor.isAvailable()) {
                        runCatching {
                            NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
                        }.getOrNull()
                    } else {
                        null
                    }
                    Log.i(TAG, "Opened AudioRecord rate=$rate source=$src ns=${ns != null}")
                    return RecordHandle(rec, rate, src, ns)
                }
                runCatching { rec?.release() }
            }
        }
        Log.e(TAG, "No working AudioRecord configuration found (excluded=$excludeSources)")
        return null
    }

    private fun resamplePcmToTarget(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0 || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = max(1, (input.size / ratio).roundToInt())
        val out = ShortArray(outLen)
        val last = input.size - 1
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, last)
            val next = min(last, idx + 1)
            val frac = pos - idx
            val s = input[idx] * (1.0 - frac) + input[next] * frac
            out[i] = s.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun releaseAudioRecord() {
        val handle = synchronized(hardwareLock) {
            val h = activeRecordHandle
            activeRecordHandle = null
            h
        } ?: return
        releaseHandle(handle)
    }

    private fun releaseHandle(handle: RecordHandle) {
        if (!handle.released.compareAndSet(false, true)) return
        runCatching { handle.noiseSuppressor?.release() }
        if (handle.isRecording.compareAndSet(true, false)) {
            runCatching {
                if (handle.record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    handle.record.stop()
                    Log.i(TAG, "AudioRecord stopped source=${handle.source}")
                }
            }.onFailure { Log.e(TAG, "AudioRecord.stop failed", it) }
        }
        runCatching {
            handle.record.release()
        }.onFailure { Log.e(TAG, "AudioRecord release failed", it) }
    }

    private fun releaseAudioTrack(forceInterrupt: Boolean) {
        val track = synchronized(hardwareLock) {
            val t = activeTrack
            activeTrack = null
            t
        } ?: return
        runCatching {
            if (forceInterrupt && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
                track.flush()
            }
            if (track.playState != AudioTrack.PLAYSTATE_STOPPED) {
                track.stop()
            }
            track.release()
        }.onFailure { Log.e(TAG, "AudioTrack release failed", it) }
    }

    private fun requestTransientFocus(): Int {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        focusRequest = req
        return audioManager.requestAudioFocus(req)
    }

    private fun abandonFocus() {
        val req = focusRequest ?: return
        focusRequest = null
        runCatching { audioManager.abandonAudioFocusRequest(req) }
            .onFailure { Log.e(TAG, "abandonAudioFocusRequest failed", it) }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                becomingNoisyReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }.onFailure { Log.e(TAG, "Failed registering noisy receiver", it) }
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        noisyReceiverRegistered = false
        runCatching { appContext.unregisterReceiver(becomingNoisyReceiver) }
            .onFailure { Log.e(TAG, "Failed unregistering noisy receiver", it) }
    }

    private fun destroySpeechRecognizerOnMain() {
        val rec = speechRecognizer ?: return
        speechRecognizer = null
        runOnMain {
            runCatching { rec.cancel(); rec.destroy() }
                .onFailure { Log.e(TAG, "SpeechRecognizer destroy failed", it) }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun resetToIdleIfSession(sessionId: Long) {
        if (sessionCounter.get() != sessionId) return
        resetToIdle()
    }

    private fun resetToIdle() {
        micLevel = 0f
        voiceAmp = 0f
        _state.value = VoiceState.IDLE
        unregisterNoisyReceiver()
        runOnMain { engine.endVoiceSession() }
    }

    override fun stop() {
        if (!stopping.compareAndSet(false, true)) return
        try {
            sessionCounter.incrementAndGet()
            activeJob?.cancel()
            activeJob = null
            releaseAudioRecord()
            releaseAudioTrack(forceInterrupt = true)
            abandonFocus()
            destroySpeechRecognizerOnMain()
            runCatching { textToSpeech?.stop(); textToSpeech?.shutdown(); textToSpeech = null }
            resetToIdle()
        } finally {
            stopping.set(false)
        }
    }

    override fun release() {
        stop()
        scope.cancel()
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        private const val TAG = "BuffyAudio"
        private const val MAX_STATIC_TRACK_BYTES = 512 * 1024
    }
}
