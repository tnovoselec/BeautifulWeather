package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.LocationPreference
import com.tnovoselec.beautifulweather.domain.model.RecentCitiesLru
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared storage key constants used by platform-native [SettingsRepository] implementations.
 */
object SettingsStorageKeys {
    const val PREFERENCES_NAME: String = "beautiful_weather_settings"
    const val TEMPERATURE_UNIT: String = "temperature_unit"
    const val WIND_SPEED_UNIT: String = "wind_speed_unit"
    const val LOCATION_MODE: String = "location_mode"
    const val CUSTOM_CITY_NAME: String = "custom_city_name"
    const val CUSTOM_CITY_STATE: String = "custom_city_state"
    const val CUSTOM_CITY_COUNTRY: String = "custom_city_country"
    const val CUSTOM_CITY_LAT: String = "custom_city_lat"
    const val CUSTOM_CITY_LON: String = "custom_city_lon"
    const val RECENT_CITIES: String = "recent_cities_json"
}

/**
 * Multiplatform contract for reading and updating user unit, location, and recent city preferences
 * (REQ-602, REQ-702, REQ-707).
 */
interface SettingsRepository {
    val settings: StateFlow<WeatherSettings>

    fun setTemperatureUnit(unit: TemperatureUnit)

    fun setWindSpeedUnit(unit: WindSpeedUnit)

    fun setLocationPreference(preference: LocationPreference)

    fun recordRecentCity(city: CitySearchResult)

    fun removeRecentCity(city: CitySearchResult)
}

/**
 * In-memory [SettingsRepository] for tests and ephemeral previews.
 */
class InMemorySettingsRepository(
    initial: WeatherSettings = WeatherSettings(),
) : SettingsRepository {
    private val _settings = MutableStateFlow(initial)
    override val settings: StateFlow<WeatherSettings> = _settings.asStateFlow()

    override fun setTemperatureUnit(unit: TemperatureUnit) {
        _settings.update { it.copy(temperatureUnit = unit) }
    }

    override fun setWindSpeedUnit(unit: WindSpeedUnit) {
        _settings.update { it.copy(windSpeedUnit = unit) }
    }

    override fun setLocationPreference(preference: LocationPreference) {
        _settings.update { it.copy(locationPreference = preference) }
    }

    override fun recordRecentCity(city: CitySearchResult) {
        _settings.update { current ->
            current.copy(recentCities = RecentCitiesLru.record(current.recentCities, city))
        }
    }

    override fun removeRecentCity(city: CitySearchResult) {
        _settings.update { current ->
            current.copy(recentCities = RecentCitiesLru.remove(current.recentCities, city))
        }
    }
}
