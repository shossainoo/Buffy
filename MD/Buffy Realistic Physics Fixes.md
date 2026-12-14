# Buffy Realistic Physics & Bug-Fix Implementation Guide

This guide provides verified, copy-ready **JavaScript** and **Android (Kotlin)** fixes for Buffy's drop-height hurt logic, visual weight and squash/stretch deformation, corner-pin audio spam, Dual-mode character separation, and decoupled ball scaling.

## 1. Issue & Fix Summary

| Bug / Behavior | Root Cause | Fix Included |
| :--- | :--- | :--- |
| Hurt (`X X`) triggers on normal jumps & low drops | Fixed low pixel threshold; no distinction between normal jump vs. user drag-drop | `wasDragged` guard + release-apex height ratio & velocity ratio check |
| Rigid, weightless drag & sudden flat fall | No drag pendulum tilt, no mid-air velocity stretch, no floor altitude shadow | Velocity pendulum tilt + air stretch + spring squash + dynamic shadow |
| Corner-pin jitter & rapid repeating impact sound | Ball pinned between wall and Buffy; no sound cooldown or minimum impact gate | Corner-escape inward lofted kick + `95 ms` audio cooldown + `SoundPool` |
| Dual-mode Buffys stacking/overlapping | Missing positional depenetration between Buffy 1 and Buffy 2 | Symmetric horizontal separation + sign-safe elastic impulse + wall clamp |
| Ball shrinks to a dot when Buffy size is `40–50px` | Ball radius coupled to Buffy scale instead of independent stage scale | Decoupled `ballRadius` and size-normalized collision/kick constants |

## 2. Fix 1 — Scale-Independent Drop-Height & Hurt Logic

Normal jumps and football collisions must **never** trigger the `"ধপাস! পড়ে গেলাম 😵"` (`X X`) hurt state. Only a deliberate **user drag-and-drop** released from high up (`>= 58%` of stage height) or thrown downward fast (`>= 1.55×` normal jump speed) should hurt Buffy.

Set `dropPeakY` on **release** (not during drag), then track the highest free-fall apex while airborne. That way, if the user lifts Buffy high and gently lowers him back near the floor before letting go, he lands softly without getting hurt.

### JavaScript

```javascript
const FALL_CFG = {
  gravity: 1450,
  normalJumpV: 760,
  hurtHeightRatio: 0.58,   // Must fall from >= 58% of stage height
  hurtSpeedMult: 1.55,     // Or thrown down faster than 1.55x normal jump speed
  mediumHeightRatio: 0.30, // Soft bump without hurt
  hurtDuration: 1.15
};

let isDragging = false;
let wasDragged = false;
let dropPeakY = 0;

function onDragStart() {
  isDragging = true;
  wasDragged = true;
}

function onDragRelease(curY, releaseVx, releaseVy) {
  isDragging = false;
  y = curY;
  dropPeakY = curY; // Start measuring fall height from actual release point
  vxBuffy = clamp(releaseVx, -950, 950);
  vy = clamp(releaseVy, -900, 1200);
}

// Call every frame while airborne (!isDragging) to capture upward-toss apex
function trackAirborneApex(curY) {
  if (!isDragging && curY < dropPeakY) {
    dropPeakY = curY; // Smaller Y = higher on screen
  }
}

function onGroundLanding(impactSpeed, floorY, stageHeight) {
  const fallHeight = Math.max(0, floorY - dropPeakY);
  const heightRatio = fallHeight / Math.max(1, stageHeight);
  const hurtSpeed = FALL_CFG.normalJumpV * FALL_CFG.hurtSpeedMult;

  if (wasDragged && (heightRatio >= FALL_CFG.hurtHeightRatio || impactSpeed >= hurtSpeed)) {
    // HIGH DROP -> HURT (X X) with elastic rebound & squash
    const severity = clamp(heightRatio + Math.max(0, impactSpeed - hurtSpeed) / 900, 0.6, 1.4);
    vy = -impactSpeed * 0.34;
    SP.sx.vel += 0.34 * severity;
    SP.sy.vel -= 0.30 * severity;
    SP.rot.vel += (vxBuffy >= 0 ? 1 : -1) * 18 * severity;
    triggerHurtState(severity);
  } else if (wasDragged && heightRatio >= FALL_CFG.mediumHeightRatio) {
    // MEDIUM DROP -> Firm cushion bounce, NOT hurt
    vy = -impactSpeed * 0.18;
    SP.sx.vel += 0.18;
    SP.sy.vel -= 0.16;
    playBounceSafe(impactSpeed * 0.7);
  } else {
    // LOW DROP or NORMAL JUMP -> Soft cushioned landing, zero hurt
    vy = 0;
    SP.sx.vel += clamp(impactSpeed / 4800, 0.04, 0.12);
    SP.sy.vel -= clamp(impactSpeed / 5000, 0.04, 0.11);
  }

  wasDragged = false;
  dropPeakY = floorY;
}
```

