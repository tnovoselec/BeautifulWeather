package com.tnovoselec.beautifulweather.platform

import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Verifies REQ-602 on Desktop JVM using an isolated Java Preferences node.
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
}
