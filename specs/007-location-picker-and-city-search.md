# Spec 007: Location Picker & City Search

- **Spec ID**: `SPEC-007`
- **Status**: `Approved`
- **Target Modules**: `:composeApp` (`commonMain`, `androidMain`, `iosMain`, `desktopMain`, `commonTest`, `desktopTest`, `androidHostTest`)

---

## Requirements

### REQ-701: OpenWeatherMap Direct Geocoding Client & City Search Repository

**Contract**: City search resolves user queries via OpenWeatherMap's Direct Geocoding API (`GET https://api.openweathermap.org/geo/1.0/direct`) reusing the existing `OPENWEATHER_API_KEY`:
- Query parameters: `q=<trimmedQuery>`, `limit=5` (default), `appid=<OPENWEATHER_API_KEY>`.
- DTO `GeocodingResultDto` is `@Serializable` with `ignoreUnknownKeys = true` and safe optional defaults for `name`, `lat`, `lon`, `country`, `state`.
- Valid entries (non-blank `name`, finite `lat` in `[-90, 90]`, finite `lon` in `[-180, 180]`) map to `CitySearchResult(name, state, country, coordinates)` and deduplicate identical `(name, state, country)` tuples preserving API ranking order.
- Blank or single-character queries (`trimmed.length < 2`) return `emptyList()` immediately without making a network request.
- All HTTP, network, and JSON errors throw `WeatherApiException` with sanitized messages that never leak `OPENWEATHER_API_KEY` or raw URLs.
- When `OPENWEATHER_API_KEY` is blank (Demo Mode), `DemoCitySearchRepository` provides instant offline city filtering over built-in world cities.

- **Given** query `"Zagreb"` with a valid API key
- **When** `GeocodingApiClient.searchCities("Zagreb")` is invoked
- **Then** a `GET` request is sent to `/geo/1.0/direct?q=Zagreb&limit=5&appid=<key>` and matching `CitySearchResult` items are returned

- **Given** query `"a"` or `"   "`
- **When** `RemoteCitySearchRepository.searchCities(query)` is invoked
- **Then** `emptyList()` is returned without executing any HTTP request

**Edge Cases**:
- HTTP 401/429/5xx or malformed JSON throws sanitized `WeatherApiException` with no key or URL leakage.
- Duplicate entries returned by OpenWeather for the same `(name, state, country)` collapse to the first entry.

---

### REQ-702: Persistent Location Preference (`CurrentLocation` vs `CustomCity`)

**Contract**: `WeatherSettings` includes `locationPreference: LocationPreference` where `LocationPreference` is either:
- `LocationPreference.CurrentLocation` (default — uses platform geolocation via `LocationProvider`), or
- `LocationPreference.CustomCity(name, state, country, coordinates)` (fetches forecast for the chosen city coordinates without invoking device GPS).

`SettingsRepository` persists `locationPreference` across app restarts on all targets:
- **Android**: `SharedPreferences` (`AndroidSettingsRepository`).
- **iOS**: `NSUserDefaults` (`IosSettingsRepository`).
- **Desktop (JVM)**: `java.util.prefs.Preferences` (`DesktopSettingsRepository`).
- **Tests**: `InMemorySettingsRepository`.

- **Given** the user selects `CustomCity("Tokyo", null, "JP", Coordinates(35.6762, 139.6503))`
- **When** a new repository instance is opened against the same backing store (simulating app restart)
- **Then** `settings.value.locationPreference` restores `CustomCity("Tokyo", null, "JP", Coordinates(35.6762, 139.6503))`

**Edge Cases**:
- Corrupt, incomplete, or out-of-range persisted coordinates safely fall back to `LocationPreference.CurrentLocation`.

---

### REQ-703: ViewModel Location Mode Switching & Debounced City Search

**Contract**: `WeatherViewModel` manages location choice and city search state:
- Exposes `val citySearchState: StateFlow<CitySearchUiState>` (`query`, `isSearching`, `results`, `errorMessage`, `hasSearched`).
- `onCitySearchQueryChanged(query)`: debounces queries (`300ms` default, configurable for deterministic tests), cancels in-flight search jobs on new keystrokes, clears results when `< 2` chars, and populates `results` or sanitized `errorMessage`.
- `selectCity(city: CitySearchResult)`: persists `LocationPreference.CustomCity`, clears search state, and immediately loads the forecast for `city.coordinates` (skipping `LocationProvider`), preferring `city.name` as the displayed city name in `dayData.city.name`.
- `selectCurrentLocation()`: persists `LocationPreference.CurrentLocation`, clears search state, exits demo mode if an API key is configured, and reloads via `LocationProvider`.
- On initial `loadForecast()`, honors any previously persisted `CustomCity` without invoking `LocationProvider`.