### Android (Kotlin)

```kotlin
enum class DropOutcome { SOFT_LANDING, MEDIUM_BOUNCE, HARD_HURT }

fun classifyLanding(
    wasDragged: Boolean,
    releaseApexY: Float,
    floorY: Float,
    stageHeightPx: Float,
    impactSpeedPxPerSec: Float,
    normalJumpSpeedPxPerSec: Float
): DropOutcome {
    if (!wasDragged) return DropOutcome.SOFT_LANDING

    val dropHeightPx = (floorY - releaseApexY).coerceAtLeast(0f)
    val heightRatio = dropHeightPx / stageHeightPx.coerceAtLeast(1f)
    val hurtSpeed = normalJumpSpeedPxPerSec * 1.55f

    return when {
        heightRatio >= 0.58f || impactSpeedPxPerSec >= hurtSpeed -> DropOutcome.HARD_HURT
        heightRatio >= 0.30f -> DropOutcome.MEDIUM_BOUNCE
        else -> DropOutcome.SOFT_LANDING
    }
}
```

## 3. Fix 2 — Weight & Visual Realism (Pendulum Tilt, Air Stretch & Floor Shadow)

Couple visual deformation directly to physical velocity and altitude so dragging and falling feel weighted and elastic:

1. **Drag Pendulum Tilt**: Moving the pointer horizontally swings Buffy's body smoothly like a plush toy held from the top.
2. **Airborne Stretch**: Falling fast stretches vertically (`sy > 1`, `sx < 1`); landing snaps into horizontal squash (`sx > 1`, `sy < 1`).
3. **Dynamic Floor Shadow**: Always anchored to `floorY`, shrinking and fading smoothly as altitude increases so the eye perceives true height and weight.

### JavaScript

```javascript
function updateVisualRealism(dt, floorY, stageHeight) {
  let targetRot = 0;
  let targetSx = 1;
  let targetSy = 1;

  if (isDragging) {
    // Pendulum swing proportional to horizontal drag speed
    targetRot = clamp(dragVx * 0.035, -24, 24);
    targetSx = 0.96;
    targetSy = 1.05;
  } else if (y < floorY - 2) {
    // Mid-air velocity stretch (volume-preserving)
    const speedFactor = clamp(Math.abs(vy) / 1400, 0, 0.22);
    targetSy = 1 + speedFactor;
    targetSx = 1 / targetSy;
    targetRot = clamp(vxBuffy * 0.025, -18, 18);
  }

  // Smooth spring follow
  const rot = stepSpring(SP.rot, targetRot, 260, 16, dt);
  const sx = clamp(stepSpring(SP.sx, targetSx, 300, 18, dt), 0.72, 1.35);
  const sy = clamp(stepSpring(SP.sy, targetSy, 300, 18, dt), 0.68, 1.30);

  // Altitude-linked floor shadow
  const altitude = Math.max(0, floorY - y);
  const shadowScale = clamp(1 - altitude / (stageHeight * 0.75), 0.22, 1.0);
  const shadowAlpha = clamp(0.45 * shadowScale, 0.08, 0.45);

  return { rot, sx, sy, shadowScale, shadowAlpha };
}
```

### Android (Kotlin)

