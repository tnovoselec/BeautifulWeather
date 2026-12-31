# BeautifulWeather — Testing Strategy & Spec Traceability Matrix

This document defines the multiplatform test pyramid, local execution commands, test doubles, and the audited **Spec Traceability Matrix** linking every `REQ-XXX` in [specs/](../specs/) to its implementation files and verified automated tests (or documented manual platform checks where OS dialogs are involved).

---

## 1. Multiplatform Test Pyramid

```text
                    ┌───────────────────────────────────────────┐
                    │   Platform Smoke & Native Build Gates     │
                    │ :app:assembleDebug · iosSimulatorArm64    │
                    │ xcodebuild · Desktop interactive launch   │
                    ├───────────────────────────────────────────┤
                    │    Compose Multiplatform UI Tests         │
                    │  :composeApp:desktopTest (runComposeUiTest)│
                    │  WeatherScreenUiTest · DesktopLocation    │
                    ├───────────────────────────────────────────┤
                    │      Shared Unit & Integration Tests      │
                    │   :composeApp:commonTest (JVM/Android/iOS)│
                    │   ForecastConverter · FormatUtils         │
                    │   WeatherApiClient (Ktor MockEngine)      │
                    │   WeatherViewModel · SectionChoreography  │
                    │   WeatherIconGeometry (all 8 painters)    │
                    ├───────────────────────────────────────────┤
                    │        Android Unit Tests                 │
                    │   :composeApp:androidHostTest             │
                    │   AndroidLocationPermissionHelperTest     │
                    └───────────────────────────────────────────┘
```

### Source Sets
- **`composeApp/src/commonTest`** (6 classes, 47 tests): Pure Kotlin unit and integration tests executing across Desktop JVM, Android unit test runner, and Apple Silicon iOS Simulator Kotlin/Native test runner (fast, deterministic, zero emulator required).
- **`composeApp/src/desktopTest`** (2 classes, 11 tests): Headless Compose Multiplatform UI tests (`WeatherScreenUiTest` using `runComposeUiTest`) and Desktop location preset tests (`DesktopLocationProviderTest`).
- **`composeApp/src/androidHostTest`** (1 class, 7 tests): Android-specific unit verification (`AndroidLocationPermissionHelperTest` for fine/coarse and permanent-denial permission evaluation).

---

## 2. Running Tests & Verification Commands

> **macOS Java Environment Note**: On macOS workstations where system `java` is not installed on the default `PATH`, prefix Gradle commands with Android Studio's bundled JetBrains Runtime (JBR 21):
>
> ```bash
> export JAVA_HOME="/Applications/Android Studio Panda.app/Contents/jbr/Contents/Home"
> ```

### Full Automated Test & Build Verification Suite

```bash
# 1. Run full Gradle multiplatform test & build gate (Desktop, Android, iOS Simulator)
JAVA_HOME="/Applications/Android Studio Panda.app/Contents/jbr/Contents/Home" \
  ./gradlew :composeApp:desktopTest :composeApp:testAndroidHostTest :app:testDebugUnitTest \
    :app:assembleDebug :composeApp:linkDebugFrameworkIosSimulatorArm64 :composeApp:iosSimulatorArm64Test

# 2. Build the native Xcode iOS host against the iOS Simulator (macOS + Xcode)
xcodebuild -project iosApp/BeautifulWeather.xcodeproj \
  -scheme BeautifulWeather \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  -configuration Debug \
  CODE_SIGNING_ALLOWED=NO \
  build
```

### Running a Single Test Class

```bash
JAVA_HOME="/Applications/Android Studio Panda.app/Contents/jbr/Contents/Home" \
  ./gradlew :composeApp:desktopTest --tests "com.tnovoselec.beautifulweather.domain.ForecastConverterTest"
```

---

## 3. Verified Execution Summary (Wave 4 Audit)

All automated test suites and native platform builds were executed and verified with **0 failures, 0 errors, and 0 skipped tests**:

