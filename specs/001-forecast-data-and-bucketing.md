# Spec 001: Forecast Data, UTC Bucketing, Icon Mapping & Formatting

- **Spec ID**: `SPEC-001`
- **Status**: `Approved`
- **Target Modules**: `:composeApp` (`commonMain`, `commonTest`)
- **Related Legacy Files**:
  - `app/src/main/java/com/tnovoselec/beautifulweather/api/WeatherApi.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/api/WeatherService.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/api/model/HourlyForecast.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/business/ModelConverter.java`
  - `app/src/main/java/com/tnovoselec/beautifulweather/ui/util/FormatUtils.java`
- **Defects Resolved**: `D2` (frozen static `DateTime` constants), `D7` (unsafe `weather.get(0)`), `D8` (trailing space & missing units), `D9` (hardcoded API key)

---

## Requirements

### REQ-101: OpenWeatherMap Forecast Endpoint Contract

**Contract**: `WeatherApiClient` fetches the 5-day / 3-hour forecast from OpenWeatherMap over HTTPS using metric units and query parameters `lat`, `lon`, `units=metric`, and `APPID`.

- **Given** coordinates `(lat = 45.815, lon = 15.9819)` and a non-blank API key `"test-key"`
- **When** `WeatherApiClient.getForecast(latitude, longitude)` is invoked
- **Then** an HTTP `GET` request is sent to `https://api.openweathermap.org/data/2.5/forecast` with query parameters `lat=45.815`, `lon=15.9819`, `units=metric`, and `APPID=test-key`
- **And** a `200 OK` JSON response is deserialized into `ForecastResponseDto`

**Edge Cases**:
- HTTP 4xx (e.g., `401 Unauthorized` for invalid API key, `429 Too Many Requests`) and 5xx responses MUST throw a typed/propagated exception rather than returning empty or corrupt data.
- Network timeouts, DNS failures, and malformed/truncated JSON payloads MUST fail with a catchable exception so the ViewModel transitions cleanly to `WeatherUiState.Error`.

---

### REQ-102: Externalized API Key & Demo Fallback

**Contract**: The OpenWeatherMap API key MUST NOT be hardcoded in committed Kotlin source files. It is injected at build time into `WeatherBuildConfig.OPENWEATHER_API_KEY` from `local.properties` (`OPENWEATHER_API_KEY=...`), Gradle property (`-POPENWEATHER_API_KEY=...`), or environment variable (`OPENWEATHER_API_KEY`), defaulting to `""` when absent.

- **Given** no `OPENWEATHER_API_KEY` is configured in `local.properties`, Gradle properties, or environment
- **When** the project builds and launches
- **Then** compilation succeeds with `WeatherBuildConfig.OPENWEATHER_API_KEY == ""`
- **And** the app falls back cleanly to Demo mode (`MockForecastRepository`) instead of issuing a doomed unauthenticated HTTP request

- **Given** `OPENWEATHER_API_KEY` is configured with a non-blank value
- **When** the app launches in live mode
- **Then** `WeatherApiClient` uses that key as the `APPID` query parameter

**Edge Cases**:
- Whitespace-only API keys (e.g., `"   "`) MUST be treated identically to empty `""`.
- Precedence order at build time: Gradle `-POPENWEATHER_API_KEY` > `local.properties` `OPENWEATHER_API_KEY` > environment variable `OPENWEATHER_API_KEY` > `""`.

---

### REQ-103: Multiplatform Serializable Forecast DTOs

**Contract**: OpenWeatherMap JSON responses are parsed in `commonMain` using `kotlinx.serialization` with `ignoreUnknownKeys = true` and safe defaults for optional fields.

- **Given** a valid OpenWeatherMap `/data/2.5/forecast` JSON payload containing `city` (`id`, `name`, `country`) and `list` of forecast entries (`dt` in epoch seconds, `main` with `temp` and `humidity`, `weather` list with `id` and `description`, `wind` with `speed`, plus extra fields like `pop`, `sys`, `dt_txt`, `visibility`)
- **When** deserialized into `ForecastResponseDto`
- **Then** unknown JSON fields are ignored without error
- **And** `dt` (epoch seconds) converts cleanly to `Instant.fromEpochSeconds(dt)`

