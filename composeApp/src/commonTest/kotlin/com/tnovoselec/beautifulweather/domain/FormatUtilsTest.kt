package com.tnovoselec.beautifulweather.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Verifies REQ-107, REQ-108, and legacy defect regression D8.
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
}