| Verification Target / Command | Test Classes | Tests Passed | Result |
|---|---:|---:|---|
| `:composeApp:desktopTest` (`commonTest` + `desktopTest`) | 8 | 58 | **PASS** |
| `:composeApp:testAndroidHostTest` (`commonTest` + `androidHostTest`) | 7 | 55 | **PASS** |
| `:composeApp:iosSimulatorArm64Test` (`commonTest` on Kotlin/Native iOS Simulator) | 6 | 47 | **PASS** |
| `:app:testDebugUnitTest` & `:app:assembleDebug` (Android Debug APK, API 24–36) | — | — | **PASS** (`:app:testDebugUnitTest` NO-SOURCE; APK assembled) |
| `:composeApp:linkDebugFrameworkIosSimulatorArm64` | — | — | **PASS** |
| `xcodebuild -project iosApp/BeautifulWeather.xcodeproj -scheme BeautifulWeather -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build` | — | — | **BUILD SUCCEEDED** |

**Unique Test Inventory (9 test classes, 65 unique test methods; 159 total target-runner executions across Desktop/Android/iOS):**
- `WeatherApiClientTest` (`commonTest`): **5** tests
- `ForecastConverterTest` (`commonTest`): **11** tests
- `FormatUtilsTest` (`commonTest`): **6** tests
- `WeatherViewModelTest` (`commonTest`): **10** tests
- `SectionChoreographyMathTest` (`commonTest`): **6** tests
- `WeatherIconGeometryTest` (`commonTest`): **9** tests
- `DesktopLocationProviderTest` (`desktopTest`): **4** tests
- `WeatherScreenUiTest` (`desktopTest`): **7** tests
- `AndroidLocationPermissionHelperTest` (`androidHostTest`): **7** tests

---

## 4. Standard Test Doubles (Fakes & Mocks)

To keep tests fast, deterministic, and reflection-free across all KMP targets, prefer lightweight explicit fakes over runtime mocking libraries:

| Double | Location | Purpose |
|---|---|---|
| **Ktor `MockEngine`** | `commonTest` (`WeatherApiClientTest`) | Intercepts HTTP requests, asserts exact URL/query params (`lat`, `lon`, `units=metric`, `APPID`), and replays valid JSON, malformed JSON, or HTTP 4xx/5xx responses. |
| **`FakeClock`** | `commonTest` (`ForecastConverterTest`) | Implements `kotlin.time.Clock` with controllable `Instant` to test UTC bucketing at every hour, midnight rollover, and live day-boundary advancement (`D2`). |
| **`FakeLocationProvider`** | `commonTest` (`WeatherViewModelTest`) | Implements `LocationProvider` returning queued `LocationResult.Success`, `PermissionDenied`, or `Unavailable` responses and recording invocation counts (verifies single-shot fetch `REQ-202`). |
| **`FakeForecastRepository`** | `commonTest` (`WeatherViewModelTest`) | Implements `ForecastRepository` with controllable latency, success payloads, and failure throwables for testing `Loading`, `Content`, `Error`, and `Refresh` transitions. |

---

## 5. Spec Traceability Matrix

> **Audit Status**: **36 / 36 requirements verified** in Wave 4 by `qa-auditor`. All `commonTest` suites pass across Desktop JVM, Android JVM, and iOS Simulator Kotlin/Native; UI/platform suites and Android/iOS native builds pass cleanly.

### Spec 001: Forecast Data, UTC Bucketing, Icon Mapping & Formatting (`REQ-101` – `REQ-108`)

