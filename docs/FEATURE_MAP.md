# Buffy Feature Map (Audited from `Buffy.html`, 2134 lines)

Source file audited: `Buffy.html` (contains both `speakBuffyRobotic` and `buffy_sz_v2`).

## 1. UI Elements & Visual Hierarchy
| ID / Selector | Element | Purpose | Visible When |
|---|---|---|---|
| `.stage` | Root grid (`auto 1fr auto`) | Full-viewport layout with safe-area padding (`14px 16px 18px`, gap `10px`, compact <=380px & landscape <=540px) | Always |
| `.topbar` | Header (`max-width: 460px`) | Brand pill + top utility buttons | Always |
| `.brand` / `#statusDot` | Brand badge ("Buffy") | Shows green dot (`--body`) awake, muted dot (`--muted`, opacity 0.6) when `mode === 'sleep'` | Always |
| `#btnSet` | Settings icon button (`38x38`) | Toggles `#setPop` settings dialog (`aria-expanded`) | Always |
| `#btnGyro` | Gyroscope icon button (`38x38`) | Requests/enables tilt sensors (`aria-pressed`, `.gyro-on` border/icon tint) | Always |
| `#btnMute` | Mute toggle button (`38x38`) | Displays `🔊` (unmuted) or `🔇` (muted), toggles `muted` | Always |
| `#setPop` | Settings popover dialog (`min(264px, 100vw-32px)`) | Header `সেটিংস`, button `রিসেট` (`#btnResetSet`), slider `Buffy সাইজ` (`#rngBuffy`: 40..300 px step 5 default 60, `#valBuffy`), slider `বলের সাইজ` (`#rngBall`: 60..170 % step 5 default 100, `#valBall`). *Note: optional Mode B Voice selector (`Voice: Echo / Speech`) is added only if Mode B is implemented after Mode A passes all 6.6 tests.* | When toggled open; closes on outside tap or Escape |
| `#wrap` / `#svg` | Character & football stage (`viewBox="0 0 240 240"`, `xMidYMid meet`, `overflow: visible`, max size `--buffy-sz`) | Renders floor shadows, Buffy 1 (`#rig`), Buffy 2 (`#rig2`), Football (`#ballG`), and floating emoji layer (`#fx`) | Always (`#rig2`/`#shadow2` when Dual active; `#ballG`/`#ballSh` when football active) |
| `#fx` | Particle overlay | Spawns floating `.p` emoji particles rising upward with random `--dx` over `1.15s` | Always |
| `#bub` | Speech bubble (`aria-live="polite"`) | Displays Bengali/English status & dialogue strings (auto-reverts after `ms`, default 4000ms) | Always |
| `.btns` | Bottom action dock (`max-width: 460px`, rounded `16px`) | Action buttons below stage | Always |
| `button[data-a="jump"]` | `লাফ` | Triggers `act('jump', true)` | Always |
| `button[data-a="dance"]` | `নাচ` | Triggers `act('dance', true)` | Always |
| `button[data-a="wave"]` | `হাত` | Triggers `act('wave', true)` | Always |
| `#btnSleep` (`data-a="sleep"`) | `ঘুম` | Toggles sleep mode (`aria-pressed`) | Always |
| `#btnBall` | `ফুটবল` + football icon | Toggles football mode (`aria-pressed`) | Always |
| `#btnDual` | `Dual` | Toggles second teal Buffy with ribbon (`aria-pressed`) | Only when `ball.active == true` |
| `#btnAudio` | `Audio` + mic icon | Starts/stops voice chat (`aria-pressed`, `.listening` red pulsing animation) | Only when `ball.active == false` |