```kotlin
data class VisualDeformation(
    val rotDeg: Float,
    val sx: Float,
    val sy: Float,
    val shadowScale: Float,
    val shadowAlpha: Float
)

fun computeVisualDeformation(
    isDragging: Boolean,
    dragVx: Float,
    vx: Float,
    vy: Float,
    y: Float,
    floorY: Float,
    stageHeight: Float
): VisualDeformation {
    val rot: Float
    val sx: Float
    val sy: Float

    when {
        isDragging -> {
            rot = (dragVx * 0.035f).coerceIn(-24f, 24f)
            sx = 0.96f
            sy = 1.05f
        }
        y < floorY - 2f -> {
            val stretch = (kotlin.math.abs(vy) / 1400f).coerceIn(0f, 0.22f)
            sy = 1f + stretch
            sx = 1f / sy
            rot = (vx * 0.025f).coerceIn(-18f, 18f)
        }
        else -> {
            rot = 0f; sx = 1f; sy = 1f
        }
    }

    val altitude = (floorY - y).coerceAtLeast(0f)
    val shadowScale = (1f - altitude / (stageHeight * 0.75f).coerceAtLeast(1f)).coerceIn(0.22f, 1f)
    val shadowAlpha = (0.45f * shadowScale).coerceIn(0.08f, 0.45f)
    return VisualDeformation(rot, sx, sy, shadowScale, shadowAlpha)
}
```

## 4. Fix 3 — Corner-Escape Kick & Audio Cooldown (Stops Rapid Sound Spam)

When the ball gets pinned against a side wall between characters, repeated micro-collisions trigger rapid audio spam. Adding an inward lofted corner-escape kick and a `95 ms` audio cooldown eliminates both jitter and excessive `AudioTrack` churn.

### JavaScript

```javascript
let lastBounceSndMs = 0;
let lastKickSndMs = 0;

function playBounceSafe(impactSpeed) {
  const now = performance.now();
  // Gate quiet micro-jitters and enforce 95ms cooldown
  if (impactSpeed < 95 || now - lastBounceSndMs < 95) return;
  lastBounceSndMs = now;
  bounceSnd(impactSpeed);
}

function playKickSafe(power) {
  const now = performance.now();
  if (now - lastKickSndMs < 110) return;
  lastKickSndMs = now;
  kickSnd(power);
}

// Corner-escape rule inside Buffy <-> Ball kick handler
function computeSafeKick(ball, buffyX, bounds, rawPow, ballRadius) {
  const cornerMargin = Math.max(76, ballRadius * 3.5);
  let kickDir = ball.x >= buffyX ? 1 : -1;
  let inCorner = false;

  if (ball.x < bounds.left + cornerMargin) {
    kickDir = 1; // Always clear inward to the right
    inCorner = true;
  } else if (ball.x > bounds.right - cornerMargin) {
    kickDir = -1; // Always clear inward to the left
    inCorner = true;
  }

  ball.vx = kickDir * (inCorner ? 340 + rawPow * 180 : 145 + rawPow * 275);
  ball.vy = inCorner ? -Math.max(420, 340 + rawPow * 160) : -(240 + rawPow * 240);
  ball.av = (ball.vx / Math.max(1, ballRadius)) * (1 + rawPow * 0.4);
  ball.cd = inCorner ? 0.32 : 0.22; // Longer cooldown prevents immediate re-pin
  playKickSafe(rawPow);
}
```

### Android (Kotlin) — `SoundPool` + Cooldown

Replace per-impact `AudioTrack` creation with a single `SoundPool` instance and a `95 ms` throttle:

```kotlin
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock

class ThrottledSfxPlayer {
    val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private var lastBounceMs = 0L
    private var lastKickMs = 0L

    fun playBounce(soundId: Int, impactSpeed: Float) {
        val now = SystemClock.elapsedRealtime()
        if (impactSpeed < 120f || now - lastBounceMs < 95L) return
        lastBounceMs = now
        val vol = (impactSpeed / 1400f).coerceIn(0.15f, 1.0f)
        soundPool.play(soundId, vol, vol, 1, 0, 1.0f)
    }

    fun playKick(soundId: Int, power: Float) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastKickMs < 110L) return
        lastKickMs = now
        val vol = power.coerceIn(0.25f, 1.0f)
        val pitch = (0.9f + power * 0.25f).coerceIn(0.85f, 1.3f)
        soundPool.play(soundId, vol, vol, 1, 0, pitch)
    }

    fun release() = soundPool.release()
}
```

