package com.tnovoselec.beautifulweather

import com.tnovoselec.beautifulweather.config.WeatherBuildConfig

/**
 * Exposes build-time configuration generated from Gradle properties, `local.properties`,
 * or environment variables.
 */
object BuildConfigProvider {
    val openWeatherApiKey: String
        get() = WeatherBuildConfig.OPENWEATHER_API_KEY
}