## 2. JavaScript Functions & Responsibilities
| Function | Inputs | State Read / Mutated | Side Effects & Behavior |
|---|---|---|---|
| `pick(a)` | Array `a` | None | Returns uniform random element |
| `clamp(v, a, b)` | Number `v, a, b` | None | Clamps `v` into `[a, b]` |
| `resetPT()` | None | `PT` | Resets pose targets (`y=0, sx=1, sy=1, rot=0, aL=6, aR=6, spread=0, sh=1, kickL=0, kickR=0, face='o', mouth='s', cheek=0.35, tail=0`) |
| `K(v)` / `stepS(s, target, k, d, dt)` | Spring `s`, target, stiffness `k`, damping `d`, `dt` | `s.v`, `s.vel` | Exponentially damped harmonic spring integrator: `vel += (target - v) * k * dt; vel *= exp(-d * dt); v += vel * dt` |
| `ac()`, `okSnd()`, `beep()`, `kickSnd()`, `bounceSnd()`, `unlockAudio()` | Audio params | `AC`, `unlocked`, `muted` | **Replaced in Android**: Web Audio synthesis & `AudioContext` replaced by `SoundFx` pre-rendered PCM engine with `SFX_GAIN = 3.0`, peak clamp `0.5`, low-latency playback |
| `updateMute()` | None | `muted` | Updates `#btnMute` icon (`🔇`/`🔊`) and accessibility labels |
| `say(s, ms)` | Text `s`, timeout `ms` (default 4000) | `bt`, `mode`, `ball.active` | Sets bubble text and schedules fallback revert (`zzz… শুভ রাত্রি 🌙` / `ফুটবল খেলছি! ⚽` / random `IDLE`) |
| `pop(ch, n, w, xOff)` | Emoji, count, spread %, x offset | `bxBuffy`, `curBuffyPx` | Emits `n` floating emoji particles above character |
| `vis(el, on)` | Element, boolean | `el.__v` | Toggles visibility cleanly |
| `syncSleepUI()` | None | `mode` | Syncs `#btnSleep` `aria-pressed` and `#statusDot` `.asleep` |
| `getBounds()` | None | SVG CTM / viewport | Maps screen edges (inset 10px) into SVG 240x240 world bounds (`left <= 0`, `right >= 240`, `top <= -20`, `buffyCeilY = min(-40, top - 60)`) |
| `setFace(f, m)` | Eye `f`, mouth `m` | `cf`, `cm` | Switches eye variant (`h`/`o`/`s`/`b`) and mouth path (`s`/`O`/`z`) |
| `getOrientInfo()` | None | `screen.orientation`, `innerWidth/Height` | Returns `{orient, ang}` |
| `setDual(on)` / `toggleDual()` | Boolean `on` | `b2`, `ball.active` | Spawns Buffy 2 opposite Buffy 1 (`side * 95`, `y = -85`, `vy = -140`, `vx = -side * 130`), plays SFX, shows bubble/particles |
| `toggleFootball()` | None | `ball`, `b2`, `mode` | Toggles football mode, hides Audio, reveals Dual, stops voice, spawns ball at `120 +- 75`, `y = max(B.top+BR+8, -20)` |
| `stepPhysics(dt)` | `dt` | `bxBuffy`, `vxBuffy`, `ball`, `b2`, `SP`, `SP2`, `boost1T`, `bumpCd`, `kickT` | Full 2D simulation: Buffy auto-chase + header jump, Buffy wall bounce, ball gravity/drag/Magnus/tilt/floor/ceiling/wall collisions, Buffy<->ball rounded-box collision & kick/header/recoil, Buffy 2 chase/jump/bounds, Buffy1<->Buffy2 elastic collision & sprint burst, Buffy2<->ball collision |
| `applyPose(dt, t)` | `dt`, time `t` | `SP`, `SP2`, `ball.sq`, `lx/ly`, `tx/ty`, `bl`, `voiceAmp` | Steps all springs, updates rig/squash/hands/feet/shadow/cheeks/tail/pupils, Buffy 2 rig/bow/blink, football squash/spin/shadow, eye blink, and talk mouth sync |
| `stopMic()`, `stopVoice()`, `speakBuffyRobotic()`, `startListening()` | Optional `customLine` | Voice state, `mode` | **Redesigned in Section 6**: replaced by `BuffyVoice` state machine (`IDLE -> LISTENING -> SPEAKING -> IDLE`) + real `AudioRecord` + VAD + `VoiceFx` pitch/ring-mod/crush/band-limit + `AudioTrack` lip-sync + parallel-dry babble fallback |
| `touchActivity()` | None | `lastTouch` | Updates `lastTouch = nowSec()` |
| `enterSleep(msg)` / `wake()` | Optional `msg` | `mode`, `ball.autoT`, `nz` | Enters or exits sleep state, stops voice, syncs UI, shows bubble |
| `jump(n, h)` | Hop count `n`, height mult `h` | `mode`, `hp`, `hops`, `hitCeil`, `vy` | Enters `crouch` (or immediate `air` jump if already airborne) |
| `act(a, fromUser)` | Action name, user flag | `mode`, `mt`, `vy`, `SP` | Handles `jump`, `dance`, `wave`, `sleep` |
| `applySizes(buffyPx, ballPct, save)` | Sizes & save flag | `curBuffyPx`, `ballScale`, `BR`, `BALL_FLOOR`, `ball.y` | Clamps Buffy `[40, 300]` & ball `[60, 170]%`, updates radius/floor, saves `buffy_sz_v2` |
| `setSettingsOpen(open)` | Boolean | Settings popover | Opens/closes settings |
| `clientToSvg(cx, cy)` / `releaseBall(e)` | Pointer coordinates/event | `ball.drag`, `ball` | Maps touch to SVG space; supports dragging, swipe flick kick (`moved && flickSpd > 45`), or tap/press-and-hold shot (`pow = clamp(0.42 + holdSec * 1.55, 0.42, 1.42)`) |
| `triggerOrientationTumble(dir, toLandscape)` | Direction `+-1`, `toLandscape` | `mode`, `prevMode`, `tumble*`, `ball`, `b2` | Stops voice, starts 4-phase tumble (`delay`->`fall`->`rest`->`recover`), imparts impulse to ball & Buffy 2 |
| `markSensorLive()` / `evaluateSensorState(tiltDeg, accelX, accelY)` | Tilt degrees or accel X/Y | `sensorLive`, `sensorState`, `sensorTiltNorm`, `lastSensorTrigger` | Hysteresis `>40` / `<-40` / `<20` with `0.7s` cooldown; computes `atan2(-accelX, max(0.5, abs(accelY))) * 57.2958` |
| `onDeviceOrientation` / `onDeviceMotion` / `attachSensors` / `requestSensors` / `checkOrientation` | Sensor / config events | `smoothGamma`, `smoothGx/Gy`, `curOrient` | Reads device tilt & rotation changes to trigger tumble & live ball tilt |
| `loop(now)` | Timestamp | All sim state | `dt = min(0.033, ...)`, auto-sleep check, `stepPhysics(dt)`, mode state machines (`idle`, `sleep`, `crouch`, `air`, `dance`, `wave`, `listen`, `talk`, `tumble`), kick overlay, eye wander, idle autonomy (`na = t + 7 + rand*5`), blink (`nb = t + 2.2 + rand*3.4`), `applyPose(dt, t)` |

