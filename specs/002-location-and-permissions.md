# Spec 002: Multiplatform Location & Permissions

- **Spec ID**: `SPEC-002`
- **Status**: `Approved`
- **Target Modules**: `:composeApp` (`commonMain`, `androidMain`, `iosMain`, `desktopMain`, `commonTest`), `:app`, `iosApp/`
- **Related Legacy Files**:
  - `app/src/main/java/com/tnovoselec/beautifulweather/business/LocationDealer.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/activity/MainActivity.java`
  - `app/src/main/AndroidManifest.xml`
- **Defects Resolved**: `D4` (fine-only permission check, continuous location re-fetch on every update & `onResume`), unmaintained `android-reactive-location` / Jetifier dependency

---

## Requirements

### REQ-201: Multiplatform `LocationProvider` Contract

**Contract**: `commonMain` defines a pure Kotlin `LocationProvider` interface returning a sealed `LocationResult` with immutable `Coordinates(latitude: Double, longitude: Double)`:

```kotlin
data class Coordinates(val latitude: Double, val longitude: Double)

sealed interface LocationResult {
    data class Success(val coordinates: Coordinates) : LocationResult
    data class PermissionDenied(val permanentlyDenied: Boolean = false) : LocationResult
    data class Unavailable(val reason: String) : LocationResult
}

interface LocationProvider {
    suspend fun getCurrentLocation(): LocationResult
}
```

- **Given** any platform implementation (`AndroidLocationProvider`, `IosLocationProvider`, `DesktopLocationProvider`, or `FakeLocationProvider`)
- **When** `getCurrentLocation()` is called from a coroutine
- **Then** it suspends until a single `LocationResult` (`Success`, `PermissionDenied`, or `Unavailable`) is produced
- **And** cancelling the calling coroutine cancels any underlying in-flight location request cleanly

**Edge Cases**:
- Platform exceptions (e.g., `SecurityException`, `CLError`, disabled GPS) MUST be mapped to `LocationResult.PermissionDenied` or `LocationResult.Unavailable(reason)` rather than crashing the caller with unhandled platform exceptions.

---

### REQ-202: Single-Shot Location Acquisition & Explicit Refresh

**Contract**: `WeatherViewModel` acquires coordinates via a single-shot call to `LocationProvider.getCurrentLocation()` on initial load and when the user explicitly triggers refresh or retry. It MUST NOT subscribe to a continuous location update stream that repeatedly re-fetches weather on minor GPS drift or Android `onResume()` (fixing `D4`).

- **Given** `WeatherViewModel` has already transitioned to `WeatherUiState.Content`
- **When** the host activity/window pauses and resumes without user action
- **Then** `LocationProvider.getCurrentLocation()` is NOT called again and existing forecast data remains displayed

- **Given** the user taps Refresh or Retry
- **When** `WeatherViewModel.refresh()` or `retry()` is invoked
- **Then** `LocationProvider.getCurrentLocation()` is called once and the forecast is updated

**Edge Cases**:
- Overlapping refresh calls while a load is already in progress MUST be coalesced or cancel the prior in-flight job to avoid out-of-order state updates.

---

### REQ-203: Android Location & Fine/Coarse Permission Handling

**Contract**: `AndroidLocationProvider` uses Google Play Services `FusedLocationProviderClient` (removing `android-reactive-location`) and treats **either** `ACCESS_FINE_LOCATION` **or** `ACCESS_COARSE_LOCATION` as sufficient authorization (fixing `D4`).

- **Given** the Android user grants only `ACCESS_COARSE_LOCATION` ("Approximate" location on Android 12+)
- **When** `AndroidLocationProvider.getCurrentLocation()` executes
- **Then** permission check succeeds and `FusedLocationProviderClient` returns `LocationResult.Success(coordinates)`

- **Given** neither `ACCESS_FINE_LOCATION` nor `ACCESS_COARSE_LOCATION` is granted
- **When** `AndroidLocationProvider.getCurrentLocation()` executes
- **Then** it returns `LocationResult.PermissionDenied` without throwing `SecurityException`
- **And** `:app` `MainActivity` requests both `[ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION]` via `ActivityResultContracts.RequestMultiplePermissions` when the user invokes the permission action

- **Given** `fusedLocationClient.lastLocation` returns `null` (cold device / emulator)
- **When** `AndroidLocationProvider.getCurrentLocation()` executes
- **Then** it falls back to `getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cancellationToken)` before returning `LocationResult.Unavailable`

