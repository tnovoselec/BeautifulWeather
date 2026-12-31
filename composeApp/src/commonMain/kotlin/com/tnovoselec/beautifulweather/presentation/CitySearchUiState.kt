package com.tnovoselec.beautifulweather.presentation

import com.tnovoselec.beautifulweather.domain.model.CitySearchResult

/**
 * UI state for the city search input and OpenWeatherMap Direct Geocoding results (REQ-703, REQ-705).
 */
data class CitySearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: List<CitySearchResult> = emptyList(),
    val errorMessage: String? = null,
    val hasSearched: Boolean = false,
)
