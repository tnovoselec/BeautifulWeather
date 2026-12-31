# Spec 003: Four-Band Section Choreography, Layout & Edge-to-Edge Insets

- **Spec ID**: `SPEC-003`
- **Status**: `Approved`
- **Target Modules**: `:composeApp` (`commonMain`, `androidMain`, `iosMain`, `desktopMain`, `commonTest`, `desktopTest`)
- **Related Legacy Files**:
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/SectionChoreographer.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/view/DaySectionView.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/activity/MainActivity.java`
  - `app/src/main/res/layout/activity_main.xml`
  - `app/src/main/res/layout/item_section.xml`
  - `app/src/main/res/values/colors.xml`
  - `app/src/main/res/values/dimens.xml`

---

## Requirements

### REQ-301: Four-Band Forecast Layout & Black City Bar

**Contract**: The forecast screen stacks a weight-`1f` forecast container holding 4 chronological `DaySectionBand` views directly above a full-width `#000000` city bar.

- **Given** `WeatherUiState.Content` with 4 sections (`MORNING`, `DAY`, `EVENING`, `NIGHT` in chronological order) and city `"Zagreb"`
- **When** `WeatherScreen` renders
- **Then** all 4 bands are displayed in their chronological order (`index = 0..3`)
- **And** the bottom city bar renders `#000000` background, `#FFFFFF` city name text (`"Zagreb"`), and `20.dp` base padding on all sides (plus system navigation bar bottom inset)
- **And** inside each band:
  - Content padding is `16.dp` (`activity_horizontal_margin`)
  - Horizontal layout splits `3:2` (`weight(3f)` left icon slot holding a `150.dp × 150.dp` `WeatherIconCanvas`; `weight(2f)` right text column)
  - Right text column displays:
    1. Section label (`MORNING` / `DAY` / `EVENING` / `NIGHT`), `20.sp`, color `#EED6B7`, `2.dp` bottom spacing
    2. Temperature (`e.g. "22° C"`), `26.sp`, color `#FFFFFF`, `24.dp` bottom spacing
    3. Animated detail block (visible only on the selected section): description (`22.sp`, `#FFFFFF`, `16.dp` bottom spacing), wind (`16.sp`, `#FFFFFF`), humidity (`16.sp`, `#FFFFFF`)

**Edge Cases**:
- On compact heights (e.g., landscape phone or small desktop window), icon size scales down gracefully within available band height so text and icon do not overlap or clip off-screen.
- Long city names or weather descriptions ellipsize cleanly or wrap without overflowing outside the band bounds.

---

### REQ-302: Exact Color Palette & Visual Tokens

**Contract**: Shared Compose theme tokens in `WeatherColors` MUST match the legacy palette exactly:

| Token | Hex | Usage |
|---|---|---|
| `MorningBg` | `#E3BB88` | `DaySection.MORNING` band background |
| `DayBg` | `#D89864` | `DaySection.DAY` band background |
| `EveningBg` | `#B1695A` | `DaySection.EVENING` band background |
| `NightBg` | `#644749` | `DaySection.NIGHT` band background |
| `LoaderBg` | `#E3BB88` (`MorningBg`) | Top status-bar color of the full-screen warm dawn-to-dusk loading gradient (`#E3BB88` → `#D89864` → `#B1695A` → `#644749`) |
| `SectionLabel` | `#EED6B7` | Section heading (`MORNING` / `DAY` / `EVENING` / `NIGHT`) |
| `PrimaryForeground` | `#FFFFFF` | Temperatures, details, city name, animated icon strokes |
| `CityBarBg` | `#000000` | Bottom city bar background |

- **Given** each `DaySection` enum value
- **When** mapped to its background color via `WeatherColors.backgroundFor(daySection)`
- **Then** the returned Compose `Color` matches the exact hex value in the table above

**Edge Cases**:
- Color mapping lives in the UI theme layer (`WeatherColors`), never coupled to Android `R.color` integers inside domain models.

---

### REQ-303: Container-Relative Section Sizing & Collapsed Strip Math

