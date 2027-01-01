---
description: BeautifulWeather project rules covering Gitflow, Spec-Driven Development (SDD), Compose Multiplatform guardrails, and build/visual verification gates.
---

# BeautifulWeather — Agent Rules

## 1. Project Overview & Module Layout

BeautifulWeather is a **Kotlin Multiplatform (KMP) + Compose Multiplatform (CMP)** app targeting **Android (API 24–36)**, **iOS (`iosArm64`, `iosSimulatorArm64`)**, and **Desktop (JVM)**:

- `:composeApp` — Shared library (`commonMain`, `androidMain`, `iosMain`, `desktopMain`, `commonTest`, `desktopTest`, `androidHostTest`). Package root: `com.tnovoselec.beautifulweather`.
- `:app` — Thin Android application host (`MainActivity`, manifest, Play Store signing & metadata).
- `iosApp/` — Native Xcode SwiftUI host (`BeautifulWeather.xcodeproj`, shared scheme `BeautifulWeather`).

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and `docs/adr/ADR-*.md` for architectural contracts.

---

## 2. Gitflow & Branching Rules

- **Protected branches:** `master` (tagged releases like `1.2.0+13`) and `develop` (integration).
- **Never commit or push directly to `master` or `develop`** unless the user explicitly asks to merge a PR, finalize a release, or tag `master`.
- **Before editing code**, check `git branch --show-current`. If on `develop` or `master`, create a feature/fix branch from `develop` using `tn/<kebab-case>` (e.g., `tn/location-picker`, `tn/fix-top-insets`).
- **End-of-task report:** Always state the active branch, whether changes are committed or left unstaged, and which verification commands passed.

---

## 3. Spec-Driven Development (SDD) & Comment Sync

Follow [docs/SDD.md](docs/SDD.md) (`Specify -> Plan -> Test -> Implement -> Verify`):

1. **Spec sync:** Every behavioral change must add or update a numbered `REQ-XXX` requirement (with Given/When/Then + Edge Cases) in `specs/NNN-*.md` alongside code changes.
2. **Traceability:** Reference covered `REQ-XXX` IDs in test KDoc and update the **Spec Traceability Matrix** in [docs/TESTING.md](docs/TESTING.md).
3. **Architecture decisions:** Record cross-cutting architectural choices in `docs/adr/ADR-NNN-*.md`.
4. **Comment & doc hygiene:** Whenever modifying existing behavior, audit and update adjacent KDoc, inline comments, and `README.md` / `docs/` affected by the diff in the same change.

---

## 4. Compose Multiplatform & Platform Guardrails

- **Shared-first architecture:** Keep >90% of logic in `commonMain` behind clean domain interfaces (`LocationProvider`, `SettingsRepository`, `CitySearchRepository`) or minimal `expect`/`actual` bindings (`HttpClientFactory`, `SystemStatusBarEffect`, `PlatformBackHandler`).
- **DI & state:** Use manual constructor DI via `AppContainer` and unidirectional data flow via `WeatherViewModel` (`StateFlow<WeatherUiState>`). Prefer explicit lightweight fakes over runtime mocking libraries in tests.
- **Edge-to-edge & insets:** Every screen, overlay, and bottom sheet must explicitly handle status bar, display cutout / Dynamic Island, navigation bar, and IME insets. Do not rely solely on `0.dp` Desktop defaults — test layout math with **non-zero insets** as well.
- **System Back handling:** Every secondary screen or full-screen overlay (`SettingsScreen`, `LocationPickerScreen`, etc.) must wire `PlatformBackHandler` so Android Back dismisses it cleanly instead of exiting the app.
- **Status bar contrast:** Compute status bar icon contrast using WCAG relative luminance (`> 0.18` threshold).
- **Android Play Store constraints:** Keep `minSdk >= 24` in `app/build.gradle.kts` and `composeApp/build.gradle.kts`.
- **Secrets hygiene:** Never hardcode or commit `OPENWEATHER_API_KEY`, `local.properties`, `*.keystore`, `*.jks`, `*.pem`, or signing passwords in source, tests, docs, or tool configs. Sanitize error messages so secrets/query parameters never leak to UI state or logs.

---

## 5. Toolchain & Verification Gates

### macOS Java Environment
Always prefix `./gradlew` with Android Studio's bundled JBR 21 on macOS (avoids missing `java` or JDK 25 / Gradle incompatibilities):

```bash
export JAVA_HOME="/Applications/Android Studio Panda.app/Contents/jbr/Contents/Home"
```

### Automated Test & Build Gate (Required Before Concluding Code Changes)

```bash
JAVA_HOME="/Applications/Android Studio Panda.app/Contents/jbr/Contents/Home" \
  ./gradlew :composeApp:desktopTest :composeApp:testAndroidHostTest :app:testDebugUnitTest \
    :app:assembleDebug :composeApp:linkDebugFrameworkIosSimulatorArm64 :composeApp:iosSimulatorArm64Test
```

When touching `iosApp/`, `iosMain/`, or Xcode config, also verify the native iOS Simulator build:

```bash
xcodebuild -project iosApp/BeautifulWeather.xcodeproj \
  -scheme BeautifulWeather \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  -configuration Debug \
  CODE_SIGNING_ALLOWED=NO \
  build
```

### Visual / Device Verification Gate (Required for UI Milestones)
For any UI, layout, inset, icon, or navigation change, do **not** treat headless tests as final proof: deploy to the Android emulator (`android screen` / `android layout`) and/or iOS Simulator (`xcrun simctl io booted screenshot`), inspect the rendered screenshot, and verify system bars, insets, and Back navigation before concluding.