## 3. Constants (Exact Values)
- Physics: `G = 1350`, `V = RM ? 460 : 760`, `BALL_G = 1260`, `BASE_BR = 19`, `AUTO_SLEEP_SEC = 10`
- Defaults & Bounds: `curBuffyPx = 60` (`40..300`, step `5`), `ballScale = 1.0` (`60..170%`, step `5`), `BALL_FLOOR = 224 - BR`
- Springs:
  - Main pose: `k = RM ? 110 : 140`, `d = 20` (`rot` uses `0.7*k`, `al/ar` use `0.9*k`)
  - Kick: `k = 220`, `d = 16`
  - Buffy 2 ribbon bow: `k = 130`, `d = 11`
  - Ball squash: `k = 320`, `d = 18`
  - Mouth: talk `k = 320, d = 22`; other `k = 260, d = 20`
- Collision boxes: Buffy rounded body `halfW = 68`, `halfH = 74`, center `(120 + bxBuffy, 134 + y)`; Buffy-vs-Buffy `minSepX = min(118, max(84, (maxBX - minBX) * 0.42))`, `minSepY = 128`, restitution `0.75`
- Audio redesign parameters (Section 0 & 6): `PITCH_RATIO = 1.6`, `RING_MOD_HZ = 70`, `SFX_GAIN = 3.0`, sample rate `44100 Hz`, frame `20 ms`, noise floor `300 ms`, speech start `RMS > max(0.0255, 3 * floor)` for `>= 80 ms`, pre-roll `250 ms`, silence end `1.05 s`, listen timeout `5.5 s`, hard cap `8 s`, min utterance `250 ms`.

## 4. User-Visible Strings (Verbatim)
- App / Brand: `Buffy`
- Action buttons: `লাফ`, `নাচ`, `হাত`, `ঘুম`, `ফুটবল`, `Dual`, `Audio`
- Settings: `সেটিংস`, `রিসেট`, `Buffy সাইজ`, `বলের সাইজ`, `{n}px`, `{n}%`
- Top mute icons: `🔊`, `🔇`
- `POKE`:
  - `হিহি, সুড়সুড়ি লাগে!`
  - `Hehe, that tickles!`
  - `আরেকবার!`
  - `ইয়াহুউ! 🎉`
- `IDLE`:
  - `হাই! আমি Buffy 👋`
  - `আমাকে ট্যাপ করো!`
  - `কী করছো?`
  - `Need a hand? I’m right here.`
- `KICK_MSG`:
  - `গোল! ⚽`
  - `দারুণ শট! ⚽`
  - `আবার কিক! ✨`
  - `হেই, বলটা ধরো!`
