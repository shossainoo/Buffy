# Buffy (Native Kotlin & Jetpack Compose Android App)

Native Kotlin + Jetpack Compose port of the interactive single-file app [`Buffy.html`](Buffy.html), featuring full 2D spring-damped character animation, physics-driven football & Dual mode, gyroscope/accelerometer tilt tumble, persistent settings, and a redesigned real-time offline baby-robot voice echo pipeline.

## Features

- **Native 60 fps Vector Character**: Exact `240x240` SVG paths parsed with Compose `PathParser` and drawn on a single `Canvas` driven by `withFrameNanos`, with spring-damped secondary motion, 9 behavior modes (`idle`, `crouch`, `air`, `dance`, `wave`, `sleep`, `listen`, `talk`, `tumble`), eye tracking/blinking, floating emoji particles, and bundled **Noto Sans Bengali** typography.
- **Interactive Controls & Football**:
  - Action dock: **লাফ** (Jump), **নাচ** (Dance), **হাত** (Wave), **ঘুম** (Sleep toggle), **ফুটবল** (Football toggle), **Dual** (Second teal Buffy with animated ribbon, visible in football mode), and **Audio** (Voice chat, hidden in football mode).
  - Top bar: Awake/Asleep status indicator, **Settings** popover (`Buffy সাইজ` 40–300 px, `বলের সাইজ` 60–170%, `ভয়েস মোড` Echo/Speech, `থিম` Auto/Light/Dark, `রিসেট`, persisted in DataStore under `buffy_sz_v2`), **Gyroscope** toggle, and **Mute** toggle (`🔊`/`🔇`).
  - Gestures: Tap Buffy to jump (or kick nearby ball), drag/flick/hold the football for velocity throws or power shots, tap Buffy 2 to jump.
- **Sensors & Rotation**: Tilt hysteresis (`40°`/`20°`) with accelerometer `atan2` fallback, `0.7 s` cooldown, and configuration-change screen rotation tumble without recreating the Activity.
- **Redesigned Audio & Baby-Robot Voice (`BuffyAudio`)**:
  - **Mode A (`Echo`, default, 100% offline)**: Captures 44.1 kHz mono PCM16 via `AudioRecord` (`VOICE_RECOGNITION` fallback `MIC`), detects speech with calibrated noise-floor `VadEngine` (`250 ms` pre-roll, `1.05 s` silence end, `8 s` cap, `5.5 s` timeout), transforms speech via `VoiceFx` (80 Hz HP -> trim -> -3 dBFS -> `1.6x` pitch up -> `70 Hz` ring-mod + 8-bit crush + 300–3800 Hz bandpass + `tanh` -> -3 dBFS -> 60 ms entry/exit chirps), and plays via `AudioTrack` (`MODE_STATIC`) with `playbackHeadPosition` real-time lip-sync.
  - **Mode B (`Speech`, optional)**: Uses Android `SpeechRecognizer` (preferring on-device on API 33+) + `TextToSpeech` synthesized through the same `VoiceFx` pipeline, automatically falling back to Mode A on any failure.
  - **Pre-rendered SFX (`SoundFx`)**: Waveforms pre-rendered off the main thread (`SFX_GAIN = 3.0`, peak clamp `0.5`) and played via `SoundPool`.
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

## Install

```bash
adb install -r dist/Buffy-v1.0.1-release.apk
# or debug build:
adb install -r dist/Buffy-debug.apk
```

## How to Use Voice

1. Ensure **ফুটবল** mode is off so the **Audio** button is visible in the bottom dock.
2. Tap **Audio** and grant microphone permission (`RECORD_AUDIO`) when prompted.
3. Speak naturally while the button pulses red (`শুনছি… কিছু বলো! 🎙️`).
4. Pause for `~1.05 s` (or tap **Audio** again) and Buffy will echo your speech in a child-like robotic voice (`শুনলাম! এবার আমি বলি 🤖`) with synchronized mouth and body motion.
5. **Debug self-test (`DEBUG` builds only)**: Long-press **Audio** to feed a synthetic voiced sample through `VoiceFx` -> `AudioTrack` without using the microphone (`adb logcat -s BuffyAudio`).

## Documentation

- [`docs/FEATURE_MAP.md`](docs/FEATURE_MAP.md)
- [`docs/ASSUMPTIONS.md`](docs/ASSUMPTIONS.md)
- [`docs/PARITY_CHECKLIST.md`](docs/PARITY_CHECKLIST.md)
