package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.data.remote.dto.CityDto
import com.tnovoselec.beautifulweather.data.remote.dto.ForecastItemDto
import com.tnovoselec.beautifulweather.data.remote.dto.ForecastResponseDto
import com.tnovoselec.beautifulweather.data.remote.dto.MainDto
import com.tnovoselec.beautifulweather.data.remote.dto.WeatherDto
import com.tnovoselec.beautifulweather.data.remote.dto.WindDto
import com.tnovoselec.beautifulweather.domain.model.DaySection
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Verifies REQ-104, REQ-105, REQ-106 and legacy defect regressions D2 and D7.
 */
@OptIn(ExperimentalTime::class)
class ForecastConverterTest {

    private class FakeClock(var current: Instant) : Clock {
        override fun now(): Instant = current
    }

    /** Verifies REQ-104: 06:00Z produces [MORNING, DAY, EVENING, NIGHT] in chronological order. */
    @Test
    fun convertAt0600UtcOrdersMorningDayEveningNight() {
        val clock = FakeClock(Instant.parse("2026-05-10T06:00:00Z"))
        val converter = ForecastConverter(clock)

        val response = ForecastResponseDto(
            city = CityDto(id = 1, name = "Zagreb", country = "HR"),
            list = listOf(
                slot("2026-05-10T09:00:00Z", temp = 15.0, weatherId = 800, description = "clear sky"),
                slot("2026-05-10T15:00:00Z", temp = 24.0, weatherId = 801, description = "few clouds"),
                slot("2026-05-10T21:00:00Z", temp = 18.0, weatherId = 500, description = "light rain"),
                slot("2026-05-11T03:00:00Z", temp = 11.0, weatherId = 800, description = "clear sky"),
            ),
        )

        val dayData = converter.convert(response)

        assertEquals("Zagreb", dayData.city.name)
        assertEquals("HR", dayData.city.country)
        assertEquals(
            listOf(DaySection.MORNING, DaySection.DAY, DaySection.EVENING, DaySection.NIGHT),
            dayData.sections.map { it.daySection },
        )
        assertEquals(listOf(15.0, 24.0, 18.0, 11.0), dayData.sections.map { it.temperature })
        assertEquals(
            listOf(WeatherIcon.SUN, WeatherIcon.CLOUD, WeatherIcon.RAIN, WeatherIcon.MOON),
            dayData.sections.map { it.icon },
        )
    }

    /** Verifies REQ-104: 16:30Z rolls MORNING, DAY, and NIGHT forward -> [EVENING, NIGHT, MORNING, DAY]. */
    @Test
    fun convertAt1630UtcRollsPastAnchorsToNextDay() {
        val clock = FakeClock(Instant.parse("2026-05-10T16:30:00Z"))
        val converter = ForecastConverter(clock)

        val response = ForecastResponseDto(
            city = CityDto(name = "London", country = "GB"),
            list = listOf(
                slot("2026-05-10T21:00:00Z", temp = 14.0, weatherId = 802),
                slot("2026-05-11T03:00:00Z", temp = 9.0, weatherId = 800),
                slot("2026-05-11T09:00:00Z", temp = 13.0, weatherId = 300),
                slot("2026-05-11T15:00:00Z", temp = 19.0, weatherId = 800),
            ),
        )

        val dayData = converter.convert(response)

        assertEquals(
            listOf(DaySection.EVENING, DaySection.NIGHT, DaySection.MORNING, DaySection.DAY),
            dayData.sections.map { it.daySection },
        )
        assertEquals(listOf(14.0, 9.0, 13.0, 19.0), dayData.sections.map { it.temperature })
    }

    /** Verifies REQ-104 edge case: exact midnight 00:00:00Z rolls no anchor forward. */
    @Test
    fun convertAtExactMidnightOrdersNightMorningDayEvening() {
        val clock = FakeClock(Instant.parse("2026-05-10T00:00:00Z"))
        val converter = ForecastConverter(clock)

        val response = ForecastResponseDto(
            city = CityDto(name = "Tokyo", country = "JP"),
            list = listOf(
                slot("2026-05-10T03:00:00Z", temp = 10.0),
                slot("2026-05-10T09:00:00Z", temp = 16.0),
                slot("2026-05-10T15:00:00Z", temp = 22.0),
                slot("2026-05-10T21:00:00Z", temp = 17.0),
            ),
        )

        val dayData = converter.convert(response)

        assertEquals(
            listOf(DaySection.NIGHT, DaySection.MORNING, DaySection.DAY, DaySection.EVENING),
            dayData.sections.map { it.daySection },
        )
    }