**Edge Cases**:
- Missing optional nested objects (`wind`, `clouds`, `country`) or an empty `weather: []` array MUST deserialize safely without crashing.
- Missing `city.name` defaults to `"Unknown"` (or non-null empty fallback) rather than throwing NPE.

---

### REQ-104: Clock-Injected UTC Time-Window Bucketing

**Contract**: `ForecastConverter` MUST inject a `kotlinx.datetime.Clock` (never `static final` class-load timestamps) and compute four UTC anchor timestamps per conversion:
- `MORNING`: `09:00:00 UTC`
- `DAY`: `15:00:00 UTC`
- `EVENING`: `21:00:00 UTC`
- `NIGHT`: `03:00:00 UTC`

Any anchor strictly earlier than `clock.now()` rolls forward by `+1 day` (`+24h`). Anchors are sorted chronologically so the soonest upcoming day-part appears first (index `0`). Each anchor matches forecast slots within `±1 hour` (`abs(slotInstant - anchorInstant) < 1 hour`, or `<= 1 hour` picking the closest slot).

- **Given** `clock.now()` is `2026-05-10T06:00:00Z` and forecast slots exist at `09:00Z`, `15:00Z`, `21:00Z`, and next-day `03:00Z`
- **When** `ForecastConverter.convert(response)` runs
- **Then** the returned `DayData.sections` contains `[MORNING, DAY, EVENING, NIGHT]` in that chronological order

- **Given** `clock.now()` is `2026-05-10T16:30:00Z` (after Morning `09:00Z` and Day `15:00Z`)
- **When** `ForecastConverter.convert(response)` runs
- **Then** `MORNING` and `DAY` anchors roll forward to `2026-05-11`
- **And** `DayData.sections` is ordered `[EVENING, NIGHT, MORNING, DAY]`

- **Given** the same `ForecastConverter` instance stays alive across a day boundary while `clock.now()` advances by 12 hours
- **When** `convert()` is invoked again
- **Then** anchors are recomputed fresh from the new `clock.now()` (fixes `D2`)

**Edge Cases**:
- Exact midnight (`00:00:00Z`) rolls no anchor forward and produces `[NIGHT, MORNING, DAY, EVENING]`.
- Exact anchor timestamp (`clock.now() == 09:00:00Z`): anchor at `09:00:00Z` is not strictly less than `now`, so `MORNING` remains today.
- Multiple forecast entries falling inside `±1h` of the same anchor MUST yield only one `DaySectionData` for that anchor (the slot with minimum `|slot - anchor|`), never duplicates.

---

### REQ-105: Nearest-Slot Fallback & Four-Section Invariant

**Contract**: Whenever `ForecastResponseDto.list` is non-empty, `ForecastConverter.convert()` MUST produce **exactly 4** chronological `DaySectionData` entries (one for each of `MORNING`, `DAY`, `EVENING`, `NIGHT`). If no forecast slot falls within `±1h` of a given anchor, the converter falls back to the chronologically nearest available forecast slot (preferring unused slots when ≥4 slots exist).

- **Given** a forecast payload with 3-hour slots shifted by 90 minutes (e.g., `07:30Z`, `10:30Z`, `13:30Z`, `16:30Z`, `19:30Z`, `22:30Z`, `01:30Z`, `04:30Z`) so none fall strictly inside `±1h`
- **When** `ForecastConverter.convert(response)` runs
- **Then** exactly 4 sections are returned, each matched to the nearest slot for its anchor, in chronological anchor order

- **Given** a partial payload containing only 2 forecast slots
- **When** `ForecastConverter.convert(response)` runs
- **Then** exactly 4 sections are still produced by falling back to the nearest available slot for each anchor (preventing `IndexOutOfBoundsException` in the 4-band UI)

**Edge Cases**:
- If `ForecastResponseDto.list` is completely empty, `ForecastConverter.convert()` MUST fail explicitly (throw `IllegalArgumentException` / return `Result.failure`) so the UI enters `WeatherUiState.Error` rather than rendering fabricated data or crashing on index access.

---

### REQ-106: Null-Safe Weather Extraction & Condition ID-to-Icon Mapping