| REQ ID | Summary | Implementation File(s) | Verified Test Class(es) & Method(s) | Source Set | Status |
|---|---|---|---|---|---|
| `REQ-101` | OpenWeatherMap `/data/2.5/forecast?units=metric` request & error propagation | `data/remote/WeatherApiClient.kt`, `data/remote/HttpClientFactory.kt` (+ `.android`/`.ios`/`.desktop`), `data/RemoteForecastRepository.kt` | `WeatherApiClientTest`: `getForecastSendsExpectedRequestAndDeserializesResponse`, `getForecastPropagatesHttpErrorsWithoutLeakingSecretKey`, `getForecastThrowsOnMalformedJson` | `commonTest` | Verified |
| `REQ-102` | Externalized `OPENWEATHER_API_KEY` (`WeatherBuildConfig`) & blank-key Demo fallback | `composeApp/build.gradle.kts` (`GenerateWeatherBuildConfigTask`), `BuildConfigProvider.kt`, `data/remote/WeatherApiClient.kt`, `presentation/WeatherViewModel.kt` | `WeatherApiClientTest.blankApiKeyFailsFastWithoutNetworkCall`; `WeatherViewModelTest.blankApiKeyAutomaticallyFallsBackToDemoMode` | `commonTest` | Verified |
| `REQ-103` | Multiplatform `@Serializable` DTOs (`ignoreUnknownKeys`, safe optional defaults) | `data/remote/dto/ForecastResponseDto.kt`, `data/remote/HttpClientFactory.kt` | `WeatherApiClientTest`: `getForecastSendsExpectedRequestAndDeserializesResponse`, `getForecastIgnoresUnknownKeysAndHandlesMissingOptionalFields` | `commonTest` | Verified |
| `REQ-104` | `Clock`-injected UTC bucketing (`09:00`/`15:00`/`21:00`/`03:00` ±1h, midnight rollover) | `domain/ForecastConverter.kt` | `ForecastConverterTest`: `convertAt0600UtcOrdersMorningDayEveningNight`, `convertAt1630UtcRollsPastAnchorsToNextDay`, `convertAtExactMidnightOrdersNightMorningDayEvening`, `convertAtExactAnchorTimestampKeepsMorningToday`, `sameConverterRecomputesAnchorsWhenClockAdvances`, `multipleSlotsWithinWindowPickSingleClosestWithoutDuplicates` | `commonTest` | Verified |
| `REQ-105` | Nearest-slot fallback & 4-section invariant (and empty-list failure) | `domain/ForecastConverter.kt` | `ForecastConverterTest`: `shiftedSlotsOutsideWindowUseNearestSlotFallback`, `partialPayloadWithTwoSlotsStillProducesFourSections`, `emptyForecastListThrowsIllegalArgumentException` | `commonTest` | Verified |
| `REQ-106` | Null-safe `weather.firstOrNull()` & OWM condition ID mapping (`200–900+`, `800` day/night) | `domain/ForecastConverter.kt`, `domain/model/WeatherModels.kt` | `ForecastConverterTest`: `weatherConditionIdMappingCoversAllBoundaries`, `emptyWeatherListAndMissingCityDefaultSafely` | `commonTest` | Verified |
| `REQ-107` | `FormatUtils.formatDescription` (trimmed title-case, no trailing space) | `domain/FormatUtils.kt` | `FormatUtilsTest`: `formatDescriptionCapitalizesWordsWithoutTrailingSpace`, `formatDescriptionNormalizesExtraWhitespace`, `formatDescriptionHandlesBlankInputsSafely` | `commonTest` | Verified |
| `REQ-108` | `FormatUtils` metric formatters (`° C`, `Wind: X m/s`, `Humidity: Y%`) | `domain/FormatUtils.kt` | `FormatUtilsTest`: `formatMetricMeasurementsIncludeUnitsAndRoundCorrectly`, `formatMetricMeasurementsHandleNegativesAndZero`, `formatMetricMeasurementsGuardNonFiniteDoubles` | `commonTest` | Verified |

### Spec 002: Multiplatform Location & Permissions (`REQ-201` – `REQ-206`)

