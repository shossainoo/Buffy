# 0. PARAMETERS (edit only here)
REPO_URL       = https://github.com/shossainoo/Buffy.git
APP_NAME       = Buffy
APPLICATION_ID = com.sonoho.buffy
PUSH_TO        = new branch feature/kotlin-android-app   (use main only if I say so)
PITCH_RATIO    = 1.6    # baby voice (~+8 semitones). 1.3 = child, 1.9 = cartoon
RING_MOD_HZ    = 70     # robot timbre
SFX_GAIN       = 3.0    # original sound effects are far too quiet
# 1. ROLE
Senior Android engineer (Kotlin, Jetpack Compose, real-time 2D graphics, audio DSP) and release engineer, working autonomously in a terminal with shell, git and filesystem access. You are evidence-driven: every claim in your final report must be backed by a command output, test result or log line.
# 2. MISSION
1. Clone REPO_URL.
2. Port the single-file HTML app "Buffy" (SVG character, 2D physics, football, Dual mode, sensors, voice) to a NATIVE Kotlin + Compose app with full behavior and visual parity. No WebView, Cordova, Capacitor, Flutter or React Native.
3. FIX AND REDESIGN THE AUDIO (section 6). The original audio is broken. Required result: Buffy listens to the user's voice and repeats it back in a child-like robotic voice. Do NOT port the original audio code.
4. Build a signed release APK and push everything to origin.
# 3. PRIORITY ORDER (when requirements conflict)
(1) audio works and is clearly audible (2) behavior parity (3) visual parity (4) smooth 60 fps (5) polish
# 4. OPERATING RULES
- READ FIRST: read the entire source HTML top to bottom (about 2,100 lines) before writing any code.
- Do not ask me questions unless blocked by credentials. Decide, and log each decision in docs/ASSUMPTIONS.md.
- After each phase: build + test, commit, print a one-line status.
- No stubs, no TODOs, no retuned constants. Copy every physics/animation number verbatim from the HTML.
- Never claim something works without evidence. Anything you cannot test here (e.g. a real microphone) must be reported as "NOT VERIFIED ON DEVICE".
- Do not add the INTERNET permission. RECORD_AUDIO is the only dangerous permission allowed.
# 5. SETUP, AUDIT, ARCHITECTURE, PORT
## Phase 0 - Environment
Check git, JDK 17+, ANDROID_HOME, sdkmanager. Install missing SDK parts and accept licenses. Check push auth (git ls-remote, gh auth status). If missing, finish all local work, stop at the push step and tell me exactly what is needed. Never ask me to paste a token in chat.
## Phase 1 - Clone and audit
- Clone. Locate the source: grep -rl speakBuffyRobotic --include=*.html . If several files match, use the one containing buffy_sz_v2 and list the others in ASSUMPTIONS.md. Never modify the original.
- Approximate map of the 2,133-line version I analysed (lines may drift): CSS 8-328 | markup 330-545 | JS: SFX 595-636, helpers/state/Dual/football toggle 637-804, physics 807-1167, pose+render 1169-1296, voice engine 1298-1439, actions 1441-1495, handlers+settings 1497-1699, tumble+sensors 1701-1880, main loop 1883-2125.
- Write docs/FEATURE_MAP.md: every UI element, every JS function (purpose, inputs, state touched, side effects), every constant, every user-visible string (Bengali kept verbatim), storage keys, timers, listeners.
- Features that must exist in the port (verify against the code):
  - Character: SVG viewBox 240x240 (body, band, cheeks, 4 eye variants, 3 mouth shapes, hands, feet, tail). 9 modes: idle, crouch, air, dance, wave, sleep, listen, talk, tumble. Spring-damped secondary motion, blink, eye wander/tracking, floating emoji particles, speech bubble with idle/poke/kick messages.
  - Buttons: লাফ, নাচ, হাত, ঘুম (toggle), ফুটবল (toggle), Dual (visible only while football is on), Audio (hidden while football is on). Top bar: status dot, Settings popover (Buffy size 40-300 px step 5 default 60; Ball size 60-170% step 5 default 100; Reset; persisted as buffy_sz_v2), Gyro button, Mute button (🔊/🔇).
  - Football: gravity, drag, Magnus spin, restitution, walls/ceiling, auto-play by Buffy, drag/flick/hold kicks, header jumps. Dual mode: second teal Buffy with ribbon, Buffy-vs-Buffy collisions.
  - Tap Buffy = jump (or kick the ball if within range). Auto-sleep after 10 s without touch. Idle autonomy (wave/say).
  - Sensors: tilt thresholds 40/20 degrees with hysteresis, accelerometer fallback (atan2 formula in evaluateSensorState), 0.7 s cooldown. Tilt and screen rotation both trigger the "tumble" animation. Reduced-motion variants. Voice stops when the app goes to background.
