package com.tnovoselec.beautifulweather.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * A single city match returned by OpenWeatherMap Direct Geocoding or offline demo search (REQ-701).
 */
@Serializable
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
 * Pure LRU cache operations and safe JSON serialization for the 5 most recently selected cities (REQ-707).
 */
object RecentCitiesLru {
    const val MAX_RECENT_CITIES: Int = 5

    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun identityKey(city: CitySearchResult): String =
        "${city.name.trim().lowercase()}|${city.state?.trim()?.lowercase().orEmpty()}|${city.country.trim().lowercase()}"

    /**
     * Records [city] as most recently used (index 0), removing any prior duplicate and evicting
     * the least recently used tail entry when exceeding [maxSize].
     */
    fun record(
        current: List<CitySearchResult>,
        city: CitySearchResult,
        maxSize: Int = MAX_RECENT_CITIES,
    ): List<CitySearchResult> {
        val cleanName = city.name.trim()
        if (
            cleanName.isEmpty() ||
            !city.coordinates.latitude.isFinite() || city.coordinates.latitude !in -90.0..90.0 ||
            !city.coordinates.longitude.isFinite() || city.coordinates.longitude !in -180.0..180.0
        ) {
            return current.take(maxSize.coerceAtLeast(0))
        }
        val normalized = city.copy(
            name = cleanName,
            state = city.state?.trim()?.takeIf { it.isNotEmpty() },
            country = city.country.trim(),
        )
        val key = identityKey(normalized)
        val remaining = current.filterNot { identityKey(it) == key }
        return (listOf(normalized) + remaining).take(maxSize.coerceAtLeast(0))
    }

    /**
     * Removes any entry matching [city]'s identity key while preserving the relative order of all others.
     */
    fun remove(
        current: List<CitySearchResult>,
        city: CitySearchResult,
    ): List<CitySearchResult> {
        val key = identityKey(city)
        return current.filterNot { identityKey(it) == key }
    }

    fun encode(cities: List<CitySearchResult>): String =
        json.encodeToString(cities.take(MAX_RECENT_CITIES))

    fun decode(raw: String?): List<CitySearchResult> {
        if (raw.isNullOrBlank()) return emptyList()
        val parsed = runCatching { json.decodeFromString<List<CitySearchResult>>(raw) }.getOrNull()
            ?: return emptyList()
        val seen = HashSet<String>()
        val result = ArrayList<CitySearchResult>(MAX_RECENT_CITIES)
        for (item in parsed) {
            val cleanName = item.name.trim()
            val lat = item.coordinates.latitude
            val lon = item.coordinates.longitude
            if (
                cleanName.isEmpty() ||
                !lat.isFinite() || lat !in -90.0..90.0 ||
                !lon.isFinite() || lon !in -180.0..180.0
            ) {
                continue
            }
            val normalized = item.copy(
                name = cleanName,
                state = item.state?.trim()?.takeIf { it.isNotEmpty() },
                country = item.country.trim(),
            )
            if (seen.add(identityKey(normalized))) {
                result += normalized
                if (result.size >= MAX_RECENT_CITIES) break
            }
        }
        return result
    }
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
