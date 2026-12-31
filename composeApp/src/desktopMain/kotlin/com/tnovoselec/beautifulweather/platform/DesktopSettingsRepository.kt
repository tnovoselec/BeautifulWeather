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
import java.util.prefs.Preferences

/**
 * Desktop JVM [SettingsRepository] backed by [Preferences] (REQ-602).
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

    private fun loadSettings(): WeatherSettings = WeatherSettings(
        temperatureUnit = TemperatureUnit.fromStorageKey(
            preferences.get(SettingsStorageKeys.TEMPERATURE_UNIT, null),
        ),
        windSpeedUnit = WindSpeedUnit.fromStorageKey(
            preferences.get(SettingsStorageKeys.WIND_SPEED_UNIT, null),
        ),
    )

    companion object {
        const val DEFAULT_NODE_PATH: String = "com/tnovoselec/beautifulweather"
    }
}
