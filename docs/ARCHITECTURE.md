# BeautifulWeather — Compose Multiplatform Architecture

This document describes the target **Kotlin Multiplatform (KMP)** + **Compose Multiplatform (CMP)** architecture of BeautifulWeather across **Android**, **iOS**, and **Desktop (JVM)**.

---

## 1. Module & Source Set Graph

BeautifulWeather separates the shared multiplatform library (`:composeApp`) from the thin Android application host (`:app`) and the native Xcode SwiftUI host (`iosApp/`). See [ADR-001](adr/ADR-001-compose-multiplatform-targets.md) for the rationale.

```mermaid
flowchart TD
    APP[":app (com.android.application)\nMainActivity.kt, AndroidManifest.xml,\nPlay Store metadata & signing"] --> CMP
    IOS["iosApp/ (Xcode SwiftUI Host)\niOSApp.swift, ContentView.swift, Info.plist"] --> CMP
    CMP[":composeApp (KMP + Compose Multiplatform Library)"]

    subgraph CMP_SOURCES [":composeApp Source Sets"]
        COMMON["commonMain\n• config/WeatherBuildConfig (generated)\n• domain/ (models, ForecastConverter, FormatUtils, LocationProvider)\n• data/ (Ktor WeatherApiClient, DTOs, ForecastRepository, MockForecastRepository)\n• presentation/ (WeatherUiState, WeatherViewModel)\n• di/ (AppContainer)\n• ui/ (WeatherTheme, SectionChoreography, WeatherScreen, 8 Canvas Painters)"]
        ANDROID["androidMain\n• platform/AndroidLocationProvider (FusedLocationProviderClient + AndroidLocationPermissionHelper)\n• data/remote/HttpClientFactory.android.kt (OkHttp engine)\n• ui/theme/SystemStatusBarEffect.android.kt (WindowInsetsController)"]
        IOSMAIN["iosMain\n• platform/IosLocationProvider (CLLocationManager)\n• data/remote/HttpClientFactory.ios.kt (Darwin engine)\n• ui/theme/SystemStatusBarEffect.ios.kt (UIStatusBarStyle bridge)\n• MainViewController (ComposeUIViewController)"]
        DESKTOP["desktopMain\n• Main.kt (Compose Desktop Window + City/Demo toolbar)\n• platform/DesktopLocationProvider (presets + default coords)\n• data/remote/HttpClientFactory.desktop.kt (OkHttp engine)\n• ui/theme/SystemStatusBarEffect.desktop.kt (no-op)"]
        CTEST["commonTest\n• ForecastConverterTest, FormatUtilsTest\n• WeatherApiClientTest (Ktor MockEngine)\n• WeatherViewModelTest\n• SectionChoreographyMathTest\n• WeatherIconGeometryTest"]
        DTEST["desktopTest\n• WeatherScreenUiTest (runComposeUiTest)\n• DesktopLocationProviderTest"]
        ATEST["androidHostTest\n• AndroidLocationPermissionHelperTest"]
    end

    CMP --- CMP_SOURCES
```

### Package Root
All shared Kotlin code lives under `com.tnovoselec.beautifulweather`:
- `com.tnovoselec.beautifulweather.config` — Gradle-generated `WeatherBuildConfig` (`OPENWEATHER_API_KEY`), exposed via `BuildConfigProvider`.
- `com.tnovoselec.beautifulweather.domain` — Pure Kotlin models, `ForecastConverter`, `FormatUtils`, `LocationProvider`, `ForecastRepository`.
- `com.tnovoselec.beautifulweather.data` — Ktor `WeatherApiClient`, `HttpClientFactory`, `@Serializable` DTOs, `RemoteForecastRepository`, `MockForecastRepository`.
- `com.tnovoselec.beautifulweather.platform` — Target-specific `LocationProvider` implementations (`AndroidLocationProvider`, `IosLocationProvider`, `DesktopLocationProvider`).
- `com.tnovoselec.beautifulweather.presentation` — `WeatherUiState`, `WeatherViewModel`.
- `com.tnovoselec.beautifulweather.di` — `AppContainer` constructor-injection graph.
- `com.tnovoselec.beautifulweather.ui` — `theme`, `choreography`, `icon`, `components`, `WeatherScreen`, `BeautifulWeatherApp`.

---

## 2. Unidirectional Data Flow (UDF) & State Machine

