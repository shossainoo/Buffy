# Realistic 2D Football Physics Guide

This guide documents the lightweight, zero-dependency 2D rigid-body football physics engine built for the Buffy interactive SVG web app. Every constant, formula, and code snippet below matches the production implementation in `buffy.html`.

## Architecture Overview

Rather than relying on an external physics library, the ball simulation runs inside the main `requestAnimationFrame` loop using a clamped delta time (`dt = Math.min(0.033, (now - last) / 1000)`). The engine combines six core mechanisms:

- **Continuous air integration** with gravity, exponential air drag, spin-driven Magnus curve, and optional gyroscope tilt acceleration.
- **Coefficient-of-restitution bounces** against the floor, ceiling, and viewport walls, transitioning smoothly into exponential rolling friction and no-slip angular velocity.
- **Damped harmonic spring squash** that compresses the ball proportionally to impact speed or hold-to-charge duration.
- **Box-vs-circle character collision** with positional depenetration, elastic normal impulse, momentum-based kick/header scaling, and Newton's third-law recoil.
- **Direct touch and pointer physics** supporting both velocity-tracked swipe flicks and press-and-hold charged shots.
- **Decoupled SVG rendering** where only the inner seam layer rotates while the outer sphere highlight stays fixed and the floor shadow scales with altitude.

## Physics Constants & Tuning Reference

| Parameter | Value / Range | Role |
| :--- | :--- | :--- |
| `BALL_G` | `1260` px/s² | Downward gravitational acceleration |
| `BASE_BR` | `19` px | Base SVG ball radius at `100%` scale |
| `ballScale` | `0.6` – `1.7` (default `1.0`) | User-configurable size multiplier |
| `BR` | `BASE_BR * ballScale` | Live collision radius synced to ball size |
| `BALL_FLOOR` | `224 - BR` | Dynamic floor contact Y-coordinate |
| Air drag (`vx`, `vy`, `av`) | `-0.18`, `-0.08`, `-0.35` | Exponential decay rates per second in flight |
| Floor restitution | `0.72` (threshold `vy > 55`) | Vertical bounce energy retention on floor impact |
| Floor rolling drag | `Math.exp(-1.7 * dt)` | Horizontal ground deceleration when rolling |
| Wall / ceiling restitution | `0.76` / `0.62` | Energy retention on side walls and top boundary |
| Character bounce (`rest`) | `0.74` | Elastic normal bounce off Buffy's body box |
| Spring squash (`k`, `d`) | `320`, `18` (clamped `±0.22`) | Stiffness and damping for impact deformation |

## 1. Constants, Dynamic Scaling & State Object

All ball physics properties live in a single mutable state object. When the user adjusts the ball size slider in Settings, `BR` and `BALL_FLOOR` recalculate immediately so collisions, rolling spin, and floor contact stay accurate at every scale.

```javascript
const BALL_G = 1260;
const BASE_BR = 19;

let ballScale = 1;
let BR = BASE_BR * ballScale;
let BALL_FLOOR = 224 - BR;

const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);

// Damped harmonic spring helper (shared with character secondary motion)
function K(v) {
  return { v: v, vel: 0 };
}

function stepS(s, target, k, d, dt) {
  s.vel += (target - s.v) * k * dt;
  s.vel *= Math.exp(-d * dt);
  s.v += s.vel * dt;
  return s.v;
}

// 2D rigid-body football state
const ball = {
  active: false,
  x: 120,
  y: 20,
  vx: 0,
  vy: 0,
  ang: 0,      // rotation angle in radians
  av: 0,       // angular velocity in rad/s
  cd: 0,       // kick cooldown timer (s)
  autoT: 0,
  passReady: false,
  lastKicker: 0,
  sq: K(0),    // elastic squash spring state
  drag: null   // active pointer drag/flick state
};
```

## 2. Air Integration, Magnus Curve & Gyroscope Tilt

While the ball is not being held by a pointer (`!ball.drag`), each frame applies gyroscope tilt (when active), aerodynamic Magnus forces from real spin in mid-air, gravity, and frame-rate-independent exponential damping (`Math.exp(-rate * dt)`).

