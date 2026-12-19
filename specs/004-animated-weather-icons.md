# Spec 004: Animated Weather Icons (Compose `Canvas` Painters)

- **Spec ID**: `SPEC-004`
- **Status**: `Approved`
- **Target Modules**: `:composeApp` (`commonMain`, `commonTest`)
- **Related Legacy Files**:
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/IconViewEnum.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/IconPainterFactory.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/Cloud.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/view/WeatherIconView.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/painter/SunPainter.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/painter/MoonPainter.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/painter/CloudPainter.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/painter/RainPainter.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/painter/ThunderPainter.java`
- **Defects Resolved**: `D1` (missing `SNOW`/`MIST`/`WIND` crash), `D3` (`ThunderPainter` unbounded `thPath` leak & `PathMeasure`), `D5` (frame-rate-coupled `invalidate()` CPU burn), `D6` (`RainPainter` control-point copy-paste bug & stale resize anchors)

---

## Requirements

### REQ-401: Exhaustive Eight-Variant `WeatherIcon` Contract

**Contract**: `WeatherIcon` defines all 8 weather icon variants (`SUN`, `MOON`, `CLOUD`, `RAIN`, `THUNDERSTORM`, `SNOW`, `MIST`, `WIND`). `WeatherIconCanvas` and painter dispatch handle every variant exhaustively via Kotlin `when (icon)` with zero runtime exceptions (fixing `D1`).

- **Given** every entry in `WeatherIcon.entries` (all 8 variants)
- **When** a painter or draw routine is resolved and invoked on a non-empty canvas (`Size(240f, 240f)`)
- **Then** every variant renders valid, finite vector geometry without throwing `RuntimeException`, `NotImplementedError`, or `IllegalStateException`

**Edge Cases**:
- Switching `icon` dynamically on an existing `WeatherIconCanvas` resets or swaps painter state cleanly without leaking state from the previous icon.

---

### REQ-402: 60fps-Normalized Delta-Time (`dtSeconds`) Progression

**Contract**: All icon animation state advances via frame delta time (`dtSeconds`) normalized to the legacy 60fps pacing (`frameScale = clampedDt * 60f`, where `clampedDt = dtSeconds.coerceIn(0f, 0.1f)`), eliminating 2× speedups on 120Hz displays (fixing `D5`).

- **Given** any painter animation state advanced by two steps of `dt = 1f / 120f` (`0.008333s` each)
- **When** compared against an identical initial state advanced by one step of `dt = 1f / 60f` (`0.016667s`)
- **Then** the resulting phase/angle values match within floating-point tolerance (`<= 1e-4f`)

- **Given** a large background-resume frame gap (`dtSeconds = 5.0f`)
- **When** `advance(dtSeconds)` is called
- **Then** `dtSeconds` is clamped to `<= 0.1f` so animations do not visibly jump or skip multiple cycles

**Edge Cases**:
- Negative or zero `dtSeconds` (e.g., clock jitter on frame 0) MUST advance by `0f` (no backward motion or NaN).

---

### REQ-403: Pause-When-Hidden, Zero-Size Guard & Bounded Phase Counters

**Contract**:
1. `WeatherIconCanvas(icon, strokeColor, isAnimating, modifier)` runs its `withFrameNanos` loop **only** while `isAnimating == true`. When `isAnimating == false` (e.g., collapsed band), zero frame callbacks are scheduled (fixing `D5`).
2. Every painter guards against `size.width <= 0f || size.height <= 0f` (including `Size.Zero`) and returns immediately without throwing or generating `NaN`/`Infinity`.
3. All periodic phase counters stay strictly bounded (modulo `360f`, modulo `1f`, or ping-pong range) even after hours of continuous execution.

- **Given** any of the 8 painters and `Size.Zero` (or `Size(0f, 100f)`, `Size(100f, 0f)`)
- **When** drawing or computing geometry is invoked
- **Then** it exits safely with no exception and zero `NaN` coordinates

- **Given** any of the 8 painter states stepped continuously for `100,000` frames (`~27 minutes` at 60fps)
- **When** state counters are inspected
- **Then** every phase/counter value remains finite and within its documented bounded range

**Edge Cases**:
- Toggling `isAnimating` from `false` -> `true` resumes smoothly from the preserved phase without a large initial `dt` spike (previous frame timestamp resets on effect restart).

---

### REQ-404: `SUN` Painter Geometry & Rotation

**Contract**: Preserves legacy `SunPainter` geometry in Compose `DrawScope` with round caps/joins and proportional stroke width `strokeWidth = 0.02083f * dimension` (where `dimension = min(width, height)`):
- Center circle at `(cx, cy)` with radius `0.20f * dimension`
- 8 evenly spaced rays at base angles `0°, 45°, 90°, 135°, 180°, 225°, 270°, 315°` plus current `angleDeg`
- Each ray spans from inner radius `0.2858f * dimension` to outer radius `0.3875f * dimension`
- `angleDeg` advances at `90f` degrees/second (`1.5°` per 60fps frame), wrapped modulo `360f`

- **Given** `Size(240f, 240f)` and `angleDeg = 0f`
- **When** `SunGeometry` computes rays and circle
- **Then** circle radius is `48f`, stroke width is `~5f`, and 8 rays span radii `68.592f` to `93.0f`
- **When** advanced by `1.0f` second
- **Then** `angleDeg == 90f` (within `1e-3f`)

**Edge Cases**:
- Non-square bounds (`Size(300f, 150f)`) center the sun at `(width / 2f, height / 2f)` and scale by `min(width, height)` so rays never clip vertically or horizontally.

---

### REQ-405: `MOON` Painter Crescent Geometry & Analytical Endpoint Sampling

**Contract**: Preserves legacy `MoonPainter` oscillating crescent geometry without Android `PathMeasure`:
- Outer arc centered at `(cx, cy)` with radius `r = 0.2458f * dimension`, sweep angle `275°`, stroke width `0.02083f * dimension`, round cap.
- Phase `m` advances at `90f` units/second (`1.5` per 60fps frame) across `[0f, 100f)`, flipping `clockwise` at `100f` (ping-pong start angle between `15°` and `65°`):
  - `startAngleDeg = if (clockwise) 15f + (m / 2f) else 65f - (m / 2f)`
- Arc start point `(c, d)` at `startAngleDeg` and arc end point `(a, b)` at `startAngleDeg + 275°` are computed analytically via `cx + r * cos(rad)`, `cy + r * sin(rad)`.
- Inner concave crescent curve connects `(a, b)` to `(c, d)` via a cubic Bezier with perpendicular control points at angle `atan2(d - b, c - a) - π/2` and distance `-0.6f * chordLength` from `(a, b)` and `(c, d)` respectively.

- **Given** `Size(240f, 240f)` and `m = 0f, clockwise = true`
- **When** `MoonGeometry` computes arc endpoints and cubic control points
- **Then** `startAngleDeg = 15f`, `endAngleDeg = 290f`, endpoints lie on radius `0.2458f * 240f` from `(120f, 120f)`, and all coordinates are finite without invoking any Android API

**Edge Cases**:
- Wraparound when `m` crosses `100f` in a single step preserves overshoot remainder (`m = m - 100f` or `m % 100f` with direction flip) so `2 × dt` invariance holds across the turnaround boundary.

---

### REQ-406: `CLOUD` Painter Morphing 5-Lobe Bezier Geometry

**Contract**: Ports `Cloud.java` + `CloudPainter.java` into pure Kotlin `CloudGeometry`:
- Radii: `r1 = 0.2875f * dimension`, `r2 = 0.2041667f * dimension`, `offset = 0.00023125f * dimension`, stroke width `0.02083f * dimension`, round cap/join.
- Counter `count` advances at `210f` units/second (`3.5` per 60fps frame), wrapped modulo `360f`.
- 5 anchor vertices around `(cx, cy)`:
  - `V0 (X1, Y1)`: `(r1 * cos(0° + 0.222 * count), r2 * sin(0° + 0.222 * count))`
  - `V1 (P1)`: `(r1 * cos(80° + 0.111 * count), r2 * sin(80° + 0.111 * count))`
  - `V2 (P2)`: `(r1 * cos(120° + 0.222 * count), (r2 + offset * count) * sin(120° + 0.222 * count))`
  - `V3 (P3)`: `(r1 * cos(200° + 0.222 * count), r1 * sin(200° + 0.222 * count))`
  - `V4 (P4)`: `(r1 * cos(280° + 0.222 * count), r1 * sin(280° + 0.222 * count))`
- Between each consecutive vertex pair `(A, B)`, two cubic Bezier control points are computed by `calculateTriangle(A, B, left)`:
  - `sideDist = 0.45f * hypot(B.x - A.x, B.y - A.y)`
  - `left == true`: angle `atan2(dy, dx) - π/3` offset from `A`
  - `left == false`: angle `atan2(dy, dx) - π/1.5` offset from `B`
- Uses floating-point coordinates (avoiding legacy `(int)` truncation jitter while preserving identical proportions).

- **Given** `Size(240f, 240f)` and any `count in 0f..360f`
- **When** `CloudGeometry.compute(center, dimension, count)` runs
- **Then** 5 vertices and 10 cubic control points (`P1c1..P5c2`) are returned, all finite and bounded inside the canvas

**Edge Cases**:
- `CloudGeometry` exposes `P1c1`, `P1c2`, `P2c1`, `P2c2`, `P5c1` directly from a single computation per frame so `RainPainter` and `ThunderPainter` reuse exact geometry without redundant recomputation.

---

### REQ-407: `RAIN` Painter Geometry & Legacy Bug Fixes

**Contract**: Combines the morphing `CloudGeometry` with sequential falling teardrop raindrops while fixing both legacy `RainPainter` bugs (`D6`):
1. **Control-point bug fix**: Drop 1 anchor uses **distinct** `P1c1` and `P1c2` (not `P1c2` twice); Drop 2 anchor uses **distinct** `P2c1` and `P2c2` (not `P2c2` twice); Drop 3 anchor uses the midpoint of Drop 1 and Drop 2 anchors.
2. **Resize bug fix**: Drop origin coordinates are derived cleanly from current `Size` (never permanently frozen in `if (x1 == 0)` fields), and drop fall distance (`fallProgress in [0f, 1f)`) and teardrop radius scale proportionally to `dimension` (e.g., drop radius `~0.025f * dimension`, fall travel `~0.35f * dimension`).
3. Drop cycle advances through Drop 1 -> Drop 2 -> Drop 3 -> Drop 1 at legacy pace (`2.5 / 100` per 60fps frame = `1.5` full drop cycles/second).
4. Cloud strokes at `0.02083f * dimension`; teardrop renders filled + stroked (`0.015f * dimension`) in `strokeColor`.

- **Given** `RainPainter` rendered at `Size(150f, 150f)` and subsequently resized to `Size(300f, 300f)`
- **When** raindrop coordinates are computed at both sizes
- **Then** the `300f` drop coordinates and teardrop size scale proportionally (`2×` relative to center) with zero stale coordinates from the `150f` frame

- **Given** `CloudGeometry` at any valid `count`
- **When** `RainGeometry` computes drop 1 and drop 2 anchors
- **Then** `P1c1 != P1c2` and `P2c1 != P2c2` are both used in the anchor formula

**Edge Cases**:
- `fallProgress` wraps cleanly across drop transitions (`0 -> 1 -> 2 -> 0`) preserving remainder `dt` for `2 × dt` invariance.

---

### REQ-408: `THUNDERSTORM` Painter Geometry & Legacy Bug Fixes

**Contract**: Combines the morphing `CloudGeometry` with an animated lightning bolt beneath the cloud while fixing all legacy `ThunderPainter` defects (`D3`):
1. **No path accumulation leak**: The 4-vertex lightning polyline is recomputed fresh per frame from current `Size` (never appended to an un-reset `Path`).
2. **Resize safety**: Anchor height `thHeight` is derived from current `Size` (`P2c1.y` at reference phase or current cloud bottom), never stuck at a stale first-frame value.
3. **Analytical polyline sampling (no `PathMeasure`)**: A pure-Kotlin polyline sub-path sampler extracts the sub-segment `[tStart, tEnd]` along cumulative Euclidean length of the 4-vertex bolt (`P0 -> P1 -> P2 -> P3`):
   - Bolt vertices relative to `(cx, cy)` and `startY = thHeight * 0.9f`:
     - `V0 = (cx + cx * 0.04f, startY)`
     - `V1 = (cx - cx * 0.10f, startY + startY * 0.20f)`
     - `V2 = (cx + cx * 0.03f, startY + startY * 0.15f)`
     - `V3 = (cx - cx * 0.08f, startY + startY * 0.30f)`
   - Phase alternates between **draw-in** (`[0f, progress]`) and **erase top-to-bottom** (`[progress, 1f]`) at legacy pace (`2 / 100` per 60fps frame = `1.2` half-cycles/second).

- **Given** `ThunderGeometry` executed for `1,000` consecutive frames at `Size(240f, 240f)`
- **When** sampled polyline vertices are inspected on frame `1` and frame `1,000`
- **Then** the bolt always has at most 4 base vertices (zero unbounded segment growth) and all sampled coordinates lie on or between `V0..V3`

**Edge Cases**:
- `tStart >= tEnd` or zero-length polyline returns an empty vertex list cleanly without division by zero.

---

### REQ-409: New `SNOW`, `MIST`, and `WIND` Animated Painters

**Contract**: Implements the 3 missing `WeatherIcon` painters in the exact minimalist white round-cap line aesthetic (`strokeWidth = 0.02083f * dimension`, `StrokeCap.Round`, `StrokeJoin.Round`), fixing `D1`:

1. **`SNOW` (`SnowPainter`)**:
   - Draws the morphing `CloudGeometry` in the upper/center region.
   - Animates 3 gently falling, softly swaying and slowly rotating 6-spoke crystalline snowflakes below the cloud with staggered vertical phases (`0f`, `0.33f`, `0.66f`) wrapping smoothly in `[0f, 1f)` and fading near spawn/despawn.
2. **`MIST` (`MistPainter`)**:
   - Draws 3–4 stacked horizontal smooth sine-wave / quadratic-wave mist bands centered in the canvas, translating horizontally with staggered phase offsets and subtle lateral sway so the fog layers drift continuously.
3. **`WIND` (`WindPainter`)**:
   - Draws 3 horizontal streamlines with signature curled spiral tips (top curl upward, middle curl upward/downward, bottom curl downward), animating smoothly with a travelling dash/sweep or horizontal wave phase across the canvas.

- **Given** `WeatherIcon.SNOW`, `WeatherIcon.MIST`, and `WeatherIcon.WIND`
- **When** each painter computes geometry at `Size(240f, 240f)` across multiple `dtSeconds` steps
- **Then** all emitted points are finite, stay bounded inside `[0, width] × [0, height]`, advance continuously with `dtSeconds`, and guard cleanly against `Size.Zero`

**Edge Cases**:
- All three new painters obey `REQ-402` (`2 × dt == 1 × 2dt` invariance) and `REQ-403` (bounded phase counters and zero-size safety).
