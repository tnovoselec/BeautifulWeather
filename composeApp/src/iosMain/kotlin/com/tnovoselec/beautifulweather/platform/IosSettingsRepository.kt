package com.tnovoselec.beautifulweather.platform

import com.tnovoselec.beautifulweather.domain.SettingsRepository
import com.tnovoselec.beautifulweather.domain.SettingsStorageKeys
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import platform.Foundation.NSUserDefaults

/**
 * iOS [SettingsRepository] backed by [NSUserDefaults] (REQ-602).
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

    private fun loadSettings(): WeatherSettings = WeatherSettings(
        temperatureUnit = TemperatureUnit.fromStorageKey(
            userDefaults.stringForKey(SettingsStorageKeys.TEMPERATURE_UNIT),
        ),
        windSpeedUnit = WindSpeedUnit.fromStorageKey(
            userDefaults.stringForKey(SettingsStorageKeys.WIND_SPEED_UNIT),
        ),
    )
}