## 5. Fix 4 — Dual-Mode Character Separation (No Stacking / Overlapping)

Run symmetric horizontal separation with a sign-safe normal velocity (`vn = (b2.vx - b1.vx) * dir`) and wall clamping every frame so two characters bounce cleanly off each other's sides without stacking or pushing past the viewport walls.

### JavaScript

```javascript
function resolveDualBuffyCollision(b1, b2, buffyHalfW, buffyHalfH, bounds) {
  const dx = b2.x - b1.x;
  const dy = b2.y - b1.y;
  const minDistX = buffyHalfW * 1.85;
  const minDistY = buffyHalfH * 1.75;

  const overlapX = minDistX - Math.abs(dx);
  const overlapY = minDistY - Math.abs(dy);

  if (overlapX > 0 && overlapY > 0) {
    // Push apart along X so one never sits on top of the other
    const dir = dx >= 0 ? 1 : -1;
    const push = overlapX * 0.52;
    b1.x = clamp(b1.x - dir * push, bounds.left + buffyHalfW, bounds.right - buffyHalfW);
    b2.x = clamp(b2.x + dir * push, bounds.left + buffyHalfW, bounds.right - buffyHalfW);

    // Sign-safe elastic momentum exchange along normal `dir`
    const vn = (b2.vx - b1.vx) * dir;
    if (vn < 0) {
      const restitution = 0.72;
      const j = -(1 + restitution) * vn * 0.5;
      b1.vx -= dir * j;
      b2.vx += dir * j;
      playBounceSafe(Math.abs(vn));
    }
  }
}
```

### Android (Kotlin)

```kotlin
fun resolveDualBuffyCollision(
    b1: BuffyBody,
    b2: BuffyBody,
    buffyHalfW: Float,
    buffyHalfH: Float,
    leftWall: Float,
    rightWall: Float,
    onBump: (Float) -> Unit
) {
    val dx = b2.x - b1.x
    val dy = b2.y - b1.y
    val overlapX = buffyHalfW * 1.85f - kotlin.math.abs(dx)
    val overlapY = buffyHalfH * 1.75f - kotlin.math.abs(dy)

    if (overlapX > 0f && overlapY > 0f) {
        val dir = if (dx >= 0f) 1f else -1f
        val push = overlapX * 0.52f
        b1.x = (b1.x - dir * push).coerceIn(leftWall + buffyHalfW, rightWall - buffyHalfW)
        b2.x = (b2.x + dir * push).coerceIn(leftWall + buffyHalfW, rightWall - buffyHalfW)

        val vn = (b2.vx - b1.vx) * dir
        if (vn < 0f) {
            val j = -(1f + 0.72f) * vn * 0.5f
            b1.vx -= dir * j
            b2.vx += dir * j
            onBump(kotlin.math.abs(vn))
        }
    }
}
```

## 6. Fix 5 — Decoupled Ball Size Scaling

Compute the ball's visual and physical radius independently from Buffy's size slider so shrinking Buffy to `40–50px` never shrinks the football into a dot.

### JavaScript

```javascript
// Independent stage-space radius (never multiply by buffyScale)
const BASE_BALL_RADIUS = 19; // Fixed base radius in stage coordinates
const ballRadius = BASE_BALL_RADIUS * clamp(ballSizePercent / 100, 0.6, 1.7);
const ballFloorY = STAGE_FLOOR_Y - ballRadius;

// Scale Buffy's hitbox directly from current Buffy size
const buffyHalfW = (buffySizePx * 0.5) * 0.88;
const buffyHalfH = (buffySizePx * 0.5) * 0.92;
```

### Android (Kotlin)

```kotlin
// Keep ball radius independent of Buffy's dp/px size slider
val baseBallRadiusPx = 19f * density
val ballRadiusPx = baseBallRadiusPx * (ballSizePercent / 100f).coerceIn(0.6f, 1.7f)
val ballFloorY = stageFloorY - ballRadiusPx

val buffyHalfW = (buffySizePx * 0.5f) * 0.88f
val buffyHalfH = (buffySizePx * 0.5f) * 0.92f
```
