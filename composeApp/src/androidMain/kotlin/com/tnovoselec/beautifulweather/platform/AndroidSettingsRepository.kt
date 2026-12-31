package com.tnovoselec.beautifulweather.platform

import android.content.Context
import android.content.SharedPreferences
import com.tnovoselec.beautifulweather.domain.SettingsRepository
import com.tnovoselec.beautifulweather.domain.SettingsStorageKeys
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Android [SettingsRepository] backed by [SharedPreferences] (REQ-602).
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

    private fun loadSettings(): WeatherSettings = WeatherSettings(
        temperatureUnit = TemperatureUnit.fromStorageKey(
            sharedPreferences.getString(SettingsStorageKeys.TEMPERATURE_UNIT, null),
        ),
        windSpeedUnit = WindSpeedUnit.fromStorageKey(
            sharedPreferences.getString(SettingsStorageKeys.WIND_SPEED_UNIT, null),
        ),
    )
}
