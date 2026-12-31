package com.tnovoselec.beautifulweather.presentation

import com.tnovoselec.beautifulweather.domain.model.DayData

/**
 * Unidirectional Data Flow (UDF) state machine for BeautifulWeather.
 * Satisfies REQ-501.
 */
sealed interface WeatherUiState {
    data object Loading : WeatherUiState

    data class PermissionRequired(
        val permanentlyDenied: Boolean = false,
    ) : WeatherUiState

    data class Content(
        val dayData: DayData,
        val selectedIndex: Int = 0,
        val isRefreshing: Boolean = false,
        val isDemoMode: Boolean = false,
    ) : WeatherUiState

    data class Error(
        val message: String,
        val canRetry: Boolean = true,
    ) : WeatherUiState
}