`WeatherViewModel` owns a single `StateFlow<WeatherUiState>`. UI composables render purely from state and dispatch discrete user intents (`loadForecast`, `retry`, `refresh`, `onSectionSelected`, `onPermissionResult`, `enableDemoMode`, `disableDemoMode`, `selectCoordinates`).

```mermaid
stateDiagram-v2
    [*] --> Loading: init / loadForecast()
    Loading --> PermissionRequired: LocationResult.PermissionDenied
    Loading --> Content: Forecast loaded (live or demo)
    Loading --> Error: LocationUnavailable or API/Parse error

    PermissionRequired --> Loading: Permission granted / retry
    PermissionRequired --> Content: Use Demo Mode

    Error --> Loading: Retry
    Error --> Content: Use Demo Mode

    Content --> Content: Select band (selectedIndex)
    Content --> Content: Refresh (isRefreshing = true -> false)
    Content --> Error: Refresh failed (optional fallback / error)
    Content --> Loading: Switch Live/Demo or City Preset
```

### State Model (`WeatherUiState`)
```kotlin
sealed interface WeatherUiState {
    data object Loading : WeatherUiState

    data class PermissionRequired(
        val permanentlyDenied: Boolean = false,
    ) : WeatherUiState

    data class Content(
        val dayData: DayData,
        val selectedIndex: Int = 0,
        val isRefreshing: Boolean = false,
        val isDemoMode: Boolean = false,
    ) : WeatherUiState

    data class Error(
        val message: String,
        val canRetry: Boolean = true,
    ) : WeatherUiState
}
```

### Key Behavioral Guarantees
- **Single-shot location fetch**: Unlike legacy `MainActivity` (which subscribed to continuous location updates on every `onResume`), `WeatherViewModel` loads once per startup and only re-fetches on explicit user refresh, city preset switch, or retry.
- **Demo fallback**: When `WeatherBuildConfig.OPENWEATHER_API_KEY` is blank, the app gracefully defaults to `MockForecastRepository` with `isDemoMode = true` rather than failing with HTTP 401.
- **Pure layout choreography**: `SectionChoreography` computes `sectionHeight = containerHeight / 2` and collapsed strip offsets purely from the forecast container's current measured height, keeping rotation, split-screen, and Desktop window resizing exact.

---

## 3. Platform Boundaries (`expect`/`actual` & Interfaces)

Platform-specific behavior is isolated behind minimal boundaries so >90% of the codebase stays in `commonMain` and is testable on JVM without emulators:

| Boundary | Mechanism | `androidMain` | `iosMain` | `desktopMain` |
|---|---|---|---|---|
| **Location** | Interface `LocationProvider` | `AndroidLocationProvider` (`FusedLocationProviderClient`; accepts Fine or Coarse permission) | `IosLocationProvider` (`CLLocationManager` `WhenInUse`) | `DesktopLocationProvider` (configurable city presets, no OS prompt) |
| **HTTP Engine** | `expect fun createPlatformHttpClientEngine(): HttpClientEngine` (or `HttpClientFactory`) | Ktor `OkHttp` engine | Ktor `Darwin` (`NSURLSession`) engine | Ktor `OkHttp` engine |
| **Status Bar Contrast** | `@Composable expect fun SystemStatusBarEffect(useDarkIcons: Boolean)` | `WindowCompat.getInsetsController(...).isAppearanceLightStatusBars = useDarkIcons` | Updates preferred `UIStatusBarStyle` (`darkContent` vs `lightContent`) via host callback | No-op (desktop window chrome) |
| **Permission Request Trigger** | Lambda callback passed from host to `BeautifulWeatherApp` | `ActivityResultContracts.RequestMultiplePermissions` (`FINE` + `COARSE`) | `CLLocationManager.requestWhenInUseAuthorization()` / Settings deep-link | Not required (no-op / immediate grant) |
| **Entry Point** | Platform host | `:app` `MainActivity` (`enableEdgeToEdge()`, `setContent`) | `MainViewController()` embedded in SwiftUI `ContentView` | `desktopMain/Main.kt` Compose `Window` (`420.dp × 840.dp`) |

---

## 4. Lightweight Manual DI (`AppContainer`)

As decided in [ADR-002](adr/ADR-002-ktor-coroutines-and-manual-di.md), Dagger 2 (11 legacy DI files + annotation processing) is replaced by a single constructor-injected `AppContainer` in `commonMain`:

