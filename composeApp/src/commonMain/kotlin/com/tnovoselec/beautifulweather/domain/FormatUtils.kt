package com.tnovoselec.beautifulweather.domain

import kotlin.math.roundToInt

/**
 * Pure Kotlin formatting helpers for weather descriptions and metric measurements.
 * Satisfies REQ-107 and REQ-108.
 */
object FormatUtils {
    private val whitespaceRegex = Regex("\\s+")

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

    fun formatTemperature(tempCelsius: Double): String {
        val rounded = safeRoundToInt(tempCelsius)
        return "$rounded° C"
    }

    fun formatWind(speedMetersPerSecond: Double): String {
        val rounded = safeRoundToInt(speedMetersPerSecond)
        return "Wind: $rounded m/s"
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
