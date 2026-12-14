# Buffy (Native Kotlin & Jetpack Compose Android App)

Native Kotlin + Jetpack Compose port of the interactive single-file app [`Buffy.html`](Buffy.html), featuring full 2D spring-damped character animation, physics-driven football & Dual mode, gyroscope/accelerometer tilt tumble, persistent settings, and a redesigned real-time offline baby-robot voice echo pipeline.

## Features

- **Native 60 fps Vector Character**: Exact `240x240` SVG paths parsed with Compose `PathParser` and drawn on a single `Canvas` driven by `withFrameNanos`, with spring-damped secondary motion, 12 behavior modes (`idle`, `crouch`, `air`, `dance`, `wave`, `sleep`, `listen`, `talk`, `tumble`, `confused`, `held`, `crash`), eye tracking/blinking/dizzy spirals (`😵‍💫`)/crash X-eyes (`😵`), floating emoji particles, and bundled **Noto Sans Bengali** typography.
- **Interactive Controls & Football**:
  - Action dock (minimal child-friendly **Red / Green / Blue / Yellow** buttons): **লাফ** (Jump), **নাচ** (Dance), **হাত** (Wave), **ঘুম** (Sleep toggle), **ফুটবল** (Football toggle), **Dual** (Second teal Buffy with animated ribbon, visible in football mode), and **Audio** (Static voice-mode toggle; live voice wave bars/arcs animate on Buffy's sides, hidden in football mode).
  - Top bar: Awake/Asleep status indicator, **Settings** popover (`Buffy সাইজ` 40–250 px default `200 px`, `বলের সাইজ` 60–170%, `ভয়েস মোড` Echo/Speech, `থিম` Auto/Light/Dark, `রিসেট`, persisted in DataStore under `buffy_sz_v2`), **Gyroscope** toggle, and **Mute** toggle (`🔊`/`🔇`).
  - Gestures: Tap Buffy (or Buffy 2) to jump/kick nearby ball; **tap & hold / drag** Buffy or Buffy 2 to **fly** in the air and **release** for height- & speed-based landing physics (safe low drop, medium bump rebound, or high-fall/slam **crash** `😵`); drag/flick/hold the football for velocity throws or power shots.
- **Sensors & Rotation**: Sustained tilt hysteresis (`45°`/`18°` with `280 ms` hold timer) with `TYPE_GRAVITY` + accelerometer `atan2` fallback, `TYPE_GYROSCOPE` angular spin/lean, guarded multi-peak shake detection (`SafeShakeDetector`: `13.5 m/s²` threshold, 3 peaks in `500 ms`, `90 ms` gap, `1800 ms` cooldown, `0.85` HP fallback, `350 ms` touch debounce via `dispatchTouchEvent`, and strict protection during active Voice listening/speaking) driving **confused/dizzy (`🫨` / `😵‍💫`)**, `0.7 s` orientation cooldown, and configuration-change screen rotation tumble without recreating the Activity.
- **Audio & Natural Cute Voice (`BuffyAudio`)**:
  - **Mode A (`Echo`, default, 100% offline)**: Captures 44.1 kHz mono PCM16 via `AudioRecord` (`MIC` with automatic `VOICE_RECOGNITION`/`DEFAULT` zero-frame fallback, explicit single-stop `isRecording` guard, `240 ms` post-beep startup wait, and `700 ms` early VAD silence-stop grace), detects speech with calibrated noise-floor `VadEngine` (`250 ms` pre-roll, `1.05 s` silence end, `8 s` cap, continuous listening that auto-remains active across voice turns and auto-turns off after `1 minute` / `60 s` of no voice), transforms speech via `VoiceFx` (80 Hz HP -> trim -> -3 dBFS -> `1.35x` cute pitch up -> gentle `60 Hz` shimmer (`6%`) + `120–7500 Hz` clear vocal filter + soft-limit -> -3 dBFS -> 45 ms gentle chirps), and plays via `AudioTrack` (`MODE_STATIC`) with `playbackHeadPosition` real-time lip-sync and side sound-wave animations beside Buffy.
  - **Mode B (`Speech`, optional)**: Uses Android `SpeechRecognizer` (preferring on-device on API 33+) + `TextToSpeech` synthesized through the same `VoiceFx` pipeline, automatically falling back to Mode A on any failure.
  - **Pre-rendered SFX (`SoundFx`) & Lifecycle**: Waveforms pre-rendered off the main thread (`SFX_GAIN = 3.0`, peak clamp `0.5`) and played via `SoundPool`; `onPause()` immediately stops active mic/voice handles and pauses `SoundPool` streams so background power freezing works cleanly.
- **Privacy & Permissions**: Only `RECORD_AUDIO` is declared (`INTERNET` permission is never requested).

## Build

Requires **JDK 17+** (tested with JDK 21) and **Android SDK** (`compileSdk 37.2`, `minSdk 26`, `targetSdk 36`).

```bash
# Unit tests, lint, and debug APK
./gradlew testDebugUnitTest lintDebug assembleDebug

# Signed release APK (configure ~/.keystores/buffy-release.jks via keystore.properties or env vars)
./gradlew assembleRelease
```

Signing environment variables (alternatively use gitignored `keystore.properties` in project root):
- `BUFFY_KEYSTORE_PATH`
- `BUFFY_KEYSTORE_PASSWORD`
- `BUFFY_KEY_ALIAS`
- `BUFFY_KEY_PASSWORD`

## Install & In-Place Upgrades

Release builds (`com.sonoho.buffy`) are consistently signed with APK Signature Scheme v2/v3 using the persistent release keystore (`SHA-256: 0bef5a620aabb494d746b04fd09d0a9f1d735289fb8d11a76ad5e31088aced6a`), so updating from `v1.0.0`–`v1.0.3` release APKs **never requires uninstalling first**. Debug builds use `com.sonoho.buffy.debug` so they install side-by-side without signature conflicts.

```bash
adb install -r dist/Buffy-v1.0.5-release.apk
# or side-by-side debug build:
adb install -r dist/Buffy-debug.apk
```

## How to Use Voice

1. Ensure **ফুটবল** mode is off so the **Audio** button is visible in the bottom dock.
2. Tap **Audio** and grant microphone permission (`RECORD_AUDIO`) when prompted to turn Voice Mode ON.
3. Speak naturally while animated red sound waves appear beside Buffy (`শুনছি… কিছু বলো! 🎙️`).
4. Pause for `~1.05 s` and Buffy will echo your speech in a child-like robotic voice (`শুনলাম! এবার আমি বলি 🤖`) with synchronized mouth, body motion, and green side waves, then **automatically stay in Voice Mode** for your next phrase.
5. Voice Mode automatically turns off after `1 minute` (`60 s`) with no voice input, or anytime you tap **Audio** again.
6. **Debug self-test (`DEBUG` builds only)**: Long-press **Audio** to feed a synthetic voiced sample through `VoiceFx` -> `AudioTrack` without using the microphone (`adb logcat -s BuffyAudio`).

## Documentation

- [`docs/FEATURE_MAP.md`](docs/FEATURE_MAP.md)
- [`docs/ASSUMPTIONS.md`](docs/ASSUMPTIONS.md)
- [`docs/PARITY_CHECKLIST.md`](docs/PARITY_CHECKLIST.md)
