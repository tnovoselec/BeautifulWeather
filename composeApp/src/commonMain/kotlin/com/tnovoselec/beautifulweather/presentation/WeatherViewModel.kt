package com.tnovoselec.beautifulweather.presentation

import com.tnovoselec.beautifulweather.data.DemoCitySearchRepository
import com.tnovoselec.beautifulweather.data.MockForecastRepository
import com.tnovoselec.beautifulweather.data.remote.GeocodingApiClient
import com.tnovoselec.beautifulweather.domain.CitySearchRepository
import com.tnovoselec.beautifulweather.domain.ForecastRepository
import com.tnovoselec.beautifulweather.domain.InMemorySettingsRepository
import com.tnovoselec.beautifulweather.domain.LocationProvider
import com.tnovoselec.beautifulweather.domain.LocationResult
import com.tnovoselec.beautifulweather.domain.SettingsRepository
import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DayData
import com.tnovoselec.beautifulweather.domain.model.DefaultCityPresets
import com.tnovoselec.beautifulweather.domain.model.LocationPreference
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Shared UDF ViewModel orchestrating single-shot location fetch, city search, remote/demo
 * forecast loading, permission handling, refresh, unit settings, and section selection.
 *
 * Satisfies REQ-102, REQ-201..206, REQ-501..506, REQ-603, and REQ-701..703.
 */
