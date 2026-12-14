# Shake False-Trigger Fix & Realistic Shake/Tilt Physics Guide

This guide documents the root cause and complete fix for the overly sensitive shake detection bug in **Buffy** (`com.sonoho.buffy` and `buffy.html`)—where slight hand movement or screen taps cancel active modes (such as microphone recording or football) and immediately trigger shaking—along with the realistic 2D shake, tilt, and tumble physics model.

## 1. Root Cause Analysis

From the Android logcat (`com.sonoho.buffy`) and sensor handler behavior, four compounding issues cause slight movement to interrupt everything:

1. **Unfiltered Gravity & Low Threshold**: Raw accelerometer readings include `9.81 m/s²` of gravity. Without isolating linear acceleration, small wrist tilts or screen taps easily cross a low trigger threshold.
2. **Single-Sample Spike Triggering**: Firing shake on a single noisy sensor frame instead of requiring **2–3 deliberate acceleration peaks** within a `450–500 ms` window causes micro-vibrations to register as a full shake.
3. **No Touch-Debounce or Cooldown**: Tapping a UI button physically jolts the phone for `150–250 ms`. Without ignoring sensor spikes right after a touch—and without a `1.5–2.0 s` post-shake cooldown—button taps and residual hand motion continuously re-trigger shaking.
4. **No Active-Mode Priority Guard**: The sensor callback immediately interrupts active states (`AudioRecord` / voice listening, talking, or active gameplay), causing the `180–220 ms` microphone cutoffs observed in logcat.

## 2. Recommended Sensor Tuning Parameters

| Parameter | Recommended Value | Purpose |
| :--- | :--- | :--- |
| Sensor Type (Android) | `TYPE_LINEAR_ACCELERATION` | Hardware-fused acceleration with gravity already removed |
| High-Pass Filter `alpha` | `0.85` (fallback if raw accel) | Isolates sudden linear jerks from slow gravity/tilt |
| Shake Peak Threshold | `13.5 m/s²` (`~1.38g` linear) | Ignores normal handling, walking, and screen taps |
| Required Peak Count | `3` peaks (min `2`) | Ensures intentional back-and-forth shaking |
| Peak Time Window | `500 ms` | Peaks must happen close together to count as a shake |
| Minimum Peak Spacing | `90 ms` | Prevents one single bump from counting as multiple peaks |
| Post-Shake Cooldown | `1800 ms` | Stops immediate re-triggering as the hand settles |
| Touch-Ignore Window | `350 ms` after any touch | Prevents UI button taps from tripping the shake detector |
| Tilt Tumble Hold Time | `280 ms` above `45°` | Requires a real landscape tilt, not a brief wrist flick |

## 3. Android (Kotlin) Fix: Guarded Multi-Peak Shake Detector

Use `Sensor.TYPE_LINEAR_ACCELERATION` with a fallback high-pass filter on `Sensor.TYPE_ACCELEROMETER`, multi-peak counting, touch suppression, and an active-mode guard so voice recording and gameplay are never cut off by slight movement.