    /** Verifies REQ-104 edge case: exact anchor timestamp (09:00:00Z) keeps MORNING today. */
    @Test
    fun convertAtExactAnchorTimestampKeepsMorningToday() {
        val clock = FakeClock(Instant.parse("2026-05-10T09:00:00Z"))
        val converter = ForecastConverter(clock)

        val response = ForecastResponseDto(
            city = CityDto(name = "New York", country = "US"),
            list = listOf(
                slot("2026-05-10T09:00:00Z", temp = 12.0),
                slot("2026-05-10T15:00:00Z", temp = 20.0),
                slot("2026-05-10T21:00:00Z", temp = 16.0),
                slot("2026-05-11T03:00:00Z", temp = 8.0),
            ),
        )

        val dayData = converter.convert(response)

        assertEquals(
            listOf(DaySection.MORNING, DaySection.DAY, DaySection.EVENING, DaySection.NIGHT),
            dayData.sections.map { it.daySection },
        )
        assertEquals(12.0, dayData.sections.first().temperature)
    }

    /** Verifies REQ-104 & D2 regression: same converter instance recomputes fresh anchors as clock advances. */
    @Test
    fun sameConverterRecomputesAnchorsWhenClockAdvances() {
        val clock = FakeClock(Instant.parse("2026-05-10T06:00:00Z"))
        val converter = ForecastConverter(clock)

        val slots = listOf(
            slot("2026-05-10T09:00:00Z", temp = 11.0),
            slot("2026-05-10T15:00:00Z", temp = 21.0),
            slot("2026-05-10T21:00:00Z", temp = 17.0),
            slot("2026-05-11T03:00:00Z", temp = 9.0),
            slot("2026-05-11T09:00:00Z", temp = 12.0),
            slot("2026-05-11T15:00:00Z", temp = 22.0),
        )
        val response = ForecastResponseDto(city = CityDto(name = "Zagreb"), list = slots)

        val morningRun = converter.convert(response)
        assertEquals(
            listOf(DaySection.MORNING, DaySection.DAY, DaySection.EVENING, DaySection.NIGHT),
            morningRun.sections.map { it.daySection },
        )

        // Advance clock by 12 hours to 18:00:00Z on the same converter instance.
        clock.current = clock.current + 12.hours
        val eveningRun = converter.convert(response)
        assertEquals(
            listOf(DaySection.EVENING, DaySection.NIGHT, DaySection.MORNING, DaySection.DAY),
            eveningRun.sections.map { it.daySection },
        )
        assertEquals(listOf(17.0, 9.0, 12.0, 22.0), eveningRun.sections.map { it.temperature })
    }

    /** Verifies REQ-104 edge case: multiple slots inside +/-1h yield only the single closest slot without duplicates. */
    @Test
    fun multipleSlotsWithinWindowPickSingleClosestWithoutDuplicates() {
        val clock = FakeClock(Instant.parse("2026-05-10T06:00:00Z"))
        val converter = ForecastConverter(clock)

        val response = ForecastResponseDto(
            city = CityDto(name = "Zagreb"),
            list = listOf(
                slot("2026-05-10T08:15:00Z", temp = 13.0),
                slot("2026-05-10T09:10:00Z", temp = 15.5), // closest to 09:00Z
                slot("2026-05-10T09:45:00Z", temp = 16.0),
                slot("2026-05-10T15:00:00Z", temp = 23.0),
                slot("2026-05-10T21:00:00Z", temp = 18.0),
                slot("2026-05-11T03:00:00Z", temp = 10.0),
            ),
        )

        val dayData = converter.convert(response)
        assertEquals(4, dayData.sections.size)
        assertEquals(15.5, dayData.sections[0].temperature)
    }

    /** Verifies REQ-105: shifted slots outside +/-1h still produce exactly 4 chronological sections via fallback. */
    @Test
    fun shiftedSlotsOutsideWindowUseNearestSlotFallback() {
        val clock = FakeClock(Instant.parse("2026-05-10T06:00:00Z"))
        val converter = ForecastConverter(clock)

        val response = ForecastResponseDto(
            city = CityDto(name = "Sydney", country = "AU"),
            list = listOf(
                slot("2026-05-10T07:30:00Z", temp = 14.0),
                slot("2026-05-10T10:30:00Z", temp = 16.0),
                slot("2026-05-10T13:30:00Z", temp = 22.0),
                slot("2026-05-10T16:30:00Z", temp = 24.0),
                slot("2026-05-10T19:30:00Z", temp = 19.0),
                slot("2026-05-10T22:30:00Z", temp = 17.0),
                slot("2026-05-11T01:30:00Z", temp = 12.0),
                slot("2026-05-11T04:30:00Z", temp = 11.0),
            ),
        )

        val dayData = converter.convert(response)

        assertEquals(4, dayData.sections.size)
        assertEquals(
            listOf(DaySection.MORNING, DaySection.DAY, DaySection.EVENING, DaySection.NIGHT),
            dayData.sections.map { it.daySection },
        )
    }

    /** Verifies REQ-105: partial payload with only 2 slots still yields 4 sections without IndexOutOfBounds. */
    @Test
    fun partialPayloadWithTwoSlotsStillProducesFourSections() {
        val clock = FakeClock(Instant.parse("2026-05-10T06:00:00Z"))
        val converter = ForecastConverter(clock)

        val response = ForecastResponseDto(
            city = CityDto(name = "Zagreb"),
            list = listOf(
                slot("2026-05-10T09:00:00Z", temp = 15.0),
                slot("2026-05-10T21:00:00Z", temp = 19.0),
            ),
        )

        val dayData = converter.convert(response)

        assertEquals(4, dayData.sections.size)
        assertEquals(
            listOf(DaySection.MORNING, DaySection.DAY, DaySection.EVENING, DaySection.NIGHT),
            dayData.sections.map { it.daySection },
        )
    }