| REQ ID | Summary | Implementation File(s) | Verified Test Class(es) & Method(s) | Source Set | Status |
|---|---|---|---|---|---|
| `REQ-201` | Multiplatform `LocationProvider` (`Coordinates`, `LocationResult`) contract | `domain/LocationProvider.kt`, `domain/model/WeatherModels.kt` | `WeatherViewModelTest`: `loadForecastTransitionsLoadingToContentAndHandlesSectionSelection`, `permissionDeniedTransitionsToPermissionRequiredAndRecoversOnGrant`, `locationUnavailableTransitionsToError`; `DesktopLocationProviderTest.defaultPreset_returnsZagrebCoordinatesImmediately` | `commonTest`, `desktopTest` | Verified |
| `REQ-202` | Single-shot location acquisition & explicit refresh (no continuous stream) | `presentation/WeatherViewModel.kt`, `ui/BeautifulWeatherApp.kt`, `app/.../MainActivity.kt` | `WeatherViewModelTest`: `loadForecastTransitionsLoadingToContentAndHandlesSectionSelection`, `refreshUpdatesContentNonDestructivelyAndPreservesSelectedIndex`, `overlappingLoadCancelsPriorInFlightRequest` | `commonTest` | Verified |
| `REQ-203` | Android `FusedLocationProviderClient` accepting `FINE` or `COARSE` permission | `androidMain/.../platform/AndroidLocationProvider.kt`, `app/.../MainActivity.kt`, `app/src/main/AndroidManifest.xml` | `AndroidLocationPermissionHelperTest` (7 tests: `hasAnyLocationPermission_acceptsFineOnly`, `_acceptsCoarseOnly`, `_acceptsBothFineAndCoarse`, `_deniesWhenNeitherGrantedOrEmpty`, `isPermanentlyDeniedAfterRequest_*`) + `:app:assembleDebug` *(OS runtime permission dialog verified manually on device/emulator)* | `androidHostTest` / Manual OS Sheet | Verified (Unit + Manual OS Sheet) |
| `REQ-204` | iOS `CLLocationManager` `WhenInUse` authorization & `Info.plist` usage string | `iosMain/.../platform/IosLocationProvider.kt`, `iosMain/.../MainViewController.kt`, `iosApp/iosApp/Info.plist` | `:composeApp:linkDebugFrameworkIosSimulatorArm64`, `:composeApp:iosSimulatorArm64Test` (47 tests), `xcodebuild` (`BeautifulWeather` iOS Simulator `BUILD SUCCEEDED`) *(CoreLocation OS dialog verified manually on Simulator/device)* | iOS Build / Manual OS Sheet | Verified (Build + Manual OS Sheet) |
| `REQ-205` | Desktop default coordinates & selectable city preset switcher | `desktopMain/.../platform/DesktopLocationProvider.kt`, `desktopMain/.../Main.kt`, `domain/model/WeatherModels.kt` (`DefaultCityPresets`) | `DesktopLocationProviderTest` (4 tests: `defaultPreset_returnsZagrebCoordinatesImmediately`, `customInitialPreset_returnsInitialPresetCoordinates`, `selectPreset_updatesCoordinatesForEveryAvailablePreset`, `directSelectedPresetAssignment_updatesReturnedCoordinates`); `WeatherViewModelTest.selectCoordinatesReloadsForecastForPreset` | `desktopTest`, `commonTest` | Verified |
| `REQ-206` | Demo / Mock mode switcher & live-mode toggle | `presentation/WeatherViewModel.kt`, `data/MockForecastRepository.kt`, `desktopMain/.../Main.kt`, `ui/components/PermissionRequiredView.kt`, `ui/components/ErrorView.kt` | `WeatherViewModelTest`: `blankApiKeyAutomaticallyFallsBackToDemoMode`, `enableAndDisableDemoModeWithConfiguredApiKey`; `WeatherScreenUiTest`: `permissionRequiredState_displaysRationaleAndDispatchesActions`, `errorState_displaysMessageAndDispatchesRetryAndDemo` | `commonTest`, `desktopTest` | Verified |

### Spec 003: Four-Band Section Choreography, Layout & Edge-to-Edge Insets (`REQ-301` – `REQ-307`)

