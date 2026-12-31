# ADR-003: Frame-Delta-Time Compose `Canvas` (`DrawScope`) Weather Icon Painters

- **Status**: Accepted
- **Date**: 2026-12-19
- **Deciders**: BeautifulWeather Migration Team

---

## Context

The legacy Android app rendered animated weather icons through a custom `WeatherIconView` (`android.view.View`) delegating to 5 `android.graphics.Canvas` painters (`SunPainter`, `MoonPainter`, `CloudPainter`, `RainPainter`, `ThunderPainter`) plus `Cloud.java`. Code analysis uncovered several critical and medium defects in the legacy rendering layer:

- **D1 (Crash)**: `IconPainterFactory` only handled 5 of the 8 `IconViewEnum` values and threw `RuntimeException` for `SNOW`, `MIST`, and `WIND` — even though `ModelConverter` actively returned `SNOW` and `MIST`.
- **D3 (Memory leak & resize bug)**: `ThunderPainter.paint()` never reset `thPath`, appending 4 new line segments on every single frame indefinitely, relied on Android-only `android.graphics.PathMeasure`, and never reset cached `thHeight` on resize.
- **D5 (Frame-rate coupled & always-on CPU burn)**: `WeatherIconView.onDraw()` called `invalidate()` unconditionally on every draw and painters incremented counters by fixed constants per frame (`+1.5`, `+3.5`, `+2.5`), causing animations to run 2× too fast on 120Hz displays and burning CPU/battery even when an icon was collapsed/invisible.
- **D6 (Copy-paste & resize bug)**: `RainPainter` queried `cloud.getP1c2` twice (instead of `P1c1` and `P1c2`) and `cloud.getP2c2` twice, and cached `x1..y3` coordinates on first draw without resetting them when the view resized.
- **Platform lock-in**: `android.graphics.Canvas`, `Paint`, `Path`, `PathMeasure`, and `View` cannot run on iOS or Desktop.

## Decision

We will port all weather icon rendering to **100% shared Compose Multiplatform `Canvas` (`DrawScope`) painters** driven by a **60fps-normalized delta-time (`dtSeconds`)** clock:

1. **Exhaustive `WeatherIcon` Enum (8 Variants)**: `SUN`, `MOON`, `CLOUD`, `RAIN`, `THUNDERSTORM`, `SNOW`, `MIST`, `WIND`. A single exhaustive `when (icon)` dispatches to a dedicated pure-Kotlin painter for every variant.
2. **Delta-Time Progression (`withFrameNanos`)**:
   - Each painter holds a small immutable/pure state (or deterministic `advance(dtSeconds: Float)` state machine) normalized to 60fps (`frameScale = dtSeconds * 60f`, with `dtSeconds` clamped to `[0f, 0.1f]` to prevent visual jumps after backgrounding).
   - Legacy per-frame increments (`Sun: +1.5°/frame`, `Moon: +1.5/frame`, `Cloud: +3.5/frame`, `Rain: +2.5/frame`, `Thunder: +2/frame`) translate directly to frame-rate-independent angular/linear velocities (`increment * 60f * dtSeconds`).
   - All periodic phase counters are explicitly bounded (modulo or ping-pong) to avoid precision drift over long uptime.
3. **Lifecycle & Zero-Size Safety**:
   - Animation coroutine (`LaunchedEffect(isAnimating)`) runs **only** while the icon is visible (`isAnimating == true`, i.e., active loader or currently selected/transitioning band). Collapsed bands consume zero frame callbacks.
   - Painters guard against `size.width <= 0f || size.height <= 0f` and return cleanly without throwing or producing `NaN`.
4. **Pure Analytical Geometry (No `PathMeasure`)**:
   - `MoonPainter` computes the `275°` arc's start and end points analytically via `cos`/`sin` instead of sampling 1,000 points with `PathMeasure`.
   - `ThunderPainter` computes its 4-vertex lightning polyline fresh per frame from current `Size` (fixing `D3`) and samples sub-polylines analytically by cumulative segment length (no `PathMeasure`, zero allocation leak).
   - `RainPainter` derives all 3 raindrop anchors cleanly from current `Size` using distinct `P1c1`/`P1c2` and `P2c1`/`P2c2` control points (fixing `D6`).
   - Geometry calculations are separated into pure Kotlin functions so `commonTest` can verify finite coordinates, resize scaling, bounded phases, and delta-time invariance (`2 × dt == 1 × 2dt`) across all 8 icons.

## Alternatives Considered

1. **Lottie / Rive vector animations**:
   - Rejected because BeautifulWeather's iconic look comes from its procedural, continuously morphing Bezier cloud and minimalist geometric stroke animations. External animation runtimes add heavy multiplatform dependencies and do not match the original procedural geometry.
2. **Platform-specific `Canvas` implementations (`View` / `CoreGraphics` / `Skia`)**:
   - Rejected because Compose Multiplatform's Skia-backed `DrawScope` + `Path` already renders identically across Android, iOS, and Desktop from a single `commonMain` codebase.
3. **Unbounded `infiniteTransition` per icon**:
   - Considered for simple icons like `SUN`, but `RAIN`, `THUNDERSTORM`, and `MOON` combine coupled continuous rotation with sequential/ping-pong phases. A unified `withFrameNanos` delta-time engine gives all 8 painters consistent pause/resume semantics, deterministic unit testing via `advance(dtSeconds)`, and identical timing math.

## Consequences

### Positive
- Identical, smooth 60fps-paced visual motion across 60Hz, 90Hz, and 120Hz screens on Android, iOS, and Desktop.
- Eliminates crashes (`D1`), unbounded path memory leaks (`D3`), hidden-icon CPU drain (`D5`), and resize/control-point glitches (`D6`).
- Pure geometry helpers enable fast, deterministic unit tests in `commonTest` covering every icon variant and edge case.

### Negative / Trade-offs
- Analytical polyline/arc math requires careful unit-test verification against the legacy formulas (addressed directly by `WeatherIconGeometryTest` in `specs/004-animated-weather-icons.md`).
