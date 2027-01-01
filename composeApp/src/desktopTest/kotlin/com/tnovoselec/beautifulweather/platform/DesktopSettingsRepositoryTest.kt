package com.tnovoselec.beautifulweather.platform

import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.LocationPreference
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Verifies REQ-602 and REQ-702 on Desktop JVM using an isolated Java Preferences node.
 */
class DesktopSettingsRepositoryTest {

    @Test
    fun desktopSettingsRepository_persistsUnitsAcrossInstances() {
        val nodePath = "com/tnovoselec/beautifulweather/test/${UUID.randomUUID()}"
        val prefs = Preferences.userRoot().node(nodePath)
        try {
            val firstInstance = DesktopSettingsRepository(preferences = prefs)
            assertEquals(WeatherSettings(), firstInstance.settings.value)

            firstInstance.setTemperatureUnit(TemperatureUnit.FAHRENHEIT)
            firstInstance.setWindSpeedUnit(WindSpeedUnit.KILOMETERS_PER_HOUR)

            val reloadedInstance = DesktopSettingsRepository(preferences = prefs)
            assertEquals(
                WeatherSettings(
                    temperatureUnit = TemperatureUnit.FAHRENHEIT,
                    windSpeedUnit = WindSpeedUnit.KILOMETERS_PER_HOUR,
                ),
                reloadedInstance.settings.value,
            )
        } finally {
            runCatching {
                prefs.removeNode()
                prefs.flush()
            }
        }
    }

    @Test
    fun desktopSettingsRepository_persistsCustomCityAndResetsToCurrentLocation() {
        val nodePath = "com/tnovoselec/beautifulweather/test/${UUID.randomUUID()}"
        val prefs = Preferences.userRoot().node(nodePath)
        try {
            val customCity = LocationPreference.CustomCity(
                name = "Tokyo",
                state = "Tokyo",
                country = "JP",
                coordinates = Coordinates(35.6762, 139.6503),
            )
            val first = DesktopSettingsRepository(preferences = prefs)
            first.setLocationPreference(customCity)

            val reloadedCustom = DesktopSettingsRepository(preferences = prefs)
            assertEquals(customCity, reloadedCustom.settings.value.locationPreference)

            reloadedCustom.setLocationPreference(LocationPreference.CurrentLocation)
            val reloadedCurrent = DesktopSettingsRepository(preferences = prefs)
            assertEquals(
                LocationPreference.CurrentLocation,
                reloadedCurrent.settings.value.locationPreference,
            )
        } finally {
            runCatching {
                prefs.removeNode()
                prefs.flush()
            }
        }
    }

    @Test
    fun desktopSettingsRepository_persistsRecentCitiesLruAcrossInstances() {
        val nodePath = "com/tnovoselec/beautifulweather/test/${UUID.randomUUID()}"
        val prefs = Preferences.userRoot().node(nodePath)
        try {
            val cities = listOf("Zagreb", "Paris", "London", "Tokyo", "Sydney", "Rome").mapIndexed { i, name ->
                CitySearchResult(
                    name = name,
                    country = "C$i",
                    coordinates = Coordinates(10.0 + i, 20.0 + i),
                )
            }
            val first = DesktopSettingsRepository(preferences = prefs)
            cities.forEach { first.recordRecentCity(it) }

            val reloaded = DesktopSettingsRepository(preferences = prefs)
            assertEquals(
                listOf("Rome", "Sydney", "Tokyo", "London", "Paris"),
                reloaded.settings.value.recentCities.map { it.name },
            )

            reloaded.removeRecentCity(cities[3]) // Remove Tokyo
            val afterRemoval = DesktopSettingsRepository(preferences = prefs)
            assertEquals(
                listOf("Rome", "Sydney", "London", "Paris"),
                afterRemoval.settings.value.recentCities.map { it.name },
            )
        } finally {
            runCatching {
                prefs.removeNode()
                prefs.flush()
            }
        }
    }
}
