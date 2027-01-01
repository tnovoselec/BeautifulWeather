package com.tnovoselec.beautifulweather.di

import com.tnovoselec.beautifulweather.BuildConfigProvider
import com.tnovoselec.beautifulweather.data.DemoCitySearchRepository
import com.tnovoselec.beautifulweather.data.MockForecastRepository
import com.tnovoselec.beautifulweather.data.RemoteCitySearchRepository
import com.tnovoselec.beautifulweather.data.RemoteForecastRepository
import com.tnovoselec.beautifulweather.data.remote.GeocodingApiClient
import com.tnovoselec.beautifulweather.data.remote.HttpClientFactory
import com.tnovoselec.beautifulweather.data.remote.WeatherApiClient
import com.tnovoselec.beautifulweather.domain.CitySearchRepository
import com.tnovoselec.beautifulweather.domain.ForecastConverter
import com.tnovoselec.beautifulweather.domain.ForecastRepository
import com.tnovoselec.beautifulweather.domain.InMemorySettingsRepository
import com.tnovoselec.beautifulweather.domain.LocationProvider
import com.tnovoselec.beautifulweather.domain.SettingsRepository
import com.tnovoselec.beautifulweather.presentation.WeatherViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Lightweight constructor-injected dependency graph replacing legacy Dagger 2 modules.
 */
@OptIn(ExperimentalTime::class)
class AppContainer(
    val locationProvider: LocationProvider,
    val settingsRepository: SettingsRepository = InMemorySettingsRepository(),
    val apiKey: String = BuildConfigProvider.openWeatherApiKey,
    val clock: Clock = Clock.System,
    val httpClient: HttpClient = HttpClientFactory.create(),
) {
    val forecastConverter: ForecastConverter = ForecastConverter(clock = clock)
    val weatherApiClient: WeatherApiClient = WeatherApiClient(
        httpClient = httpClient,
        apiKey = apiKey,
    )
    val geocodingApiClient: GeocodingApiClient = GeocodingApiClient(
        httpClient = httpClient,
        apiKey = apiKey,
    )
    val remoteRepository: ForecastRepository = RemoteForecastRepository(
        apiClient = weatherApiClient,
        converter = forecastConverter,
    )
    val remoteCitySearchRepository: CitySearchRepository = RemoteCitySearchRepository(
        apiClient = geocodingApiClient,
    )
    val demoCitySearchRepository: CitySearchRepository = DemoCitySearchRepository()
    val mockRepository: MockForecastRepository = MockForecastRepository()

    fun createWeatherViewModel(scope: CoroutineScope): WeatherViewModel =
        WeatherViewModel(
            locationProvider = locationProvider,
            remoteRepository = remoteRepository,
            mockRepository = mockRepository,
            apiKey = apiKey,
            scope = scope,
            settingsRepository = settingsRepository,
            citySearchRepository = remoteCitySearchRepository,
            demoCitySearchRepository = demoCitySearchRepository,
        )

    fun close() {
        httpClient.close()
    }
}
