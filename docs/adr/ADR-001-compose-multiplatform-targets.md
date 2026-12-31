# ADR-001: Compose Multiplatform Targets & Module Split (`:composeApp` + `:app` + `iosApp/`)

- **Status**: Accepted
- **Date**: 2026-12-19
- **Deciders**: BeautifulWeather Migration Team

---

## Context

BeautifulWeather began as a single-module (`:app`) Java/XML Android application (`applicationId = com.tnovoselec.beautifulweather`, `minSdk = 23`, `targetSdk = 36`, `versionCode = 9`, `versionName = "1.1.2"`). We are migrating it to **Kotlin** and **Compose Multiplatform (CMP)** to target **Android**, **iOS**, and **Desktop (JVM)** while preserving full Play Store upgrade continuity for existing Android users and ensuring compatibility with upcoming Android Gradle Plugin (AGP 9) KMP conventions.

## Decision

We will structure the project into three top-level units:

1. **`:composeApp`** (`kotlin("multiplatform")` + `com.android.kotlin.multiplatform.library`, `composeMultiplatform`, `composeCompiler`, `kotlinxSerialization`):
   - Targets: `android` (JVM 17, `minSdk = 24`, `compileSdk = 36`, `withHostTest {}`), `jvm("desktop")` (JVM 17), `iosArm64()`, and `iosSimulatorArm64()` producing a static XCFramework/framework named `ComposeApp`.
   - Owns all shared domain logic, networking, ViewModel state, Compose UI, animated `Canvas` icons, platform adapters (`androidMain`, `iosMain`, `desktopMain`), and automated tests (`commonTest`, `desktopTest`).
2. **`:app`** (`com.android.application` + `kotlin("android")` + `composeCompiler`):
   - Thin Android host depending on `projects.composeApp`.
   - Preserves `applicationId = "com.tnovoselec.beautifulweather"`, `versionCode = 9`, `versionName = "1.1.2"`, `AndroidManifest.xml`, launcher icons, and Play Store release signing configuration.
   - Contains only the thin `MainActivity.kt` wiring `enableEdgeToEdge()`, Android runtime permission requests, and `BeautifulWeatherApp(...)`.
3. **`iosApp/`** (native Xcode SwiftUI project):
   - Embeds `MainViewController()` exported from `:composeApp` inside a full-bleed SwiftUI `UIViewControllerRepresentable` (`ignoresSafeArea()`).
   - Owns iOS bundle metadata and `NSLocationWhenInUseUsageDescription` in `Info.plist`.

## Alternatives Considered

1. **Single-module `:app` combining `com.android.application` and `kotlin("multiplatform")`**:
   - Rejected because combining `com.android.application` with KMP in the same module is deprecated in modern AGP/KMP tooling and incompatible with AGP 9's `com.android.kotlin.multiplatform.library` direction.
2. **Share domain/data only (KMP) with native SwiftUI + Jetpack Compose UIs**:
   - Rejected because BeautifulWeather's signature value is its custom four-band choreography and 8 animated vector weather icons. Sharing UI and `DrawScope` painters via Compose Multiplatform avoids duplicating complex animation math across Android, iOS, and Desktop and enables headless cross-platform Compose UI testing on JVM.
3. **Include Web/Wasm target in initial migration**:
   - Rejected to keep scope focused on Android, iOS, and Desktop JVM (where local SDKs/toolchains can compile and verify all targets deterministically). The architecture leaves `:composeApp` clean enough to add `wasmJs` later if desired.

## Consequences

### Positive
- Zero disruption to Android Play Store `applicationId`, version numbering, or signing artifacts.
- Clean AGP 9 separation between KMP library (`:composeApp` using `com.android.kotlin.multiplatform.library`) and Android application entry point (`:app` using AGP 9 built-in Kotlin).
- Fast local feedback loop: `commonTest` and headless Compose UI tests (`desktopTest`) run on JVM in seconds without booting an Android emulator or iOS simulator.
- Single source of truth for layout choreography, color tokens, and all 8 animated weather icons across Android, iOS, and Desktop.

### Negative / Trade-offs
- Requires maintaining a lightweight Xcode project (`iosApp/`) alongside Gradle Kotlin DSL scripts.
- iOS framework linking (`linkDebugFrameworkIosSimulatorArm64`) requires macOS + Xcode for native verification (Android and Desktop targets remain buildable on any OS).
