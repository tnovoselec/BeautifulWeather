package com.tnovoselec.beautifulweather.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * OpenWeatherMap Direct Geocoding API (`/geo/1.0/direct`) response item DTO (REQ-701).
 */
@Serializable
data class GeocodingResultDto(
    val name: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
    val country: String = "",
    val state: String? = null,
)