**Edge Cases**:
- If the coroutine is cancelled while awaiting `getCurrentLocation`, the `CancellationTokenSource` MUST be cancelled.
- If Play Services location returns `null` after both `lastLocation` and `getCurrentLocation`, return `LocationResult.Unavailable("Unable to determine device location")`.

---

### REQ-204: iOS Location & `WhenInUse` Authorization Handling

**Contract**: `IosLocationProvider` wraps `CLLocationManager` in `iosMain` with `NSLocationWhenInUseUsageDescription` declared in `iosApp/iosApp/Info.plist`.

- **Given** iOS authorization status is `kCLAuthorizationStatusAuthorizedWhenInUse` or `kCLAuthorizationStatusAuthorizedAlways`
- **When** `IosLocationProvider.getCurrentLocation()` executes
- **Then** it performs a single-shot `requestLocation()` (or uses fresh cached `location`) and resumes with `LocationResult.Success(Coordinates(lat, lon))`

- **Given** iOS authorization status is `kCLAuthorizationStatusNotDetermined`
- **When** `IosLocationProvider.getCurrentLocation()` executes
- **Then** it triggers `requestWhenInUseAuthorization()` and awaits `locationManagerDidChangeAuthorization` to either fetch coordinates on grant or return `LocationResult.PermissionDenied` on denial

- **Given** iOS authorization status is `kCLAuthorizationStatusDenied` or `kCLAuthorizationStatusRestricted`
- **When** `IosLocationProvider.getCurrentLocation()` executes
- **Then** it returns `LocationResult.PermissionDenied(permanentlyDenied = true)` immediately

**Edge Cases**:
- `CLLocationManager` delegate calls MUST be dispatched safely on the main thread / run loop and detach the delegate after resuming the continuation to avoid double-resume crashes or retain cycles.
- `didFailWithError` (`kCLErrorDenied`) maps to `LocationResult.PermissionDenied`; other `CLError` codes map to `LocationResult.Unavailable`.

---

### REQ-205: Desktop Default Location & City Preset Switcher

**Contract**: `DesktopLocationProvider` provides an immediate default coordinate set without requiring OS location permissions, plus a curated list of selectable city presets in the Desktop window chrome.

- **Given** the Desktop JVM application launches
- **When** `DesktopLocationProvider.getCurrentLocation()` is called
- **Then** it returns `LocationResult.Success` immediately for the currently selected preset (defaulting to a well-known city such as Zagreb `(45.8150, 15.9819)` or New York `(40.7128, -74.0060)`)

- **Given** the user selects a different city preset from the Desktop toolbar (minimum 4 presets covering diverse latitudes/climates, e.g., Zagreb, New York, London, Tokyo, Reykjavik)
- **When** the preset changes
- **Then** `DesktopLocationProvider` updates its active coordinates and `WeatherViewModel` reloads the forecast for the new coordinates

**Edge Cases**:
- Changing the city preset while in Demo mode either updates the live preset or switches cleanly to live mode if an API key is configured; if no API key is configured, the UI clearly indicates Demo mode is active.

---

### REQ-206: Demo Mode Switcher & Override

**Contract**: Users MUST be able to switch into Demo mode (backed by `MockForecastRepository`, requiring zero network or location hardware) from the Desktop toolbar, from `PermissionRequired` / `Error` screens on any platform, or automatically when `OPENWEATHER_API_KEY` is blank.

- **Given** the app is in `PermissionRequired` or `Error` state on Android, iOS, or Desktop
- **When** the user activates "Try Demo Weather" / "Demo Mode"
- **Then** `WeatherViewModel` loads `MockForecastRepository` without calling `LocationProvider` or `WeatherApiClient`
- **And** transitions to `WeatherUiState.Content(..., isDemoMode = true)`

- **Given** the app is in Demo mode and a valid API key is configured
- **When** the user switches back to Live mode
- **Then** `WeatherViewModel` re-runs the live `LocationProvider` -> `RemoteForecastRepository` flow

**Edge Cases**:
- Toggling Demo mode when `OPENWEATHER_API_KEY` is blank MUST NOT trap the user in an unrecoverable 401 error loop; either Demo mode stays active or clearly informs the user that an API key is needed for live forecasts.