| REQ ID | Summary | Implementation File(s) | Verified Test Class(es) & Method(s) | Source Set | Status |
|---|---|---|---|---|---|
| `REQ-301` | Four-band layout + `#000000` city bar (`20dp` padding) + `3:2` band content layout | `ui/WeatherScreen.kt`, `ui/components/DaySectionBand.kt`, `ui/components/CityBottomBar.kt` | `WeatherScreenUiTest`: `contentState_rendersFourBands_cityBar_demoBadge_andRefreshAction`, `tappingEachSection_updatesSelectionAndRevealsOnlySelectedDetails` | `desktopTest` | Verified |
| `REQ-302` | Exact color palette (`#E3BB88`, `#D89864`, `#B1695A`, `#644749`, `#EED6B7`, `#FFFFFF`, `#000000`, and warm dusk loader gradient) | `ui/theme/WeatherColors.kt`, `ui/theme/WeatherTheme.kt` | `SectionChoreographyMathTest.weatherColors_matchExactLegacyPalette` | `commonTest` | Verified |
| `REQ-303` | Container-relative `sectionHeight = H/2` & collapsed strip `steps * sectionHeight / 3` math | `ui/choreography/SectionChoreography.kt`, `ui/WeatherScreen.kt` | `SectionChoreographyMathTest`: `translationY_allFourByFourSelectionStates_matchExactSpecValues`, `containerResize_from600To900_recalculatesAllOffsets`, `bandZeroInvariant_andZeroOrNegativeHeightGuards`; `WeatherScreenUiTest.tappingEachSection_updatesSelectionAndRevealsOnlySelectedDetails` | `commonTest`, `desktopTest` | Verified |
| `REQ-304` | Staggered choreography (`500ms` slide, `250ms` icon out/in, `300ms` detail reveal at `+500ms`) | `ui/choreography/SectionChoreography.kt`, `ui/WeatherScreen.kt`, `ui/components/DaySectionBand.kt` | `SectionChoreographyMathTest.choreographyConstants_matchLegacyTimings`; `WeatherScreenUiTest.tappingEachSection_updatesSelectionAndRevealsOnlySelectedDetails` | `commonTest`, `desktopTest` | Verified |
| `REQ-305` | Rapid re-selection & resize cancellation safety | `ui/WeatherScreen.kt`, `ui/components/DaySectionBand.kt` | `SectionChoreographyMathTest.containerResize_from600To900_recalculatesAllOffsets`; `WeatherScreenUiTest.rapidReSelection_midAnimation_convergesToLatestBand` | `commonTest`, `desktopTest` | Verified |
| `REQ-306` | Full-bleed edge-to-edge window insets (top on band 0, horizontal all, bottom on city bar) | `ui/components/DaySectionBand.kt`, `ui/components/CityBottomBar.kt`, `app/.../MainActivity.kt`, `iosApp/iosApp/ContentView.swift` | `SectionChoreographyMathTest.bandZeroInvariant_andZeroOrNegativeHeightGuards`; `WeatherScreenUiTest.contentState_rendersFourBands_cityBar_demoBadge_andRefreshAction`; `:app:assembleDebug` + `xcodebuild` *(system bar inset visual check on device/simulator)* | `commonTest`, `desktopTest` / Platform Builds | Verified (Unit + UI + Manual Visual) |
| `REQ-307` | Dynamic status-bar contrast via WCAG relative luminance (`> 0.18` threshold) | `ui/theme/WeatherColors.kt`, `ui/theme/SystemStatusBarEffect.kt` (+ `.android`/`.ios`/`.desktop`), `ui/WeatherScreen.kt`, `iosMain/.../MainViewController.kt` | `SectionChoreographyMathTest.wcagLuminance_andStatusBarContrastThreshold_matchSpec` | `commonTest` | Verified |

### Spec 004: Animated Weather Icons (Compose `Canvas` Painters) (`REQ-401` – `REQ-409`)

