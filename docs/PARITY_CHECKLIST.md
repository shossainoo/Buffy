# Buffy Native Android Parity Checklist

Tick items (`[x]`) ONLY after implementation AND verification.

## Visual & UI Parity
- [ ] Light & dark theme colors match CSS `:root` and dark mode tokens
- [ ] Topbar brand pill with `Buffy` and live/sleep status dot (`--body` vs `--muted` 0.6)
- [ ] Settings button + popover (`সেটিংস`, `রিসেট`, `Buffy সাইজ` 40..300 step 5 default 60, `বলের সাইজ` 60..170% step 5 default 100)
- [ ] Gyroscope toggle button (`#btnGyro`) with active tint/border
- [ ] Mute toggle button (`🔊` / `🔇`) with original toast messages
- [ ] Speech bubble (`#bub`) with 4s revert to idle / football / sleep text
- [ ] Bottom dock buttons: `লাফ`, `নাচ`, `হাত`, `ঘুম` (toggle), `ফুটবল` (toggle), `Dual` (visible only in football), `Audio` (hidden in football, red pulsing while listening)
- [ ] Buffy 1 SVG paths parsed identically via `PathParser` (body, band, bandHi, band2, bodyShade, cheeks, 4 eye variants, 3+sync mouth, hands, feet, tail, shadow)
- [ ] Buffy 2 teal rig + stylish head ribbon (`bow2`) + shadow
- [ ] Football SVG with rotating clipped pentagon/patches + non-rotating specular + impact squash + floor shadow
- [ ] Floating emoji particles (`#fx`) with upward drift & fade
- [ ] Bundled `Noto Sans Bengali` font renders Bengali cleanly everywhere

## Behavior & Physics Parity
- [ ] Single `withFrameNanos` game loop, `dt` clamped to `0.033s`, zero per-frame allocations in simulation
- [ ] Verbatim constants in `Constants.kt` (`G=1350`, `V=760/460`, `BALL_G=1260`, `BASE_BR=19`, `AUTO_SLEEP_SEC=10`, spring `k`/`d`)
- [ ] 9 modes: `idle`, `crouch`, `air`, `dance`, `wave`, `sleep`, `listen`, `talk`, `tumble`
- [ ] Tap Buffy -> jump (or kick nearby ball if `dist < 125` in football mode)
- [ ] Auto-sleep after `10s` without touch; wake on tap/action; idle autonomy (wave/say)
- [ ] Eye tracking (pointer/touch when idle, ball when football active, random wander when idle) + periodic blinking
- [ ] Football physics: gravity, air drag, Magnus spin, restitution, walls/ceiling, Buffy auto-chase + header jump + recoil
- [ ] Dual mode: Buffy 2 spawn/AI/bounds, Buffy1<->Buffy2 elastic collision & sprint boost, tap Buffy 2 to jump
- [ ] Football touch gestures: drag, fast flick throw/kick, tap/press-and-hold power shot
- [ ] Sensors: tilt thresholds `40`/`20` deg with hysteresis, accelerometer `atan2` fallback, `0.7s` cooldown, live tilt on ball
- [ ] Screen rotation (`configChanges`) triggers tumble animation without Activity recreation
- [ ] Reduced-motion support (`ANIMATOR_DURATION_SCALE == 0`)
- [ ] Persistence of `buffy_sz_v2` via DataStore
- [ ] Lifecycle: `ON_STOP` stops voice cleanly

## Audio Redesign (Section 6)
- [ ] `BuffyVoice` StateFlow state machine (`IDLE -> LISTENING -> SPEAKING -> IDLE`) + idempotent `stop()`
- [ ] `RECORD_AUDIO` runtime permission flow + Bengali rationale + denied bubble + settings prompt on permanent denial
- [ ] `AudioRecord` 44100 Hz mono PCM16 capture on background dispatcher + original `micLevel` formula
- [ ] `VadEngine`: 300ms noise floor, `max(0.0255, 3*floor)` >= 80ms trigger, 250ms pre-roll, 1.05s silence end, 8s hard cap, 5.5s no-speech timeout, <250ms ignore
- [ ] `VoiceFx.process`: 80 Hz HP -> trim -> -3 dBFS -> 1.6x pitch shift -> 70 Hz ring-mod (35%) + 8-bit x2 crush (30%) + 300-3800 Hz bandpass + tanh -> -3 dBFS -> 60 ms chirps -> 20 ms normalized envelope
- [ ] `AudioTrack` `MODE_STATIC`, `USAGE_MEDIA`, `GAIN_TRANSIENT_MAY_DUCK`, volume 0 check (`ভলিউম বাড়াও 🔊`), `playbackHeadPosition` lip-sync
- [ ] Formant babble PCM fallback with parallel dry signal, -3 dBFS normalization, robot FX
- [ ] `SoundFx`: pre-rendered SFX waveforms (`SFX_GAIN = 3.0`, clamp `0.5`, `< 50 ms`)
- [ ] Audio focus loss & `ACTION_AUDIO_BECOMING_NOISY` handling; `StrictMode` in debug
- [ ] Mode B optional Speech mode (`Voice: Echo / Speech`, default Echo) with automatic fallback to Echo
- [ ] Audio 6.6 unit tests (VoiceFx + VAD) pass
- [ ] Debug self-test on long-press `Audio` button + `BuffyAudio` log tags
