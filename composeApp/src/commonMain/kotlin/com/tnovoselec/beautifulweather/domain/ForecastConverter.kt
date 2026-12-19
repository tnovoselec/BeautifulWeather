package com.tnovoselec.beautifulweather.domain

import com.tnovoselec.beautifulweather.data.remote.dto.ForecastItemDto
import com.tnovoselec.beautifulweather.data.remote.dto.ForecastResponseDto
import com.tnovoselec.beautifulweather.domain.model.CityData
import com.tnovoselec.beautifulweather.domain.model.DayData
import com.tnovoselec.beautifulweather.domain.model.DaySection
import com.tnovoselec.beautifulweather.domain.model.DaySectionData
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Pure Kotlin converter transforming OpenWeatherMap 3-hour forecast responses into the
 * four chronological day-part sections (MORNING, DAY, EVENING, NIGHT).
 *
 * Satisfies REQ-104, REQ-105, and REQ-106.
 */
@OptIn(ExperimentalTime::class)
class ForecastConverter(
    private val clock: Clock = Clock.System,
) {
    private data class SectionAnchor(
        val section: DaySection,
        val instant: Instant,
    )

    private data class IndexedSlot(
        val index: Int,
        val dto: ForecastItemDto,
        val instant: Instant,
    )

    fun convert(response: ForecastResponseDto): DayData {
        require(response.list.isNotEmpty()) {
            "Forecast response contains no forecast entries."
        }

        val now = clock.now()
        val anchors = computeChronologicalAnchors(now)
        val slots = response.list.mapIndexed { index, item ->
            IndexedSlot(
                index = index,
                dto = item,
                instant = Instant.fromEpochSeconds(item.dt),
            )
        }

        val matchedBySection = mutableMapOf<DaySection, IndexedSlot>()
        val usedSlotIndices = mutableSetOf<Int>()

        // Pass 1: Match anchors that have a forecast slot within +/- 1 hour.
        for (anchor in anchors) {
            val bestInWindow = slots
                .filter { it.index !in usedSlotIndices }
                .map { slot -> slot to (slot.instant - anchor.instant).absoluteValue }
                .filter { (_, delta) -> delta <= WINDOW_RADIUS }
                .minWithOrNull(compareBy<Pair<IndexedSlot, Duration>> { it.second }.thenBy { it.first.index })
                ?.first

            if (bestInWindow != null) {
                matchedBySection[anchor.section] = bestInWindow
                usedSlotIndices.add(bestInWindow.index)
            }
        }

        // Pass 2: Nearest-slot fallback for any anchor without a slot inside +/- 1 hour.
        // Prefers unused slots when available; reuses nearest slot when fewer than 4 slots exist.
        for (anchor in anchors) {
            if (anchor.section in matchedBySection) continue
            val unusedCandidates = slots.filter { it.index !in usedSlotIndices }
            val candidates = unusedCandidates.ifEmpty { slots }
            val nearest = candidates.minWith(
                compareBy<IndexedSlot> { (it.instant - anchor.instant).absoluteValue }
                    .thenBy { it.index }
            )
            matchedBySection[anchor.section] = nearest
            usedSlotIndices.add(nearest.index)
        }

        val sections = anchors.map { anchor ->
            val slot = matchedBySection.getValue(anchor.section).dto
            toDaySectionData(slot, anchor.section)
        }

        val cityName = response.city?.name?.trim()?.takeIf { it.isNotEmpty() } ?: UNKNOWN_CITY
        val country = response.city?.country?.trim().orEmpty()

        return DayData(
            city = CityData(name = cityName, country = country),
            sections = sections,
        )
    }

    private fun computeChronologicalAnchors(now: Instant): List<SectionAnchor> {
        val todayUtc = now.toLocalDateTime(TimeZone.UTC).date
        return SECTION_ANCHOR_HOURS.map { (section, hour) ->
            val todayAnchor = LocalDateTime(todayUtc, LocalTime(hour = hour, minute = 0, second = 0))
                .toInstant(TimeZone.UTC)
            val resolvedAnchor = if (todayAnchor < now) todayAnchor + 1.days else todayAnchor
            SectionAnchor(section = section, instant = resolvedAnchor)
        }.sortedBy { it.instant }
    }

    private fun toDaySectionData(
        slot: ForecastItemDto,
        daySection: DaySection,
    ): DaySectionData {
        val firstWeather = slot.weather.firstOrNull()
        return DaySectionData(
            daySection = daySection,
            temperature = slot.main?.temp ?: 0.0,
            description = firstWeather?.description.orEmpty(),
            windSpeed = slot.wind?.speed ?: 0.0,
            humidity = slot.main?.humidity ?: 0.0,
            icon = resolveWeatherIcon(weatherId = firstWeather?.id, daySection = daySection),
        )
    }

    companion object {
        private const val UNKNOWN_CITY = "Unknown"
        private val WINDOW_RADIUS: Duration = 1.hours

        private val SECTION_ANCHOR_HOURS: List<Pair<DaySection, Int>> = listOf(
            DaySection.NIGHT to 3,
            DaySection.MORNING to 9,
            DaySection.DAY to 15,
            DaySection.EVENING to 21,
        )

        fun resolveWeatherIcon(weatherId: Int?, daySection: DaySection): WeatherIcon {
            if (weatherId == null) return WeatherIcon.SUN
            return when (weatherId) {
                in 200..299 -> WeatherIcon.THUNDERSTORM
                in 300..599 -> WeatherIcon.RAIN
                in 600..699 -> WeatherIcon.SNOW
                in 700..799 -> WeatherIcon.MIST
                800 -> if (daySection == DaySection.NIGHT) WeatherIcon.MOON else WeatherIcon.SUN
                in 801..900 -> WeatherIcon.CLOUD
                else -> WeatherIcon.SUN
            }
        }
    }
}
