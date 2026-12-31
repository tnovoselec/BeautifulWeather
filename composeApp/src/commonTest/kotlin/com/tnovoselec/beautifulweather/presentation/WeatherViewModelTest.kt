package com.tnovoselec.beautifulweather.presentation

import com.tnovoselec.beautifulweather.data.MockForecastRepository
import com.tnovoselec.beautifulweather.domain.ForecastRepository
import com.tnovoselec.beautifulweather.domain.LocationProvider
import com.tnovoselec.beautifulweather.domain.LocationResult
import com.tnovoselec.beautifulweather.domain.model.CityData
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DayData
import com.tnovoselec.beautifulweather.domain.model.DaySection
import com.tnovoselec.beautifulweather.domain.model.DaySectionData
import com.tnovoselec.beautifulweather.domain.model.DefaultCityPresets
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Verifies REQ-102, REQ-201..206, REQ-501..506, and legacy defect regression D4.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WeatherViewModelTest {

    private class FakeLocationProvider(
        private val results: ArrayDeque<LocationResult> = ArrayDeque(),
    ) : LocationProvider {
        var callCount: Int = 0
            private set

        fun enqueue(result: LocationResult) {
            results.addLast(result)
        }

        override suspend fun getCurrentLocation(): LocationResult {
            callCount++
            return if (results.size > 1) results.removeFirst() else results.first()
        }
    }

    private class FakeForecastRepository(
        private val handler: suspend (Coordinates) -> DayData,
    ) : ForecastRepository {
        var callCount: Int = 0
            private set
        var lastCoordinates: Coordinates? = null
            private set

        override suspend fun getForecast(coordinates: Coordinates): DayData {
            callCount++
            lastCoordinates = coordinates
            return handler(coordinates)
        }
    }

    private fun sampleDayData(cityName: String = "Zagreb", tempOffset: Double = 0.0): DayData = DayData(
        city = CityData(name = cityName, country = "HR"),
        sections = listOf(
            DaySectionData(DaySection.MORNING, 12.0 + tempOffset, "morning mist", 4.0, 75.0, WeatherIcon.MIST),
            DaySectionData(DaySection.DAY, 22.0 + tempOffset, "clear sky", 5.0, 55.0, WeatherIcon.SUN),
            DaySectionData(DaySection.EVENING, 16.0 + tempOffset, "light rain", 6.0, 80.0, WeatherIcon.RAIN),
            DaySectionData(DaySection.NIGHT, 9.0 + tempOffset, "clear sky", 3.0, 70.0, WeatherIcon.MOON),
        ),
    )

    /** Verifies REQ-201, REQ-202, REQ-501: initial Loading -> Content via single-shot location fetch, and section selection. */
    @Test
    fun loadForecastTransitionsLoadingToContentAndHandlesSectionSelection() = runTest {
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.Success(DefaultCityPresets.zagreb.coordinates))
        }
        val remoteRepo = FakeForecastRepository { sampleDayData("Zagreb") }
        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "live-key",
            scope = this,
        )

        assertIs<WeatherUiState.Loading>(viewModel.uiState.value)

        viewModel.loadForecast()
        advanceUntilIdle()

        val content = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertEquals("Zagreb", content.dayData.city.name)
        assertEquals(0, content.selectedIndex)
        assertFalse(content.isRefreshing)
        assertFalse(content.isDemoMode)
        assertEquals(1, locationProvider.callCount)
        assertEquals(1, remoteRepo.callCount)

        // Section selection updates selectedIndex without triggering network or location reload.
        viewModel.onSectionSelected(2)
        val selected = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertEquals(2, selected.selectedIndex)
        assertEquals(1, locationProvider.callCount)
        assertEquals(1, remoteRepo.callCount)

        // Out-of-bounds indices are safely ignored.
        viewModel.onSectionSelected(-1)
        viewModel.onSectionSelected(99)
        assertEquals(2, (viewModel.uiState.value as WeatherUiState.Content).selectedIndex)
    }

    /** Verifies REQ-201, REQ-503, D4: PermissionDenied transitions cleanly to PermissionRequired and recovers on grant. */
    @Test
    fun permissionDeniedTransitionsToPermissionRequiredAndRecoversOnGrant() = runTest {
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.PermissionDenied(permanentlyDenied = false))
            enqueue(LocationResult.Success(DefaultCityPresets.zagreb.coordinates))
        }
        val remoteRepo = FakeForecastRepository { sampleDayData("Zagreb") }
        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "live-key",
            scope = this,
        )

        viewModel.loadForecast()
        advanceUntilIdle()

        val denied = assertIs<WeatherUiState.PermissionRequired>(viewModel.uiState.value)
        assertFalse(denied.permanentlyDenied)
        assertEquals(0, remoteRepo.callCount)

        // Repeated denial updates permanentlyDenied cleanly without crashing.
        viewModel.onPermissionResult(granted = false, permanentlyDenied = true)
        val permanentlyDenied = assertIs<WeatherUiState.PermissionRequired>(viewModel.uiState.value)
        assertTrue(permanentlyDenied.permanentlyDenied)

        // Granting permission triggers forecast reload and reaches Content.
        viewModel.onPermissionResult(granted = true)
        advanceUntilIdle()

        val content = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertEquals("Zagreb", content.dayData.city.name)
        assertEquals(2, locationProvider.callCount)
        assertEquals(1, remoteRepo.callCount)
    }

    /** Verifies REQ-504 & D4: API / location failures transition to sanitized Error state and recover on retry. */
    @Test
    fun errorStateSanitizesSecretsAndRecoversOnRetry() = runTest {
        val secretKey = "my-secret-api-key-123"
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.Success(DefaultCityPresets.zagreb.coordinates))
        }
        var shouldFail = true
        val remoteRepo = FakeForecastRepository {
            if (shouldFail) {
                throw IllegalStateException(
                    "Request failed for https://api.openweathermap.org/data/2.5/forecast?APPID=$secretKey\n\tat com.example.Stack",
                )
            }
            sampleDayData("Zagreb")
        }

        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = secretKey,
            scope = this,
        )

        viewModel.loadForecast()
        advanceUntilIdle()

        val error = assertIs<WeatherUiState.Error>(viewModel.uiState.value)
        assertTrue(error.canRetry)
        assertTrue(error.message.isNotBlank())
        assertFalse(error.message.contains(secretKey))
        assertFalse(error.message.contains("https://"))
        assertFalse(error.message.contains("\n"))

        shouldFail = false
        viewModel.retry()
        advanceUntilIdle()

        val content = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertEquals("Zagreb", content.dayData.city.name)
    }

    /** Verifies REQ-201, REQ-504: LocationResult.Unavailable maps to Error state. */
    @Test
    fun locationUnavailableTransitionsToError() = runTest {
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.Unavailable("GPS signal unavailable"))
        }
        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = FakeForecastRepository { sampleDayData() },
            mockRepository = MockForecastRepository(),
            apiKey = "live-key",
            scope = this,
        )

        viewModel.loadForecast()
        advanceUntilIdle()

        val error = assertIs<WeatherUiState.Error>(viewModel.uiState.value)
        assertEquals("GPS signal unavailable", error.message)
        assertTrue(error.canRetry)
    }

    /** Verifies REQ-202 & REQ-505: explicit refresh keeps Content visible with isRefreshing=true and preserves selectedIndex. */
    @Test
    fun refreshUpdatesContentNonDestructivelyAndPreservesSelectedIndex() = runTest {
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.Success(DefaultCityPresets.zagreb.coordinates))
        }
        val gate = CompletableDeferred<Unit>()
        var call = 0
        val remoteRepo = FakeForecastRepository {
            call++
            if (call == 1) {
                sampleDayData("Zagreb", tempOffset = 0.0)
            } else {
                gate.await()
                sampleDayData("Zagreb", tempOffset = 5.0)
            }
        }

        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "live-key",
            scope = this,
        )

        viewModel.loadForecast()
        advanceUntilIdle()
        viewModel.onSectionSelected(3)

        viewModel.refresh()
        val refreshingState = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertTrue(refreshingState.isRefreshing)
        assertEquals(3, refreshingState.selectedIndex)
        assertEquals(12.0, refreshingState.dayData.sections.first().temperature)

        gate.complete(Unit)
        advanceUntilIdle()

        val updated = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertFalse(updated.isRefreshing)
        assertEquals(3, updated.selectedIndex)
        assertEquals(17.0, updated.dayData.sections.first().temperature)
        assertEquals(2, locationProvider.callCount)
        assertEquals(2, remoteRepo.callCount)
    }

    /** Verifies REQ-505 edge case: failed refresh surfaces explicit Error state rather than silent failure. */
    @Test
    fun failedRefreshTransitionsToError() = runTest {
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.Success(DefaultCityPresets.zagreb.coordinates))
        }
        var call = 0
        val remoteRepo = FakeForecastRepository {
            call++
            if (call == 1) sampleDayData("Zagreb") else throw RuntimeException("Network timeout")
        }

        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "live-key",
            scope = this,
        )

        viewModel.loadForecast()
        advanceUntilIdle()
        assertIs<WeatherUiState.Content>(viewModel.uiState.value)

        viewModel.refresh()
        advanceUntilIdle()

        val error = assertIs<WeatherUiState.Error>(viewModel.uiState.value)
        assertEquals("Network timeout", error.message)
    }

    /** Verifies REQ-202 edge case: overlapping loads cancel prior in-flight job to prevent out-of-order updates. */
    @Test
    fun overlappingLoadCancelsPriorInFlightRequest() = runTest {
        val firstGate = CompletableDeferred<DayData>()
        val secondGate = CompletableDeferred<DayData>()
        var firstWasCancelled = false
        var call = 0
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.Success(DefaultCityPresets.zagreb.coordinates))
        }
        val remoteRepo = FakeForecastRepository {
            call++
            if (call == 1) {
                try {
                    firstGate.await()
                } catch (e: CancellationException) {
                    firstWasCancelled = true
                    throw e
                }
            } else {
                secondGate.await()
            }
        }

        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "live-key",
            scope = this,
        )

        viewModel.loadForecast()
        runCurrent() // First request is now in-flight and suspended on firstGate.

        viewModel.loadForecast()
        runCurrent() // First request cancelled; second request is now in-flight on secondGate.

        assertTrue(firstWasCancelled)
        firstGate.complete(sampleDayData("StaleFirstCity"))
        secondGate.complete(sampleDayData("SecondCity"))
        advanceUntilIdle()

        val content = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertEquals("SecondCity", content.dayData.city.name)
    }

    /** Verifies REQ-102 & REQ-506: blank API key automatically activates Demo mode without calling location or remote API. */
    @Test
    fun blankApiKeyAutomaticallyFallsBackToDemoMode() = runTest {
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.PermissionDenied())
        }
        val remoteRepo = FakeForecastRepository { error("Remote API should not be called when API key is blank") }

        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "   ",
            scope = this,
        )

        viewModel.loadForecast()
        advanceUntilIdle()

        val content = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertTrue(content.isDemoMode)
        assertEquals(4, content.dayData.sections.size)
        assertEquals(0, locationProvider.callCount)
        assertEquals(0, remoteRepo.callCount)

        // REQ-206 edge case: disabling demo mode with blank API key does not call remote API or trap in 401.
        viewModel.disableDemoMode()
        advanceUntilIdle()
        val stillDemo = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertTrue(stillDemo.isDemoMode)
        assertEquals(0, remoteRepo.callCount)
    }

    /** Verifies REQ-206 & REQ-506: switching to Demo mode from PermissionRequired and back to Live mode when key exists. */
    @Test
    fun enableAndDisableDemoModeWithConfiguredApiKey() = runTest {
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.PermissionDenied())
            enqueue(LocationResult.Success(DefaultCityPresets.zagreb.coordinates))
        }
        val remoteRepo = FakeForecastRepository { sampleDayData("LiveZagreb") }

        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "valid-key",
            scope = this,
        )

        viewModel.loadForecast()
        advanceUntilIdle()
        assertIs<WeatherUiState.PermissionRequired>(viewModel.uiState.value)

        viewModel.enableDemoMode(cityName = "Tokyo")
        advanceUntilIdle()
        val demo = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertTrue(demo.isDemoMode)
        assertEquals("Tokyo", demo.dayData.city.name)
        assertEquals(0, remoteRepo.callCount)

        // Refreshing while in demo mode completes cleanly in demo mode.
        viewModel.refresh()
        advanceUntilIdle()
        val refreshedDemo = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertTrue(refreshedDemo.isDemoMode)
        assertFalse(refreshedDemo.isRefreshing)

        // Disabling demo mode switches back to live location + remote repository.
        viewModel.disableDemoMode()
        advanceUntilIdle()
        val live = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertFalse(live.isDemoMode)
        assertEquals("LiveZagreb", live.dayData.city.name)
        assertEquals(1, remoteRepo.callCount)
    }

    /** Verifies REQ-205: selectCoordinates reloads forecast for selected preset in both live and demo modes. */
    @Test
    fun selectCoordinatesReloadsForecastForPreset() = runTest {
        val locationProvider = FakeLocationProvider().apply {
            enqueue(LocationResult.Success(DefaultCityPresets.zagreb.coordinates))
        }
        val remoteRepo = FakeForecastRepository { coords ->
            if (coords == DefaultCityPresets.london.coordinates) {
                sampleDayData("London")
            } else {
                sampleDayData("Zagreb")
            }
        }

        val liveVm = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "valid-key",
            scope = this,
        )

        liveVm.selectCoordinates(DefaultCityPresets.london.coordinates, cityLabel = "London")
        advanceUntilIdle()

        val liveContent = assertIs<WeatherUiState.Content>(liveVm.uiState.value)
        assertFalse(liveContent.isDemoMode)
        assertEquals("London", liveContent.dayData.city.name)
        assertEquals(DefaultCityPresets.london.coordinates, remoteRepo.lastCoordinates)

        // With blank key, selectCoordinates updates demo forecast city cleanly.
        val demoVm = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "",
            scope = this,
        )
        demoVm.selectCoordinates(DefaultCityPresets.sydney.coordinates, cityLabel = "Sydney")
        advanceUntilIdle()

        val demoContent = assertIs<WeatherUiState.Content>(demoVm.uiState.value)
        assertTrue(demoContent.isDemoMode)
        assertEquals("Sydney", demoContent.dayData.city.name)
    }
}