```javascript
if (ball.cd > 0) ball.cd = Math.max(0, ball.cd - dt);

if (!ball.drag) {
  // Optional device-tilt horizontal acceleration
  if (sensorLive && Math.abs(sensorTiltNorm) > 0.18) {
    ball.vx += sensorTiltNorm * 340 * dt;
  }

  // Subtle Magnus effect from real ball spin while airborne
  if (ball.y < BALL_FLOOR - 2) {
    ball.vy += clamp(ball.av * ball.vx * 0.00022, -220, 220) * dt;
    ball.vx -= clamp(ball.av * ball.vy * 0.00014, -160, 160) * dt;
  }

  // Gravity and exponential air / spin drag
  ball.vy += BALL_G * dt;
  ball.vx *= Math.exp(-0.18 * dt);
  ball.vy *= Math.exp(-0.08 * dt);
  ball.av *= Math.exp(-0.35 * dt);

  // Position and angle integration
  ball.x += ball.vx * dt;
  ball.y += ball.vy * dt;
  ball.ang += ball.av * dt;
}
```

## 3. Floor, Ceiling & Wall Collisions with No-Slip Rolling

When the ball hits the floor faster than `55` px/s, it rebounds using a restitution coefficient of `0.72`, loses `7%` horizontal speed, plays a speed-scaled bounce sound, and receives a positive squash impulse. Once vertical speed drops below the threshold, the ball settles into pure rolling with exponential ground friction (`-1.7`) and no-slip angular velocity ($\omega = v_x / R$).

```javascript
// Floor collision with restitution, impact squash & rolling friction
const floorY = BALL_FLOOR;
if (ball.y >= floorY) {
  ball.y = floorY;
  if (ball.vy > 55) {
    const imp = ball.vy;
    bounceSnd(imp);
    ball.sq.vel += clamp(imp / 900, 0.06, 0.55);
    ball.vy = -imp * 0.72;
    ball.vx *= 0.93;
    ball.av = ball.vx / BR;
  } else {
    ball.vy = 0;
    ball.vx *= Math.exp(-1.7 * dt);
    ball.av = ball.vx / BR;
  }
}

// Top ceiling collision
const ceilY = B.top + BR + 2;
if (ball.y <= ceilY) {
  ball.y = ceilY;
  if (ball.vy < 0) {
    const imp = Math.abs(ball.vy);
    bounceSnd(imp);
    ball.sq.vel += clamp(imp / 950, 0.05, 0.45);
    ball.vy = imp * 0.62;
    ball.av *= 0.82;
  }
}

// Left & right wall collisions
const wallL = B.left + BR + 2;
const wallR = B.right - BR - 2;
if (ball.x <= wallL) {
  ball.x = wallL;
  if (ball.vx < 0) {
    const imp = Math.abs(ball.vx);
    bounceSnd(imp);
    ball.sq.vel -= clamp(imp / 950, 0.05, 0.45);
    ball.vx = imp * 0.76;
    ball.av = ball.vx / BR;
  }
} else if (ball.x >= wallR) {
  ball.x = wallR;
  if (ball.vx > 0) {
    const imp = Math.abs(ball.vx);
    bounceSnd(imp);
    ball.sq.vel -= clamp(imp / 950, 0.05, 0.45);
    ball.vx = -imp * 0.76;
    ball.av = ball.vx / BR;
  }
}
```

## 4. Character-to-Ball Collision, Momentum Kicking & Recoil

Buffy's body is modeled as an axis-aligned rounded box (`halfW = 68`, `halfH = 74`) tested against the football's circle (`BR`). The closest point on the box yields the exact surface normal `(nx, ny)`.

1. **Positional separation** pushes the ball out by `pen = BR - dist + 0.5` so it never tunnels into the character.
2. **Elastic normal impulse** reflects incoming relative velocity `vn` with `rest = 0.74`.
3. **Hard vs. soft kick power (`rawPow`)** combines approach speed (`vxBuffy`), sprint boost (`boost1T > 0`), and incoming impact speed (`Math.abs(vn)`). Slow contacts (`rawPow < 0.58`) produce a gentle low dribble; fast approaches unleash a lofted power shot with extra topspin.
4. **Newton's third-law recoil** subtracts `kickDir * (22 + rawPow * 48)` from Buffy's horizontal velocity so every kick has physical weight.

