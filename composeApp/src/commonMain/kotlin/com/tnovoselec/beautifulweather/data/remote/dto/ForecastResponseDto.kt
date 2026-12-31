package com.tnovoselec.beautifulweather.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@Serializable
data class ForecastResponseDto(
    val list: List<ForecastItemDto> = emptyList(),
    val city: CityDto? = null,
)

@Serializable
data class CityDto(
    val id: Long = 0L,
    val name: String = "Unknown",
    val country: String = "",
)

@Serializable
data class ForecastItemDto(
    val dt: Long,
    val main: MainDto? = null,
    val weather: List<WeatherDto> = emptyList(),
    val wind: WindDto? = null,
    val clouds: CloudsDto? = null,
) {
    val timestampMillis: Long
        get() = dt * 1_000L

    @OptIn(ExperimentalTime::class)
    fun toInstant(): Instant = Instant.fromEpochSeconds(dt)
}

@Serializable
data class MainDto(
    val temp: Double = 0.0,
    @SerialName("temp_min") val tempMin: Double = 0.0,
    @SerialName("temp_max") val tempMax: Double = 0.0,
    val pressure: Double = 0.0,
    val humidity: Double = 0.0,
)

@Serializable
data class WeatherDto(
    val id: Int = 0,
    val main: String = "",
    val description: String = "",
    val icon: String = "",
)

@Serializable
data class WindDto(
    val speed: Double = 0.0,
    val deg: Double = 0.0,
)

@Serializable
data class CloudsDto(
    val all: Double = 0.0,
)