class WeatherViewModel(
    private val locationProvider: LocationProvider,
    private val remoteRepository: ForecastRepository,
    private val mockRepository: ForecastRepository,
    private val apiKey: String,
    private val scope: CoroutineScope,
    private val settingsRepository: SettingsRepository = InMemorySettingsRepository(),
    private val citySearchRepository: CitySearchRepository = DemoCitySearchRepository(),
    private val demoCitySearchRepository: CitySearchRepository = DemoCitySearchRepository(),
    private val searchDebounceMs: Long = DEFAULT_SEARCH_DEBOUNCE_MS,
) {
    private val _uiState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    val settings: StateFlow<WeatherSettings> = settingsRepository.settings

    private val _citySearchState = MutableStateFlow(CitySearchUiState())
    val citySearchState: StateFlow<CitySearchUiState> = _citySearchState.asStateFlow()

    val isApiKeyConfigured: Boolean
        get() = apiKey.isNotBlank()

    fun setTemperatureUnit(unit: TemperatureUnit) {
        settingsRepository.setTemperatureUnit(unit)
    }

    fun setWindSpeedUnit(unit: WindSpeedUnit) {
        settingsRepository.setWindSpeedUnit(unit)
    }

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var isDemoModeActive: Boolean = false
    private var selectedCoordinates: Coordinates? = null
    private var selectedCityLabel: String? = null

    fun onCitySearchQueryChanged(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < GeocodingApiClient.MIN_QUERY_LENGTH) {
            _citySearchState.value = CitySearchUiState(query = query)
            return
        }

        _citySearchState.value = _citySearchState.value.copy(
            query = query,
            isSearching = true,
            errorMessage = null,
        )

        searchJob = scope.launch {
            if (searchDebounceMs > 0L) {
                delay(searchDebounceMs)
            }
            val repository = if (isApiKeyConfigured) citySearchRepository else demoCitySearchRepository
            try {
                val results = repository.searchCities(trimmed)
                _citySearchState.value = _citySearchState.value.copy(
                    isSearching = false,
                    results = results,
                    errorMessage = null,
                    hasSearched = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _citySearchState.value = _citySearchState.value.copy(
                    isSearching = false,
                    results = emptyList(),
                    errorMessage = sanitizeErrorMessage(e.message),
                    hasSearched = true,
                )
            }
        }
    }

    fun clearCitySearch() {
        searchJob?.cancel()
        _citySearchState.value = CitySearchUiState()
    }

    fun selectCurrentLocation() {
        settingsRepository.setLocationPreference(LocationPreference.CurrentLocation)
        selectedCoordinates = null
        selectedCityLabel = null
        isDemoModeActive = !isApiKeyConfigured
        clearCitySearch()
        loadForecast()
    }

    fun selectCity(city: CitySearchResult) {
        settingsRepository.recordRecentCity(city)
        settingsRepository.setLocationPreference(
            LocationPreference.CustomCity(
                name = city.name,
                state = city.state,
                country = city.country,
                coordinates = city.coordinates,
            ),
        )
        selectedCoordinates = city.coordinates
        selectedCityLabel = city.name
        isDemoModeActive = !isApiKeyConfigured
        clearCitySearch()
        loadForecast()
    }

    fun removeRecentCity(city: CitySearchResult) {
        settingsRepository.removeRecentCity(city)
    }

    fun loadForecast() {
        loadJob?.cancel()
        _uiState.value = WeatherUiState.Loading
        loadJob = scope.launch {
            executeLoad(
                preservePreviousContent = null,
            )
        }
    }

    fun retry() {
        loadForecast()
    }

    fun refresh() {
        val current = _uiState.value
        if (current !is WeatherUiState.Content) {
            loadForecast()
            return
        }

        loadJob?.cancel()
        _uiState.value = current.copy(isRefreshing = true)
        loadJob = scope.launch {
            executeLoad(
                preservePreviousContent = current,
            )
        }
    }

    fun onSectionSelected(index: Int) {
        val current = _uiState.value as? WeatherUiState.Content ?: return
        if (index !in current.dayData.sections.indices) return
        if (current.selectedIndex == index) return
        _uiState.value = current.copy(selectedIndex = index)
    }

    fun onPermissionResult(granted: Boolean, permanentlyDenied: Boolean = false) {
        if (granted) {
            if (isApiKeyConfigured) {
                isDemoModeActive = false
            }
            loadForecast()
        } else {
            loadJob?.cancel()
            _uiState.value = WeatherUiState.PermissionRequired(
                permanentlyDenied = permanentlyDenied,
            )
        }
    }

    fun enableDemoMode(cityName: String? = null) {
        isDemoModeActive = true
        if (cityName != null) {
            selectedCityLabel = cityName
        }
        loadJob?.cancel()
        _uiState.value = WeatherUiState.Loading
        loadJob = scope.launch {
            loadDemoForecast(selectedIndex = 0)
        }
    }

    fun disableDemoMode() {
        if (!isApiKeyConfigured) {
            // REQ-206 edge case: do not trap user in an unrecoverable 401 loop when API key is blank.
            isDemoModeActive = true
            val current = _uiState.value
            if (current !is WeatherUiState.Content || !current.isDemoMode) {
                loadJob?.cancel()
                loadJob = scope.launch {
                    loadDemoForecast(selectedIndex = 0)
                }
            }
            return
        }

        isDemoModeActive = false
        loadForecast()
    }

    fun selectCoordinates(coordinates: Coordinates, cityLabel: String? = null) {
        selectedCoordinates = coordinates
        selectedCityLabel = cityLabel
        val trimmedLabel = cityLabel?.trim().orEmpty()
        if (trimmedLabel.isNotEmpty()) {
            settingsRepository.setLocationPreference(
                LocationPreference.CustomCity(
                    name = trimmedLabel,
                    coordinates = coordinates,
                ),
            )
        }
        isDemoModeActive = !isApiKeyConfigured
        loadForecast()
    }

    private suspend fun executeLoad(
        preservePreviousContent: WeatherUiState.Content?,
    ) {
        val preservedIndex = preservePreviousContent?.selectedIndex ?: 0
        val locationPreference = settings.value.locationPreference
        val customCity = locationPreference as? LocationPreference.CustomCity

        if (isDemoModeActive || !isApiKeyConfigured) {
            isDemoModeActive = true
            loadDemoForecast(selectedIndex = preservedIndex)
            return
        }

        val coords = customCity?.coordinates
            ?: selectedCoordinates
            ?: when (val locationResult = fetchLocationSafely()) {
                is LocationResult.Success -> locationResult.coordinates
                is LocationResult.PermissionDenied -> {
                    _uiState.value = WeatherUiState.PermissionRequired(
                        permanentlyDenied = locationResult.permanentlyDenied,
                    )
                    return
                }
                is LocationResult.Unavailable -> {
                    _uiState.value = WeatherUiState.Error(
                        message = sanitizeErrorMessage(locationResult.reason),
                        canRetry = true,
                    )
                    return
                }
            }

        try {
            val rawDayData = remoteRepository.getForecast(coords)
            val customLabel = customCity?.name?.trim()?.takeIf { it.isNotEmpty() }
            val fallbackLabel = selectedCityLabel?.trim()?.takeIf { it.isNotEmpty() }
            val dayData = when {
                customLabel != null -> rawDayData.copy(
                    city = rawDayData.city.copy(
                        name = customLabel,
                        country = customCity.country.ifBlank { rawDayData.city.country },
                    ),
                )
                fallbackLabel != null && (rawDayData.city.name.isBlank() || rawDayData.city.name == "Unknown") -> {
                    rawDayData.copy(city = rawDayData.city.copy(name = fallbackLabel))
                }
                else -> rawDayData
            }
            val safeIndex = coerceSelectedIndex(preservedIndex, dayData)
            _uiState.value = WeatherUiState.Content(
                dayData = dayData,
                selectedIndex = safeIndex,
                isRefreshing = false,
                isDemoMode = false,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _uiState.value = WeatherUiState.Error(
                message = sanitizeErrorMessage(e.message),
                canRetry = true,
            )
        }
    }

    private suspend fun fetchLocationSafely(): LocationResult =
        try {
            locationProvider.getCurrentLocation()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            LocationResult.Unavailable(
                reason = sanitizeErrorMessage(e.message),
            )
        }

    private suspend fun loadDemoForecast(selectedIndex: Int) {
        try {
            val customCity = settings.value.locationPreference as? LocationPreference.CustomCity
            val coords = customCity?.coordinates ?: selectedCoordinates ?: DefaultCityPresets.default.coordinates
            val label = customCity?.name?.trim()?.takeIf { it.isNotEmpty() }
                ?: selectedCityLabel?.trim()?.takeIf { it.isNotEmpty() }
            val dayData = if (label != null && mockRepository is MockForecastRepository) {
                mockRepository.getDemoForecast(
                    cityName = label,
                    country = customCity?.country?.ifBlank { "HR" } ?: "HR",
                )
            } else {
                val base = mockRepository.getForecast(coords)
                if (label != null) {
                    base.copy(city = base.city.copy(name = label))
                } else {
                    base
                }
            }
            val safeIndex = coerceSelectedIndex(selectedIndex, dayData)
            _uiState.value = WeatherUiState.Content(
                dayData = dayData,
                selectedIndex = safeIndex,
                isRefreshing = false,
                isDemoMode = true,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _uiState.value = WeatherUiState.Error(
                message = sanitizeErrorMessage(e.message),
                canRetry = true,
            )
        }
    }

    private fun coerceSelectedIndex(index: Int, dayData: DayData): Int {
        if (dayData.sections.isEmpty()) return 0
        return index.coerceIn(0, dayData.sections.lastIndex)
    }

    internal fun sanitizeErrorMessage(raw: String?): String {
        if (raw.isNullOrBlank()) return DEFAULT_ERROR_MESSAGE
        val firstLine = raw.lineSequence().firstOrNull()?.trim().orEmpty()
        if (firstLine.isEmpty()) return DEFAULT_ERROR_MESSAGE

        var sanitized = firstLine
            .replace(APPID_PARAM_REGEX, "$1[REDACTED]")
            .replace(URL_REGEX, "[service]")

        val trimmedKey = apiKey.trim()
        if (trimmedKey.isNotEmpty()) {
            sanitized = sanitized.replace(trimmedKey, "[REDACTED]")
        }

        sanitized = sanitized.trim()
        if (sanitized.isEmpty()) return DEFAULT_ERROR_MESSAGE
        return if (sanitized.length > MAX_ERROR_LENGTH) {
            sanitized.take(MAX_ERROR_LENGTH)
        } else {
            sanitized
        }
    }

    companion object {
        private const val DEFAULT_ERROR_MESSAGE = "Unable to load weather forecast. Please try again."
        private const val MAX_ERROR_LENGTH = 200
        private const val DEFAULT_SEARCH_DEBOUNCE_MS = 300L
        private val APPID_PARAM_REGEX = Regex("(?i)(appid=)[^&\\s]+")
        private val URL_REGEX = Regex("https?://\\S+")
    }
}
