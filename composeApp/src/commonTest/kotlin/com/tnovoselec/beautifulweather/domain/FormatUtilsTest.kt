package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Verifies REQ-107, REQ-108, REQ-601, and legacy defect regression D8.
 */
class FormatUtilsTest {

    /** Verifies REQ-107: title-cases each word with no leading or trailing spaces. */
    @Test
    fun formatDescriptionCapitalizesWordsWithoutTrailingSpace() {
        val formatted = FormatUtils.formatDescription("light rain")
        assertEquals("Light Rain", formatted)
        assertEquals(10, formatted.length)
    }

    /** Verifies REQ-107: trims leading/trailing whitespace and collapses internal runs. */
    @Test
    fun formatDescriptionNormalizesExtraWhitespace() {
        assertEquals("Scattered Clouds", FormatUtils.formatDescription("  scattered   clouds  "))
        assertEquals("Clear Sky", FormatUtils.formatDescription("Clear Sky"))
        assertEquals("A", FormatUtils.formatDescription("a"))
    }

    /** Verifies REQ-107 edge case: empty and whitespace-only strings return empty string. */
    @Test
    fun formatDescriptionHandlesBlankInputsSafely() {
        assertEquals("", FormatUtils.formatDescription(""))
        assertEquals("", FormatUtils.formatDescription("     "))
    }

    /** Verifies REQ-108: temperature, wind, and humidity formatting with metric units. */
    @Test
    fun formatMetricMeasurementsIncludeUnitsAndRoundCorrectly() {
        assertEquals("22° C", FormatUtils.formatTemperature(21.6))
        assertEquals("Wind: 5 m/s", FormatUtils.formatWind(5.4))
        assertEquals("Humidity: 76%", FormatUtils.formatHumidity(76.2))
    }

    /** Verifies REQ-108 edge cases: negative temperatures, -0.2 avoids "-0° C", and zero values. */
    @Test
    fun formatMetricMeasurementsHandleNegativesAndZero() {
        assertEquals("-1° C", FormatUtils.formatTemperature(-1.4))
        assertEquals("0° C", FormatUtils.formatTemperature(-0.2))
        assertEquals("0° C", FormatUtils.formatTemperature(0.0))
        assertEquals("Wind: 0 m/s", FormatUtils.formatWind(0.0))
        assertEquals("Humidity: 0%", FormatUtils.formatHumidity(0.0))
    }

    /** Verifies REQ-108 edge cases: NaN and infinite values are guarded without throwing. */
    @Test
    fun formatMetricMeasurementsGuardNonFiniteDoubles() {
        assertEquals("0° C", FormatUtils.formatTemperature(Double.NaN))
        assertEquals("0° C", FormatUtils.formatTemperature(Double.POSITIVE_INFINITY))
        assertEquals("0° C", FormatUtils.formatTemperature(Double.NEGATIVE_INFINITY))
        assertEquals("Wind: 0 m/s", FormatUtils.formatWind(Double.NaN))
        assertEquals("Humidity: 0%", FormatUtils.formatHumidity(Double.POSITIVE_INFINITY))
    }

    /** Verifies REQ-601: Celsius-to-Fahrenheit conversion, rounding, and negative-zero guard. */
    @Test
    fun formatTemperature_fahrenheitConversionsAndEdgeCases() {
        assertEquals("32° F", FormatUtils.formatTemperature(0.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("68° F", FormatUtils.formatTemperature(20.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("-40° F", FormatUtils.formatTemperature(-40.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("0° F", FormatUtils.formatTemperature(-17.8, TemperatureUnit.FAHRENHEIT))
        assertEquals("0° F", FormatUtils.formatTemperature(Double.NaN, TemperatureUnit.FAHRENHEIT))
    }

    /** Verifies REQ-601: Wind speed conversion across m/s, km/h, and mph with non-finite guards. */
    @Test
    fun formatWind_allSupportedUnitsAndEdgeCases() {
        assertEquals("Wind: 5 m/s", FormatUtils.formatWind(5.0, WindSpeedUnit.METERS_PER_SECOND))
        assertEquals("Wind: 18 km/h", FormatUtils.formatWind(5.0, WindSpeedUnit.KILOMETERS_PER_HOUR))
        assertEquals("Wind: 11 mph", FormatUtils.formatWind(5.0, WindSpeedUnit.MILES_PER_HOUR))
        assertEquals("Wind: 0 km/h", FormatUtils.formatWind(Double.NaN, WindSpeedUnit.KILOMETERS_PER_HOUR))
        assertEquals("Wind: 0 mph", FormatUtils.formatWind(Double.POSITIVE_INFINITY, WindSpeedUnit.MILES_PER_HOUR))
    }
}
