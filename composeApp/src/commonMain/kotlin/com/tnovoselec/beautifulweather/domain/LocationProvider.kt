package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.domain.model.Coordinates

sealed interface LocationResult {
    data class Success(val coordinates: Coordinates) : LocationResult
    data class PermissionDenied(val permanentlyDenied: Boolean = false) : LocationResult
    data class Unavailable(val reason: String) : LocationResult
}

interface LocationProvider {
    suspend fun getCurrentLocation(): LocationResult
}
