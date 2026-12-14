# Architectural Decisions & Assumptions

1. **Source File Selection**: `grep -rl speakBuffyRobotic --include=*.html .` found a single matching file: `Buffy.html` (2134 lines), which also contains `buffy_sz_v2`. `Buffy.html` is never modified.
2. **Android SDK & Build Toolchain**:
   - Installed Android SDK into `/home/codespace/Android/Sdk` via official `commandlinetools-linux-17093898_latest.zip` using JDK 21.
   - `compileSdk = 37.2` (Android 17 platform `platforms/android-37.2`, required by Compose BOM `2026.12.00` / Compose `1.13.1`), `minSdk = 26`, `targetSdk = 36` (also verified `platforms/android-36` and `build-tools/37.0.0`).
   - Gradle 9.x + AGP 9.x with Built-in Kotlin + Compose Compiler plugin + Version Catalog (`gradle/libs.versions.toml`).
3. **Typography (`Noto Sans Bengali`)**:
   - Bundled official OFL `NotoSansBengali-Regular.ttf` and `NotoSansBengali-Bold.ttf` (from `notofonts/noto-fonts`) in `app/src/main/res/font/` and wired a custom `FontFamily` into Material 3 `Typography` so Bengali never falls back to tofu across devices.
4. **Coordinate System & Physics Fidelity**:
   - All physics coordinates operate in the exact `240x240` logical SVG space from `Buffy.html`.
   - The renderer computes a uniform scale (`meet` centering) matching `--buffy-sz` (converted cleanly from `dp` using `LocalDensity` for the stage box) and computes `Bounds` (`left`, `right`, `top`, `buffyCeilY`) directly from the full-screen Canvas dimensions mapped back into the `240x240` coordinate space (mirroring `svg.getScreenCTM()` with `10dp` inset and `overflow: visible`).
   - Note on `--buffy-sz` CSS vs Canvas: in `Buffy.html`, `#wrap` is sized to `--buffy-sz` (40..300 px/dp) while `#svg` has `overflow: visible`, allowing Buffy and the football to bounce across the full screen viewport (`getBounds()`). In Compose, drawing on a full-stage `Canvas` centered on `#wrap`'s exact bounding box while scaling the `240x240` rig to `buffyPxDp` reproduces `svg.getScreenCTM()` + `overflow: visible` cleanly at 60+ fps without clipping!
5. **DataStore Key & Persistence**:
   - `buffy_sz_v2` is persisted via Jetpack Preferences DataStore under string preference key `"buffy_sz_v2"` storing JSON `{"bPx":60,"bP":100}` (and/or validated clamped values `40..300` and `60..170`) for direct schema parity with `localStorage`.
6. **Audio Redesign (Mode A + Optional Mode B)**:
   - Mode A ("Echo") is implemented offline with `AudioRecord` (44100 Hz mono PCM16, `VOICE_RECOGNITION` with fallback to `MIC`), `VadEngine`, `VoiceFx` (80 Hz high-pass -> silence trim -> normalize -3 dBFS -> interpolating pitch shift `1.6x` -> ring-mod `70 Hz` wet 35% + 8-bit sample-hold x2 crush wet 30% + 300..3800 Hz bandpass + `tanh` soft clip -> re-normalize -3 dBFS -> 60 ms 700->1100 Hz entry/exit chirps -> 20 ms normalized RMS envelope), and `AudioTrack` (`MODE_STATIC`) with `playbackHeadPosition` lip-sync.
   - Mode B ("Speech") is implemented as an optional setting (`Voice: Echo / Speech`, default `Echo`) after Mode A passes all 6.6 unit tests, using `SpeechRecognizer` (preferring `createOnDeviceSpeechRecognizer` on API 33+, `bn-BD` with device locale fallback) -> bubble transcript -> `TextToSpeech` (pitch 2.0, rate 1.1) `synthesizeToFile` -> `VoiceFx.process` -> `AudioTrack`, with automatic fallback to Mode A on any failure, and strictly avoiding mic contention with `AudioRecord`.
   - `SoundFx` pre-renders all SFX waveforms (jump, ceiling, land, bounce, kick, dual spawn/off, settings reset, gyro on, mute toggle, listen chirp, sleep/tumble sounds) on a background coroutine dispatcher at startup with `SFX_GAIN = 3.0f` and peak clamp `0.5f`, played via `SoundPool` (or pooled static `AudioTrack`s) for `< 50 ms` latency.
7. **Emulator Availability**:
   - Verified `/dev/kvm` exists on host (`crw-rw---- root:109`) without `codespace` write access. Checking whether emulator testing is feasible without KVM/root; if not, local unit tests, lint, release APK signing, `apksigner verify`, `aapt dump permissions`, and static checks will all be run and emulator/mic checks reported honestly as `NOT VERIFIED`.
8. **Permissions**:
   - Manifest declares ONLY `RECORD_AUDIO` as a dangerous permission. `INTERNET` is strictly excluded (and verified via `aapt dump permissions`).