```javascript
const cx = 120 + bxBuffy;
const cy = 134 + y;
const halfW = 68, halfH = 74;

// Closest point on Buffy's body box
const qx = clamp(ball.x, cx - halfW, cx + halfW);
const qy = clamp(ball.y, cy - halfH, cy + halfH);
const dx = ball.x - qx;
const dy = ball.y - qy;
const distSq = dx * dx + dy * dy;

if (distSq < BR * BR) {
  const dist = Math.sqrt(distSq);
  let nx = 0, ny = -1;
  if (dist > 0.001) {
    nx = dx / dist;
    ny = dy / dist;
  } else {
    nx = ball.x >= cx ? 1 : -1;
    ny = -0.6;
    const m = Math.hypot(nx, ny);
    nx /= m;
    ny /= m;
  }

  // Positional separation
  const pen = BR - dist + 0.5;
  ball.x += nx * pen;
  ball.y += ny * pen;

  // Relative velocity along collision normal
  const rvx = ball.vx - vxBuffy;
  const rvy = ball.vy - vy;
  const vn = rvx * nx + rvy * ny;

  if (vn < 0) {
    const rest = 0.74;
    ball.vx -= (1 + rest) * vn * nx;
    ball.vy -= (1 + rest) * vn * ny;
  }

  // Active kick or header when awake and off cooldown
  if (mode !== 'sleep' && ball.cd <= 0) {
    ball.cd = 0.22;
    if (ball.active) {
      const isHeader = ny < -0.45 || ball.y < cy - 15;
      let kickDir = ball.x >= cx ? 1 : -1;
      if (ball.x < B.left + 72) kickDir = 1;
      else if (ball.x > B.right - 72) kickDir = -1;

      const runSpd = Math.abs(vxBuffy);
      const rawPow = clamp(
        0.36 + (runSpd / 360) * 0.72 + (boost1T > 0 ? 0.32 : 0) + (Math.abs(vn) / 700) * 0.22,
        0.34,
        1.38
      );

      if (isHeader) {
        const jumpPow = clamp(0.45 + Math.abs(vy) / 700 + runSpd / 600, 0.45, 1.25);
        ball.vy = Math.min(ball.vy, -(280 + jumpPow * 240));
        ball.vx += kickDir * (85 + jumpPow * 135) + vxBuffy * 0.4;
        ball.av = (ball.vx / BR) * (0.9 + jumpPow * 0.35);
        ball.sq.vel += jumpPow * 0.36;
        SP.sy.vel -= 0.12 * jumpPow;
        SP.sx.vel += 0.11 * jumpPow;
        kickSnd(jumpPow * 0.85);
      } else {
        // Soft dribble when slow, powerful lofted shot when sprinting
        const isSoft = rawPow < 0.58;
        ball.vx = kickDir * (145 + rawPow * 275) + vxBuffy * 0.35;
        ball.vy = Math.min(ball.vy, -(isSoft ? 210 + rawPow * 170 : 320 + rawPow * 245));
        ball.av = (ball.vx / BR) * (1 + rawPow * 0.45);
        ball.sq.vel -= rawPow * 0.42;
        ball.lastKicker = 1;

        // Newton's 3rd-law recoil proportional to kick power
        vxBuffy -= kickDir * (22 + rawPow * 48);
        SP.sx.vel += 0.11 * rawPow;
        SP.sy.vel -= 0.1 * rawPow;
        kickT = 0.16 + rawPow * 0.1;
        kickSide = kickDir;
        kickPow = rawPow;
        kickSnd(rawPow);
      }
    } else if (Math.abs(vn) > 60) {
      bounceSnd(Math.abs(vn));
      SP.sx.vel += 0.08;
      SP.sy.vel -= 0.08;
    }
  }
}
```

## 5. Interactive Swipe-Flick & Hold-to-Charge Controls

Users can grab, flick, tap, or press-and-hold the football directly. Pointer coordinates are converted into SVG space via `svg.getScreenCTM()`, and drag velocity is smoothed with an exponential moving average (`0.45 * prev + 0.55 * inst`) to eliminate single-frame touch jitter.

- **Swipe-flick** (`d.moved && flickSpd > 45`): Launches the ball at `72%` of swipe velocity (clamped to realistic max speeds) with matching spin.
- **Tap vs. press-and-hold**: Computes `pow = clamp(0.42 + holdSec * 1.55, 0.42, 1.42)` so a quick tap produces a soft pass while holding charges a high-power shot.

