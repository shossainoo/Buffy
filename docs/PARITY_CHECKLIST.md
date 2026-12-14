# Buffy Native Android Parity Checklist

Honest verification status:
- `[x]` = Implemented and verified via unit tests, build, lint, or static/APK verification.
- `[ ]` = Implemented in code, but live on-device / emulator runtime verification was NOT performed here (no physical device or KVM-accessible emulator).

## Visual & UI Parity
- [x] Light & dark theme colors match CSS `:root` and dark mode tokens (`BuffyTheme.kt`)
- [x] Topbar brand pill with `Buffy` and live/sleep status dot (`BuffyScreen.kt`)
- [x] Settings button + popover (`সেটিংস`, `রিসেট`, `Buffy সাইজ` 40..250 step 5 default 200, `বলের সাইজ` 60..170% step 5 default 100) (`BuffyScreen.kt`)
- [x] Gyroscope toggle button (`#btnGyro`) with active border/tint (`BuffyScreen.kt`)
- [x] Mute toggle button (`🔊` / `🔇`) with original toast messages (`BuffyScreen.kt`, `BuffyEngine.kt`)
- [x] Speech bubble (`#bub`) with 4s revert to idle / football / sleep text (`MainActivity.kt`, `BuffyEngine.kt`)
- [x] Bottom dock buttons: `লাফ`, `নাচ`, `হাত`, `ঘুম`, `ফুটবল`, `Dual` (football only), `Audio` (hidden in football; static active state on button with voice wave animation on Buffy's sides) (`BuffyScreen.kt`, `BuffyCanvas.kt`)
- [x] Buffy 1 SVG paths parsed identically via `PathParser` (`BuffySvgPaths.kt`, `BuffyCanvas.kt`)
- [x] Buffy 2 teal rig + stylish head ribbon (`bow2`) + shadow (`BuffyCanvas.kt`)
- [x] Football SVG with rotating clipped pentagon/patches + non-rotating specular + impact squash + floor shadow (`BuffyCanvas.kt`)
- [x] Floating emoji particles (`#fx`) with upward drift & fade (`BuffyCanvas.kt`)
- [x] Bundled `Noto Sans Bengali` font wired into Material 3 `Typography` (`app/src/main/res/font/`, `BuffyTheme.kt`)
- [ ] Visual pixel inspection on physical phone / emulator (NOT VERIFIED ON DEVICE)

## Behavior & Physics Parity
- [x] Single `withFrameNanos` game loop, `dt` clamped to `0.033s`, zero per-frame allocations in simulation (`BuffyScreen.kt`, `BuffyEngine.kt`)
- [x] Verbatim constants in `Constants.kt` (`G=1350`, `V=760/460`, `BALL_G=1260`, `BASE_BR=19`, `AUTO_SLEEP_SEC=10`, spring `k`/`d`)
- [x] 12 modes (`IDLE`, `CROUCH`, `AIR`, `DANCE`, `WAVE`, `SLEEP`, `LISTEN`, `TALK`, `TUMBLE`, `CONFUSED`, `HELD`, `CRASH`) (`BuffyEngine.kt`, `BuffyEngineTest.kt`)
- [x] Tap Buffy -> jump / kick nearby ball; tap Buffy 2 -> jump; tap & hold / drag Buffy or Buffy 2 -> fly in air & release with 3-tier drop height/impact physics (safe low drop, medium bump, or floor crash `😵` X-eyes) (`BuffyEngine.kt`, `BuffyScreen.kt`, `BuffyCanvas.kt`, `BuffyEngineTest.kt`)
- [x] Auto-sleep after `10s` without touch; wake on tap/action; idle autonomy (`BuffyEngine.kt`, `BuffyEngineTest.kt`)
- [x] Eye tracking + periodic blinking (`BuffyEngine.kt`)
- [x] Football physics + Dual mode Buffy1<->Buffy2 collisions (`BuffyEngine.kt`, `BuffyEngineTest.kt`)
- [x] Football touch gestures: drag, fast flick throw/kick, tap/hold power shot (`BuffyEngine.kt`, `BuffyScreen.kt`)
- [x] Sensors: sustained tilt hysteresis `45`/`18` deg (`280 ms` hold), `SafeShakeDetector` multi-peak shake (`13.5 m/s²`, `350 ms` touch debounce, `1800 ms` cooldown, `0.85` HP fallback, protected during active voice), phone shake confused/dizzy (`🫨` + `😵‍💫` spiral eyes & wavy mouth) (`BuffyEngine.kt`, `BuffyEngineTest.kt`, `SafeShakeDetector.kt`, `BuffySensorController.kt`, `SensorAndThemeTest.kt`, `BuffyCanvas.kt`)
- [x] Screen rotation (`configChanges`) triggers tumble animation without Activity recreation (`AndroidManifest.xml`, `MainActivity.kt`)
- [x] Reduced-motion support (`ANIMATOR_DURATION_SCALE == 0`) (`MainActivity.kt`, `BuffyEngineTest.kt`)
- [x] Persistence of `buffy_sz_v2` via DataStore (`BuffyPreferences.kt`)
- [x] Lifecycle: `ON_PAUSE` & `ON_STOP` stop voice, pause `SoundPool` (`autoPause`), and stop sensors cleanly so background power freeze works (`MainActivity.kt`, `SoundFxImpl.kt`)
- [ ] Real sensor hardware & touch gesture feel on device (NOT VERIFIED ON DEVICE)

## Audio Redesign (Section 6)
- [x] `BuffyVoice` StateFlow state machine (`IDLE -> LISTENING -> SPEAKING -> IDLE`) + idempotent `stop()` (`BuffyVoiceImpl.kt`)
- [x] `RECORD_AUDIO` runtime flow + Bengali rationale + denied bubble + settings prompt (`MainActivity.kt`, `BuffyVoiceImpl.kt`)
- [x] `AudioRecord` 44100 Hz mono PCM16 + `isRecording` single-stop guard + `240ms` chime wait + original `micLevel` formula (`BuffyVoiceImpl.kt`, `VadEngine.kt`)
- [x] `VadEngine`: 300ms floor with adaptive downward recovery, `max(0.0105, 3*floor)` >= 60ms trigger, `700ms` early silence-stop grace, 250ms pre-roll, 1.05s silence end, 8s hard cap, 60s (1-minute) no-voice auto-off, <180ms ignore; continuous multi-turn voice mode (`VadEngine.kt`, `BuffyVoiceImpl.kt`, `VadEngineTest.kt`)
- [x] `VoiceFx.process`: 80 Hz HP -> trim -> -3 dBFS -> 1.6x pitch -> 70 Hz ring-mod + 8-bit x2 crush + 300-3800 Hz bandpass + tanh -> -3 dBFS -> 60 ms chirps -> 20 ms normalized envelope (`VoiceFx.kt`, `VoiceFxTest.kt`)
- [x] `AudioTrack` `MODE_STATIC`, `USAGE_MEDIA`, `GAIN_TRANSIENT_MAY_DUCK`, volume 0 check (`ভলিউম বাড়াও 🔊`), `playbackHeadPosition` lip-sync (`BuffyVoiceImpl.kt`)
- [x] Formant babble PCM fallback with parallel dry signal + `-3 dBFS` + robot FX (`BabbleSynth.kt`, `VoiceFxTest.kt`)
- [x] `SoundFx`: pre-rendered SFX waveforms (`SFX_GAIN = 3.0`, clamp `0.5`, `< 50 ms`) (`SfxSynth.kt`, `SoundFxImpl.kt`, `VoiceFxTest.kt`)
- [x] Audio focus loss & `ACTION_AUDIO_BECOMING_NOISY` handling; `StrictMode` in debug (`BuffyVoiceImpl.kt`, `MainActivity.kt`)
- [x] Mode B optional Speech mode (`Voice: Echo / Speech`, default Echo) with fallback to Echo (`BuffyVoiceImpl.kt`, `BuffyScreen.kt`)
- [x] Audio 6.6a & 6.6b unit tests pass (`VoiceFxTest.kt`, `VadEngineTest.kt`)
- [ ] Debug self-test logcat capture on device/emulator (NOT VERIFIED ON DEVICE)
- [ ] Real microphone capture & speaker playback on physical device (NOT VERIFIED ON DEVICE)