- **Given** the app starts with a persisted `CustomCity("Paris", ...)`
- **When** `loadForecast()` runs
- **Then** `remoteRepository.getForecast(parisCoords)` is called directly and `locationProvider.getCurrentLocation()` is NOT called

- **Given** the app is showing a custom city forecast
- **When** `selectCurrentLocation()` is called
- **Then** `locationPreference` resets to `CurrentLocation`, `locationProvider.getCurrentLocation()` is called, and the forecast reloads for GPS coordinates

---

### REQ-704: Location Picker Entry Points

**Contract**:
- Tapping the city name area in `CityBottomBar` (`testTag = "location_picker_button"`, `contentDescription = "Change location"`) opens `LocationPickerScreen`.
- `CityBottomBar` displays a subtle mode indicator glyph (GPS crosshair when using `CurrentLocation`, map pin when using `CustomCity`) and subtle chevron next to the city name while preserving `testTag = "city_name_text"`.
- `PermissionRequiredView` also exposes a `"Search for a City"` action (`testTag = "permission_search_city_button"`) so users who decline GPS permission can immediately pick a city manually.

---

### REQ-705: Location Picker Screen UI & Controls

**Contract**: `LocationPickerScreen` renders full-bleed edge-to-edge in BeautifulWeather's warm dusk palette (`NightBg` `#644749` backdrop with light status-bar icons, warm sand `#E3BB88` active highlight, and `#FFFFFF` typography):
- Header with `"Location"` title and Close button (`testTag = "location_close_button"`).
- **Current Location** card (`testTag = "location_current_button"`) showing `"Current Location"` with an `"Active"` badge when `LocationPreference.CurrentLocation` is selected.
- **City Search** input field (`testTag = "location_search_input"`) with placeholder `"Search city..."`, clear button (`testTag = "location_search_clear"`) when non-empty, and inline progress indicator while searching.
- Live results list (`testTag = "city_result_0"`, `"city_result_1"`, ...) showing city name and region/country subtitle, plus empty-results and sanitized error states.

---

### REQ-706: Dismiss & System Back Behavior

**Contract**: Selecting Current Location, selecting a city result, tapping Close (`"location_close_button"`), or pressing Android system Back while `LocationPickerScreen` is open dismisses the overlay and clears transient search input without exiting the app.

---

### REQ-707: LRU Recent Cities Cache (Max 5)

**Contract**: The application maintains a persisted Least Recently Used (LRU) list of up to **5** recently selected cities inside `WeatherSettings.recentCities`:
- Selecting any city (from live search results or from the recent cities list) records it at **index 0** (most recently used), removing any prior duplicate matching `(name, state, country)` case-insensitively, and truncates the list to at most `5` entries (evicting the least recently used entry at the tail).
- Re-selecting an existing recent city promotes it to index `0` without increasing the list size.
- Switching back to `CurrentLocation` preserves the saved recent cities list.
- Users can remove an individual recent city via its remove action without affecting the other entries.
- Persisted across app restarts on all targets (`SharedPreferences` on Android, `NSUserDefaults` on iOS, `java.util.prefs.Preferences` on Desktop) via safe JSON encoding with fallback to `emptyList()` on corrupt/invalid data.
- `LocationPickerScreen` displays a **"RECENT CITIES"** card (`testTag = "recent_cities_card"`) with rows (`testTag = "recent_city_0"`..`"recent_city_4"`) and remove buttons (`testTag = "recent_city_remove_0"`..`"recent_city_remove_4"`) whenever the search input is blank and at least one recent city is saved.

- **Given** 5 cities (`A, B, C, D, E`) were selected in order (so LRU order is `[E, D, C, B, A]`)
- **When** city `F` is selected
- **Then** the list becomes `[F, E, D, C, B]` and `A` (least recently used) is evicted

- **Given** LRU order is `[E, D, C, B, A]`
- **When** city `C` is re-selected
- **Then** the list becomes `[C, E, D, B, A]` with size still `5`

