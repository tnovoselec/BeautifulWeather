package com.tnovoselec.beautifulweather.domain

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
}

/**
 * Multiplatform contract for reading and updating user unit preferences (REQ-602).
 */
interface SettingsRepository {
    val settings: StateFlow<WeatherSettings>

    fun setTemperatureUnit(unit: TemperatureUnit)

    fun setWindSpeedUnit(unit: WindSpeedUnit)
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
}