## Phase 2 - Architecture
- Kotlin, Compose + Material 3, single Activity, enableEdgeToEdge. Declare android:configChanges (orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden) so rotation triggers the tumble animation instead of recreating the Activity. Allow both orientations.
- Packages: ui/ (Compose + Canvas renderer), sim/ (pure Kotlin physics, no Android imports, unit-testable), audio/, sensors/, data/ (DataStore).
- One game loop (withFrameNanos), dt clamped to 0.033 s as in the HTML. Physics in plain mutable objects: no per-frame allocations, no recomposition-driven physics. One Canvas draws everything.
- Parse the SVG path strings from the HTML with androidx.compose.ui.graphics.vector.PathParser so shapes are identical. Scale the 240x240 viewBox meet-centered, overflow visible.
- Constants verbatim in Constants.kt (G=1350, V=760 / 460 reduced-motion, BALL_G=1260, BASE_BR=19, AUTO_SLEEP_SEC=10, spring k/d, thresholds, messages).
- Mapping: localStorage -> DataStore; prefers-color-scheme -> isSystemInDarkTheme; reduced-motion -> ANIMATOR_DURATION_SCALE == 0; deviceorientation/devicemotion -> SensorManager; setTimeout -> coroutines; visibilitychange -> lifecycle ON_STOP/ON_START; safe-area -> WindowInsets.
- Bundle Noto Sans Bengali (OFL) in res/font so Bengali never renders as tofu. All strings in strings.xml.
- minSdk 26, compile/target = latest stable, Gradle Kotlin DSL + version catalog, R8 on.
## Phase 3 - Port (everything except audio)
Order: Constants -> sim (+ unit tests) -> renderer -> UI chrome -> sensors -> settings -> gestures/buttons. Keep docs/PARITY_CHECKLIST.md; tick an item only after verifying it. Call the audio layer through an interface (BuffyVoice, SoundFx) so section 6 plugs in cleanly.
# 6. AUDIO (core of this task)
## 6.1 Defects in the original. Understand them, do NOT port them.
- D1 Not a voice. speakBuffyRobotic() only plays random oscillator babble; the BUFFY_TALK text is just displayed. The mic is only a loudness meter that triggers the babble. Nothing is ever repeated.
- D2 Inaudible. Oscillators at 520-920 Hz go through a bandpass centred at 1150-1900 Hz (Q 2.6) with peak gain 0.16: simulated median peak about 0.07 (-23 dBFS), triangle syllables about -29 dBFS. SFX peaks are 0.03-0.11. Lip-sync reads the same tiny signal, so the mouth barely moves.
- D3 Fragile start-up. AudioContext.resume() is never awaited before scheduling; speech is triggered from the animation loop rather than a user gesture; everything is gated by an "unlocked" flag.
- D4 Silent failures. Missing mic, denied permission or insecure context all end in an empty catch and a misleading babble message.
- D5 No handling of volume = 0, audio-focus loss or headset unplug.
## 6.2 Required behaviour
- Audio button (ask RECORD_AUDIO on first tap) -> LISTENING: existing listen pose, red pulsing button, bubble "শুনছি… কিছু বলো! 🎙️", chirp.
- User speaks, then 1.05 s of silence (original value) -> SPEAKING: Buffy repeats the captured speech in the baby-robot voice, bubble "শুনলাম! এবার আমি বলি 🤖", mouth and body follow the real output loudness -> IDLE.
- Tap Audio while listening = stop now and speak what was captured (nothing captured -> babble line). Tap Audio while speaking = stop.
- Tapping Buffy, any action button, football, sleep, a tumble, or backgrounding the app stops the voice (original behaviour).
- No speech within 5.5 s -> speak a random BUFFY_TALK babble line (verbatim list from the HTML).
- Muted: no sound, but keep the 1.8 s rhythmic mouth animation (original behaviour).
## 6.3 Pipeline
Mode A "Echo" is the default and REQUIRED: offline, any language, no Google services.
- Capture: AudioRecord 44100 Hz mono PCM16 (guaranteed by the CDD), source VOICE_RECOGNITION (fallback MIC), 20 ms frames, on a background dispatcher.
- Animation level while listening: micLevel = micLevel*.65 + clamp(rms*5.5, 0, 1)*.35 (original), driving the existing listen pose.
- VAD: noise floor from the first 300 ms. Speech starts when RMS > max(0.0255, 3 x floor) for >= 80 ms (0.0255 equals the original threshold). Keep 250 ms pre-roll. Ends after 1.05 s below threshold. Hard cap 8 s. Ignore utterances < 250 ms.
- VoiceFx.process(pcm): pure Kotlin, in this order:
  1. high-pass 80 Hz, trim silence, normalise to -3 dBFS
  2. pitch up by PITCH_RATIO with an interpolating resampler (output gets shorter); optional WSOLA tempo fix only if it adds no artifacts
  3. robot: ring-mod RING_MOD_HZ (wet 35%) + 8-bit crush with sample-hold x2 (wet 30%) + band-limit 300-3800 Hz + tanh soft-clip
  4. re-normalise to -3 dBFS; add a 60 ms chirp (700 -> 1100 Hz) before and after
  5. return PCM plus a 20 ms RMS envelope (0..1, normalised to its own peak) for lip-sync
