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

    WeatherTheme {
        WeatherScreen(
            uiState = uiState,
            onSectionSelected = viewModel::onSectionSelected,
            onRefresh = viewModel::refresh,
            onRetry = viewModel::retry,
            onRequestPermission = onRequestLocationPermission,
            onOpenSettings = onOpenSettings,
            onEnableDemoMode = { viewModel.enableDemoMode() },
            topOverlay = topOverlay,
        )
    }
}
