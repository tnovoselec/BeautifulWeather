package com.tnovoselec.beautifulweather.presentation

import com.tnovoselec.beautifulweather.data.MockForecastRepository
import com.tnovoselec.beautifulweather.domain.CitySearchRepository
import com.tnovoselec.beautifulweather.domain.ForecastRepository
import com.tnovoselec.beautifulweather.domain.InMemorySettingsRepository
import com.tnovoselec.beautifulweather.domain.LocationProvider
import com.tnovoselec.beautifulweather.domain.LocationResult
import com.tnovoselec.beautifulweather.domain.model.CityData
import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DayData
import com.tnovoselec.beautifulweather.domain.model.DaySection
import com.tnovoselec.beautifulweather.domain.model.DaySectionData
import com.tnovoselec.beautifulweather.domain.model.LocationPreference
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Verifies REQ-702 and REQ-703: location preference parsing, custom city vs GPS switching,
 * persisted city restoration on startup, and debounced city search orchestration.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocationPickerViewModelTest {

    private val gpsCoords = Coordinates(45.8150, 15.9819)
    private val parisCoords = Coordinates(48.8566, 2.3522)
    private val tokyoCoords = Coordinates(35.6762, 139.6503)

    private fun sampleDayData(cityName: String, country: String = "HR"): DayData = DayData(
        city = CityData(name = cityName, country = country),
        sections = listOf(
            DaySectionData(DaySection.MORNING, 12.0, "clear sky", 3.0, 60.0, WeatherIcon.SUN),
            DaySectionData(DaySection.DAY, 20.0, "few clouds", 4.0, 50.0, WeatherIcon.CLOUD),
            DaySectionData(DaySection.EVENING, 15.0, "light rain", 5.0, 75.0, WeatherIcon.RAIN),
            DaySectionData(DaySection.NIGHT, 9.0, "clear sky", 2.0, 65.0, WeatherIcon.MOON),
        ),
    )

    @Test
    fun locationPreferenceFromStorage_validatesBoundsAndFallsBackSafely() {
        val valid = LocationPreference.fromStorage(
            mode = LocationPreference.MODE_CUSTOM,
            name = "Paris",
            state = "Ile-de-France",
            country = "FR",
            latitudeRaw = "48.8566",
            longitudeRaw = "2.3522",
        )
        val custom = assertIs<LocationPreference.CustomCity>(valid)
        assertEquals("Paris", custom.name)
        assertEquals("Ile-de-France", custom.state)
        assertEquals("FR", custom.country)
        assertEquals(parisCoords, custom.coordinates)

        assertEquals(
            LocationPreference.CurrentLocation,
            LocationPreference.fromStorage(null, "Paris", null, "FR", "48.85", "2.35"),
        )
        assertEquals(
            LocationPreference.CurrentLocation,
            LocationPreference.fromStorage(LocationPreference.MODE_CUSTOM, "", null, "FR", "48.85", "2.35"),
        )
        assertEquals(
            LocationPreference.CurrentLocation,
            LocationPreference.fromStorage(LocationPreference.MODE_CUSTOM, "Paris", null, "FR", "91.0", "2.35"),
        )
        assertEquals(
            LocationPreference.CurrentLocation,
            LocationPreference.fromStorage(LocationPreference.MODE_CUSTOM, "Paris", null, "FR", "NaN", "2.35"),
        )
    }

    @Test
    fun persistedCustomCity_loadsDirectlyWithoutCallingLocationProvider() = runTest {
        var gpsCalls = 0
        val locationProvider = object : LocationProvider {
            override suspend fun getCurrentLocation(): LocationResult {
                gpsCalls++
                return LocationResult.Success(gpsCoords)
            }
        }
        var lastFetchedCoords: Coordinates? = null
        val remoteRepo = object : ForecastRepository {
            override suspend fun getForecast(coordinates: Coordinates): DayData {
                lastFetchedCoords = coordinates
                return sampleDayData("Arrondissement de Paris", country = "FR")
            }
        }
        val settingsRepo = InMemorySettingsRepository(
            initial = WeatherSettings(
                locationPreference = LocationPreference.CustomCity(
                    name = "Paris",
                    state = "Ile-de-France",
                    country = "FR",
                    coordinates = parisCoords,
                ),
            ),
        )

        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "live-key",
            scope = this,
            settingsRepository = settingsRepo,
        )

        viewModel.loadForecast()
        advanceUntilIdle()

        assertEquals(0, gpsCalls)
        assertEquals(parisCoords, lastFetchedCoords)
        val content = assertIs<WeatherUiState.Content>(viewModel.uiState.value)
        assertEquals("Paris", content.dayData.city.name)
    }

    @Test
    fun selectCity_persistsPreferenceLoadsCityForecast_andSelectCurrentLocationSwitchesBackToGps() = runTest {
        var gpsCalls = 0
        val locationProvider = object : LocationProvider {
            override suspend fun getCurrentLocation(): LocationResult {
                gpsCalls++
                return LocationResult.Success(gpsCoords)
            }
        }
        val fetchedCoords = mutableListOf<Coordinates>()
        val remoteRepo = object : ForecastRepository {
            override suspend fun getForecast(coordinates: Coordinates): DayData {
                fetchedCoords += coordinates
                return if (coordinates == tokyoCoords) {
                    sampleDayData("Chiyoda", country = "JP")
                } else {
                    sampleDayData("Zagreb", country = "HR")
                }
            }
        }
        val settingsRepo = InMemorySettingsRepository()
        val viewModel = WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepo,
            mockRepository = MockForecastRepository(),
            apiKey = "live-key",
            scope = this,
            settingsRepository = settingsRepo,
        )

        viewModel.loadForecast()
        advanceUntilIdle()
        assertEquals(1, gpsCalls)
        assertEquals("Zagreb", (viewModel.uiState.value as WeatherUiState.Content).dayData.city.name)

        // Select Tokyo via city search result.
        viewModel.selectCity(
            CitySearchResult(
                name = "Tokyo",
                state = null,
                country = "JP",
                coordinates = tokyoCoords,
            ),
        )
        advanceUntilIdle()

        assertEquals(1, gpsCalls) // No GPS call for custom city!
        assertEquals(tokyoCoords, fetchedCoords.last())
        assertEquals("Tokyo", (viewModel.uiState.value as WeatherUiState.Content).dayData.city.name)
        val storedPref = assertIs<LocationPreference.CustomCity>(settingsRepo.settings.value.locationPreference)
        assertEquals("Tokyo", storedPref.name)

        // Switch back to Current Location.
        viewModel.selectCurrentLocation()
        advanceUntilIdle()

        assertEquals(2, gpsCalls)
        assertEquals(gpsCoords, fetchedCoords.last())
        assertEquals("Zagreb", (viewModel.uiState.value as WeatherUiState.Content).dayData.city.name)
        assertEquals(LocationPreference.CurrentLocation, settingsRepo.settings.value.locationPreference)
    }

    @Test
    fun citySearchQueryChanged_debouncesCancelsStaleAndSurfacesResultsOrSanitizedErrors() = runTest {
        val queriesExecuted = mutableListOf<String>()
        var shouldFail = false
        val searchRepo = object : CitySearchRepository {
            override suspend fun searchCities(query: String, limit: Int): List<CitySearchResult> {
                queriesExecuted += query
                if (shouldFail) {
                    throw RuntimeException("Failed https://api.openweathermap.org/geo/1.0/direct?appid=secret-key")
                }
                return listOf(
                    CitySearchResult(
                        name = "Paris",
                        state = "Ile-de-France",
                        country = "FR",
                        coordinates = parisCoords,
                    ),
                )
            }
        }

        val viewModel = WeatherViewModel(
            locationProvider = object : LocationProvider {
                override suspend fun getCurrentLocation(): LocationResult = LocationResult.Success(gpsCoords)
            },
            remoteRepository = object : ForecastRepository {
                override suspend fun getForecast(coordinates: Coordinates): DayData = sampleDayData("Zagreb")
            },
            mockRepository = MockForecastRepository(),
            apiKey = "secret-key",
            scope = this,
            citySearchRepository = searchRepo,
            searchDebounceMs = 300L,
        )

        // Short query clears state without searching.
        viewModel.onCitySearchQueryChanged("P")
        advanceUntilIdle()
        assertTrue(queriesExecuted.isEmpty())
        assertFalse(viewModel.citySearchState.value.hasSearched)

        // Rapid typing cancels intermediate debounced queries and executes only the final query.
        viewModel.onCitySearchQueryChanged("Pa")
        advanceTimeBy(150L)
        viewModel.onCitySearchQueryChanged("Par")
        advanceTimeBy(150L)
        viewModel.onCitySearchQueryChanged("Paris")
        advanceUntilIdle()

        assertEquals(listOf("Paris"), queriesExecuted)
        assertEquals(1, viewModel.citySearchState.value.results.size)
        assertEquals("Paris", viewModel.citySearchState.value.results.first().name)
        assertTrue(viewModel.citySearchState.value.hasSearched)
        assertNull(viewModel.citySearchState.value.errorMessage)

        // Search errors are sanitized and never leak secret key or URLs.
        shouldFail = true
        viewModel.onCitySearchQueryChanged("Rome")
        advanceUntilIdle()

        val errorMsg = viewModel.citySearchState.value.errorMessage
        assertNotNull(errorMsg)
        assertFalse(errorMsg.contains("secret-key"))
        assertFalse(errorMsg.contains("https://"))

        // Clear resets state completely.
        viewModel.clearCitySearch()
        assertEquals(CitySearchUiState(), viewModel.citySearchState.value)
    }
}