```kotlin
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.SystemClock
import kotlin.math.sqrt

class SafeShakeDetector(
    private val isProtectedModeActive: () -> Boolean, // true during mic listen/talk
    private val onConfirmedShake: (intensity: Float) -> Unit
) : SensorEventListener {

    companion object {
        private const val SHAKE_THRESHOLD_MS2 = 13.5f   // Linear acceleration (gravity removed)
        private const val REQUIRED_PEAKS = 3            // Deliberate shake = 3+ peaks
        private const val PEAK_WINDOW_MS = 500L         // Window for counting peaks
        private const val MIN_PEAK_GAP_MS = 90L         // Debounce single jolt
        private const val COOLDOWN_MS = 1800L           // Rest period after a shake
        private const val TOUCH_GUARD_MS = 350L         // Ignore jolts right after screen tap
        private const val GRAVITY_ALPHA = 0.85f         // Fallback low-pass filter factor
    }

    private val gravity = floatArrayOf(0f, 0f, 0f)
    private var peakCount = 0
    private var firstPeakTime = 0L
    private var lastPeakTime = 0L
    private var lastShakeTriggerTime = 0L
    private var lastTouchTime = 0L

    /** Call this from MainActivity.dispatchTouchEvent() on ACTION_DOWN / ACTION_UP */
    fun notifyUserTouch() {
        lastTouchTime = SystemClock.elapsedRealtime()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val now = SystemClock.elapsedRealtime()

        // 1. Hard guards: never interrupt voice recording, recent taps, or cooldown
        if (isProtectedModeActive()) return
        if (now - lastTouchTime < TOUCH_GUARD_MS) return
        if (now - lastShakeTriggerTime < COOLDOWN_MS) return

        // 2. Obtain gravity-free linear acceleration
        val lx: Float
        val ly: Float
        val lz: Float
        if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
            lx = event.values[0]
            ly = event.values[1]
            lz = event.values[2]
        } else {
            // Fallback high-pass filter when using TYPE_ACCELEROMETER
            gravity[0] = GRAVITY_ALPHA * gravity[0] + (1f - GRAVITY_ALPHA) * event.values[0]
            gravity[1] = GRAVITY_ALPHA * gravity[1] + (1f - GRAVITY_ALPHA) * event.values[1]
            gravity[2] = GRAVITY_ALPHA * gravity[2] + (1f - GRAVITY_ALPHA) * event.values[2]
            lx = event.values[0] - gravity[0]
            ly = event.values[1] - gravity[1]
            lz = event.values[2] - gravity[2]
        }

        val linearMag = sqrt(lx * lx + ly * ly + lz * lz)

        // 3. Reset peak counter if the window expired
        if (peakCount > 0 && now - firstPeakTime > PEAK_WINDOW_MS) {
            peakCount = 0
        }

        // 4. Count distinct acceleration peaks
        if (linearMag >= SHAKE_THRESHOLD_MS2 && now - lastPeakTime >= MIN_PEAK_GAP_MS) {
            if (peakCount == 0) firstPeakTime = now
            peakCount++
            lastPeakTime = now

            if (peakCount >= REQUIRED_PEAKS) {
                peakCount = 0
                lastShakeTriggerTime = now
                val normalizedIntensity = ((linearMag - SHAKE_THRESHOLD_MS2) / 14f).coerceIn(0.35f, 1.5f)
                onConfirmedShake(normalizedIntensity)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
```

### Additional Android Audio Fixes (From Logcat)

- **Prevent 180 ms `AudioRecord` cutoffs**: Ignore silence/VAD auto-stop for the first `700 ms` after `AudioRecord.start()`, wait for any UI tap sound to finish before starting capture, and guard `audioRecord.stop()` with a boolean `isRecording` flag so `stop()` is never called 3 times.
- **Allow background freeze**: Pause or release active `AudioTrack` / `AudioContext` instances in `onPause()` so Android's `PolicyMaker` does not hold `active audio` locks in the background.

## 4. Web / JavaScript Fix (`buffy.html` Sensor Engine)

In mobile WebViews and browsers, `deviceorientation` (`e.gamma`) suffers from gimbal noise when held flat, and `devicemotion` (`e.accelerationIncludingGravity`) spikes on taps. The hardened handler below separates **deliberate shake detection** from **sustained tilt detection** using a `280 ms` hold timer and touch/voice guards.

