package com.tnovoselec.beautifulweather.domain.model

/**
 * Supported display units for temperature measurements (REQ-601).
 */
enum class TemperatureUnit(
    val symbol: String,
    val displayName: String,
) {
    CELSIUS(symbol = "° C", displayName = "Celsius"),
    FAHRENHEIT(symbol = "° F", displayName = "Fahrenheit"),
    ;

    companion object {
        fun fromStorageKey(raw: String?): TemperatureUnit =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: CELSIUS
    }
}

/**
 * Supported display units for wind speed measurements (REQ-601).
 */
enum class WindSpeedUnit(
    val symbol: String,
    val displayName: String,
) {
    METERS_PER_SECOND(symbol = "m/s", displayName = "Meters per second"),
    KILOMETERS_PER_HOUR(symbol = "km/h", displayName = "Kilometers per hour"),
    MILES_PER_HOUR(symbol = "mph", displayName = "Miles per hour"),
    ;

    companion object {
        fun fromStorageKey(raw: String?): WindSpeedUnit =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: METERS_PER_SECOND
    }
}

/**
 * User-configurable display and location preferences persisted across sessions (REQ-601, REQ-602, REQ-702, REQ-707).
 */
data class WeatherSettings(
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val windSpeedUnit: WindSpeedUnit = WindSpeedUnit.METERS_PER_SECOND,
    val locationPreference: LocationPreference = LocationPreference.CurrentLocation,
    val recentCities: List<CitySearchResult> = emptyList(),
)
