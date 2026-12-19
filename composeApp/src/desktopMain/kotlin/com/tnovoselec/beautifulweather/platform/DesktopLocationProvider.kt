package com.tnovoselec.beautifulweather.platform

import com.tnovoselec.beautifulweather.domain.LocationProvider
import com.tnovoselec.beautifulweather.domain.LocationResult
import com.tnovoselec.beautifulweather.domain.model.CityPreset
import com.tnovoselec.beautifulweather.domain.model.DefaultCityPresets

/**
 * Desktop JVM [LocationProvider] backed by configurable [CityPreset] coordinates.
 *
 * Returns [LocationResult.Success] immediately with no OS location permission prompt,
 * defaulting to [DefaultCityPresets.default] (Zagreb).
 *
 * Satisfies REQ-201 and REQ-205.
 */
class DesktopLocationProvider(
    initialPreset: CityPreset = DefaultCityPresets.default,
) : LocationProvider {

    @Volatile
    var selectedPreset: CityPreset = initialPreset

    val availablePresets: List<CityPreset> = DefaultCityPresets.all

    fun selectPreset(preset: CityPreset) {
        selectedPreset = preset
    }

    override suspend fun getCurrentLocation(): LocationResult =
        LocationResult.Success(selectedPreset.coordinates)
}
