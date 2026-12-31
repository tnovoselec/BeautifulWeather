package com.tnovoselec.beautifulweather.domain.model

/**
 * A single city match returned by OpenWeatherMap Direct Geocoding or offline demo search (REQ-701).
 */
data class CitySearchResult(
    val name: String,
    val state: String? = null,
    val country: String = "",
    val coordinates: Coordinates,
) {
    val subtitle: String
        get() = listOfNotNull(
            state?.trim()?.takeIf { it.isNotEmpty() },
            country.trim().takeIf { it.isNotEmpty() },
        ).joinToString(", ")

    val displayLabel: String
        get() = if (subtitle.isNotEmpty()) "$name, $subtitle" else name
}

/**
 * Persisted user choice between automatic device geolocation and a manually searched city (REQ-702).
 */
sealed interface LocationPreference {
    data object CurrentLocation : LocationPreference

    data class CustomCity(
        val name: String,
        val state: String? = null,
        val country: String = "",
        val coordinates: Coordinates,
    ) : LocationPreference {
        val subtitle: String
            get() = listOfNotNull(
                state?.trim()?.takeIf { it.isNotEmpty() },
                country.trim().takeIf { it.isNotEmpty() },
            ).joinToString(", ")

        val displayLabel: String
            get() = if (subtitle.isNotEmpty()) "$name, $subtitle" else name
    }

    companion object {
        const val MODE_CURRENT: String = "CURRENT"
        const val MODE_CUSTOM: String = "CUSTOM"

        /**
         * Safely reconstructs a [LocationPreference] from primitive storage fields, falling back
         * to [CurrentLocation] when data is missing, corrupt, or out of valid coordinate bounds.
         */
        fun fromStorage(
            mode: String?,
            name: String?,
            state: String?,
            country: String?,
            latitudeRaw: String?,
            longitudeRaw: String?,
        ): LocationPreference {
            if (!mode.equals(MODE_CUSTOM, ignoreCase = true)) {
                return CurrentLocation
            }
            val cleanName = name?.trim().orEmpty()
            val lat = latitudeRaw?.trim()?.toDoubleOrNull()
            val lon = longitudeRaw?.trim()?.toDoubleOrNull()
            if (
                cleanName.isEmpty() ||
                lat == null || !lat.isFinite() || lat !in -90.0..90.0 ||
                lon == null || !lon.isFinite() || lon !in -180.0..180.0
            ) {
                return CurrentLocation
            }
            return CustomCity(
                name = cleanName,
                state = state?.trim()?.takeIf { it.isNotEmpty() },
                country = country?.trim().orEmpty(),
                coordinates = Coordinates(latitude = lat, longitude = lon),
            )
        }
    }
}
