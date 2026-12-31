package com.tnovoselec.beautifulweather

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tnovoselec.beautifulweather.di.AppContainer
import com.tnovoselec.beautifulweather.platform.AndroidLocationPermissionHelper
import com.tnovoselec.beautifulweather.platform.AndroidLocationProvider
import com.tnovoselec.beautifulweather.platform.AndroidSettingsRepository
import com.tnovoselec.beautifulweather.presentation.WeatherViewModel
import com.tnovoselec.beautifulweather.ui.BeautifulWeatherApp
import kotlin.time.ExperimentalTime

/**
 * Retains [AppContainer] and [WeatherViewModel] across configuration changes (e.g., rotation)
 * without holding an [android.app.Activity] reference, and closes the HTTP client in [onCleared].
 */
@OptIn(ExperimentalTime::class)
internal class WeatherHostViewModel(
    applicationContext: Context,
) : ViewModel() {

    @Volatile
    var isPermanentlyDenied: Boolean = false

    val appContainer: AppContainer = AppContainer(
        locationProvider = AndroidLocationProvider(
            context = applicationContext,
            isPermanentlyDenied = { isPermanentlyDenied },
        ),
        settingsRepository = AndroidSettingsRepository(applicationContext),
    )

    val weatherViewModel: WeatherViewModel = appContainer.createWeatherViewModel(viewModelScope)

    override fun onCleared() {
        super.onCleared()
        appContainer.close()
    }
}

private class WeatherHostViewModelFactory(
    private val applicationContext: Context,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(WeatherHostViewModel::class.java)) {
            return WeatherHostViewModel(applicationContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

class MainActivity : ComponentActivity() {

    private val hostViewModel: WeatherHostViewModel by lazy {
        ViewModelProvider(
            this,
            WeatherHostViewModelFactory(applicationContext),
        )[WeatherHostViewModel::class.java]
    }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val granted = AndroidLocationPermissionHelper.hasAnyLocationPermission(results)
            val permanentlyDenied = AndroidLocationPermissionHelper.isPermanentlyDeniedAfterRequest(
                grantResults = results,
                shouldShowFineRationale = shouldShowRequestPermissionRationale(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ),
                shouldShowCoarseRationale = shouldShowRequestPermissionRationale(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
            hostViewModel.isPermanentlyDenied = permanentlyDenied
            hostViewModel.weatherViewModel.onPermissionResult(
                granted = granted,
                permanentlyDenied = permanentlyDenied,
            )
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        val viewModel = hostViewModel.weatherViewModel

        setContent {
            BeautifulWeatherApp(
                viewModel = viewModel,
                onRequestLocationPermission = {
                    locationPermissionLauncher.launch(
                        AndroidLocationPermissionHelper.LOCATION_PERMISSIONS,
                    )
                },
                onOpenSettings = ::openAppSettings,
            )
        }
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}
