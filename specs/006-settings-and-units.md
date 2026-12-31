# Spec 006: Settings Screen & Measurement Units

- **Spec ID**: `SPEC-006`
- **Status**: `Approved`
- **Target Modules**: `:composeApp` (`commonMain`, `androidMain`, `iosMain`, `desktopMain`, `commonTest`, `desktopTest`, `androidHostTest`), `:app`

---

## Requirements

### REQ-601: Unit Models & Client-Side Conversion Math

**Contract**: OpenWeatherMap forecast data remains stored canonically in metric units (`°C` and `m/s`) inside `DaySectionData`, while `FormatUtils` converts and formats values client-side according to `WeatherSettings`:

- **`TemperatureUnit`**:
  - `CELSIUS` (default): `value = tempCelsius`, formatted as `"$rounded° C"`
  - `FAHRENHEIT`: `value = tempCelsius * 9.0 / 5.0 + 32.0`, formatted as `"$rounded° F"`
- **`WindSpeedUnit`**:
  - `METERS_PER_SECOND` (default): `value = speedMps`, formatted as `"Wind: $rounded m/s"`
  - `KILOMETERS_PER_HOUR`: `value = speedMps * 3.6`, formatted as `"Wind: $rounded km/h"`
  - `MILES_PER_HOUR`: `value = speedMps * 2.2369362920544`, formatted as `"Wind: $rounded mph"`

- **Given** `tempCelsius = 0.0`
- **When** formatted in `CELSIUS` and `FAHRENHEIT`
- **Then** outputs are `"0° C"` and `"32° F"`

- **Given** `tempCelsius = 20.0` and `tempCelsius = -40.0`
- **When** formatted in `FAHRENHEIT`
- **Then** outputs are `"68° F"` and `"-40° F"`

- **Given** `speedMps = 5.0`
- **When** formatted in `METERS_PER_SECOND`, `KILOMETERS_PER_HOUR`, and `MILES_PER_HOUR`
- **Then** outputs are `"Wind: 5 m/s"`, `"Wind: 18 km/h"`, and `"Wind: 11 mph"`

**Edge Cases**:
- Non-finite values (`NaN`, `Infinity`, `-Infinity`) format safely as `0` in all units (`"0° C"`, `"0° F"`, `"Wind: 0 m/s"`, `"Wind: 0 km/h"`, `"Wind: 0 mph"`).
- Negative-zero rounding (e.g. `-0.2° C` or `-17.8° C -> 0° F`) normalizes to `"0° C"` / `"0° F"`, never `"-0° ..."`.
- Default parameters (`TemperatureUnit.CELSIUS`, `WindSpeedUnit.METERS_PER_SECOND`) preserve full backward compatibility with `REQ-108`.

---

### REQ-602: Multiplatform Settings Persistence

**Contract**: User unit preferences are managed through `SettingsRepository` (`val settings: StateFlow<WeatherSettings>`, `setTemperatureUnit`, `setWindSpeedUnit`) with platform-native persistent implementations and an in-memory test implementation:
- **Android**: `AndroidSettingsRepository` backed by `SharedPreferences` (`"beautiful_weather_settings"`).
- **iOS**: `IosSettingsRepository` backed by `NSUserDefaults.standardUserDefaults`.
- **Desktop (JVM)**: `DesktopSettingsRepository` backed by `java.util.prefs.Preferences`.
- **Tests**: `InMemorySettingsRepository`.

- **Given** a user changes temperature unit to `FAHRENHEIT` and wind speed unit to `MILES_PER_HOUR`
- **When** a new repository instance is created against the same backing store (simulating app restart)
- **Then** `settings.value` restores `WeatherSettings(FAHRENHEIT, MILES_PER_HOUR)`

**Edge Cases**:
- Missing, blank, or unrecognized persisted enum names safely fall back to `TemperatureUnit.CELSIUS` and `WindSpeedUnit.METERS_PER_SECOND` without throwing.

---

### REQ-603: Reactive Unit Updates Without Network Reload

**Contract**: `WeatherViewModel` exposes `val settings: StateFlow<WeatherSettings>` along with `setTemperatureUnit(unit)` and `setWindSpeedUnit(unit)`.

- **Given** `WeatherUiState.Content` is displayed with `selectedIndex = 2`
- **When** the user switches `TemperatureUnit` to `FAHRENHEIT` or `WindSpeedUnit` to `KILOMETERS_PER_HOUR`
- **Then** all four bands immediately re-render in the newly selected units
- **And** zero network or location calls are triggered
- **And** `selectedIndex` (`2`) and loaded `dayData` remain unchanged

---

### REQ-604: Settings Entry Point in City Bottom Bar

**Contract**: `CityBottomBar` renders a minimalist Settings icon button (`testTag = "settings_button"`, `contentDescription = "Open settings"`) alongside the Refresh action in the `#000000` bottom bar.

- **Given** `WeatherScreen` is displaying `WeatherUiState.Content`
- **When** the user taps `"settings_button"`
- **Then** the Settings screen opens smoothly over the forecast view

---

### REQ-605: Settings Screen Visual Design & Controls

**Contract**: `SettingsScreen` renders full-bleed edge-to-edge in BeautifulWeather's warm dusk palette (`NightBg` `#644749` backdrop with light status bar icons via `SystemStatusBarEffect(useDarkIcons = false)`, warm sand `#E3BB88` active pills, and `#FFFFFF` typography):
- Header with `"Settings"` title and a Close/Back button (`testTag = "settings_close_button"`).
- **Temperature** card with selectable options `"°C"` (`testTag = "unit_temp_celsius"`) and `"°F"` (`testTag = "unit_temp_fahrenheit"`) plus live example preview.
- **Wind Speed** card with selectable options `"m/s"` (`testTag = "unit_wind_mps"`), `"km/h"` (`testTag = "unit_wind_kmh"`), and `"mph"` (`testTag = "unit_wind_mph"`) plus live example preview.

- **Given** `SettingsScreen` is open with `TemperatureUnit.CELSIUS` and `WindSpeedUnit.METERS_PER_SECOND`
- **When** the user taps `"unit_temp_fahrenheit"` and `"unit_wind_mph"`
- **Then** both selections highlight immediately, previews update to `"68° F"` and `"Wind: 11 mph"`, and closing Settings shows all forecast bands in `° F` and `mph`

---

### REQ-606: Dismiss & System Back Behavior

**Contract**: Tapping the Close button (or triggering platform system Back on Android while Settings is open) closes the Settings overlay and returns to the forecast screen without exiting the app or resetting `selectedIndex`.

- **Given** Settings is open over `WeatherUiState.Content(selectedIndex = 1)`
- **When** the user taps `"settings_close_button"` (or presses system Back on Android)
- **Then** Settings dismisses smoothly and band `1` remains selected
