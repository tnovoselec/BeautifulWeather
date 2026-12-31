package com.tnovoselec.beautifulweather.data

import com.tnovoselec.beautifulweather.data.remote.WeatherApiClient
import com.tnovoselec.beautifulweather.domain.ForecastConverter
import com.tnovoselec.beautifulweather.domain.ForecastRepository
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DayData

class RemoteForecastRepository(
    private val apiClient: WeatherApiClient,
    private val converter: ForecastConverter,
) : ForecastRepository {

    override suspend fun getForecast(coordinates: Coordinates): DayData {
        val response = apiClient.getForecast(
            latitude = coordinates.latitude,
            longitude = coordinates.longitude,
        )
        return converter.convert(response)
    }
}
