package com.tnovoselec.beautifulweather.data

import com.tnovoselec.beautifulweather.domain.ForecastRepository
import com.tnovoselec.beautifulweather.domain.model.CityData
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DayData
import com.tnovoselec.beautifulweather.domain.model.DaySection
import com.tnovoselec.beautifulweather.domain.model.DaySectionData
import com.tnovoselec.beautifulweather.domain.model.DefaultCityPresets
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import kotlin.math.abs

/**
 * Deterministic demo / preview forecast repository returning 4 realistic day-part sections
 * with varied weather icons (MIST, SUN, RAIN, MOON). Satisfies REQ-506.
 */
class MockForecastRepository(
    private val defaultCityName: String = DefaultCityPresets.default.name,
    private val defaultCountry: String = DefaultCityPresets.default.country,
) : ForecastRepository {

    override suspend fun getForecast(coordinates: Coordinates): DayData {
        val matchedPreset = DefaultCityPresets.all.firstOrNull { preset ->
            abs(preset.coordinates.latitude - coordinates.latitude) < PRESET_EPSILON &&
                abs(preset.coordinates.longitude - coordinates.longitude) < PRESET_EPSILON
        }
        return getDemoForecast(
            cityName = matchedPreset?.name ?: defaultCityName,
            country = matchedPreset?.country ?: defaultCountry,
        )
    }

    fun getDemoForecast(
        cityName: String? = null,
        country: String? = null,
    ): DayData {
        val resolvedName = cityName?.trim()?.takeIf { it.isNotEmpty() } ?: defaultCityName
        val matchedByName = DefaultCityPresets.all.firstOrNull {
            it.name.equals(resolvedName, ignoreCase = true)
        }
        val resolvedCountry = country?.trim()?.takeIf { it.isNotEmpty() }
            ?: matchedByName?.country
            ?: defaultCountry

        return DayData(
            city = CityData(
                name = resolvedName,
                country = resolvedCountry,
            ),
            sections = defaultSections(),
        )
    }

    companion object {
        private const val PRESET_EPSILON = 0.01

        fun defaultSections(): List<DaySectionData> = listOf(
            DaySectionData(
                daySection = DaySection.MORNING,
                temperature = 14.0,
                description = "morning mist",
                windSpeed = 4.5,
                humidity = 78.0,
                icon = WeatherIcon.MIST,
            ),
            DaySectionData(
                daySection = DaySection.DAY,
                temperature = 24.0,
                description = "clear sky",
                windSpeed = 5.5,
                humidity = 52.0,
                icon = WeatherIcon.SUN,
            ),
            DaySectionData(
                daySection = DaySection.EVENING,
                temperature = 17.0,
                description = "light rain",
                windSpeed = 7.2,
                humidity = 81.0,
                icon = WeatherIcon.RAIN,
            ),
            DaySectionData(
                daySection = DaySection.NIGHT,
                temperature = 11.0,
                description = "clear night",
                windSpeed = 3.1,
                humidity = 70.0,
                icon = WeatherIcon.MOON,
            ),
        )
    }
}