```kotlin
class AppContainer(
    val locationProvider: LocationProvider,
    val apiKey: String = BuildConfigProvider.openWeatherApiKey,
    val clock: Clock = Clock.System,
    val httpClient: HttpClient = HttpClientFactory.create(),
) {
    val forecastConverter = ForecastConverter(clock = clock)
    val weatherApiClient = WeatherApiClient(httpClient = httpClient, apiKey = apiKey)
    val remoteRepository: ForecastRepository = RemoteForecastRepository(weatherApiClient, forecastConverter)
    val mockRepository: MockForecastRepository = MockForecastRepository()

    fun createWeatherViewModel(scope: CoroutineScope): WeatherViewModel = ...
    fun close() { httpClient.close() }
}
```

Every collaborator (`Clock`, `HttpClient`, `LocationProvider`, `ForecastRepository`) is injectable in `commonTest` with zero mocking frameworks or reflection.

---

## 5. Legacy-to-CMP Class Mapping

| Legacy Android File(s) | Target CMP File(s) | Notes |
|---|---|---|
| `BeautifulWeatherApplication.java`, `di/*` (11 files) | `commonMain/.../di/AppContainer.kt` | Pure Kotlin constructor DI; removes Dagger 2 & APT |
| `activity/BaseActivity.java`, `activity/MainActivity.java` | `app/.../MainActivity.kt`, `commonMain/.../presentation/WeatherViewModel.kt`, `commonMain/.../ui/WeatherScreen.kt` | Thin edge-to-edge Compose host + shared UDF screen |
| `api/WeatherApi.java`, `api/WeatherService.java`, `api/model/HourlyForecast.java` | `commonMain/.../data/remote/WeatherApiClient.kt`, `.../dto/ForecastResponseDto.kt` | Ktor 3 + `@Serializable` DTOs, externalized API key |
| `business/ModelConverter.java` | `commonMain/.../domain/ForecastConverter.kt` | `Clock`-injected UTC bucketing, nearest-slot fallback, null-safe weather extraction |
| `business/LocationDealer.java` | `commonMain/.../domain/LocationProvider.kt`, `androidMain/.../AndroidLocationProvider.kt`, `iosMain/.../IosLocationProvider.kt`, `desktopMain/.../DesktopLocationProvider.kt` | Replaces unmaintained `android-reactive-location` & disables Jetifier |
| `model/{CityData,DayData,DaySection,DaySectionData}.java` | `commonMain/.../domain/model/WeatherModels.kt` | Immutable Kotlin models decoupled from Android `R.color` |
| `mock/MockDataProvider.java` | `commonMain/.../data/MockForecastRepository.kt` | Shared Demo mode & UI preview fixture provider |
| `ui/SectionChoreographer.java`, `ui/view/DaySectionView.java`, `res/layout/*.xml` | `commonMain/.../ui/choreography/SectionChoreography.kt`, `.../ui/components/{DaySectionBand,CityBottomBar,LoaderOverlay,PermissionRequiredView,ErrorView}.kt`, `.../ui/WeatherScreen.kt` | Pure layout math + Compose staggered animations + explicit state views |
| `ui/Cloud.java`, `ui/IconViewEnum.java`, `ui/IconPainterFactory.java`, `ui/view/WeatherIconView.java`, `ui/painter/*.java` | `commonMain/.../ui/icon/WeatherIconCanvas.kt`, `WeatherIconState.kt`, `CloudGeometry.kt`, `SunPainter.kt`, `MoonPainter.kt`, `CloudPainter.kt`, `RainPainter.kt`, `ThunderPainter.kt`, `SnowPainter.kt`, `MistPainter.kt`, `WindPainter.kt` | Delta-time `DrawScope` painters; all 8 icons implemented; fixes `D1`, `D3`, `D5`, `D6` |
| `ui/util/FormatUtils.java` | `commonMain/.../domain/FormatUtils.kt` | Trimmed capitalization + metric units (`° C`, `m/s`, `%`) |
| `res/values/{colors,dimens,styles}.xml` | `commonMain/.../ui/theme/WeatherColors.kt`, `WeatherTheme.kt` | Exact legacy palette + WCAG relative luminance helper |
| *(New)* iOS Host | `iosApp/BeautifulWeather.xcodeproj`, `iosApp/iosApp/{iOSApp,ContentView}.swift`, `Info.plist` | SwiftUI host embedding `MainViewController()` |
| *(New)* Desktop Host | `composeApp/src/desktopMain/.../Main.kt` | Resizable Compose Desktop window + city preset / demo switcher |