```javascript
function clientToSvg(cx, cy) {
  try {
    const ctm = svg.getScreenCTM();
    if (ctm && ctm.a && ctm.d) {
      return { x: (cx - ctm.e) / ctm.a, y: (cy - ctm.f) / ctm.d };
    }
  } catch (e) {}
  return { x: ball.x, y: ball.y };
}

ballG.addEventListener('pointerdown', (e) => {
  e.stopPropagation();
  unlockAudio();
  touchActivity();
  if (mode === 'sleep') wake();

  const pt = clientToSvg(e.clientX, e.clientY);
  const now = performance.now();
  ball.drag = {
    id: e.pointerId,
    x0: pt.x, y0: pt.y,
    lx: pt.x, ly: pt.y,
    lt: now, t0: now,
    vx: 0, vy: 0,
    moved: false
  };
  ball.vx *= 0.25;
  ball.vy *= 0.25;
  try { ballG.setPointerCapture(e.pointerId); } catch (err) {}
});

ballG.addEventListener('pointermove', (e) => {
  if (!ball.drag || ball.drag.id !== e.pointerId) return;
  const pt = clientToSvg(e.clientX, e.clientY);
  const now = performance.now();
  const dtS = Math.max(0.008, (now - ball.drag.lt) / 1000);

  const ivx = (pt.x - ball.drag.lx) / dtS;
  const ivy = (pt.y - ball.drag.ly) / dtS;
  ball.drag.vx = ball.drag.vx * 0.45 + ivx * 0.55;
  ball.drag.vy = ball.drag.vy * 0.45 + ivy * 0.55;

  if (Math.hypot(pt.x - ball.drag.x0, pt.y - ball.drag.y0) > 8) {
    ball.drag.moved = true;
  }

  const B = getBounds();
  ball.x = clamp(pt.x, B.left + BR + 2, B.right - BR - 2);
  ball.y = clamp(pt.y, B.top + BR + 2, BALL_FLOOR);
  ball.drag.lx = pt.x;
  ball.drag.ly = pt.y;
  ball.drag.lt = now;
});

function releaseBall(e) {
  if (!ball.drag || ball.drag.id !== e.pointerId) return;
  const d = ball.drag;
  ball.drag = null;
  try { ballG.releasePointerCapture(e.pointerId); } catch (err) {}

  const holdSec = (performance.now() - d.t0) / 1000;
  const flickSpd = Math.hypot(d.vx, d.vy);

  if (d.moved && flickSpd > 45) {
    // True swipe-velocity throw/kick
    const scale = clamp(flickSpd / 900, 0.35, 1.45);
    ball.vx = clamp(d.vx * 0.72, -780, 780);
    ball.vy = clamp(d.vy * 0.72, -780, 520);
    ball.av = (ball.vx / BR) * (1 + scale * 0.4);
    ball.sq.vel -= clamp(scale * 0.38, 0.08, 0.48);
    kickSnd(scale);
  } else {
    // Tap (soft) vs. press-and-hold (harder power shot)
    const pow = clamp(0.42 + holdSec * 1.55, 0.42, 1.42);
    const B = getBounds();
    const bxCenter = 120 + bxBuffy;
    let dir = ball.x >= bxCenter ? -1 : 1;
    if (ball.x < B.left + 64) dir = 1;
    else if (ball.x > B.right - 64) dir = -1;

    ball.vx = dir * (130 + pow * 290);
    ball.vy = -(240 + pow * 320);
    ball.av = (ball.vx / BR) * (1 + pow * 0.45);
    ball.sq.vel -= pow * 0.38;
    kickSnd(pow);
  }
  ball.passReady = true;
}

ballG.addEventListener('pointerup', releaseBall);
ballG.addEventListener('pointercancel', releaseBall);
```

## 6. SVG Structure, Elastic Squash & Altitude Shadow

The football is drawn in pure SVG with three visual layers inside `#ballG`:

