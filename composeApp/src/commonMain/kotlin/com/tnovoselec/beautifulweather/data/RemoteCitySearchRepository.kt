package com.tnovoselec.beautifulweather.data

import com.tnovoselec.beautifulweather.data.remote.GeocodingApiClient
import com.tnovoselec.beautifulweather.domain.CitySearchRepository
import com.tnovoselec.beautifulweather.domain.model.CitySearchResult

/**
 * [CitySearchRepository] backed by OpenWeatherMap Direct Geocoding API (REQ-701).
 */
class RemoteCitySearchRepository(
    private val apiClient: GeocodingApiClient,
) : CitySearchRepository {
    override suspend fun searchCities(query: String, limit: Int): List<CitySearchResult> =
        apiClient.searchCities(query = query, limit = limit)
}
