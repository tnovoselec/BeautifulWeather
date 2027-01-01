package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.domain.model.CitySearchResult

/**
 * Multiplatform contract for searching cities by free-text query (REQ-701).
 */
interface CitySearchRepository {
    suspend fun searchCities(query: String, limit: Int = DEFAULT_LIMIT): List<CitySearchResult>

    companion object {
        const val DEFAULT_LIMIT: Int = 5
    }
}