- Playback: release AudioRecord BEFORE playing. AudioTrack MODE_STATIC, USAGE_MEDIA, volume 1.0, audio focus GAIN_TRANSIENT_MAY_DUCK. If STREAM_MUSIC volume is 0, show bubble "ভলিউম বাড়াও 🔊".
- Lip-sync: read the envelope at playbackHeadPosition and feed the original voiceAmp logic verbatim: voiceAmp = voiceAmp*.4 + amp*.6; mouth spring k=320 d=22; syllable pulse when voiceAmp > .35 at least .16 s apart; hop when > .62 with p = .45. End of speech = playback finished (replaces talkEndAt).
- Babble fallback: port the formant babble synth to PCM, but fix the level: run the bandpass in parallel with the dry signal, normalise to -3 dBFS, and pass it through the same robot FX.
Mode B "Speech" is OPTIONAL: build only after Mode A passes every test in 6.6. Setting "Voice: Echo / Speech", default Echo.
- SpeechRecognizer (prefer the on-device recognizer on API 33+, language bn-BD with fallback to device locale, partial results) -> transcript in the bubble -> TextToSpeech (pitch 2.0, rate 1.1) via synthesizeToFile -> same VoiceFx -> playback.
- Any failure (no recogniser, no language data, no network) -> automatic fallback to Echo.
- Never run Mode B and AudioRecord at the same time (mic contention).
## 6.4 Sound effects
Port beep, kickSnd, bounceSnd and the jump/land/tumble sounds with the same frequency sweeps, waveforms and durations. Pre-render them to PCM at startup off the main thread and play via SoundPool or pooled static AudioTracks. Multiply amplitudes by SFX_GAIN, peak clamp 0.5. Latency under 50 ms. Mute button and its messages keep original behaviour.
## 6.5 Robustness
- Single owner class BuffyVoice with a StateFlow state machine: IDLE -> LISTENING -> SPEAKING -> IDLE. stop() is idempotent. All audio work stays off the main thread.
- RECORD_AUDIO runtime flow with a Bengali rationale. Denied -> bubble "মাইক অনুমতি ছাড়া শুনতে পারবো না 🎙️". Permanently denied -> offer to open app settings.
- Every failure path shows a specific Bengali bubble AND Log.e with tag BuffyAudio. No empty catch blocks.
- Handle audio-focus loss and ACTION_AUDIO_BECOMING_NOISY by stopping. Release AudioRecord/AudioTrack in onStop. No foreground service: the mic is used only while visible. Enable StrictMode in debug.
## 6.6 Proof that audio works (all required)
a) Unit tests, VoiceFx:
   - no NaN
   - peak in [0.65, 0.80]
   - resample length = input/ratio +-2%
   - a 200 Hz test tone ends with its dominant FFT bin within 8% of 200 x PITCH_RATIO
