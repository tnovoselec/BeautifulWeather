# ADR-002: Ktor 3, `kotlinx.serialization`, Coroutines/`StateFlow`, `kotlinx-datetime`, and Manual `AppContainer` DI

- **Status**: Accepted
- **Date**: 2026-12-19
- **Deciders**: BeautifulWeather Migration Team

---

## Context

The legacy Android codebase relied on JVM/Android-only and end-of-life libraries:
- **Retrofit `1.9.0` + OkHttp `2.7.2` + Gson `2.8.1`** for HTTP and JSON parsing.
- **RxJava `1.3.0` + RxAndroid `1.2.1`** for asynchronous composition.
- **Joda-Time `2.9.9`** for UTC forecast bucketing (with frozen `static final` `DateTime` constants that caused stale bucketing bugs).
- **Dagger `2.56.2`** across 11 DI files (`@Singleton`, `@ActivityScope`, 4 modules, 2 components, qualifiers) for a graph of only 3 runtime dependencies.
- **`android-reactive-location:1.0@aar`**, an unmaintained Android Support Library wrapper forcing `android.enableJetifier=true`.

None of these libraries work in Kotlin Multiplatform `commonMain` across Android, iOS, and Desktop.

## Decision

We will replace the legacy stack with idiomatic Kotlin Multiplatform libraries and zero-codegen dependency injection:

1. **Networking & Serialization**: **Ktor Client `3.3.0`** (`ktor-client-core`, `ktor-client-content-negotiation`, `ktor-serialization-kotlinx-json`) with platform engines (`OkHttp` on Android/Desktop, `Darwin` on iOS) and **`kotlinx-serialization-json` `1.9.0`** (`ignoreUnknownKeys = true`). Tests use **`ktor-client-mock`** (`MockEngine`) in `commonTest`.
2. **Concurrency & State**: **`kotlinx-coroutines` `1.10.2`** (`suspend` functions, `StateFlow`, structured concurrency) and JetBrains multiplatform Lifecycle (`2.9.6`) / coroutine-scoped `WeatherViewModel`.
3. **Date & Time**: **`kotlinx-datetime` `0.7.1`** with an injected `Clock` (`Clock.System` in production, deterministic `FakeClock` in tests) to eliminate frozen static timestamps (`D2`).
4. **Dependency Injection**: Pure Kotlin constructor-injected **`AppContainer`** in `commonMain`, eliminating Dagger 2 and all annotation processors / KSP plugins.
5. **Location & Build Hygiene**: Direct coroutine wrappers over native platform APIs (`FusedLocationProviderClient` on Android, `CLLocationManager` on iOS, preset provider on Desktop), removing `android-reactive-location` and disabling Jetifier (`android.enableJetifier=false`).

## Alternatives Considered

1. **Koin or Kotlin-Inject for multiplatform DI**:
   - Rejected as unnecessary complexity for a small dependency graph (`HttpClient`, `LocationProvider`, `Clock`, `ForecastConverter`, `ForecastRepository`, `WeatherViewModel`). Constructor injection in `AppContainer` is compile-time safe, requires zero runtime reflection or KSP build overhead, and makes test wiring explicit.
2. **Retrofit on Android + separate `URLSession` client on iOS**:
   - Rejected because duplicating HTTP clients, DTOs, and error handling undermines KMP's primary benefit and breaks `commonTest` network testing.
3. **Keep RxJava via Reaktive**:
   - Rejected because Compose Multiplatform natively integrates with Kotlin Coroutines and `StateFlow` (`collectAsState` / `LaunchedEffect`).

## Consequences

### Positive
- 100% of networking, JSON parsing, UTC time bucketing, formatting, and ViewModel state transitions run in `commonMain` and are unit-tested in `commonTest` with `MockEngine`, `FakeClock`, and `FakeLocationProvider`.
- Zero KAPT/KSP code generation overhead and Jetifier disabled, resulting in faster, cleaner builds.
- Compile-time safe DI with negligible boilerplate (1 `AppContainer.kt` file replacing 11 legacy Dagger files).
- Eliminates legacy defects `D2` (frozen static `DateTime`), `D4` (silent Rx error swallowing & continuous location stream), `D7` (unsafe `weather.get(0)`), and `D9` (hardcoded API key).

### Negative / Trade-offs
- Platform hosts must wire a tiny factory for `LocationProvider` and `HttpClientEngine` (typically < 30 lines per platform).
- If the app ever scales to dozens of feature screens with complex scoping, introducing a DI framework (e.g., Metro/kotlin-inject/Koin) may be revisited later; `AppContainer` constructor signatures make such a future transition straightforward.
