package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import kotlin.math.roundToInt

/**
 * Pure Kotlin formatting and client-side unit conversion helpers for weather descriptions
 * and measurements. Satisfies REQ-107, REQ-108, and REQ-601.
 */
object FormatUtils {
    private val whitespaceRegex = Regex("\\s+")
    private const val MPS_TO_KMH_FACTOR: Double = 3.6
    private const val MPS_TO_MPH_FACTOR: Double = 2.2369362920544

    fun formatDescription(description: String): String {
        val trimmed = description.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .split(whitespaceRegex)
            .filter { it.isNotEmpty() }
            .joinToString(separator = " ") { word ->
                word.replaceFirstChar { ch -> ch.uppercaseChar() }
            }
    }

    fun convertTemperature(
        tempCelsius: Double,
        unit: TemperatureUnit,
    ): Double {
        if (!tempCelsius.isFinite()) return 0.0
        return when (unit) {
            TemperatureUnit.CELSIUS -> tempCelsius
            TemperatureUnit.FAHRENHEIT -> tempCelsius * 9.0 / 5.0 + 32.0
        }
    }

    fun convertWindSpeed(
        speedMetersPerSecond: Double,
        unit: WindSpeedUnit,
    ): Double {
        if (!speedMetersPerSecond.isFinite()) return 0.0
        return when (unit) {
            WindSpeedUnit.METERS_PER_SECOND -> speedMetersPerSecond
            WindSpeedUnit.KILOMETERS_PER_HOUR -> speedMetersPerSecond * MPS_TO_KMH_FACTOR
            WindSpeedUnit.MILES_PER_HOUR -> speedMetersPerSecond * MPS_TO_MPH_FACTOR
        }
    }

    fun formatTemperature(
        tempCelsius: Double,
        unit: TemperatureUnit = TemperatureUnit.CELSIUS,
    ): String {
        val converted = convertTemperature(tempCelsius, unit)
        val rounded = safeRoundToInt(converted)
        return "$rounded${unit.symbol}"
    }

    fun formatWind(
        speedMetersPerSecond: Double,
        unit: WindSpeedUnit = WindSpeedUnit.METERS_PER_SECOND,
    ): String {
        val converted = convertWindSpeed(speedMetersPerSecond, unit)
        val rounded = safeRoundToInt(converted)
        return "Wind: $rounded ${unit.symbol}"
    }

    fun formatHumidity(humidityPercent: Double): String {
        val rounded = safeRoundToInt(humidityPercent)
        return "Humidity: $rounded%"
    }

    private fun safeRoundToInt(value: Double): Int {
        if (!value.isFinite()) return 0
        val rounded = value.roundToInt()
        return if (rounded == 0) 0 else rounded
    }
}
