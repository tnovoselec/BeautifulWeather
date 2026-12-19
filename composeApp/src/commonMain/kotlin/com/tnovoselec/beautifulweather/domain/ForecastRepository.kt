package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DayData

interface ForecastRepository {
    suspend fun getForecast(coordinates: Coordinates): DayData
}