```javascript
const SHAKE_CFG = {
  threshold: 13.5,     // m/s^2 linear acceleration (gravity removed)
  requiredPeaks: 3,    // Number of distinct peaks needed
  windowMs: 500,       // Max span for peaks
  minPeakGapMs: 90,    // Debounce single bump
  cooldownMs: 1800,    // Rest time after shake
  touchGuardMs: 350,   // Ignore jolts right after pointerdown
  tiltHoldMs: 280,     // Must stay tilted >45 deg before tumbling
  tiltEnterDeg: 45,    // Landscape entry angle
  tiltExitDeg: 18      // Portrait return angle (hysteresis)
};

const shakeState = {
  gx: 0, gy: 9.81, gz: 0,
  peaks: 0,
  firstPeakMs: 0,
  lastPeakMs: 0,
  lastTriggerMs: 0,
  lastTouchMs: 0,
  pendingTilt: 'portrait',
  tiltSinceMs: 0
};

// Call on any pointerdown so UI taps never count as a shake
addEventListener('pointerdown', () => {
  shakeState.lastTouchMs = performance.now();
}, { passive: true });

function isProtectedMode() {
  return mode === 'listen' || mode === 'talk';
}

function handleSafeDeviceMotion(e) {
  const now = performance.now();
  if (isProtectedMode()) return;
  if (now - shakeState.lastTouchMs < SHAKE_CFG.touchGuardMs) return;
  if (now - shakeState.lastTriggerMs < SHAKE_CFG.cooldownMs) return;

  // Prefer hardware linear acceleration; fall back to high-pass filtered gravity removal
  let lx = 0, ly = 0, lz = 0;
  const lin = e.acceleration;
  const raw = e.accelerationIncludingGravity;

  if (lin && typeof lin.x === 'number' && (lin.x !== 0 || lin.y !== 0 || lin.z !== 0)) {
    lx = lin.x; ly = lin.y; lz = lin.z;
  } else if (raw && typeof raw.x === 'number') {
    const a = 0.85;
    shakeState.gx = a * shakeState.gx + (1 - a) * raw.x;
    shakeState.gy = a * shakeState.gy + (1 - a) * raw.y;
    shakeState.gz = a * shakeState.gz + (1 - a) * raw.z;
    lx = raw.x - shakeState.gx;
    ly = raw.y - shakeState.gy;
    lz = raw.z - shakeState.gz;
  } else {
    return;
  }

  const mag = Math.hypot(lx, ly, lz);

  if (shakeState.peaks > 0 && now - shakeState.firstPeakMs > SHAKE_CFG.windowMs) {
    shakeState.peaks = 0;
  }

  if (mag >= SHAKE_CFG.threshold && now - shakeState.lastPeakMs >= SHAKE_CFG.minPeakGapMs) {
    if (shakeState.peaks === 0) shakeState.firstPeakMs = now;
    shakeState.peaks++;
    shakeState.lastPeakMs = now;

    if (shakeState.peaks >= SHAKE_CFG.requiredPeaks) {
      shakeState.peaks = 0;
      shakeState.lastTriggerMs = now;
      const intensity = clamp((mag - SHAKE_CFG.threshold) / 14, 0.35, 1.5);
      const dir = lx >= 0 ? 1 : -1;
      applyShakeImpulse(dir, intensity);
    }
  }
}

function evaluateSafeTilt(deg) {
  const now = performance.now();
  if (isProtectedMode()) return;

  let candidate = sensorState;
  if (deg > SHAKE_CFG.tiltEnterDeg) candidate = 'land-right';
  else if (deg < -SHAKE_CFG.tiltEnterDeg) candidate = 'land-left';
  else if (Math.abs(deg) < SHAKE_CFG.tiltExitDeg) candidate = 'portrait';

  if (candidate !== shakeState.pendingTilt) {
    shakeState.pendingTilt = candidate;
    shakeState.tiltSinceMs = now;
  }

  // Only tumble if the phone stays genuinely tilted for tiltHoldMs
  if (
    candidate !== sensorState &&
    now - shakeState.tiltSinceMs >= SHAKE_CFG.tiltHoldMs &&
    now - shakeState.lastTriggerMs >= SHAKE_CFG.cooldownMs
  ) {
    const prev = sensorState;
    sensorState = candidate;
    shakeState.lastTriggerMs = now;
    const dir = candidate === 'land-right' ? 1 : candidate === 'land-left' ? -1 : (prev === 'land-right' ? -1 : 1);
    triggerOrientationTumble(dir, candidate !== 'portrait');
  }
}
```

## 5. Realistic Shake, Tilt & Tumble Physics

Once a **confirmed** shake or sustained tilt passes the guards above, the character and football respond with physically grounded motion rather than a rigid canned animation.

### A. Damped Harmonic Spring Model (Secondary Squash & Wobble)

All elastic character wobble (`rot`, `sx`, `sy`, `arms`) and ball deformation use a frame-rate-independent damped harmonic oscillator:

$$v_{t+\Delta t} = \bigl(v_t + k(x_{\text{target}} - x_t)\,\Delta t\bigr)\,e^{-d\,\Delta t}, \qquad x_{t+\Delta t} = x_t + v_{t+\Delta t}\,\Delta t$$

```javascript
function stepSpring(s, target, stiffness, damping, dt) {
  s.vel += (target - s.v) * stiffness * dt;
  s.vel *= Math.exp(-damping * dt);
  s.v += s.vel * dt;
  return s.v;
}
```

### B. Proportional Shake Impulse (Non-Destructive)

Instead of hard-resetting every active mode, a confirmed shake injects velocity and spring impulses scaled by `intensity` (`0.35` to `1.5`), so mild confirmed shakes give Buffy a playful jiggle while hard shakes send Buffy and the ball flying with bounce physics.