1. A large invisible hit target (`r="46"`) for comfortable mobile touch grabbing.
2. The spherical base (`r="19"`) and a **non-rotating specular highlight** (`ellipse`) so lighting always feels anchored to the scene.
3. An inner `#ballSpin` group clipped to the ball circle containing the pentagon patches and seams—only this inner group rotates (`ball.ang * 57.2958` degrees).

```xml
<ellipse id="ballSh" cx="120" cy="224" rx="22" ry="5.5" fill="url(#shGrad)" style="display:none"/>

<g id="ballG" style="display:none;cursor:pointer;touch-action:none">
  <circle cx="0" cy="0" r="46" fill="transparent"/>
  <circle cx="0" cy="0" r="19" fill="url(#ballGrad)" stroke="#23311e" stroke-width="1.6"/>
  <g id="ballSpin" clip-path="url(#ballClip)">
    <polygon points="0,-7.5 7.1,-2.3 4.4,6.1 -4.4,6.1 -7.1,-2.3" fill="#23311e"/>
    <path d="M0,-7.5 L0,-19 M7.1,-2.3 L17.8,-6.2 M4.4,6.1 L11.5,15.8 M-4.4,6.1 L-11.5,15.8 M-7.1,-2.3 L-17.8,-6.2"
          stroke="#23311e" stroke-width="1.4" stroke-linecap="round"/>
    <polygon points="-4,-19 4,-19 2,-14 -2,-14" fill="#23311e"/>
    <polygon points="15,-12 19,-4 14,-2 12,-7" fill="#23311e"/>
    <polygon points="-15,-12 -19,-4 -14,-2 -12,-7" fill="#23311e"/>
    <polygon points="9,17 16,11 12,8 7,12" fill="#23311e"/>
    <polygon points="-9,17 -16,11 -12,8 -7,12" fill="#23311e"/>
  </g>
  <ellipse cx="-6" cy="-7" rx="5.5" ry="3.2" transform="rotate(-28 -6 -7)" fill="#ffffff" opacity=".55"/>
</g>
```

Each frame updates volume-preserving squash-and-stretch (`1 + bsq` horizontally, `1 - bsq` vertically), independent seam rotation, and the altitude-attenuated floor shadow:

```javascript
if (ball.active) {
  // Subtle compression while press-and-holding to charge a shot
  const sqTarget = ball.drag ? clamp((performance.now() - ball.drag.t0) / 1200, 0, 0.16) : 0;
  const bsq = clamp(stepS(ball.sq, sqTarget, 320, 18, dt), -0.22, 0.22);

  const bsx = ((1 + bsq) * ballScale).toFixed(3);
  const bsy = ((1 - bsq) * ballScale).toFixed(3);
  ballG.setAttribute('transform', `translate(${ball.x.toFixed(2)} ${ball.y.toFixed(2)}) scale(${bsx} ${bsy})`);
  ballSpin.setAttribute('transform', `rotate(${(ball.ang * 57.2958).toFixed(1)})`);

  // Floor shadow shrinks and fades smoothly as the ball rises
  const bAlt = Math.max(0, BALL_FLOOR - ball.y);
  const bsc = clamp(1 - bAlt / 360, 0.35, 1) * ballScale;
  ballSh.setAttribute(
    'transform',
    `translate(${ball.x.toFixed(2)} 224) scale(${bsc.toFixed(3)} 1) translate(-120 -224)`
  );
  ballSh.setAttribute('opacity', clamp(0.95 * bsc, 0.25, 1).toFixed(2));
}
```

## 7. Velocity-Scaled Procedural Audio

Audio feedback reinforces physical weight using the Web Audio API. `kickSnd(power)` scales volume, pitch, and duration with kick strength and layers a crisp triangle-wave thump above `0.55` power; `bounceSnd(speed)` maps impact speed directly to volume.

```javascript
function kickSnd(power) {
  const p = clamp(power, 0.2, 1.5);
  const v = clamp(p * 0.075, 0.018, 0.11);
  const f0 = 150 + p * 65;
  beep(f0, 52, 0.07 + p * 0.05, 'sine', v);
  if (p > 0.55) {
    beep(340 + p * 140, 140, 0.05 + p * 0.02, 'triangle', v * 0.48);
  }
}

function bounceSnd(speed) {
  const v = clamp(speed / 14000, 0.015, 0.06);
  beep(260, 110, 0.08, 'sine', v);
}
```
