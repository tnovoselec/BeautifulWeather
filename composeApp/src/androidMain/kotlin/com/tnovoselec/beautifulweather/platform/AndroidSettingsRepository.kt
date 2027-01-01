package com.tnovoselec.beautifulweather.platform

import android.content.Context
import android.content.SharedPreferences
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

/**
 * Android [SettingsRepository] backed by [SharedPreferences] (REQ-602, REQ-702).
 */
class AndroidSettingsRepository(
    private val sharedPreferences: SharedPreferences,
) : SettingsRepository {

    constructor(context: Context) : this(
        sharedPreferences = (context.applicationContext ?: context).getSharedPreferences(
            SettingsStorageKeys.PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        ),
    )

    private val _settings = MutableStateFlow(loadSettings())
    override val settings: StateFlow<WeatherSettings> = _settings.asStateFlow()

    override fun setTemperatureUnit(unit: TemperatureUnit) {
        sharedPreferences.edit()
            .putString(SettingsStorageKeys.TEMPERATURE_UNIT, unit.name)
            .apply()
        _settings.update { it.copy(temperatureUnit = unit) }
    }

    override fun setWindSpeedUnit(unit: WindSpeedUnit) {
        sharedPreferences.edit()
            .putString(SettingsStorageKeys.WIND_SPEED_UNIT, unit.name)
            .apply()
        _settings.update { it.copy(windSpeedUnit = unit) }
    }

    override fun setLocationPreference(preference: LocationPreference) {
        val editor = sharedPreferences.edit()
        when (preference) {
            LocationPreference.CurrentLocation -> {
                editor
                    .putString(SettingsStorageKeys.LOCATION_MODE, LocationPreference.MODE_CURRENT)
                    .remove(SettingsStorageKeys.CUSTOM_CITY_NAME)
                    .remove(SettingsStorageKeys.CUSTOM_CITY_STATE)
                    .remove(SettingsStorageKeys.CUSTOM_CITY_COUNTRY)
                    .remove(SettingsStorageKeys.CUSTOM_CITY_LAT)
                    .remove(SettingsStorageKeys.CUSTOM_CITY_LON)
            }
            is LocationPreference.CustomCity -> {
                editor
                    .putString(SettingsStorageKeys.LOCATION_MODE, LocationPreference.MODE_CUSTOM)
                    .putString(SettingsStorageKeys.CUSTOM_CITY_NAME, preference.name)
                    .putString(SettingsStorageKeys.CUSTOM_CITY_STATE, preference.state.orEmpty())
                    .putString(SettingsStorageKeys.CUSTOM_CITY_COUNTRY, preference.country)
                    .putString(SettingsStorageKeys.CUSTOM_CITY_LAT, preference.coordinates.latitude.toString())
                    .putString(SettingsStorageKeys.CUSTOM_CITY_LON, preference.coordinates.longitude.toString())
            }
        }
        editor.apply()
        _settings.update { it.copy(locationPreference = preference) }
    }

    override fun recordRecentCity(city: CitySearchResult) {
        val updated = RecentCitiesLru.record(_settings.value.recentCities, city)
        sharedPreferences.edit()
            .putString(SettingsStorageKeys.RECENT_CITIES, RecentCitiesLru.encode(updated))
            .apply()
        _settings.update { it.copy(recentCities = updated) }
    }

    override fun removeRecentCity(city: CitySearchResult) {
        val updated = RecentCitiesLru.remove(_settings.value.recentCities, city)
        sharedPreferences.edit()
            .putString(SettingsStorageKeys.RECENT_CITIES, RecentCitiesLru.encode(updated))
            .apply()
        _settings.update { it.copy(recentCities = updated) }
    }

    private fun loadSettings(): WeatherSettings = WeatherSettings(
        temperatureUnit = TemperatureUnit.fromStorageKey(
            sharedPreferences.getString(SettingsStorageKeys.TEMPERATURE_UNIT, null),
        ),
        windSpeedUnit = WindSpeedUnit.fromStorageKey(
            sharedPreferences.getString(SettingsStorageKeys.WIND_SPEED_UNIT, null),
        ),
        locationPreference = LocationPreference.fromStorage(
            mode = sharedPreferences.getString(SettingsStorageKeys.LOCATION_MODE, null),
            name = sharedPreferences.getString(SettingsStorageKeys.CUSTOM_CITY_NAME, null),
            state = sharedPreferences.getString(SettingsStorageKeys.CUSTOM_CITY_STATE, null),
            country = sharedPreferences.getString(SettingsStorageKeys.CUSTOM_CITY_COUNTRY, null),
            latitudeRaw = sharedPreferences.getString(SettingsStorageKeys.CUSTOM_CITY_LAT, null),
            longitudeRaw = sharedPreferences.getString(SettingsStorageKeys.CUSTOM_CITY_LON, null),
        ),
        recentCities = RecentCitiesLru.decode(
            sharedPreferences.getString(SettingsStorageKeys.RECENT_CITIES, null),
        ),
    )
}