```javascript
function applyShakeImpulse(dir, intensity) {
  // Horizontal shove + vertical hop proportional to shake strength
  vxBuffy += dir * (180 + intensity * 240);
  if (y === 0) vy = -(180 + intensity * 260);

  // Elastic squash-and-stretch + rotational wobble
  SP.rot.vel += dir * (14 + intensity * 18);
  SP.sx.vel += 0.14 * intensity;
  SP.sy.vel -= 0.12 * intensity;

  // Transfer physical momentum to the football if active
  if (ball.active) {
    ball.vx += dir * (190 + intensity * 220);
    ball.vy -= 160 + intensity * 190;
    ball.av = (ball.vx / BR) * (1 + intensity * 0.35);
    ball.sq.vel -= 0.25 * intensity;
  }

  // Only enter full tumble on a strong shake (intensity > 1.05)
  if (intensity > 1.05 && mode !== 'tumble') {
    triggerOrientationTumble(dir, true);
  }
}
```

### C. Four-Phase Orientation Tumble Physics

When a sustained landscape tilt or heavy shake triggers `tumble`, Buffy moves through four physically timed phases:

| Phase | Duration / Condition | Physics Behavior |
| :--- | :--- | :--- |
| `delay` | `0.24 s` | Anticipation wobble (`Math.sin(tumbleT * 28) * 3`), leans `±8°` |
| `fall` | Until floor settle (`vy <= 90`) | Horizontal launch (`vxBuffy = dir * 330`), angular velocity (`tumbleAv = dir * 5.4 rad/s`, exponential drag `Math.exp(-1.4 * dt)`), wall restitution `0.48`, floor bounce `0.42` |
| `rest` | `0.42 s` | Smoothly settles onto side angle (`±1.38 rad ≈ ±79°`) |
| `recover` | `0.48 s` & grounded (`y === 0`) | Exponential righting spring (`tumbleAng *= Math.exp(-10 * dt)`) back to upright `0 rad` |

```javascript
// Core tumble integration inside the requestAnimationFrame loop
if (mode === 'tumble') {
  tumbleT += dt;

  if (tumblePhase === 'delay') {
    PT.rot = tumbleDir * 8 + Math.sin(tumbleT * 28) * 3;
    if (tumbleT >= 0.24) {
      tumblePhase = 'fall';
      tumbleT = 0;
      vxBuffy = tumbleDir * 330;
      tumbleAv = tumbleDir * 5.4;
    }
  } else if (tumblePhase === 'fall') {
    tumbleAng = clamp(tumbleAng + tumbleAv * dt, -1.52, 1.52);
    tumbleAv *= Math.exp(-1.4 * dt);

    // Wall bounce during tumble (restitution = 0.48)
    if (bxBuffy <= minBX && vxBuffy < 0) {
      bxBuffy = minBX;
      vxBuffy = Math.abs(vxBuffy) * 0.48;
      tumbleAv = -tumbleAv * 0.45;
    } else if (bxBuffy >= maxBX && vxBuffy > 0) {
      bxBuffy = maxBX;
      vxBuffy = -Math.abs(vxBuffy) * 0.48;
      tumbleAv = -tumbleAv * 0.45;
    }
  } else if (tumblePhase === 'rest') {
    const targetSide = tumbleDir * 1.38;
    tumbleAng += (targetSide - tumbleAng) * Math.min(1, dt * 8);
    if (tumbleT >= 0.42) {
      tumblePhase = 'recover';
      tumbleT = 0;
    }
  } else if (tumblePhase === 'recover') {
    tumbleAng *= Math.exp(-10 * dt);
    if (tumbleT >= 0.48 && y === 0) {
      tumbleAng = 0;
      tumbleAv = 0;
      mode = prevMode || 'idle';
    }
  }
}
```

## 6. Drag-Up & Drop-Height Physics (Safe Low Drop vs. High-Fall Hurt)

When the user grabs Buffy, lifts him up, and releases him, landing damage should depend on **real landing impact velocity** ($v_{\text{impact}}$) and **drop height** ($h = y_{\text{floor}} - y_{\text{release}}$)—not just a fixed flag:

$$v_{\text{impact}} = \sqrt{v_{y0}^2 + 2\,g\,h}$$

- **Low drop** (small height / low impact speed): Soft cushioned landing, gentle squash, no hurt reaction.
- **Medium drop**: Deeper squash + small elastic bounce, surprised expression, still not hurt.
- **High drop** (dropped from near the top of the screen or thrown downward fast): Heavy impact squash, floor rebound, hurt/dizzy expression (`😣` / `💫`), thud sound, and brief recovery timer.

### Drop-Impact Threshold Table

