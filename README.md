# BeautifulWeather

A minimalist, choreography-driven weather forecast application built with **Kotlin** and **Compose Multiplatform**, targeting **Android**, **iOS**, and **Desktop (JVM)**.

BeautifulWeather divides the upcoming 24 hours into four color-coded bands (**Morning**, **Day**, **Evening**, **Night**) anchored above a full-bleed black city bar, pairing staggered vertical layout choreography with eight custom procedural Compose `Canvas` weather icons.

---

## Target Platforms

| Platform | Entry Module / Host | Location Integration | HTTP Engine |
|---|---|---|---|
| **Android** (API 24 – 36) | `:app` (`MainActivity.kt`) + `:composeApp` (`androidMain`) | Google Play Services `FusedLocationProviderClient` (Fine or Coarse) | Ktor `OkHttp` |
| **iOS** (`iosArm64`, `iosSimulatorArm64`) | `iosApp/` (Xcode SwiftUI) + `:composeApp` (`iosMain`) | `CLLocationManager` (`WhenInUse`) | Ktor `Darwin` |
| **Desktop (JVM)** (macOS / Linux / Windows) | `:composeApp` (`desktopMain/Main.kt`) | Built-in city presets + live/demo switcher | Ktor `OkHttp` |

---

## Prerequisites

- **JDK 17 or 21** (on macOS with Android Studio Panda installed, the bundled JBR works out of the box):
  ```bash
  export JAVA_HOME="/Applications/Android Studio Panda.app/Contents/jbr/Contents/Home"
  ```
- **Android SDK** (API 36) configured in `local.properties` (`sdk.dir=...`) for Android builds.
- **macOS + Xcode** for building and running the `iosApp/` SwiftUI host.
- **OpenWeatherMap API Key** (optional — the app launches smoothly in **Demo Mode** with sample weather data when no key is configured).

---

## API Key Configuration

BeautifulWeather reads `OPENWEATHER_API_KEY` at build time and generates `WeatherBuildConfig.OPENWEATHER_API_KEY` into `:composeApp` (never committed to git).

Choose any of the following (listed in precedence order):

1. **Gradle property** (one-off CLI override):
   ```bash
   ./gradlew :composeApp:run -POPENWEATHER_API_KEY=your_key_here
   ```
2. **`local.properties`** (recommended for local development — ignored by git):
   ```properties
   OPENWEATHER_API_KEY=your_key_here
   ```
3. **Environment variable**:
   ```bash
   export OPENWEATHER_API_KEY=your_key_here
   ```

If `OPENWEATHER_API_KEY` is omitted or blank, the app automatically starts in **Demo Mode** (`MockForecastRepository`) so you can explore the full four-band choreography and animated icons immediately.

---

## Build, Run & Test Commands

> Prefix `./gradlew` with `JAVA_HOME="/Applications/Android Studio Panda.app/Contents/jbr/Contents/Home"` on macOS if `java` is not on your default `PATH`.

### Desktop (JVM)

```bash
# Launch the interactive Desktop app (with city presets & live/demo toggle)
./gradlew :composeApp:run

# Run all shared unit tests + headless Compose Multiplatform UI tests
./gradlew :composeApp:desktopTest
```

### Android

```bash
# Run Android unit tests
./gradlew :composeApp:testAndroidHostTest :app:testDebugUnitTest

# Build Debug APK
./gradlew :app:assembleDebug

# Install Debug APK on a connected device/emulator
./gradlew :app:installDebug

# Build Release App Bundle (.aab) — signed automatically when UPLOAD_* properties are configured
./gradlew :app:bundleRelease
```

#### Release Signing (Google Play Upload Key)

Add the following gitignored properties to `local.properties` (or pass as `-P` Gradle properties / environment variables) to sign `:app:bundleRelease` and `:app:assembleRelease` automatically with `upload.keystore`:

```properties
UPLOAD_STORE_FILE=upload.keystore
UPLOAD_STORE_PASSWORD=your_store_password
UPLOAD_KEY_ALIAS=upload
UPLOAD_KEY_PASSWORD=your_key_password
```

(`UPLOAD_STORE_FILE` defaults to `upload.keystore` and `UPLOAD_KEY_ALIAS` defaults to `upload`.)

### iOS (macOS + Xcode)

```bash
# Compile & link the Kotlin/Native framework for Apple Silicon iOS Simulator
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64

# Run shared Kotlin/Native tests on iOS Simulator
./gradlew :composeApp:iosSimulatorArm64Test

# Build the Xcode project for the iOS Simulator
xcodebuild -project iosApp/BeautifulWeather.xcodeproj \
  -scheme BeautifulWeather \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  -configuration Debug \
  CODE_SIGNING_ALLOWED=NO \
  build
```

You can also open `iosApp/BeautifulWeather.xcodeproj` directly in Xcode and run on any iOS Simulator or device.

---

## Documentation & Spec-Driven Development (SDD)

BeautifulWeather follows a Spec-Driven Development workflow where every requirement (`REQ-XXX`) maps to automated tests and architectural decisions:

### Core Documentation (`docs/`)
- [docs/SDD.md](docs/SDD.md) — Spec-Driven Development workflow, `REQ-XXX` numbering, Given/When/Then format, and verification gates
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — KMP/CMP module graph, UDF `WeatherViewModel` state machine, platform boundaries, `AppContainer` DI, and legacy class mapping
- [docs/TESTING.md](docs/TESTING.md) — Test pyramid, run commands, test doubles, and the **Spec Traceability Matrix**

### Architecture Decision Records (`docs/adr/`)
- [ADR-001: Compose Multiplatform Targets & Module Split](docs/adr/ADR-001-compose-multiplatform-targets.md)
- [ADR-002: Ktor 3, Serialization, Coroutines, `kotlinx-datetime` & Manual DI](docs/adr/ADR-002-ktor-coroutines-and-manual-di.md)
- [ADR-003: Frame-Delta-Time Compose `Canvas` Weather Icon Painters](docs/adr/ADR-003-time-based-canvas-painters.md)

### Functional Specifications (`specs/`)
- [001: Forecast Data, UTC Bucketing, Icon Mapping & Formatting](specs/001-forecast-data-and-bucketing.md) (`REQ-101` – `REQ-108`)
- [002: Multiplatform Location & Permissions](specs/002-location-and-permissions.md) (`REQ-201` – `REQ-206`)
- [003: Four-Band Section Choreography, Layout & Edge-to-Edge Insets](specs/003-section-choreography-and-layout.md) (`REQ-301` – `REQ-307`)
- [004: Animated Weather Icons (Compose `Canvas` Painters)](specs/004-animated-weather-icons.md) (`REQ-401` – `REQ-409`)
- [005: Application States, Loader Overlay & Error Handling](specs/005-app-states-and-error-handling.md) (`REQ-501` – `REQ-506`)
- [006: Settings Screen & Measurement Units](specs/006-settings-and-units.md) (`REQ-601` – `REQ-606`)
- [007: Location Picker & City Search](specs/007-location-picker-and-city-search.md) (`REQ-701` – `REQ-706`)
