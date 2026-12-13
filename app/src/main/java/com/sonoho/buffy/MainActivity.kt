package com.sonoho.buffy

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.provider.Settings
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import com.sonoho.buffy.audio.BuffyVoiceImpl
import com.sonoho.buffy.audio.PermissionRequestEvent
import com.sonoho.buffy.audio.SoundFxImpl
import com.sonoho.buffy.audio.VoiceMode
import com.sonoho.buffy.data.BuffyPreferences
import com.sonoho.buffy.sensors.BuffySensorController
import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import com.sonoho.buffy.sim.SfxWave
import com.sonoho.buffy.sim.SimSoundBridge
import com.sonoho.buffy.sim.SimUiBridge
import com.sonoho.buffy.ui.BuffyScreen
import com.sonoho.buffy.ui.theme.BuffyTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var preferences: BuffyPreferences
    private lateinit var soundFx: SoundFxImpl
    private lateinit var engine: BuffyEngine
    private lateinit var voice: BuffyVoiceImpl
    private lateinit var sensors: BuffySensorController

    private var bubbleText by mutableStateOf(Constants.MSG_INITIAL)
    private var isAsleep by mutableStateOf(false)
    private var footballActive by mutableStateOf(false)
    private var dualActive by mutableStateOf(false)
    private var mutedState by mutableStateOf(false)
    private var gyroOn by mutableStateOf(false)
    private var buffyPxState by mutableIntStateOf(Constants.DEFAULT_BUFFY_PX)
    private var ballPctState by mutableIntStateOf(Constants.DEFAULT_BALL_PCT)
    private var voiceModeState by mutableStateOf(VoiceMode.ECHO)
    private var showRationaleDialog by mutableStateOf(false)
    private var showSettingsDialog by mutableStateOf(false)
    private var isActiveForeground by mutableStateOf(true)

    private val mainHandler = Handler(Looper.getMainLooper())
    private var bubbleRevertJob: Job? = null
    private var orientDebounceRunnable: Runnable? = null
    private var lastConfigOrientation = Configuration.ORIENTATION_PORTRAIT
    private var lastDisplayRotation = Surface.ROTATION_0

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.RECORD_AUDIO
        )
        voice.onPermissionResult(granted, shouldShowRationale)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableStrictModeIfDebug()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lastConfigOrientation = resources.configuration.orientation
        lastDisplayRotation = currentDisplayRotation()

        preferences = BuffyPreferences(applicationContext)
        soundFx = SoundFxImpl(applicationContext)

        val uiBridge = object : SimUiBridge {
            override fun onSay(text: String, durationMs: Long) {
                runOnMain { say(text, durationMs) }
            }

            override fun onSleepChanged(asleep: Boolean) {
                runOnMain { isAsleep = asleep }
            }

            override fun onFootballChanged(active: Boolean) {
                runOnMain { footballActive = active }
            }

            override fun onDualChanged(active: Boolean) {
                runOnMain { dualActive = active }
            }

            override fun onStopVoiceRequested() {
                runOnMain { voice.stop() }
            }
        }

        val soundBridge = object : SimSoundBridge {
            override fun playBeep(f0: Float, f1: Float, durSec: Float, wave: SfxWave, vol: Float) {
                soundFx.playBeep(f0, f1, durSec, wave, vol)
            }

            override fun playKick(power: Float) {
                soundFx.playKick(power)
            }

            override fun playBounce(speed: Float) {
                soundFx.playBounce(speed)
            }
        }

        engine = BuffyEngine(soundBridge = soundBridge, uiBridge = uiBridge)
        engine.reducedMotion = isReducedMotionEnabled()

        voice = BuffyVoiceImpl(
            context = applicationContext,
            engine = engine,
            soundFx = soundFx,
            onSay = { msg, dur -> runOnMain { say(msg, dur) } },
            onPermissionEvent = { evt ->
                runOnMain {
                    when (evt) {
                        PermissionRequestEvent.RequestMicPermission ->
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        PermissionRequestEvent.ShowMicRationale ->
                            showRationaleDialog = true
                        PermissionRequestEvent.ShowAppSettingsPrompt ->
                            showSettingsDialog = true
                    }
                }
            }
        )

        sensors = BuffySensorController(
            context = applicationContext,
            engine = engine,
            onSensorStateChanged = { enabled, live ->
                runOnMain { gyroOn = enabled || live }
            }
        )
        sensors.setDisplayRotation(lastDisplayRotation)

        lifecycleScope.launch {
            val saved = preferences.settingsFlow.first()
            buffyPxState = saved.buffyPx
            ballPctState = saved.ballPct
            voiceModeState = saved.voiceMode
            engine.applySizes(saved.buffyPx, saved.ballPct)
            voice.setVoiceMode(saved.voiceMode)
        }

        say(Constants.MSG_INITIAL, 4000L)

        setContent {
            BuffyTheme {
                BuffyScreen(
                    engine = engine,
                    voice = voice,
                    bubbleText = bubbleText,
                    isAsleep = isAsleep,
                    footballActive = footballActive,
                    dualActive = dualActive,
                    muted = mutedState,
                    gyroOn = gyroOn,
                    buffyPx = buffyPxState,
                    ballPct = ballPctState,
                    voiceMode = voiceModeState,
                    showRationaleDialog = showRationaleDialog,
                    showSettingsDialog = showSettingsDialog,
                    isActiveForeground = isActiveForeground,
                    onSizesChanged = { bPx, bPct ->
                        buffyPxState = bPx
                        ballPctState = bPct
                        engine.applySizes(bPx, bPct)
                        lifecycleScope.launch {
                            preferences.saveSizes(bPx, bPct)
                        }
                    },
                    onResetSizes = {
                        buffyPxState = Constants.DEFAULT_BUFFY_PX
                        ballPctState = Constants.DEFAULT_BALL_PCT
                        engine.applySizes(Constants.DEFAULT_BUFFY_PX, Constants.DEFAULT_BALL_PCT)
                        soundFx.playBeep(480f, 620f, 0.1f, SfxWave.SINE, 0.04f)
                        lifecycleScope.launch {
                            preferences.saveSizes(Constants.DEFAULT_BUFFY_PX, Constants.DEFAULT_BALL_PCT)
                        }
                    },
                    onVoiceModeSelected = { mode ->
                        voiceModeState = mode
                        voice.setVoiceMode(mode)
                        lifecycleScope.launch {
                            preferences.saveVoiceMode(mode)
                        }
                    },
                    onToggleMute = {
                        val nextMuted = engine.toggleMute()
                        mutedState = nextMuted
                        soundFx.setMuted(nextMuted)
                        voice.setMuted(nextMuted)
                    },
                    onGyroClick = {
                        sensors.onGyroButtonClick(
                            onSay = { msg, dur -> say(msg, dur) },
                            onBeep = { soundFx.playBeep(520f, 760f, 0.12f, SfxWave.TRIANGLE, 0.05f) }
                        )
                    },
                    onDismissRationale = {
                        showRationaleDialog = false
                        say(Constants.MSG_MIC_DENIED, 4000L)
                    },
                    onConfirmRationale = {
                        showRationaleDialog = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onDismissAppSettings = {
                        showSettingsDialog = false
                    },
                    onOpenAppSettings = {
                        showSettingsDialog = false
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null)
                        )
                        startActivity(intent)
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        isActiveForeground = true
        engine.reducedMotion = isReducedMotionEnabled()
        sensors.setDisplayRotation(currentDisplayRotation())
        sensors.start()
    }

    override fun onStop() {
        super.onStop()
        isActiveForeground = false
        voice.stop()
        sensors.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        orientDebounceRunnable?.let { mainHandler.removeCallbacks(it) }
        voice.release()
        soundFx.release()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val newOrientation = newConfig.orientation
        val newRot = currentDisplayRotation()
        sensors.setDisplayRotation(newRot)

        orientDebounceRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            val orientChanged = newOrientation != lastConfigOrientation
            val landSideChanged = newOrientation == Configuration.ORIENTATION_LANDSCAPE &&
                newRot != lastDisplayRotation
            if (orientChanged || landSideChanged) {
                val toLandscape = newOrientation == Configuration.ORIENTATION_LANDSCAPE
                val dir = if (toLandscape) {
                    if (newRot == Surface.ROTATION_90) -1 else 1
                } else {
                    if (lastDisplayRotation == Surface.ROTATION_90) 1 else -1
                }
                lastConfigOrientation = newOrientation
                lastDisplayRotation = newRot
                val nowSec = System.nanoTime() / 1_000_000_000.0
                if (!engine.sensorLive || (nowSec - engine.lastSensorTriggerSec) > Constants.SENSOR_COOLDOWN_SEC) {
                    engine.lastSensorTriggerSec = nowSec
                    engine.triggerOrientationTumble(dir, toLandscape)
                }
            }
        }
        orientDebounceRunnable = runnable
        mainHandler.postDelayed(runnable, Constants.ORIENT_DEBOUNCE_MS)
    }

    private fun say(text: String, durationMs: Long) {
        bubbleText = text
        bubbleRevertJob?.cancel()
        bubbleRevertJob = lifecycleScope.launch {
            delay(durationMs)
            bubbleText = engine.getDefaultIdleMessage()
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun currentDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= 30) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }
    }

    private fun isReducedMotionEnabled(): Boolean {
        val scale = Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        )
        return scale == 0.0f
    }

    private fun enableStrictModeIfDebug() {
        if (!BuildConfig.DEBUG) return
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build()
        )
    }
}
