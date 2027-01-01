package com.tnovoselec.beautifulweather.data

import com.tnovoselec.beautifulweather.domain.CitySearchRepository
import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DefaultCityPresets

/**
 * Offline fallback [CitySearchRepository] used in Demo Mode when no API key is configured (REQ-701).
 */
class DemoCitySearchRepository : CitySearchRepository {
    override suspend fun searchCities(query: String, limit: Int): List<CitySearchResult> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val needle = trimmed.lowercase()
        return CATALOG
            .filter { city ->
                city.name.lowercase().contains(needle) ||
                    city.country.lowercase().contains(needle) ||
                    (city.state?.lowercase()?.contains(needle) == true)
            }
            .sortedBy { city -> !city.name.lowercase().startsWith(needle) }
            .take(limit.coerceAtLeast(1))
    }

    companion object {
        private val CATALOG: List<CitySearchResult> = listOf(
            CitySearchResult("Zagreb", null, "HR", DefaultCityPresets.zagreb.coordinates),
            CitySearchResult("London", "England", "GB", DefaultCityPresets.london.coordinates),
            CitySearchResult("New York", "New York", "US", DefaultCityPresets.newYork.coordinates),
            CitySearchResult("Tokyo", null, "JP", DefaultCityPresets.tokyo.coordinates),
            CitySearchResult("Sydney", "New South Wales", "AU", DefaultCityPresets.sydney.coordinates),
            CitySearchResult("Copenhagen", "Capital Region", "DK", Coordinates(55.6761, 12.5683)),
            CitySearchResult("Paris", "Ile-de-France", "FR", Coordinates(48.8566, 2.3522)),
            CitySearchResult("Berlin", null, "DE", Coordinates(52.5200, 13.4050)),
            CitySearchResult("Rome", "Lazio", "IT", Coordinates(41.9028, 12.4964)),
            CitySearchResult("San Francisco", "California", "US", Coordinates(37.7749, -122.4194)),
            CitySearchResult("Split", "Split-Dalmatia", "HR", Coordinates(43.5081, 16.4402)),
            CitySearchResult("Reykjavik", null, "IS", Coordinates(64.1466, -21.9426)),
        )
    }
}
