package com.tnovoselec.beautifulweather.platform

import com.tnovoselec.beautifulweather.domain.SettingsRepository
import com.tnovoselec.beautifulweather.domain.SettingsStorageKeys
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
import java.util.prefs.Preferences

/**
 * Desktop JVM [SettingsRepository] backed by [Preferences] (REQ-602, REQ-702).
 */
class DesktopSettingsRepository(
    private val preferences: Preferences = Preferences.userRoot().node(DEFAULT_NODE_PATH),
) : SettingsRepository {

    private val _settings = MutableStateFlow(loadSettings())
    override val settings: StateFlow<WeatherSettings> = _settings.asStateFlow()

    override fun setTemperatureUnit(unit: TemperatureUnit) {
        preferences.put(SettingsStorageKeys.TEMPERATURE_UNIT, unit.name)
        runCatching { preferences.flush() }
        _settings.update { it.copy(temperatureUnit = unit) }
    }

    override fun setWindSpeedUnit(unit: WindSpeedUnit) {
        preferences.put(SettingsStorageKeys.WIND_SPEED_UNIT, unit.name)
        runCatching { preferences.flush() }
        _settings.update { it.copy(windSpeedUnit = unit) }
    }

    override fun setLocationPreference(preference: LocationPreference) {
        when (preference) {
            LocationPreference.CurrentLocation -> {
                preferences.put(SettingsStorageKeys.LOCATION_MODE, LocationPreference.MODE_CURRENT)
                preferences.remove(SettingsStorageKeys.CUSTOM_CITY_NAME)
                preferences.remove(SettingsStorageKeys.CUSTOM_CITY_STATE)
                preferences.remove(SettingsStorageKeys.CUSTOM_CITY_COUNTRY)
                preferences.remove(SettingsStorageKeys.CUSTOM_CITY_LAT)
                preferences.remove(SettingsStorageKeys.CUSTOM_CITY_LON)
            }
            is LocationPreference.CustomCity -> {
                preferences.put(SettingsStorageKeys.LOCATION_MODE, LocationPreference.MODE_CUSTOM)
                preferences.put(SettingsStorageKeys.CUSTOM_CITY_NAME, preference.name)
                preferences.put(SettingsStorageKeys.CUSTOM_CITY_STATE, preference.state.orEmpty())
                preferences.put(SettingsStorageKeys.CUSTOM_CITY_COUNTRY, preference.country)
                preferences.put(SettingsStorageKeys.CUSTOM_CITY_LAT, preference.coordinates.latitude.toString())
                preferences.put(SettingsStorageKeys.CUSTOM_CITY_LON, preference.coordinates.longitude.toString())
            }
        }
        runCatching { preferences.flush() }
        _settings.update { it.copy(locationPreference = preference) }
    }

    override fun recordRecentCity(city: CitySearchResult) {
        val updated = RecentCitiesLru.record(_settings.value.recentCities, city)
        preferences.put(SettingsStorageKeys.RECENT_CITIES, RecentCitiesLru.encode(updated))
        runCatching { preferences.flush() }
        _settings.update { it.copy(recentCities = updated) }
    }

    override fun removeRecentCity(city: CitySearchResult) {
        val updated = RecentCitiesLru.remove(_settings.value.recentCities, city)
        preferences.put(SettingsStorageKeys.RECENT_CITIES, RecentCitiesLru.encode(updated))
        runCatching { preferences.flush() }
        _settings.update { it.copy(recentCities = updated) }
    }

    private fun loadSettings(): WeatherSettings = WeatherSettings(
        temperatureUnit = TemperatureUnit.fromStorageKey(
            preferences.get(SettingsStorageKeys.TEMPERATURE_UNIT, null),
        ),
        windSpeedUnit = WindSpeedUnit.fromStorageKey(
            preferences.get(SettingsStorageKeys.WIND_SPEED_UNIT, null),
        ),
        locationPreference = LocationPreference.fromStorage(
            mode = preferences.get(SettingsStorageKeys.LOCATION_MODE, null),
            name = preferences.get(SettingsStorageKeys.CUSTOM_CITY_NAME, null),
            state = preferences.get(SettingsStorageKeys.CUSTOM_CITY_STATE, null),
            country = preferences.get(SettingsStorageKeys.CUSTOM_CITY_COUNTRY, null),
            latitudeRaw = preferences.get(SettingsStorageKeys.CUSTOM_CITY_LAT, null),
            longitudeRaw = preferences.get(SettingsStorageKeys.CUSTOM_CITY_LON, null),
        ),
        recentCities = RecentCitiesLru.decode(
            preferences.get(SettingsStorageKeys.RECENT_CITIES, null),
        ),
    )

    companion object {
        const val DEFAULT_NODE_PATH: String = "com/tnovoselec/beautifulweather"
    }
}
