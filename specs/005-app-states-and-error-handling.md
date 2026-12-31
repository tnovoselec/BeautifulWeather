# Spec 005: Application States, Loader Overlay & Error Handling

- **Spec ID**: `SPEC-005`
- **Status**: `Approved`
- **Target Modules**: `:composeApp` (`commonMain`, `commonTest`, `desktopTest`)
- **Related Legacy Files**:
  - `app/src/main/java/com/tnovoselec/beautifulweather/activity/MainActivity.java`
  - `app/src/main/res/layout/activity_main.xml`
  - `app/src/main/java/com/tnovoselec/beautifulweather/mock/MockDataProvider.java`
- **Defects Resolved**: `D4` (silent `Throwable::printStackTrace` infinite loader, `Toast`-only permission denial), `D9` (graceful handling when API key is missing)

---

## Requirements

### REQ-501: Explicit UDF `WeatherUiState` State Machine

**Contract**: `WeatherViewModel` exposes a single `StateFlow<WeatherUiState>` with four mutually exclusive top-level states:
1. `WeatherUiState.Loading`
2. `WeatherUiState.PermissionRequired(permanentlyDenied: Boolean)`
3. `WeatherUiState.Content(dayData: DayData, selectedIndex: Int, isRefreshing: Boolean, isDemoMode: Boolean)`
4. `WeatherUiState.Error(message: String, canRetry: Boolean)`

- **Given** a freshly constructed `WeatherViewModel`
- **When** `loadForecast()` begins
- **Then** initial state is `WeatherUiState.Loading`
- **When** location succeeds and repository returns valid `DayData`
- **Then** state transitions to `WeatherUiState.Content(dayData, selectedIndex = 0, isRefreshing = false, isDemoMode = false)`
- **When** `onSectionSelected(index)` is dispatched with `index in 0..3`
- **Then** `Content.selectedIndex` updates to `index` without mutating `dayData` or triggering a reload

**Edge Cases**:
- `onSectionSelected(index)` with an out-of-bounds index (`< 0` or `>= sections.size`) or while not in `Content` state is safely ignored (no crash).

---

### REQ-502: Full-Screen Loader Overlay

**Contract**: While `WeatherUiState.Loading` is active, the screen displays a full-bleed warm dawn-to-dusk vertical gradient (`#E3BB88` → `#D89864` → `#B1695A` → `#644749`, matching the four day bands and app icon) with a centered `300.dp × 300.dp` animated `#FFFFFF` `WeatherIcon.SUN` icon. When transitioning from `Loading` to `Content`, the loader overlay fades out smoothly (`AnimatedVisibility` / alpha fade with decelerate easing) and pauses its `SUN` animation once hidden.

- **Given** `uiState == WeatherUiState.Loading`
- **When** `WeatherScreen` renders
- **Then** the loader overlay is visible (test tag `"weather_loader"`), forecast bands are not interactive beneath it, and `SystemStatusBarEffect(useDarkIcons = true)` is applied over `LoaderBg` (`#E3BB88`)

- **Given** `uiState` transitions from `Loading` to `Content`
- **When** the fade-out finishes
- **Then** the loader overlay is removed from composition (pausing its frame loop) and the 4 forecast bands + black city bar are visible

**Edge Cases**:
- On small screens where `min(width, height) < 300.dp`, the loader icon constrains to fit within available bounds (`sizeIn(maxWidth = 300.dp, maxHeight = 300.dp)`).

---

### REQ-503: Permission Required Screen & Recovery Flow

**Contract**: When `LocationProvider.getCurrentLocation()` returns `LocationResult.PermissionDenied`, the app transitions to `WeatherUiState.PermissionRequired` and presents a clear, full-bleed state explaining why location access is needed — replacing the legacy toast `"No location, no app :( "` + infinite loader (`D4`).

- **Given** `uiState == WeatherUiState.PermissionRequired(permanentlyDenied = false)`
- **When** `WeatherScreen` renders
- **Then** it displays an explanatory rationale message, a primary `"Grant Location Permission"` action button, and a secondary `"Try Demo Weather"` button
- **When** the user taps `"Grant Location Permission"`
- **Then** the platform permission callback is invoked; if permission is granted, `WeatherViewModel.loadForecast()` runs and transitions through `Loading` -> `Content`