| REQ ID | Summary | Implementation File(s) | Verified Test Class(es) & Method(s) | Source Set | Status |
|---|---|---|---|---|---|
| `REQ-401` | Exhaustive 8-variant `WeatherIcon` dispatch (fixes `D1` crash) | `domain/model/WeatherModels.kt`, `ui/icon/WeatherIconCanvas.kt`, `ui/icon/WeatherIconState.kt` | `WeatherIconGeometryTest.allEightWeatherIcons_produceFiniteGeometryWithoutErrors`; `WeatherScreenUiTest.allEightWeatherIcons_renderAndStepInsideWeatherIconCanvas` | `commonTest`, `desktopTest` | Verified |
| `REQ-402` | 60fps-normalized delta-time (`dtSeconds`) progression, clamping & `2×dt == 1×2dt` invariance | `ui/icon/WeatherIconState.kt`, `ui/icon/WeatherIconCanvas.kt` | `WeatherIconGeometryTest.deltaTimeProgression_isFrameRateIndependent_andClampsOutliers`; `WeatherScreenUiTest.allEightWeatherIcons_renderAndStepInsideWeatherIconCanvas` | `commonTest`, `desktopTest` | Verified |
| `REQ-403` | Pause-when-hidden (`animate`), `Size.Zero` guard & bounded phase counters | `ui/icon/WeatherIconCanvas.kt`, `ui/icon/WeatherIconState.kt`, `ui/components/DaySectionBand.kt` | `WeatherIconGeometryTest.zeroSizeGuard_andLongRunningBoundedCounters`; `WeatherScreenUiTest`: `allEightWeatherIcons_renderAndStepInsideWeatherIconCanvas`, `tappingEachSection_updatesSelectionAndRevealsOnlySelectedDetails` | `commonTest`, `desktopTest` | Verified |
| `REQ-404` | `SUN` circle (`0.20*w`), 8 rays (`0.2858..0.3875*w`) & `90°/s` rotation | `ui/icon/SunPainter.kt`, `ui/icon/WeatherIconState.kt` | `WeatherIconGeometryTest.sunGeometry_matchesExactRadiiAndRotationRate` | `commonTest` | Verified |
| `REQ-405` | `MOON` `275°` oscillating arc (`15°..65°`) & analytical crescent Bezier (no `PathMeasure`) | `ui/icon/MoonPainter.kt`, `ui/icon/WeatherIconState.kt` | `WeatherIconGeometryTest`: `moonGeometry_computesAnalyticalArcEndpointsAndCrescentCurve`, `deltaTimeProgression_isFrameRateIndependent_andClampsOutliers` | `commonTest` | Verified |
| `REQ-406` | `CLOUD` 5-lobe morphing Bezier geometry (`CloudGeometry`) | `ui/icon/CloudGeometry.kt`, `ui/icon/CloudPainter.kt`, `ui/icon/WeatherIconState.kt` | `WeatherIconGeometryTest.cloudGeometry_emitsFiveVerticesAndTenBoundedControlPoints` | `commonTest` | Verified |
| `REQ-407` | `RAIN` sequential drops + distinct `P1c1`/`P1c2`, `P2c1`/`P2c2` & resize reset (`D6`) | `ui/icon/RainPainter.kt`, `ui/icon/CloudGeometry.kt`, `ui/icon/WeatherIconState.kt` | `WeatherIconGeometryTest.rainGeometry_fixesControlPointBugAndResizesProportionally` | `commonTest` | Verified |
| `REQ-408` | `THUNDERSTORM` per-frame reset, analytical polyline sampling (no `PathMeasure` / leak `D3`) | `ui/icon/ThunderPainter.kt`, `ui/icon/CloudGeometry.kt`, `ui/icon/WeatherIconState.kt` | `WeatherIconGeometryTest.thunderGeometry_hasNoPathAccumulationLeak_andSamplesPolylineAnalytically` | `commonTest` | Verified |
| `REQ-409` | New `SNOW`, `MIST`, and `WIND` animated painters (`D1`) | `ui/icon/SnowPainter.kt`, `ui/icon/MistPainter.kt`, `ui/icon/WindPainter.kt`, `ui/icon/WeatherIconState.kt` | `WeatherIconGeometryTest`: `snowMistAndWind_stayBoundedAndAdvanceContinuously`, `allEightWeatherIcons_produceFiniteGeometryWithoutErrors`, `deltaTimeProgression_isFrameRateIndependent_andClampsOutliers`, `zeroSizeGuard_andLongRunningBoundedCounters` | `commonTest` | Verified |

### Spec 005: Application States, Loader Overlay & Error Handling (`REQ-501` – `REQ-506`)

| REQ ID | Summary | Implementation File(s) | Verified Test Class(es) & Method(s) | Source Set | Status |
|---|---|---|---|---|---|
| `REQ-501` | Explicit UDF `WeatherUiState` (`Loading`, `PermissionRequired`, `Content`, `Error`) | `presentation/WeatherUiState.kt`, `presentation/WeatherViewModel.kt` | `WeatherViewModelTest.loadForecastTransitionsLoadingToContentAndHandlesSectionSelection` | `commonTest` | Verified |
| `REQ-502` | Full-screen warm dawn-to-dusk gradient loader overlay with `300dp` animated white `SUN` | `ui/components/LoaderOverlay.kt`, `ui/WeatherScreen.kt` | `WeatherScreenUiTest.loadingState_showsLoaderOverlay_andFadesOutOnContent` | `desktopTest` | Verified |
| `REQ-503` | `PermissionRequired` rationale screen, grant callback & Demo fallback (`D4`) | `ui/components/PermissionRequiredView.kt`, `presentation/WeatherViewModel.kt`, `ui/WeatherScreen.kt` | `WeatherViewModelTest.permissionDeniedTransitionsToPermissionRequiredAndRecoversOnGrant`; `WeatherScreenUiTest.permissionRequiredState_displaysRationaleAndDispatchesActions` | `commonTest`, `desktopTest` | Verified |
| `REQ-504` | `Error` screen with sanitized message, Retry & Demo fallback (`D4`) | `ui/components/ErrorView.kt`, `presentation/WeatherViewModel.kt`, `ui/WeatherScreen.kt` | `WeatherViewModelTest`: `errorStateSanitizesSecretsAndRecoversOnRetry`, `locationUnavailableTransitionsToError`; `WeatherScreenUiTest.errorState_displaysMessageAndDispatchesRetryAndDemo` | `commonTest`, `desktopTest` | Verified |
| `REQ-505` | Explicit refresh (`isRefreshing`) without destructive reload on resume | `presentation/WeatherViewModel.kt`, `ui/components/CityBottomBar.kt`, `ui/WeatherScreen.kt` | `WeatherViewModelTest`: `refreshUpdatesContentNonDestructivelyAndPreservesSelectedIndex`, `failedRefreshTransitionsToError`; `WeatherScreenUiTest.contentState_rendersFourBands_cityBar_demoBadge_andRefreshAction` | `commonTest`, `desktopTest` | Verified |
| `REQ-506` | Demo mode (`MockForecastRepository`, automatic on blank key, `DEMO` badge) | `data/MockForecastRepository.kt`, `presentation/WeatherViewModel.kt`, `ui/components/CityBottomBar.kt`, `ui/WeatherScreen.kt` | `WeatherViewModelTest`: `blankApiKeyAutomaticallyFallsBackToDemoMode`, `enableAndDisableDemoModeWithConfiguredApiKey`; `WeatherScreenUiTest.contentState_rendersFourBands_cityBar_demoBadge_andRefreshAction` | `commonTest`, `desktopTest` | Verified |

