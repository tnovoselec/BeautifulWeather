package com.tnovoselec.beautifulweather.platform

import com.tnovoselec.beautifulweather.domain.LocationResult
import com.tnovoselec.beautifulweather.domain.model.CityPreset
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.DefaultCityPresets
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Unit tests for [DesktopLocationProvider] verifying default coordinates, city preset switching,
 * and permission-free immediate coordinate resolution.
 *
 * Verifies REQ-201 and REQ-205.
 */
class DesktopLocationProviderTest {

    /** Verifies REQ-201, REQ-205: Defaults to DefaultCityPresets.default (Zagreb) with immediate Success. */
    @Test
    fun defaultPreset_returnsZagrebCoordinatesImmediately() = runTest {
        val provider = DesktopLocationProvider()

        assertEquals(DefaultCityPresets.default, provider.selectedPreset)
        assertEquals("Zagreb", provider.selectedPreset.name)

        val result = provider.getCurrentLocation()
        val success = assertIs<LocationResult.Success>(result)
        assertEquals(DefaultCityPresets.zagreb.coordinates, success.coordinates)
    }

    /** Verifies REQ-205: Custom initialPreset is honored on first location query. */
    @Test
    fun customInitialPreset_returnsInitialPresetCoordinates() = runTest {
        val provider = DesktopLocationProvider(initialPreset = DefaultCityPresets.tokyo)

        assertEquals(DefaultCityPresets.tokyo, provider.selectedPreset)

        val result = provider.getCurrentLocation()
        val success = assertIs<LocationResult.Success>(result)
        assertEquals(DefaultCityPresets.tokyo.coordinates, success.coordinates)
    }

    /** Verifies REQ-205: selectPreset switches active coordinates across all available city presets. */
    @Test
    fun selectPreset_updatesCoordinatesForEveryAvailablePreset() = runTest {
        val provider = DesktopLocationProvider()
        assertTrue(provider.availablePresets.size >= 4)

        for (preset in DefaultCityPresets.all) {
            provider.selectPreset(preset)
            assertEquals(preset, provider.selectedPreset)

            val result = provider.getCurrentLocation()
            val success = assertIs<LocationResult.Success>(result)
            assertEquals(preset.coordinates, success.coordinates)
            assertTrue(success.coordinates.latitude in -90.0..90.0)
            assertTrue(success.coordinates.longitude in -180.0..180.0)
        }
    }

    /** Verifies REQ-205: Updating selectedPreset directly updates subsequent getCurrentLocation calls. */
    @Test
    fun directSelectedPresetAssignment_updatesReturnedCoordinates() = runTest {
        val provider = DesktopLocationProvider()
        val customPreset = CityPreset(
            name = "Reykjavik",
            country = "IS",
            coordinates = Coordinates(latitude = 64.1466, longitude = -21.9426),
        )

        provider.selectedPreset = customPreset

        val result = provider.getCurrentLocation()
        val success = assertIs<LocationResult.Success>(result)
        assertEquals(customPreset.coordinates, success.coordinates)
    }
}