**Contract**: `SectionChoreography` computes layout dimensions strictly from the forecast container's current measured usable height below the top system-bar / cutout inset (`usableHeight = (containerHeight - topInset).coerceAtLeast(0f)`, never display metrics) so rotation, split-screen, foldable changes, and Desktop window resizing remain exact while keeping every band's usable height identical:
- `usableHeight = (containerHeight - topInset).coerceAtLeast(0f)`
- `sectionHeight = usableHeight / 2f` (selected band's usable area occupies `50%` of the usable forecast height)
- `collapsedHeight = sectionHeight / 3f` (`= usableHeight / 6f`; 3 collapsed strips share the remaining `50%` equally)
- For `index in 0..3` and `selectedIndex in 0..3`:
  - `steps = if (index <= selectedIndex) index else index + 2`
  - `translationY(index, selectedIndex, sectionHeight) = steps * (sectionHeight / 3f)`
  - `bandTopY(index, selectedIndex, containerHeight, topInset)`:
    - `0f` when `index == 0` (so band `0` bleeds full-bleed behind the status bar / cutout)
    - `topInset + translationY(index, selectedIndex, sectionHeight)` when `index > 0`

- **Given** `containerHeight = 600f` and `topInset = 0f` (`sectionHeight = 300f`, `collapsedHeight = 100f`)
- **When** `selectedIndex = 0`
- **Then** `bandTopY` values are `[0f, 300f, 400f, 500f]`
- **When** `selectedIndex = 1`
- **Then** `bandTopY` values are `[0f, 100f, 400f, 500f]`
- **When** `selectedIndex = 2`
- **Then** `bandTopY` values are `[0f, 100f, 200f, 500f]`
- **When** `selectedIndex = 3`
- **Then** `bandTopY` values are `[0f, 100f, 200f, 300f]`

- **Given** `containerHeight = 720f` and `topInset = 120f` (`usableHeight = 600f`, `sectionHeight = 300f`, `collapsedHeight = 100f`)
- **When** `selectedIndex = 0`
- **Then** `bandTopY` values are `[0f, 420f, 520f, 620f]` (band `0` visible height is `420f = 120f inset + 300f usable`; bands `1..3` each have `100f` usable height)
- **When** `selectedIndex = 2`
- **Then** `bandTopY` values are `[0f, 220f, 320f, 620f]` (band `0` visible height is `220f = 120f inset + 100f usable`, matching bands `1` and `3` at `100f` each, while band `2` has `300f`)

- **Given** `containerHeight` resizes from `600f` to `900f` (`topInset = 0f`) while `selectedIndex = 2`
- **When** layout recomputes
- **Then** `sectionHeight` becomes `450f` and `translationY` values immediately update to `[0f, 150f, 300f, 750f]`

**Edge Cases**:
- `containerHeight <= 0f` or `topInset >= containerHeight` returns `sectionHeight = 0f` and `translationY = 0f` without division errors or `NaN`.
- Band `index == 0` always has `bandTopY == 0f` regardless of `selectedIndex`, ensuring it always anchors behind the top status bar while preserving equal usable content height with bands `1..3`.
- Band stacking order (`zIndex` / draw order) ensures higher-index bands overlap the lower half of collapsed bands above them cleanly.

---

### REQ-304: Staggered Selection Choreography Timings & Easing

**Contract**: Tapping a non-selected band (`newIndex != currentSelection`) executes the signature 3-stage staggered animation matching legacy `SectionChoreographer` + `DaySectionView` (`DELAY_INTERVAL = 250ms`):

1. **Band vertical slide (`t = 0ms .. 500ms`)**: All 4 bands animate their `translationY` to `translationY(index, newIndex, containerHeight)` over **`500ms`** with ease-in-out (`FastOutSlowInEasing` / accelerate-decelerate).
2. **Icon exit & enter (`t = 0ms .. 500ms`)**:
   - Let `movingUp = newIndex < previousSelection`.
   - Previous band's icon slides out from `0` to `if (movingUp) -iconHeight else +iconHeight` over **`250ms`** with accelerate easing (`FastOutLinearInEasing`), then hides and pauses animation.
   - At **`t = 250ms`**, newly selected band's icon becomes visible, starts animating, and slides in from `if (movingUp) +iconHeight else -iconHeight` to `0` over **`250ms`** with decelerate easing (`LinearOutSlowInEasing`).
3. **Detail block reveal (`t = 500ms .. 800ms`)**:
   - At **`t = 500ms`**, previous band's detail block (description, wind, humidity) hides immediately and newly selected band's detail block slides upward from `+sectionHeight` to `0` over **`300ms`** with decelerate easing (`LinearOutSlowInEasing`).

- **Given** `selectedIndex = 0` is active
- **When** the user taps band `2`
- **Then** `selectedIndex` updates to `2`, all 4 bands slide over `500ms`, band `0`'s icon slides downward out (`250ms`), band `2`'s icon slides downward in starting at `+250ms` (`250ms`), and band `2`'s detail block slides up at `+500ms` (`300ms`)

- **Given** `selectedIndex = 2` is already active
- **When** the user taps band `2` again
- **Then** no selection animation runs (no-op)

**Edge Cases**:
- On initial render (`selectedIndex = 0`), band `0`'s icon and detail block are visible immediately without waiting `500ms`, while bands `1..3` have hidden icons (paused) and hidden detail blocks.

---

### REQ-305: Rapid Re-Selection & Resize Cancellation Safety

**Contract**: Tapping another band before an in-flight `800ms` choreography completes MUST cleanly cancel/supersede pending staggered timers and converge to the latest `selectedIndex`.

- **Given** the user taps band `2` and `150ms` later (before `+250ms` icon-in or `+500ms` detail reveal) taps band `3`
- **When** all animations settle
- **Then** only band `3` displays its icon and detail block; bands `0`, `1`, and `2` have hidden icons and hidden detail blocks, and all 4 bands rest at exact `translationY(i, 3, containerHeight)`

**Edge Cases**:
- Container resize mid-animation snaps or converges smoothly to the new container-relative geometry without leaving any band misaligned.

---

### REQ-306: Full-Bleed Edge-to-Edge Window Insets

**Contract**: Section band backgrounds and the `#000000` city bar draw edge-to-edge under system status bars, navigation bars, and display cutouts, while content padding protects text and icons from occlusion:
- Top system-bar + display-cutout inset applies **only** to the first visual band (`index == 0`), because band `0` never translates vertically (`translationY == 0f`).
- Horizontal (`start` / `end`) system-bar + cutout insets apply to all 4 bands and the city bar.
- Bottom system-bar inset applies to the `#000000` city bar (`20.dp + bottomInset`).

- **Given** a device with top status bar inset `48.dp`, bottom gesture bar inset `24.dp`, and landscape cutout inset `32.dp` on the left
- **When** `WeatherScreen` lays out
- **Then** band `0`'s background extends to `y = 0` while its content is inset by `top = 48.dp`, `start = 32.dp`
- **And** bands `1..3` apply `top = 0.dp` extra system inset and `start = 32.dp`
- **And** the `#000000` city bar extends to the bottom edge while its text padding includes `20.dp + 24.dp` at the bottom

**Edge Cases**:
- On Desktop JVM where system bar insets are `0.dp`, content retains its clean `16.dp` band padding and `20.dp` city bar padding.

---

### REQ-307: Dynamic Status Bar Contrast via WCAG Luminance (`0.18` Threshold)

**Contract**: Status bar icon contrast adapts dynamically from the background color behind the status bar (the first visual section's background in `Content`, or `LoaderBg` `#E3BB88` at the top of the loading gradient in `Loading`) using WCAG relative luminance:

$$L = 0.2126 \cdot R_{\text{lin}} + 0.7152 \cdot G_{\text{lin}} + 0.0722 \cdot B_{\text{lin}}$$

where each sRGB channel $c \in [0, 1]$ linearizes via $c / 12.92$ if $c \le 0.03928$ else $((c + 0.055) / 1.055)^{2.4}$.
- If `L > 0.18` -> `useDarkIcons = true` (light status bar appearance, dark glyphs)
- If `L <= 0.18` -> `useDarkIcons = false` (dark status bar appearance, light/white glyphs)

- **Given** the four section colors and loader background:
  - `LoaderBg` (`#E3BB88`, $L \approx 0.536$) -> `useDarkIcons = true`
  - `MorningBg` (`#E3BB88`, $L \approx 0.536$) -> `useDarkIcons = true`
  - `DayBg` (`#D89864`, $L \approx 0.380$) -> `useDarkIcons = true`
  - `EveningBg` (`#B1695A`, $L \approx 0.202$) -> `useDarkIcons = true`
  - `NightBg` (`#644749`, $L \approx 0.077$) -> `useDarkIcons = false`
- **When** the forecast starts with `NIGHT` at `index == 0`
- **Then** `SystemStatusBarEffect(useDarkIcons = false)` is invoked so status bar icons render light over `#644749`
- **When** the forecast starts with `MORNING`, `DAY`, or `EVENING` (or during `Loading`)
- **Then** `SystemStatusBarEffect(useDarkIcons = true)` is invoked so status bar icons render dark

**Edge Cases**:
- Pure black (`#000000`, $L = 0.0$) -> `useDarkIcons = false`; pure white (`#FFFFFF`, $L = 1.0$) -> `useDarkIcons = true`; exact threshold `L == 0.18` -> `useDarkIcons = false` (strict `> 0.18`).
