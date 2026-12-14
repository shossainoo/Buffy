package com.sonoho.buffy.audio

import com.sonoho.buffy.sim.SimSoundBridge
import kotlinx.coroutines.flow.StateFlow

enum class VoiceState {
    IDLE,
    LISTENING,
    SPEAKING
}

enum class VoiceMode {
    ECHO,
    SPEECH
}

sealed interface PermissionRequestEvent {
    data object RequestMicPermission : PermissionRequestEvent
    data object ShowMicRationale : PermissionRequestEvent
    data object ShowAppSettingsPrompt : PermissionRequestEvent
}

interface BuffyVoice {
    val state: StateFlow<VoiceState>
    val micLevel: Float
    val voiceAmp: Float

    fun onAudioButtonClick()
    fun onDebugSelfTest()
    fun onPermissionResult(granted: Boolean, shouldShowRationale: Boolean)
    fun stop()
    fun setMuted(muted: Boolean)
    fun setVoiceMode(mode: VoiceMode)
    fun release()
}

interface SoundFx : SimSoundBridge {
    fun setMuted(muted: Boolean)
    fun onPause() {}
    fun onResume() {}
    fun release()
}
