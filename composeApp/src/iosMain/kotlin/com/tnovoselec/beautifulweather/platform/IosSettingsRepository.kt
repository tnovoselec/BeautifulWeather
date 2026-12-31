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
import platform.Foundation.NSUserDefaults

/**
 * iOS [SettingsRepository] backed by [NSUserDefaults] (REQ-602, REQ-702).
 */
class IosSettingsRepository(
    private val userDefaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
) : SettingsRepository {

    private val _settings = MutableStateFlow(loadSettings())
    override val settings: StateFlow<WeatherSettings> = _settings.asStateFlow()

    override fun setTemperatureUnit(unit: TemperatureUnit) {
        userDefaults.setObject(unit.name, forKey = SettingsStorageKeys.TEMPERATURE_UNIT)
        _settings.update { it.copy(temperatureUnit = unit) }
    }

    override fun setWindSpeedUnit(unit: WindSpeedUnit) {
        userDefaults.setObject(unit.name, forKey = SettingsStorageKeys.WIND_SPEED_UNIT)
        _settings.update { it.copy(windSpeedUnit = unit) }
    }

    override fun setLocationPreference(preference: LocationPreference) {
        when (preference) {
            LocationPreference.CurrentLocation -> {
                userDefaults.setObject(LocationPreference.MODE_CURRENT, forKey = SettingsStorageKeys.LOCATION_MODE)
                userDefaults.removeObjectForKey(SettingsStorageKeys.CUSTOM_CITY_NAME)
                userDefaults.removeObjectForKey(SettingsStorageKeys.CUSTOM_CITY_STATE)
                userDefaults.removeObjectForKey(SettingsStorageKeys.CUSTOM_CITY_COUNTRY)
                userDefaults.removeObjectForKey(SettingsStorageKeys.CUSTOM_CITY_LAT)
                userDefaults.removeObjectForKey(SettingsStorageKeys.CUSTOM_CITY_LON)
            }
            is LocationPreference.CustomCity -> {
                userDefaults.setObject(LocationPreference.MODE_CUSTOM, forKey = SettingsStorageKeys.LOCATION_MODE)
                userDefaults.setObject(preference.name, forKey = SettingsStorageKeys.CUSTOM_CITY_NAME)
                userDefaults.setObject(preference.state.orEmpty(), forKey = SettingsStorageKeys.CUSTOM_CITY_STATE)
                userDefaults.setObject(preference.country, forKey = SettingsStorageKeys.CUSTOM_CITY_COUNTRY)
                userDefaults.setObject(
                    preference.coordinates.latitude.toString(),
                    forKey = SettingsStorageKeys.CUSTOM_CITY_LAT,
                )
                userDefaults.setObject(
                    preference.coordinates.longitude.toString(),
                    forKey = SettingsStorageKeys.CUSTOM_CITY_LON,
                )
            }
        }
        _settings.update { it.copy(locationPreference = preference) }
    }

    override fun recordRecentCity(city: CitySearchResult) {
        val updated = RecentCitiesLru.record(_settings.value.recentCities, city)
        userDefaults.setObject(RecentCitiesLru.encode(updated), forKey = SettingsStorageKeys.RECENT_CITIES)
        _settings.update { it.copy(recentCities = updated) }
    }

    override fun removeRecentCity(city: CitySearchResult) {
        val updated = RecentCitiesLru.remove(_settings.value.recentCities, city)
        userDefaults.setObject(RecentCitiesLru.encode(updated), forKey = SettingsStorageKeys.RECENT_CITIES)
        _settings.update { it.copy(recentCities = updated) }
    }

    private fun loadSettings(): WeatherSettings = WeatherSettings(
        temperatureUnit = TemperatureUnit.fromStorageKey(
            userDefaults.stringForKey(SettingsStorageKeys.TEMPERATURE_UNIT),
        ),
        windSpeedUnit = WindSpeedUnit.fromStorageKey(
            userDefaults.stringForKey(SettingsStorageKeys.WIND_SPEED_UNIT),
        ),
        locationPreference = LocationPreference.fromStorage(
            mode = userDefaults.stringForKey(SettingsStorageKeys.LOCATION_MODE),
            name = userDefaults.stringForKey(SettingsStorageKeys.CUSTOM_CITY_NAME),
            state = userDefaults.stringForKey(SettingsStorageKeys.CUSTOM_CITY_STATE),
            country = userDefaults.stringForKey(SettingsStorageKeys.CUSTOM_CITY_COUNTRY),
            latitudeRaw = userDefaults.stringForKey(SettingsStorageKeys.CUSTOM_CITY_LAT),
            longitudeRaw = userDefaults.stringForKey(SettingsStorageKeys.CUSTOM_CITY_LON),
        ),
        recentCities = RecentCitiesLru.decode(
            userDefaults.stringForKey(SettingsStorageKeys.RECENT_CITIES),
        ),
    )
}
