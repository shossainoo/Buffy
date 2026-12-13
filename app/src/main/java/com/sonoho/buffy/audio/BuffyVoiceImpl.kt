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
import android.os.Build
import android.os.Looper
import android.os.Handler
import android.os.Bundle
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.random.Random

/**
 * Single owner class managing the Buffy voice lifecycle:
 * IDLE -> LISTENING -> SPEAKING -> IDLE
 *
 * Implements Mode A "Echo" (required, offline) and optional Mode B "Speech"
 * with automatic fallback to Mode A on any recognizer/TTS failure.
 */
class BuffyVoiceImpl(
    private val context: Context,
    private val engine: BuffyEngine,
    private val soundFx: SoundFx,
    private val onSay: (String, Long) -> Unit,
    private val onPermissionEvent: (PermissionRequestEvent) -> Unit
) : BuffyVoice {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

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

    private var activeJob: Job? = null
    private var activeRecord: AudioRecord? = null
    private var activeTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var noisyReceiverRegistered = false
    private var askedPermissionBefore = false

    private val vad = VadEngine(Constants.AUDIO_SAMPLE_RATE, Constants.AUDIO_FRAME_MS)
    private val stopping = AtomicBoolean(false)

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
        if (engine.ball.active) return
        engine.touchActivity()

        when (_state.value) {
            VoiceState.LISTENING -> {
                if (voiceMode == VoiceMode.SPEECH && speechRecognizer != null) {
                    // Stop Mode B recognizer cleanly or fall back to babble
                    stopAndSpeakCapturedOrBabble()
                } else {
                    stopAndSpeakCapturedOrBabble()
                }
                return
            }
            VoiceState.SPEAKING -> {
                stop()
                return
            }
            VoiceState.IDLE -> {
                if (engine.mode == com.sonoho.buffy.sim.Mode.TUMBLE) return
                if (!hasMicPermission()) {
                    onPermissionEvent(PermissionRequestEvent.ShowMicRationale)
                    return
                }
                startVoiceSession()
            }
        }
    }

    override fun onPermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        if (granted) {
            askedPermissionBefore = false
            startVoiceSession()
        } else {
            onSay(Constants.MSG_MIC_DENIED, 4000L)
            if (askedPermissionBefore && !shouldShowRationale) {
                onPermissionEvent(PermissionRequestEvent.ShowAppSettingsPrompt)
            }
            askedPermissionBefore = true
        }
    }

    override fun onDebugSelfTest() {
        stop()
        if (engine.ball.active || engine.mode == com.sonoho.buffy.sim.Mode.TUMBLE) return
        activeJob = scope.launch {
            runCatching {
                Log.i(TAG, "Starting debug self-test (no mic)")
                withContext(Dispatchers.Main) {
                    engine.setVoiceListening()
                    onSay(appContext.getString(R.string.msg_self_test_running), 3000L)
                }
                val synthetic = BabbleSynth.generateDebugVoicedSample()
                val fxResult = VoiceFx.process(synthetic)
                Log.i(TAG, "Self-test VoiceFx peakDbfs=${"%.2f".format(fxResult.peakDbfs)} samples=${fxResult.pcm.size}")
                playVoiceResult(fxResult, Constants.MSG_ECHO_SPEAKING)
            }.onFailure { err ->
                if (err is CancellationException) return@onFailure
                Log.e(TAG, "Debug self-test failed", err)
                withContext(Dispatchers.Main) {
                    onSay(appContext.getString(R.string.msg_playback_error), 3500L)
                    resetToIdle()
                }
            }
        }
    }

    private fun startVoiceSession() {
        stop()
        if (voiceMode == VoiceMode.SPEECH) {
            startModeBSpeechSession()
        } else {
            startModeAEchoSession()
        }
    }

    private fun startModeAEchoSession() {
        _state.value = VoiceState.LISTENING
        micLevel = 0f
        voiceAmp = 0f
        vad.reset()
        registerNoisyReceiver()
        engine.setVoiceListening()
        onSay(Constants.MSG_LISTENING, 6000L)
        soundFx.playBeep(420f, 640f, 0.1f, SfxWave.SINE, 0.04f)

        activeJob = scope.launch(Dispatchers.IO) {
            val record = openAudioRecord()
            if (record == null) {
                Log.e(TAG, "Failed to initialize AudioRecord")
                withContext(Dispatchers.Main) {
                    onSay(appContext.getString(R.string.msg_mic_unavailable), 3500L)
                    resetToIdle()
                }
                return@launch
            }
            activeRecord = record

            val frame = ShortArray(Constants.AUDIO_FRAME_SAMPLES)
            var capturedForEcho: ShortArray? = null
            var useBabbleFallback = false

            try {
                record.startRecording()
                if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IllegalStateException("AudioRecord did not enter RECORDSTATE_RECORDING")
                }

                while (isActive && _state.value == VoiceState.LISTENING) {
                    val read = record.read(frame, 0, frame.size, AudioRecord.READ_BLOCKING)
                    if (read < 0) {
                        Log.e(TAG, "AudioRecord.read error code=$read")
                        withContext(Dispatchers.Main) {
                            onSay(appContext.getString(R.string.msg_mic_read_error), 3500L)
                        }
                        releaseAudioRecord()
                        withContext(Dispatchers.Main) { resetToIdle() }
                        return@launch
                    }
                    if (read == 0) continue

                    val slice = if (read == frame.size) frame else frame.copyOf(read)
                    when (val res = vad.processFrame(slice)) {
                        is VadStepResult.Listening -> {
                            micLevel = res.micLevel
                            engine.updateMicLevel(res.micLevel)
                        }
                        is VadStepResult.UtteranceReady -> {
                            capturedForEcho = res.pcm
                            break
                        }
                        VadStepResult.TimeoutNoSpeech,
                        VadStepResult.ShortUtteranceIgnored -> {
                            useBabbleFallback = true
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
                    onSay(appContext.getString(R.string.msg_mic_read_error), 3500L)
                    resetToIdle()
                }
                return@launch
            } finally {
                // Release AudioRecord BEFORE playing!
                releaseAudioRecord()
            }

            if (!isActive || _state.value != VoiceState.LISTENING) return@launch

            val resultAndLine = if (capturedForEcho != null) {
                val fx = VoiceFx.process(capturedForEcho)
                fx to Constants.MSG_ECHO_SPEAKING
            } else if (useBabbleFallback) {
                val babble = BabbleSynth.synthesize()
                val line = Constants.BUFFY_TALK_MESSAGES[Random.nextInt(Constants.BUFFY_TALK_MESSAGES.size)]
                babble to line
            } else {
                return@launch
            }

            playVoiceResult(resultAndLine.first, resultAndLine.second)
        }
    }

    private fun stopAndSpeakCapturedOrBabble() {
        val prevJob = activeJob
        activeJob = null
        scope.launch(Dispatchers.IO) {
            prevJob?.cancel()
            releaseAudioRecord()
            destroySpeechRecognizerOnMain()

            val flushed = vad.flushManualStop()
            val (fx, line) = if (flushed != null) {
                VoiceFx.process(flushed) to Constants.MSG_ECHO_SPEAKING
            } else {
                val babble = BabbleSynth.synthesize()
                val talkLine = Constants.BUFFY_TALK_MESSAGES[Random.nextInt(Constants.BUFFY_TALK_MESSAGES.size)]
                babble to talkLine
            }
            playVoiceResult(fx, line)
        }
    }

    private suspend fun playVoiceResult(fx: VoiceFxResult, bubbleLine: String) {
        if (fx.pcm.isEmpty()) {
            withContext(Dispatchers.Main) { resetToIdle() }
            return
        }
        _state.value = VoiceState.SPEAKING
        micLevel = 0f
        engine.updateMicLevel(0f)

        val streamVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (!muted && streamVol == 0) {
            withContext(Dispatchers.Main) {
                engine.setVoiceSpeaking(Constants.MSG_VOLUME_ZERO, isMuted = true)
            }
            delay((Constants.VOICE_MUTED_ANIM_SEC * 1000L).toLong())
            withContext(Dispatchers.Main) { resetToIdle() }
            return
        }

        if (muted) {
            withContext(Dispatchers.Main) {
                engine.setVoiceSpeaking(bubbleLine, isMuted = true)
            }
            delay((Constants.VOICE_MUTED_ANIM_SEC * 1000L).toLong())
            withContext(Dispatchers.Main) { resetToIdle() }
            return
        }

        val focusResult = requestTransientFocus()
        if (focusResult != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Log.e(TAG, "AudioFocus request denied result=$focusResult")
            withContext(Dispatchers.Main) {
                onSay(appContext.getString(R.string.msg_audio_focus_denied), 3500L)
                resetToIdle()
            }
            return
        }

        withContext(Dispatchers.Main) {
            engine.setVoiceSpeaking(bubbleLine, isMuted = false)
        }

        withContext(Dispatchers.IO) {
            var track: AudioTrack? = null
            try {
                val pcmBytes = fx.pcm.size * 2
                track = AudioTrack.Builder()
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

                activeTrack = track
                val written = track.write(fx.pcm, 0, fx.pcm.size)
                if (written < 0) {
                    throw IllegalStateException("AudioTrack.write failed code=$written")
                }
                track.setVolume(1.0f)
                track.play()

                Log.i(
                    TAG,
                    "peakDbfs=${"%.2f".format(fx.peakDbfs)} audioTrackState=${track.state} " +
                        "playState=${track.playState} focusResult=$focusResult frames=${fx.pcm.size}"
                )

                val totalFrames = fx.pcm.size
                val maxWaitMs = ((totalFrames.toFloat() / Constants.AUDIO_SAMPLE_RATE) * 1000f).toLong() + 450L
                val startMs = System.currentTimeMillis()

                while (isActive && _state.value == VoiceState.SPEAKING) {
                    val head = track.playbackHeadPosition
                    if (head >= totalFrames || (System.currentTimeMillis() - startMs) > maxWaitMs) {
                        break
                    }
                    val envIdx = (head / Constants.AUDIO_FRAME_SAMPLES)
                        .coerceIn(0, max(0, fx.envelope.lastIndex))
                    val envVal = if (fx.envelope.isNotEmpty()) fx.envelope[envIdx] else 0f
                    voiceAmp = VadEngine.updateVoiceAmp(voiceAmp, envVal)
                    engine.updateVoiceOutputAmplitude(envVal)
                    delay(16L)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                Log.e(TAG, "AudioTrack playback failed", e)
                withContext(Dispatchers.Main) {
                    onSay(appContext.getString(R.string.msg_playback_error), 3500L)
                }
            } finally {
                releaseAudioTrack()
                abandonFocus()
                withContext(Dispatchers.Main) {
                    resetToIdle()
                }
            }
        }
    }

    /**
     * Optional Mode B "Speech": SpeechRecognizer (prefer on-device on API 33+)
     * -> bubble transcript -> TTS synthesizeToFile -> VoiceFx -> AudioTrack.
     * Falls back automatically to Mode A Echo on any error.
     */
    private fun startModeBSpeechSession() {
        _state.value = VoiceState.LISTENING
        micLevel = 0f
        voiceAmp = 0f
        registerNoisyReceiver()
        engine.setVoiceListening()
        onSay(Constants.MSG_LISTENING, 6000L)
        soundFx.playBeep(420f, 640f, 0.1f, SfxWave.SINE, 0.04f)

        activeJob = scope.launch {
            val defaultTag = Locale.getDefault().toLanguageTag()
            var transcript = recognizeSpeechSuspend("bn-BD")
            if (transcript.isNullOrBlank() && _state.value == VoiceState.LISTENING && defaultTag != "bn-BD") {
                destroySpeechRecognizerOnMain()
                transcript = recognizeSpeechSuspend(defaultTag)
            }
            destroySpeechRecognizerOnMain()

            if (!isActive || _state.value != VoiceState.LISTENING) return@launch
            if (transcript.isNullOrBlank()) {
                Log.w(TAG, "Mode B SpeechRecognizer unavailable or empty; falling back to Mode A Echo")
                withContext(Dispatchers.Main) {
                    startModeAEchoSession()
                }
                return@launch
            }

            withContext(Dispatchers.Main) {
                onSay(transcript, 4500L)
            }

            val ttsPcm = synthesizeTtsToPcm(transcript)
            if (ttsPcm == null || ttsPcm.isEmpty()) {
                Log.w(TAG, "Mode B TTS synth failed; falling back to babble")
                val babble = BabbleSynth.synthesize()
                playVoiceResult(babble, transcript)
                return@launch
            }

            val fx = VoiceFx.process(ttsPcm)
            playVoiceResult(fx, transcript)
        }
    }

    private suspend fun recognizeSpeechSuspend(languageTag: String): String? = withContext(Dispatchers.Main) {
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
                        onSay(partial, 3000L)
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
                runCatching { recognizer.cancel(); recognizer.destroy() }
            }
        }
    }

    private suspend fun synthesizeTtsToPcm(text: String): ShortArray? = withContext(Dispatchers.IO) {
        val wavFile = File(appContext.cacheDir, "tts_${UUID.randomUUID()}.wav")
        try {
            val ok = suspendCancellableCoroutine<Boolean> { cont ->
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
                    engineRef.setPitch(2.0f)
                    engineRef.setSpeechRate(1.1f)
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
                    val res = engineRef.synthesizeToFile(text, null, wavFile, uttId)
                    if (res != TextToSpeech.SUCCESS && cont.isActive) {
                        cont.resume(false)
                    }
                }
                cont.invokeOnCancellation {
                    runCatching { tts.stop(); tts.shutdown() }
                }
            }
            if (!ok || !wavFile.exists()) return@withContext null
            decodeWavPcm16(wavFile.readBytes())
        } catch (e: Throwable) {
            Log.e(TAG, "TTS synthesis error", e)
            null
        } finally {
            runCatching { wavFile.delete() }
            runCatching { textToSpeech?.shutdown(); textToSpeech = null }
        }
    }

    private fun decodeWavPcm16(bytes: ByteArray): ShortArray? {
        if (bytes.size < 44) return null
        // Locate 'data' chunk safely
        var pos = 12
        var channels = 1
        var srcRate = Constants.AUDIO_SAMPLE_RATE
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = (bytes[pos + 4].toInt() and 0xFF) or
                ((bytes[pos + 5].toInt() and 0xFF) shl 8) or
                ((bytes[pos + 6].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 7].toInt() and 0xFF) shl 24)
            if (id == "fmt " && pos + 24 <= bytes.size) {
                channels = (bytes[pos + 10].toInt() and 0xFF) or ((bytes[pos + 11].toInt() and 0xFF) shl 8)
                srcRate = (bytes[pos + 12].toInt() and 0xFF) or
                    ((bytes[pos + 13].toInt() and 0xFF) shl 8) or
                    ((bytes[pos + 14].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 15].toInt() and 0xFF) shl 24)
            } else if (id == "data") {
                val dataStart = pos + 8
                val dataEnd = minOf(bytes.size, dataStart + max(0, size))
                val samplePairs = (dataEnd - dataStart) / (2 * max(1, channels))
                val mono = FloatArray(samplePairs)
                var p = dataStart
                for (i in 0 until samplePairs) {
                    val lo = bytes[p].toInt() and 0xFF
                    val hi = bytes[p + 1].toInt()
                    mono[i] = ((hi shl 8) or lo) / 32768f
                    p += 2 * max(1, channels)
                }
                val resampled = if (srcRate != Constants.AUDIO_SAMPLE_RATE && srcRate > 0) {
                    VoiceFx.resamplePitch(mono, srcRate.toFloat() / Constants.AUDIO_SAMPLE_RATE)
                } else {
                    mono
                }
                return ShortArray(resampled.size) { i ->
                    (resampled[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
            }
            pos += 8 + max(0, size)
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun openAudioRecord(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(
            Constants.AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            Log.e(TAG, "Invalid AudioRecord.getMinBufferSize=$minBuf")
            return null
        }
        val bufSize = maxOf(minBuf, Constants.AUDIO_FRAME_SAMPLES * 2 * 4)
        val sources = intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
        for (src in sources) {
            val rec = runCatching {
                AudioRecord(
                    src,
                    Constants.AUDIO_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                return rec
            }
            runCatching { rec?.release() }
        }
        return null
    }

    private fun releaseAudioRecord() {
        val rec = activeRecord ?: return
        activeRecord = null
        runCatching {
            if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                rec.stop()
            }
            rec.release()
        }.onFailure { Log.e(TAG, "AudioRecord release failed", it) }
    }

    private fun releaseAudioTrack() {
        val track = activeTrack ?: return
        activeTrack = null
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
                track.flush()
            }
            track.stop()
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
        scope.launch(Dispatchers.Main) {
            runCatching { rec.cancel(); rec.destroy() }
                .onFailure { Log.e(TAG, "SpeechRecognizer destroy failed", it) }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun resetToIdle() {
        micLevel = 0f
        voiceAmp = 0f
        _state.value = VoiceState.IDLE
        unregisterNoisyReceiver()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            engine.endVoiceSession()
        } else {
            mainHandler.post { engine.endVoiceSession() }
        }
    }

    override fun stop() {
        if (!stopping.compareAndSet(false, true)) return
        try {
            activeJob?.cancel()
            activeJob = null
            releaseAudioRecord()
            releaseAudioTrack()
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
    }
}