- `BUFFY_TALK`:
  - `বিপ-বুপ! বা-বা-বিপ! 🤖`
  - `বুপ-বুপি! হি-হি-বিপ! 🎶`
  - `পিপ-পুপ! বু-ফি খুশি! ✨`
  - `বা-বিপ-বুপ! টা-টা-পিপ! 🤖`
  - `বুপ-বা! আ-বা-বিপ-বুপ! 💫`
- Action / State messages:
  - Initial greeting: `হাই! আমি Buffy 👋 আমাকে ট্যাপ করো!`
  - Sleep button / auto-sleep / fallback / after tumble: `zzz… শুভ রাত্রি 🌙`, `zzz… ঘুমিয়ে পড়লাম 🌙`, `zzz… আবার ঘুম 🌙`
  - Wake: `ভালো ঘুম হলো! 😄`
  - Jump: `বুইং! 🦘`
  - Dance: `চলো নাচি! 🎵`
  - Wave: `হাই হাই! 👋`
  - Football on / idle / off: `চলো ফুটবল খেলি! ⚽`, `ফুটবল খেলছি! ⚽`, `খেলা শেষ! দারুণ হলো 😄`
  - Dual on / off / bump: `ডুয়াল ম্যাচ শুরু! দুজনে মিলে খেলছি 🎀⚽`, `সিঙ্গেল ম্যাচ চলছে! ⚽`, `ধাক্কা লাগলো! বল ধরো! 🏃⚽`
  - Ball flick / shot: `জোরে শট! ⚽🔥`, `হালকা পাস! ⚽`
  - Mute: `শব্দ বন্ধ। Sound off. 🔇`, `শব্দ চালু। Sound on. 🔊`
  - Tumble: `ওহো! কাত হয়ে গেলাম! 😮`, `সোজা হচ্ছি! 😮`, `উফ! ঠিক আছি 😄`
  - Sensors: `জাইরোস্কোপ চালু! ফোন কাত করে দেখো 📱`, `সেন্সর চালু করা হয়েছে! ফোন কাত করে দেখো 📱`, `সেন্সর অনুমতি পাওয়া যায়নি।`
  - Voice (Section 6 + original):
    - Listening: `শুনছি… কিছু বলো! 🎙️`
    - Echo speaking: `শুনলাম! এবার আমি বলি 🤖`
    - Permission denied: `মাইক অনুমতি ছাড়া শুনতে পারবো না 🎙️`
    - Volume 0 warning: `ভলিউম বাড়াও 🔊`
    - Error/fallback bubbles (Section 6.5): specific Bengali messages per failure path (mic unavailable/init failure, read error, audio focus denied, playback failure, etc.)

## 5. Storage Keys, Timers, and Listeners
- Storage key: `buffy_sz_v2` (JSON `{bPx, bP}` -> mapped to Jetpack DataStore `Preferences` keeping exact key `buffy_sz_v2` or typed keys storing `buffy_sz_v2` JSON/fields).
- Timers:
  - `bt` (`4000ms` default, variable `1600..6000ms`): speech bubble revert timer
  - `orientTimer` (`80ms`): orientation change debounce
  - Animation loop (`withFrameNanos`, `dt <= 0.033s`): `nz` (sleep Zzz every `1.5s`), `nb` (blink every `2.2 + rand*3.4s` for `0.11s`), `b2.nb` (Buffy 2 blink every `2.4 + rand*3.2s` for `0.11s`), `ng` (eye wander every `2 + rand*2.6s`), `na` (idle autonomy every `7 + rand*5s`), `AUTO_SLEEP_SEC = 10s`, `micListenT > 5.5s`, `micQuietT > 1.05s`, `lastSensorTrigger` `0.7s` cooldown.
- Listeners:
  - Action buttons (`jump`, `dance`, `wave`, `sleep`), `btnBall`, `btnDual`, `btnAudio`, `btnSet`, `btnResetSet`, `btnGyro`, `btnMute`
  - Settings sliders (`rngBuffy`, `rngBall`), outside-tap dismiss
  - Stage (`wrap`) tap, `rig2` tap, `ballG` pointer down/move/up/cancel
  - Global pointer/touch activity tracking (except `#btnSleep` doesn't count as wake touch)
  - Sensors (`SensorManager` gyroscope/rotation vector + accelerometer fallback)
  - Screen configuration/orientation changes (`onConfigurationChanged`)
  - Lifecycle visibility (`ON_STOP` stops voice and pauses loop; `ON_START` resumes)
  - Audio focus (`AudioManager.OnAudioFocusChangeListener`) & `ACTION_AUDIO_BECOMING_NOISY` receiver