    /** Verifies REQ-105 edge case: empty forecast list fails explicitly with IllegalArgumentException. */
    @Test
    fun emptyForecastListThrowsIllegalArgumentException() {
        val converter = ForecastConverter(FakeClock(Instant.parse("2026-05-10T06:00:00Z")))
        assertFailsWith<IllegalArgumentException> {
            converter.convert(ForecastResponseDto(city = CityDto(name = "Zagreb"), list = emptyList()))
        }
    }

    /** Verifies REQ-106: exhaustive OpenWeatherMap condition ID boundary mapping including night clear-sky -> MOON. */
    @Test
    fun weatherConditionIdMappingCoversAllBoundaries() {
        assertEquals(WeatherIcon.SUN, ForecastConverter.resolveWeatherIcon(199, DaySection.DAY))
        assertEquals(WeatherIcon.THUNDERSTORM, ForecastConverter.resolveWeatherIcon(200, DaySection.DAY))
        assertEquals(WeatherIcon.THUNDERSTORM, ForecastConverter.resolveWeatherIcon(299, DaySection.NIGHT))
        assertEquals(WeatherIcon.RAIN, ForecastConverter.resolveWeatherIcon(300, DaySection.MORNING))
        assertEquals(WeatherIcon.RAIN, ForecastConverter.resolveWeatherIcon(499, DaySection.DAY))
        assertEquals(WeatherIcon.RAIN, ForecastConverter.resolveWeatherIcon(599, DaySection.EVENING))
        assertEquals(WeatherIcon.SNOW, ForecastConverter.resolveWeatherIcon(600, DaySection.DAY))
        assertEquals(WeatherIcon.SNOW, ForecastConverter.resolveWeatherIcon(699, DaySection.NIGHT))
        assertEquals(WeatherIcon.MIST, ForecastConverter.resolveWeatherIcon(700, DaySection.MORNING))
        assertEquals(WeatherIcon.MIST, ForecastConverter.resolveWeatherIcon(799, DaySection.EVENING))

        assertEquals(WeatherIcon.SUN, ForecastConverter.resolveWeatherIcon(800, DaySection.MORNING))
        assertEquals(WeatherIcon.SUN, ForecastConverter.resolveWeatherIcon(800, DaySection.DAY))
        assertEquals(WeatherIcon.SUN, ForecastConverter.resolveWeatherIcon(800, DaySection.EVENING))
        assertEquals(WeatherIcon.MOON, ForecastConverter.resolveWeatherIcon(800, DaySection.NIGHT))

        assertEquals(WeatherIcon.CLOUD, ForecastConverter.resolveWeatherIcon(801, DaySection.DAY))
        assertEquals(WeatherIcon.CLOUD, ForecastConverter.resolveWeatherIcon(900, DaySection.NIGHT))
        assertEquals(WeatherIcon.SUN, ForecastConverter.resolveWeatherIcon(901, DaySection.DAY))
        assertEquals(WeatherIcon.SUN, ForecastConverter.resolveWeatherIcon(null, DaySection.NIGHT))
    }

    /** Verifies REQ-106 & D7 regression: empty weather array and missing optional fields never throw NPE/IOOBE. */
    @Test
    fun emptyWeatherListAndMissingCityDefaultSafely() {
        val clock = FakeClock(Instant.parse("2026-05-10T06:00:00Z"))
        val converter = ForecastConverter(clock)

        val response = ForecastResponseDto(
            city = null,
            list = listOf(
                ForecastItemDto(
                    dt = Instant.parse("2026-05-10T09:00:00Z").epochSeconds,
                    main = null,
                    weather = emptyList(),
                    wind = null,
                ),
            ),
        )

        val dayData = converter.convert(response)

        assertEquals("Unknown", dayData.city.name)
        assertEquals("", dayData.city.country)
        assertEquals(4, dayData.sections.size)
        dayData.sections.forEach { section ->
            assertEquals(WeatherIcon.SUN, section.icon)
            assertEquals("", section.description)
            assertEquals(0.0, section.temperature)
            assertEquals(0.0, section.windSpeed)
            assertEquals(0.0, section.humidity)
        }
    }

    private fun slot(
        isoUtc: String,
        temp: Double = 20.0,
        weatherId: Int = 800,
        description: String = "clear sky",
        windSpeed: Double = 4.0,
        humidity: Double = 60.0,
    ): ForecastItemDto = ForecastItemDto(
        dt = Instant.parse(isoUtc).epochSeconds,
        main = MainDto(temp = temp, humidity = humidity),
        weather = listOf(WeatherDto(id = weatherId, description = description)),
        wind = WindDto(speed = windSpeed),
    )
}