**Contract**: Weather metadata is extracted safely via `slot.weather.firstOrNull()` (fixing `D7`). OpenWeatherMap condition IDs map deterministically to `WeatherIcon`:

| OpenWeatherMap `weather.id` | `DaySection` | Mapped `WeatherIcon` |
|---|---|---|
| `200..299` | Any | `WeatherIcon.THUNDERSTORM` |
| `300..599` (includes `300..399` drizzle & `500..599` rain) | Any | `WeatherIcon.RAIN` |
| `600..699` | Any | `WeatherIcon.SNOW` |
| `700..799` | Any | `WeatherIcon.MIST` |
| `800` | `DaySection.NIGHT` | `WeatherIcon.MOON` |
| `800` | `MORNING`, `DAY`, `EVENING` | `WeatherIcon.SUN` |
| `801..900` | Any | `WeatherIcon.CLOUD` |
| Any other / missing `weather` | Any | `WeatherIcon.SUN` |

- **Given** a forecast slot with `weather.id = 800`
- **When** mapped for `DaySection.NIGHT` vs `DaySection.DAY`
- **Then** `NIGHT` maps to `WeatherIcon.MOON` and `DAY` maps to `WeatherIcon.SUN`

- **Given** a forecast slot with `weather = emptyList()`
- **When** `ForecastConverter.convert()` processes the slot
- **Then** no `IndexOutOfBoundsException` or `NullPointerException` is thrown
- **And** the icon defaults to `WeatherIcon.SUN` and description defaults to `""` (or `"Clear"`)

**Edge Cases**:
- Boundary IDs: `199` -> `SUN`, `200` -> `THUNDERSTORM`, `299` -> `THUNDERSTORM`, `300` -> `RAIN`, `499` -> `RAIN`, `599` -> `RAIN`, `600` -> `SNOW`, `699` -> `SNOW`, `700` -> `MIST`, `799` -> `MIST`, `800` -> `SUN`/`MOON`, `801` -> `CLOUD`, `900` -> `CLOUD`, `901` -> `SUN`.

---

### REQ-107: Description Title-Case Formatting

**Contract**: `FormatUtils.formatDescription(description: String)` capitalizes the first character of every whitespace-separated word, joins them with a single space, and produces **no leading or trailing spaces** (fixing `D8`).

- **Given** input `"light rain"`
- **When** `FormatUtils.formatDescription("light rain")` is called
- **Then** it returns `"Light Rain"` (length 10, no trailing space)

- **Given** input `"  scattered   clouds  "`
- **When** `FormatUtils.formatDescription("  scattered   clouds  ")` is called
- **Then** it returns `"Scattered Clouds"`

**Edge Cases**:
- Empty `""` or whitespace-only `"   "` returns `""` without throwing.
- Single-character words (e.g., `"a"`) return `"A"`.
- Already capitalized input (`"Clear Sky"`) remains `"Clear Sky"`.

---

### REQ-108: Metric Measurement Formatting

**Contract**: `FormatUtils` provides consistent, multiplatform string formatters for temperature, wind speed, and humidity including explicit metric units (fixing `D8`):
- `formatTemperature(tempCelsius: Double): String` -> `"${tempCelsius.roundToInt()}° C"`
- `formatWind(speedMetersPerSecond: Double): String` -> `"Wind: ${speedMetersPerSecond.roundToInt()} m/s"`
- `formatHumidity(humidityPercent: Double): String` -> `"Humidity: ${humidityPercent.roundToInt()}%"`

- **Given** `temp = 21.6`, `wind = 5.4`, `humidity = 76.2`
- **When** formatted via `FormatUtils`
- **Then** outputs are `"22° C"`, `"Wind: 5 m/s"`, and `"Humidity: 76%"`

**Edge Cases**:
- Negative temperatures (e.g., `-1.4` -> `"-1° C"`, `-0.2` -> `"0° C"` — never `"-0° C"`).
- Zero values (`0.0` -> `"0° C"`, `"Wind: 0 m/s"`, `"Humidity: 0%"`).
- NaN or infinite doubles MUST be guarded or rounded safely without crashing the UI.
