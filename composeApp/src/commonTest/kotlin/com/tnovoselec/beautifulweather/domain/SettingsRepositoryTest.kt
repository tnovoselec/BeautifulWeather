package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.data.MockForecastRepository
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DayData
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import com.tnovoselec.beautifulweather.presentation.WeatherUiState
import com.tnovoselec.beautifulweather.presentation.WeatherViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Verifies REQ-601, REQ-602, and REQ-603.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    /** Verifies REQ-602: storage-key parsing handles valid, case-insensitive, and invalid strings safely. */
    @Test
    fun storageKeyParsing_fallsBackToDefaultsForInvalidOrMissingValues() {
        assertEquals(TemperatureUnit.CELSIUS, TemperatureUnit.fromStorageKey(null))
        assertEquals(TemperatureUnit.CELSIUS, TemperatureUnit.fromStorageKey(""))
        assertEquals(TemperatureUnit.CELSIUS, TemperatureUnit.fromStorageKey("kelvin"))
        assertEquals(TemperatureUnit.FAHRENHEIT, TemperatureUnit.fromStorageKey("FAHRENHEIT"))
        assertEquals(TemperatureUnit.FAHRENHEIT, TemperatureUnit.fromStorageKey(" fahrenheit "))

        assertEquals(WindSpeedUnit.METERS_PER_SECOND, WindSpeedUnit.fromStorageKey(null))
        assertEquals(WindSpeedUnit.METERS_PER_SECOND, WindSpeedUnit.fromStorageKey("knots"))
        assertEquals(WindSpeedUnit.KILOMETERS_PER_HOUR, WindSpeedUnit.fromStorageKey("KILOMETERS_PER_HOUR"))
        assertEquals(WindSpeedUnit.MILES_PER_HOUR, WindSpeedUnit.fromStorageKey(" miles_per_hour "))
    }

    /** Verifies REQ-602: InMemorySettingsRepository updates StateFlow independently for temperature and wind speed. */
    @Test
    fun inMemorySettingsRepository_updatesSettingsReactively() {
        val repo = InMemorySettingsRepository()
        assertEquals(WeatherSettings(), repo.settings.value)

        repo.setTemperatureUnit(TemperatureUnit.FAHRENHEIT)
        assertEquals(
            WeatherSettings(
                temperatureUnit = TemperatureUnit.FAHRENHEIT,
                windSpeedUnit = WindSpeedUnit.METERS_PER_SECOND,
            ),
            repo.settings.value,
        )

        repo.setWindSpeedUnit(WindSpeedUnit.KILOMETERS_PER_HOUR)
        assertEquals(
            WeatherSettings(
                temperatureUnit = TemperatureUnit.FAHRENHEIT,
                windSpeedUnit = WindSpeedUnit.KILOMETERS_PER_HOUR,
            ),
            repo.settings.value,
        )
    }

    /** Verifies REQ-603: Switching units in WeatherViewModel updates settings without re-fetching location or forecast. */
    @Test
    fun weatherViewModel_changingUnitsDoesNotTriggerReloadAndPreservesSelection() = runTest {
        var locationCalls = 0
        var forecastCalls = 0
        val locationProvider = object : LocationProvider {
            override suspend fun getCurrentLocation(): LocationResult {
                locationCalls += 1
                return LocationResult.Success(Coordinates(45.815, 15.9819))
            }
        }
        val mockRepo = MockForecastRepository()
        val remoteRepo = object : ForecastRepository {
            override suspend fun getForecast(coordinates: Coordinates): DayData {
                forecastCalls += 1
                return mockRepo.getDemoForecast(cityName = "Zagreb")
            }
        }
        val settingsRepo = InMemorySettingsRepository()
        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = mockRepo,
            apiKey = "test-key",
            scope = this,
            settingsRepository = settingsRepo,
        )

        viewModel.loadForecast()
        advanceUntilIdle()
        viewModel.onSectionSelected(2)

        assertEquals(1, locationCalls)
        assertEquals(1, forecastCalls)
        val before = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertEquals(2, before.selectedIndex)

        viewModel.setTemperatureUnit(TemperatureUnit.FAHRENHEIT)
        viewModel.setWindSpeedUnit(WindSpeedUnit.MILES_PER_HOUR)
        advanceUntilIdle()

        assertEquals(1, locationCalls)
        assertEquals(1, forecastCalls)
        assertEquals(
            WeatherSettings(TemperatureUnit.FAHRENHEIT, WindSpeedUnit.MILES_PER_HOUR),
            viewModel.settings.value,
        )
        val after = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertEquals(2, after.selectedIndex)
        assertEquals(before.dayData, after.dayData)
    }
}
