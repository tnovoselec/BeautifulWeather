package com.tnovoselec.beautifulweather.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class Coordinates(
    val latitude: Double,
    val longitude: Double,
)

data class CityData(
    val name: String,
    val country: String,
)

enum class DaySection(val label: String) {
    MORNING("MORNING"),
    DAY("DAY"),
    EVENING("EVENING"),
    NIGHT("NIGHT"),
}

enum class WeatherIcon {
    SUN,
    MOON,
    CLOUD,
    WIND,
    THUNDERSTORM,
    RAIN,
    SNOW,
    MIST,
}

data class DaySectionData(
    val daySection: DaySection,
    val temperature: Double,
    val description: String,
    val windSpeed: Double,
    val humidity: Double,
    val icon: WeatherIcon,
)

data class DayData(
    val city: CityData,
    val sections: List<DaySectionData>,
)

data class CityPreset(
    val name: String,
    val country: String,
    val coordinates: Coordinates,
)

object DefaultCityPresets {
    val zagreb: CityPreset = CityPreset(
        name = "Zagreb",
        country = "HR",
        coordinates = Coordinates(latitude = 45.8150, longitude = 15.9819),
    )

    val london: CityPreset = CityPreset(
        name = "London",
        country = "GB",
        coordinates = Coordinates(latitude = 51.5074, longitude = -0.1278),
    )

    val newYork: CityPreset = CityPreset(
        name = "New York",
        country = "US",
        coordinates = Coordinates(latitude = 40.7128, longitude = -74.0060),
    )

    val tokyo: CityPreset = CityPreset(
        name = "Tokyo",
        country = "JP",
        coordinates = Coordinates(latitude = 35.6762, longitude = 139.6503),
    )

    val sydney: CityPreset = CityPreset(
        name = "Sydney",
        country = "AU",
        coordinates = Coordinates(latitude = -33.8688, longitude = 151.2093),
    )

    val all: List<CityPreset> = listOf(zagreb, london, newYork, tokyo, sydney)

    val default: CityPreset = zagreb
}