- **Given** `uiState == WeatherUiState.PermissionRequired(permanentlyDenied = true)`
- **When** `WeatherScreen` renders
- **Then** the copy instructs the user to enable location in system settings and still offers `"Retry"` and `"Try Demo Weather"` actions

**Edge Cases**:
- If the user denies permission repeatedly, the UI remains cleanly in `PermissionRequired` without crashing or looping OS dialogs automatically.

---

### REQ-504: Error Screen with Retry & Demo Fallback

**Contract**: When location is unavailable (`LocationResult.Unavailable`) or forecast fetching/conversion fails (network error, HTTP 4xx/5xx, malformed JSON, empty forecast list), `WeatherViewModel` transitions to `WeatherUiState.Error(message, canRetry = true)` — never silently swallowing exceptions onto an infinite loader (`D4`).

- **Given** `WeatherApiClient` throws an `IOException` or HTTP `500` error
- **When** `WeatherViewModel.loadForecast()` runs
- **Then** `uiState` becomes `WeatherUiState.Error` with a clear non-empty human-readable message
- **And** `WeatherScreen` displays the error message, a `"Retry"` button, and a `"Try Demo Weather"` button

- **Given** `uiState == WeatherUiState.Error`
- **When** the user taps `"Retry"`
- **Then** `WeatherViewModel` transitions to `Loading` and re-attempts location + forecast fetch

- **Given** `uiState == WeatherUiState.Error`
- **When** the user taps `"Try Demo Weather"`
- **Then** `WeatherViewModel` loads `MockForecastRepository` and transitions to `Content(..., isDemoMode = true)`

**Edge Cases**:
- Raw stack traces or secret API keys MUST NEVER be leaked into `WeatherUiState.Error.message` (sanitize URLs / `APPID` query params from error strings).

---

### REQ-505: Explicit Refresh & Non-Destructive Reload

**Contract**: Users in `WeatherUiState.Content` can trigger an explicit refresh (via a discreet refresh action in the city bar or Desktop toolbar) without blindly destroying the currently displayed forecast during transient reloads.

- **Given** `uiState == WeatherUiState.Content`
- **When** the user taps Refresh
- **Then** `isRefreshing` becomes `true` while the forecast reloads
- **And** upon success, `dayData` updates with fresh sections and `isRefreshing` returns to `false` (preserving a valid `selectedIndex`)

**Edge Cases**:
- If a refresh fails while live content was previously loaded, `isRefreshing` resets to `false` and the ViewModel surfaces an explicit error state (or error recovery banner) with Retry so failures are never silent.
- Refreshing while in Demo mode refreshes `MockForecastRepository` cleanly and completes with `isRefreshing = false`.

---

### REQ-506: Demo / Mock Mode Experience

**Contract**: `MockForecastRepository` provides a realistic, deterministic 4-section forecast (`MORNING`, `DAY`, `EVENING`, `NIGHT` covering varied icons such as `SUN`, `CLOUD`, `RAIN`/`MIST`, `MOON`) so developers, reviewers, and users without an OpenWeatherMap API key or GPS hardware can experience the full choreography and animated icons immediately.

- **Given** `WeatherBuildConfig.OPENWEATHER_API_KEY` is blank (`""`)
- **When** `WeatherViewModel` loads on startup
- **Then** it automatically activates Demo mode via `MockForecastRepository` and emits `WeatherUiState.Content(..., isDemoMode = true)`

- **Given** `WeatherUiState.Content(..., isDemoMode = true)`
- **When** `WeatherScreen` renders
- **Then** the city bar displays a subtle `"DEMO"` badge/indicator alongside the city name so the user always knows sample data is shown

**Edge Cases**:
- Demo mode MUST still obey the 4-section invariant, color palette, staggered choreography, edge-to-edge insets, and status-bar luminance rules identically to live forecasts.