| Landing Tier | Drop Height (% of Stage) | Impact Speed (`vy`) | Reaction |
| :--- | :--- | :--- | :--- |
| **Safe / Soft** | `< 35%` | `< 680 px/s` | Gentle cushion squash, stays happy/idle |
| **Medium Bump** | `35% – 60%` | `680 – 1050 px/s` | Deeper squash, tiny rebound (`0.22`), surprised blink |
| **High Fall (Hurt!)** | `> 60%` | `>= 1050 px/s` | Heavy squash, bounce (`0.38`), hurt/dizzy face, `💫` stars, thud SFX, `1.1 s` recovery |

### JavaScript Implementation (Drop Height + Impact Velocity)

```javascript
const DROP_CFG = {
  gravity: 1450,           // px/s^2 downward acceleration
  safeSpeed: 680,          // Below this -> completely safe soft landing
  hurtSpeed: 1050,         // At/above this -> Buffy gets hurt!
  hurtHeightRatio: 0.58,   // Fallback ratio if dropped gently from >58% height
  hurtDuration: 1.15       // Seconds to stay in hurt/dizzy state
};

let dropPeakY = 0;         // Highest point reached before landing (smaller Y = higher)
let hurtTimer = 0;

function onBuffyRelease(currentY, releaseVy) {
  isDraggingBuffy = false;
  y = currentY;
  vy = releaseVy;          // Preserves downward/upward throw velocity
  dropPeakY = currentY;    // Track highest altitude during fall
}

function stepBuffyDropPhysics(dt, floorY, stageHeight) {
  if (isDraggingBuffy) {
    dropPeakY = Math.min(dropPeakY, y);
    return;
  }

  // Track apex if tossed slightly upward before falling
  if (y < dropPeakY) dropPeakY = y;

  // Integrate gravity
  vy += DROP_CFG.gravity * dt;
  y += vy * dt;

  // Floor impact check
  if (y >= floorY) {
    y = floorY;
    const impactSpeed = Math.abs(vy);
    const fallHeight = Math.max(0, floorY - dropPeakY);
    const heightRatio = fallHeight / Math.max(1, stageHeight);

    if (impactSpeed >= DROP_CFG.hurtSpeed || heightRatio >= DROP_CFG.hurtHeightRatio) {
      // HIGH DROP -> HURT!
      const severity = clamp((impactSpeed - DROP_CFG.hurtSpeed) / 600 + 0.5, 0.5, 1.4);
      vy = -impactSpeed * 0.36;           // Elastic rebound
      SP.sx.vel += 0.32 * severity;       // Heavy horizontal squash
      SP.sy.vel -= 0.30 * severity;
      triggerHurtState(severity);
    } else if (impactSpeed >= DROP_CFG.safeSpeed) {
      // MEDIUM DROP -> Firm bounce, not hurt
      vy = -impactSpeed * 0.20;
      SP.sx.vel += 0.16;
      SP.sy.vel -= 0.15;
      bounceSnd(impactSpeed * 0.8);
    } else {
      // LOW DROP -> Soft cushioned landing, zero hurt
      vy = 0;
      SP.sx.vel += clamp(impactSpeed / 4500, 0.03, 0.10);
      SP.sy.vel -= clamp(impactSpeed / 4800, 0.03, 0.09);
    }

    dropPeakY = floorY;
  }
}

function triggerHurtState(severity) {
  mode = 'hurt';
  hurtTimer = DROP_CFG.hurtDuration;
  bounceSnd(900 * severity);              // Heavy impact thud
  pop('💫', 3, 46);
  say('উফ! ব্যথা পেলাম! 😣', 2000);
}
```

### Android (Kotlin) Equivalent

```kotlin
data class DropPhysicsConfig(
    val gravityPxPerSec2: Float = 2600f,
    val safeImpactSpeed: Float = 1100f,
    val hurtImpactSpeed: Float = 1850f,
    val hurtHeightRatio: Float = 0.58f
)

enum class LandingResult { SOFT_SAFE, MEDIUM_BUMP, HARD_HURT }

fun evaluateLanding(
    impactSpeedPx: Float,
    dropHeightPx: Float,
    screenHeightPx: Float,
    cfg: DropPhysicsConfig = DropPhysicsConfig()
): LandingResult {
    val heightRatio = dropHeightPx / screenHeightPx.coerceAtLeast(1f)
    return when {
        impactSpeedPx >= cfg.hurtImpactSpeed || heightRatio >= cfg.hurtHeightRatio -> LandingResult.HARD_HURT
        impactSpeedPx >= cfg.safeImpactSpeed -> LandingResult.MEDIUM_BUMP
        else -> LandingResult.SOFT_SAFE
    }
}
```
