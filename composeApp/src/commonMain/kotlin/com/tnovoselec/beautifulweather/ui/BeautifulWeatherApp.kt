package com.tnovoselec.beautifulweather.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.tnovoselec.beautifulweather.presentation.WeatherViewModel
import com.tnovoselec.beautifulweather.ui.theme.WeatherTheme

/**
 * Shared stateful Compose Multiplatform entry point hosted by Android, iOS, and Desktop apps.
 * Triggers initial forecast loading once per [WeatherViewModel] instance and observes `uiState`.
 */
@Composable
fun BeautifulWeatherApp(
    viewModel: WeatherViewModel,
    onRequestLocationPermission: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    topOverlay: (@Composable () -> Unit)? = null,
) {
    LaunchedEffect(viewModel) {
        viewModel.loadForecast()
    }

    val uiState by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val citySearchState by viewModel.citySearchState.collectAsState()

    WeatherTheme {
        WeatherScreen(
            uiState = uiState,
            onSectionSelected = viewModel::onSectionSelected,
            onRefresh = viewModel::refresh,
            onRetry = viewModel::retry,
            onRequestPermission = onRequestLocationPermission,
            onOpenSettings = onOpenSettings,
            onEnableDemoMode = { viewModel.enableDemoMode() },
            settings = settings,
            onTemperatureUnitSelected = viewModel::setTemperatureUnit,
            onWindSpeedUnitSelected = viewModel::setWindSpeedUnit,
            citySearchState = citySearchState,
            onCitySearchQueryChanged = viewModel::onCitySearchQueryChanged,
            onClearCitySearch = viewModel::clearCitySearch,
            onSelectCurrentLocation = viewModel::selectCurrentLocation,
            onSelectCity = viewModel::selectCity,
            onRemoveRecentCity = viewModel::removeRecentCity,
            topOverlay = topOverlay,
        )
    }
}