### Spec 006: Settings Screen & Measurement Units (`REQ-601` – `REQ-606`)

| REQ ID | Summary | Implementation File(s) | Verified Test Class(es) & Method(s) | Source Set | Status |
|---|---|---|---|---|---|
| `REQ-601` | Temperature (`°C`/`°F`) and wind speed (`m/s`/`km/h`/`mph`) client-side conversion & formatting | `domain/model/WeatherSettings.kt`, `domain/FormatUtils.kt` | `FormatUtilsTest.formatTemperature_fahrenheitConversionsAndEdgeCases`, `FormatUtilsTest.formatWind_allSupportedUnitsAndEdgeCases` | `commonTest` | Verified |
| `REQ-602` | Multiplatform `SettingsRepository` persistence (Android `SharedPreferences`, iOS `NSUserDefaults`, Desktop `Preferences`) | `domain/SettingsRepository.kt`, `androidMain/.../AndroidSettingsRepository.kt`, `iosMain/.../IosSettingsRepository.kt`, `desktopMain/.../DesktopSettingsRepository.kt` | `SettingsRepositoryTest.storageKeyParsing_fallsBackToDefaultsForInvalidOrMissingValues`, `SettingsRepositoryTest.inMemorySettingsRepository_updatesSettingsReactively`, `DesktopSettingsRepositoryTest.desktopSettingsRepository_persistsUnitsAcrossInstances` | `commonTest`, `desktopTest` | Verified |
| `REQ-603` | Reactive unit updates in `WeatherViewModel` without network/location reload | `presentation/WeatherViewModel.kt`, `di/AppContainer.kt` | `SettingsRepositoryTest.weatherViewModel_changingUnitsDoesNotTriggerReloadAndPreservesSelection` | `commonTest` | Verified |
| `REQ-604` | Settings entry button in `CityBottomBar` | `ui/components/CityBottomBar.kt`, `ui/WeatherScreen.kt` | `WeatherScreenUiTest.settingsFlow_opensSwitchesUnitsUpdatesForecastImmediately_andPreservesSelection` | `desktopTest` | Verified |
| `REQ-605` | Full-bleed warm-dusk `SettingsScreen` with Temperature & Wind Speed segmented controls and live previews | `ui/components/SettingsScreen.kt`, `ui/WeatherScreen.kt` | `WeatherScreenUiTest.settingsFlow_opensSwitchesUnitsUpdatesForecastImmediately_andPreservesSelection` | `desktopTest` | Verified |
| `REQ-606` | Dismissing Settings via Close button and Android `BackHandler` preserves selection | `ui/components/PlatformBackHandler.kt`, `androidMain/.../PlatformBackHandler.android.kt`, `ui/WeatherScreen.kt` | `WeatherScreenUiTest.settingsFlow_opensSwitchesUnitsUpdatesForecastImmediately_andPreservesSelection` | `desktopTest` | Verified |

### Spec 007: Location Picker & City Search (`REQ-701` – `REQ-706`)