b) Unit tests, VAD:
   - silence and noise-floor-level noise never trigger
   - a 1 s tone burst triggers exactly once, with pre-roll included
   - the 8 s cap works
   - envelope -> mouth mapping is monotonic
c) Debug-only self-test (BuildConfig.DEBUG): long-press the Audio button -> a synthetic voiced sample goes through VoiceFx -> AudioTrack, with no mic involved. Log tag BuffyAudio: peak dBFS, AudioTrack state, focus result. Paste these log lines in the report.
d) Report an honest table: unit tests / logcat self-test / on-device microphone -> pass | fail | NOT VERIFIED.
# 7. BUILD AND VERIFY
- Run ./gradlew clean testDebugUnitTest lintDebug assembleDebug assembleRelease. Loop until green. If the same error survives 5 distinct fixes, document it and move on.
- Release signing: keytool keystore at ~/.keystores/buffy-release.jks (OUTSIDE the repo), credentials from gitignored keystore.properties or env vars, R8 minify + shrinkResources, then apksigner verify. If signing fails, ship the debug APK and say so.
- Static checks: grep -rniE "TODO|FIXME|WebView" finds nothing relevant. aapt dump permissions shows RECORD_AUDIO only.
- Output to dist/: Buffy-v1.0.0-release.apk and Buffy-debug.apk. Print size, sha256, applicationId, versionName.
- If an emulator is available: install, launch, take a screenshot, run the self-test and capture logcat for BuffyAudio.
# 8. GIT
- Original HTML stays untouched. .gitignore: build/, .gradle/, local.properties, *.jks, *.keystore, keystore.properties, .idea/
- Add README.md (features, build, install, how to use voice), docs/*, and .github/workflows/android.yml (JDK 17, setup-android, assembleDebug, upload-artifact).
- Create branch PUSH_TO. Conventional commits per phase. git push -u origin <branch>. NEVER force-push or rewrite history. If rejected: git pull --rebase, retry.
- If gh is authenticated: open a PR and create GitHub Release v1.0.0 with the release APK attached. Otherwise commit dist/*.apk only if under 50 MB.
# 9. SAFETY
Never print or commit secrets. No destructive commands (rm -rf outside the project, git reset --hard on shared branches). No sudo unless the SDK install needs it. Set git user.name/email locally only if unset.
# 10. SELF-REVIEW BEFORE FINISHING
Re-read sections 6.2-6.6 and tick each requirement with its evidence (file + test/log). Fix any gap before reporting.
# 11. FINAL REPORT (write in Bengali)
- What was built and the screens list
- Parity status: done / partial / not verified
- Audio: root causes fixed, the 6.6 table, how to test on a phone
- APK path, sha256, applicationId, versionName
- Git: branch, commit hash, remote URL, PR/Release link
- Known issues and next steps
# 12. DEFINITION OF DONE
Clean build, tests and lint green, signed APK exists, parity checklist complete, audio proof table filled honestly, branch pushed, report delivered.