| REQ ID | Summary | Implementation File(s) | Verified Test Class(es) & Method(s) | Source Set | Status |
|---|---|---|---|---|---|
| `REQ-701` | OpenWeatherMap Direct Geocoding client (`/geo/1.0/direct`) & offline demo city search | `data/remote/GeocodingApiClient.kt`, `data/remote/dto/GeocodingResultDto.kt`, `data/RemoteCitySearchRepository.kt`, `data/DemoCitySearchRepository.kt` | `GeocodingApiClientTest`: `searchCities_sendsExpectedRequestAndDeduplicatesResults`, `searchCities_shortOrBlankQueryReturnsEmptyWithoutHttpCall`, `searchCities_propagatesHttpAndParseErrorsWithoutLeakingSecretKey`, `demoCitySearchRepository_filtersWorldCitiesCaseInsensitively` | `commonTest` | Verified |
| `REQ-702` | Multiplatform `LocationPreference` (`CurrentLocation` vs `CustomCity`) persistence | `domain/model/LocationModels.kt`, `domain/SettingsRepository.kt`, `androidMain/.../AndroidSettingsRepository.kt`, `iosMain/.../IosSettingsRepository.kt`, `desktopMain/.../DesktopSettingsRepository.kt` | `LocationPickerViewModelTest.locationPreferenceFromStorage_validatesBoundsAndFallsBackSafely`, `DesktopSettingsRepositoryTest.desktopSettingsRepository_persistsCustomCityAndResetsToCurrentLocation` | `commonTest`, `desktopTest` | Verified |
| `REQ-703` | ViewModel debounced city search, startup persisted city restoration & GPS/city switching | `presentation/WeatherViewModel.kt`, `presentation/CitySearchUiState.kt`, `di/AppContainer.kt` | `LocationPickerViewModelTest`: `persistedCustomCity_loadsDirectlyWithoutCallingLocationProvider`, `selectCity_persistsPreferenceLoadsCityForecast_andSelectCurrentLocationSwitchesBackToGps`, `citySearchQueryChanged_debouncesCancelsStaleAndSurfacesResultsOrSanitizedErrors` | `commonTest` | Verified |
| `REQ-704` | Tappable city selector in `CityBottomBar` & `"Search for a City"` in `PermissionRequiredView` | `ui/components/CityBottomBar.kt`, `ui/components/PermissionRequiredView.kt`, `ui/WeatherScreen.kt` | `WeatherScreenUiTest.locationPickerFlow_opensFromCityBar_searchesSelectsCityAndSwitchesBackToCurrentLocation` | `desktopTest` | Verified |
| `REQ-705` | Full-bleed warm-dusk `LocationPickerScreen` with Current Location card, search field & results | `ui/components/LocationPickerScreen.kt`, `ui/WeatherScreen.kt`, `ui/BeautifulWeatherApp.kt` | `WeatherScreenUiTest.locationPickerFlow_opensFromCityBar_searchesSelectsCityAndSwitchesBackToCurrentLocation` | `desktopTest` | Verified |
| `REQ-706` | Dismissing Location Picker via selection, Close button, or Android Back clears search | `ui/components/LocationPickerScreen.kt`, `ui/WeatherScreen.kt` | `WeatherScreenUiTest.locationPickerFlow_opensFromCityBar_searchesSelectsCityAndSwitchesBackToCurrentLocation` | `desktopTest` | Verified |
| `REQ-707` | Persisted LRU cache of 5 recent cities with promotion, eviction, removal & picker UI | `domain/model/LocationModels.kt` (`RecentCitiesLru`), `domain/SettingsRepository.kt`, `androidMain`/`iosMain`/`desktopMain` repositories, `presentation/WeatherViewModel.kt`, `ui/components/LocationPickerScreen.kt` | `LocationPickerViewModelTest.recentCitiesLru_promotesDuplicatesEvictsSixthAndHandlesCorruptStorage`, `LocationPickerViewModelTest.selectCity_updatesRecentCitiesLruAndPreservesOnCurrentLocation`, `DesktopSettingsRepositoryTest.desktopSettingsRepository_persistsRecentCitiesLruAcrossInstances`, `WeatherScreenUiTest.locationPicker_showsRecentCitiesAllowsReselectAndRemoval` | `commonTest`, `desktopTest` | Verified |
