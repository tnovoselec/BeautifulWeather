package com.tnovoselec.beautifulweather.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.tnovoselec.beautifulweather.data.MockForecastRepository
import com.tnovoselec.beautifulweather.domain.FormatUtils
import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import com.tnovoselec.beautifulweather.domain.model.LocationPreference
import com.tnovoselec.beautifulweather.domain.model.RecentCitiesLru
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import com.tnovoselec.beautifulweather.presentation.CitySearchUiState
import com.tnovoselec.beautifulweather.presentation.WeatherUiState
import com.tnovoselec.beautifulweather.ui.icon.WeatherIconCanvas
import com.tnovoselec.beautifulweather.ui.theme.WeatherTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Headless Compose Multiplatform UI tests verifying rendering, choreography selection,
 * loader overlay, permission states, error recovery, and demo mode indicators.
 *
 * Verifies REQ-301, REQ-302, REQ-303, REQ-304, REQ-305, REQ-306, REQ-501, REQ-502,
 * REQ-503, REQ-504, REQ-505, and REQ-506.
 */
@OptIn(ExperimentalTestApi::class)
class WeatherScreenUiTest {

    private val demoDayData = MockForecastRepository().getDemoForecast(cityName = "Zagreb", country = "HR")

    /** Verifies REQ-502: Loading state renders full-screen loader overlay with sun icon and hides on transition to Content. */
    @Test
    fun loadingState_showsLoaderOverlay_andFadesOutOnContent() = runComposeUiTest {
        var state by mutableStateOf<WeatherUiState>(WeatherUiState.Loading)

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = state,
                    onSectionSelected = {},
                    onRefresh = {},
                    onRetry = {},
                    onRequestPermission = {},
                    onEnableDemoMode = {},
                    animateIcons = false,
                )
            }
        }

        onNodeWithTag("weather_loader").assertIsDisplayed()
        onNodeWithTag("loader_sun_icon", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("weather_content").assertDoesNotExist()

        state = WeatherUiState.Content(dayData = demoDayData, selectedIndex = 0)
        waitForIdle()

        onNodeWithTag("weather_loader").assertDoesNotExist()
        onNodeWithTag("weather_content").assertIsDisplayed()
    }

    /** Verifies REQ-301, REQ-306, REQ-505, REQ-506: Content shows 4 chronological bands, city bar, demo badge, and refresh. */
    @Test
    fun contentState_rendersFourBands_cityBar_demoBadge_andRefreshAction() = runComposeUiTest {
        var refreshClicks = 0
        var state by mutableStateOf(
            WeatherUiState.Content(
                dayData = demoDayData,
                selectedIndex = 0,
                isRefreshing = false,
                isDemoMode = true,
            ),
        )

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = state,
                    onSectionSelected = {},
                    onRefresh = { refreshClicks += 1 },
                    onRetry = {},
                    onRequestPermission = {},
                    onEnableDemoMode = {},
                    animateIcons = false,
                )
            }
        }

        demoDayData.sections.forEachIndexed { index, section ->
            onNodeWithTag("day_section_band_$index").assertIsDisplayed()
            onNodeWithTag("day_section_label_$index", useUnmergedTree = true)
                .assertTextEquals(section.daySection.label)
            onNodeWithTag("day_section_temp_$index", useUnmergedTree = true)
                .assertTextEquals(FormatUtils.formatTemperature(section.temperature))
        }

        onNodeWithTag("city_bottom_bar").assertIsDisplayed()
        onNodeWithTag("city_name_text").assertTextEquals("Zagreb")
        onNodeWithTag("demo_badge").assertIsDisplayed()
        onNodeWithTag("refresh_button").assertIsDisplayed().performClick()
        assertEquals(1, refreshClicks)

        state = state.copy(isRefreshing = true)
        waitForIdle()
        onNodeWithTag("refresh_indicator").assertIsDisplayed()
    }

    /** Verifies REQ-303, REQ-304, REQ-305: Tapping each band updates selection and reveals only that band's details and icon. */
    @Test
    fun tappingEachSection_updatesSelectionAndRevealsOnlySelectedDetails() = runComposeUiTest {
        var state by mutableStateOf(
            WeatherUiState.Content(
                dayData = demoDayData,
                selectedIndex = 0,
            ),
        )

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = state,
                    onSectionSelected = { idx -> state = state.copy(selectedIndex = idx) },
                    onRefresh = {},
                    onRetry = {},
                    onRequestPermission = {},
                    onEnableDemoMode = {},
                    animateIcons = false,
                )
            }
        }

        // Initial selection = 0 shows band 0 details & icon immediately.
        onNodeWithTag("day_section_details_0", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("day_section_icon_0", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("day_section_details_1", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("day_section_details_2", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("day_section_details_3", useUnmergedTree = true).assertDoesNotExist()

        // Tap each section in turn and confirm choreography converges to the tapped section.
        for (target in listOf(2, 3, 1, 0)) {
            onNodeWithTag("day_section_band_$target").performClick()
            waitForIdle()

            assertEquals(target, state.selectedIndex)
            val expectedSection = demoDayData.sections[target]
            onNodeWithTag("day_section_details_$target", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithTag("day_section_icon_$target", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithTag("day_section_description_$target", useUnmergedTree = true)
                .assertTextEquals(FormatUtils.formatDescription(expectedSection.description))
            onNodeWithTag("day_section_wind_$target", useUnmergedTree = true)
                .assertTextEquals(FormatUtils.formatWind(expectedSection.windSpeed))
            onNodeWithTag("day_section_humidity_$target", useUnmergedTree = true)
                .assertTextEquals(FormatUtils.formatHumidity(expectedSection.humidity))

            for (other in 0..3) {
                if (other != target) {
                    onNodeWithTag("day_section_details_$other", useUnmergedTree = true).assertDoesNotExist()
                    onNodeWithTag("day_section_icon_$other", useUnmergedTree = true).assertDoesNotExist()
                }
            }
        }
    }

    /** Verifies REQ-305: Rapid re-selection mid-choreography cancels superseded animations and settles cleanly. */
    @Test
    fun rapidReSelection_midAnimation_convergesToLatestBand() = runComposeUiTest {
        mainClock.autoAdvance = false
        var state by mutableStateOf(
            WeatherUiState.Content(
                dayData = demoDayData,
                selectedIndex = 0,
            ),
        )

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = state,
                    onSectionSelected = { idx -> state = state.copy(selectedIndex = idx) },
                    onRefresh = {},
                    onRetry = {},
                    onRequestPermission = {},
                    onEnableDemoMode = {},
                    animateIcons = false,
                )
            }
        }

        mainClock.advanceTimeBy(100L)
        onNodeWithTag("day_section_band_2").performClick()
        mainClock.advanceTimeBy(150L) // Mid-flight before 250ms icon-in or 500ms detail reveal.
        onNodeWithTag("day_section_band_3").performClick()
        mainClock.advanceTimeBy(1_200L) // Let all staggered choreography settle.

        assertEquals(3, state.selectedIndex)
        onNodeWithTag("day_section_details_3", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("day_section_icon_3", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("day_section_details_0", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("day_section_details_1", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("day_section_details_2", useUnmergedTree = true).assertDoesNotExist()
    }

    /** Verifies REQ-503: PermissionRequired renders rationale and triggers Grant, Settings, Retry, and Demo callbacks. */
    @Test
    fun permissionRequiredState_displaysRationaleAndDispatchesActions() = runComposeUiTest {
        var grantClicked = false
        var settingsClicked = false
        var retryClicked = false
        var demoClicked = false
        var state by mutableStateOf<WeatherUiState>(
            WeatherUiState.PermissionRequired(permanentlyDenied = false),
        )

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = state,
                    onSectionSelected = {},
                    onRefresh = {},
                    onRetry = { retryClicked = true },
                    onRequestPermission = { grantClicked = true },
                    onOpenSettings = { settingsClicked = true },
                    onEnableDemoMode = { demoClicked = true },
                    animateIcons = false,
                )
            }
        }

        onNodeWithTag("permission_required_view").assertIsDisplayed()
        onNodeWithTag("permission_rationale_text").assertIsDisplayed()
        onNodeWithText("Grant Location Permission").assertIsDisplayed().performClick()
        assertTrue(grantClicked)

        onNodeWithText("Try Demo Weather").assertIsDisplayed().performClick()
        assertTrue(demoClicked)

        // Permanently denied variant shows Open Settings + Retry + Demo.
        state = WeatherUiState.PermissionRequired(permanentlyDenied = true)
        waitForIdle()

        onNodeWithText("Open Settings").assertIsDisplayed().performClick()
        assertTrue(settingsClicked)
        onNodeWithText("Retry").assertIsDisplayed().performClick()
        assertTrue(retryClicked)
    }

    /** Verifies REQ-504: Error state displays error message and dispatches Retry and Demo callbacks. */
    @Test
    fun errorState_displaysMessageAndDispatchesRetryAndDemo() = runComposeUiTest {
        var retryClicked = false
        var demoClicked = false

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = WeatherUiState.Error(
                        message = "Unable to reach weather service.",
                        canRetry = true,
                    ),
                    onSectionSelected = {},
                    onRefresh = {},
                    onRetry = { retryClicked = true },
                    onRequestPermission = {},
                    onEnableDemoMode = { demoClicked = true },
                    animateIcons = false,
                )
            }
        }

        onNodeWithTag("error_view").assertIsDisplayed()
        onNodeWithTag("error_message_text").assertTextEquals("Unable to reach weather service.")
        onNodeWithText("Retry").assertIsDisplayed().performClick()
        assertTrue(retryClicked)
        onNodeWithText("Try Demo Weather").assertIsDisplayed().performClick()
        assertTrue(demoClicked)
    }

    /** Verifies REQ-401, REQ-402, REQ-403: All 8 WeatherIcon variants draw inside WeatherIconCanvas without crashing. */
    @Test
    fun allEightWeatherIcons_renderAndStepInsideWeatherIconCanvas() = runComposeUiTest {
        mainClock.autoAdvance = false
        var currentIcon by mutableStateOf(WeatherIcon.SUN)

        setContent {
            WeatherTheme {
                WeatherIconCanvas(
                    icon = currentIcon,
                    animate = true,
                    modifier = Modifier
                        .size(150.dp)
                        .testTag("icon_canvas_under_test"),
                )
            }
        }

        WeatherIcon.entries.forEach { icon ->
            currentIcon = icon
            mainClock.advanceTimeBy(160L)
            onNodeWithTag("icon_canvas_under_test").assertIsDisplayed()
        }
    }

    /** Verifies REQ-604, REQ-605, REQ-606: Opening Settings, changing °C->°F and m/s->mph updates previews and forecast bands immediately while preserving selection. */
    @Test
    fun settingsFlow_opensSwitchesUnitsUpdatesForecastImmediately_andPreservesSelection() = runComposeUiTest {
        var state by mutableStateOf(
            WeatherUiState.Content(
                dayData = demoDayData,
                selectedIndex = 1,
                isDemoMode = true,
            ),
        )
        var settings by mutableStateOf(WeatherSettings())

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = state,
                    onSectionSelected = { idx -> state = state.copy(selectedIndex = idx) },
                    onRefresh = {},
                    onRetry = {},
                    onRequestPermission = {},
                    onEnableDemoMode = {},
                    settings = settings,
                    onTemperatureUnitSelected = { settings = settings.copy(temperatureUnit = it) },
                    onWindSpeedUnitSelected = { settings = settings.copy(windSpeedUnit = it) },
                    animateIcons = false,
                )
            }
        }

        // Band 1 (DAY: 24.0°C, 5.5 m/s) starts in Celsius & m/s.
        onNodeWithTag("day_section_temp_1", useUnmergedTree = true).assertTextEquals("24° C")
        onNodeWithTag("day_section_wind_1", useUnmergedTree = true).assertTextEquals("Wind: 6 m/s")

        // Open Settings from the bottom city bar.
        onNodeWithTag("settings_button").assertIsDisplayed().performClick()
        waitForIdle()
        onNodeWithTag("settings_screen").assertIsDisplayed()
        onNodeWithTag("settings_temp_preview").assertTextEquals("20° C")
        onNodeWithTag("settings_wind_preview").assertTextEquals("Wind: 5 m/s")

        // Switch to Fahrenheit and mph.
        onNodeWithTag("unit_temp_fahrenheit").performClick()
        onNodeWithTag("unit_wind_mph").performClick()
        waitForIdle()

        onNodeWithTag("settings_temp_preview").assertTextEquals("68° F")
        onNodeWithTag("settings_wind_preview").assertTextEquals("Wind: 11 mph")

        // Close Settings and confirm band 1 remains selected and displays converted units.
        onNodeWithTag("settings_close_button").performClick()
        waitForIdle()

        onNodeWithTag("settings_screen").assertDoesNotExist()
        assertEquals(1, state.selectedIndex)
        onNodeWithTag("day_section_temp_1", useUnmergedTree = true).assertTextEquals("75° F")
        onNodeWithTag("day_section_wind_1", useUnmergedTree = true).assertTextEquals("Wind: 12 mph")
    }

    /** Verifies REQ-704, REQ-705, REQ-706: Tapping city name opens Location Picker, searches cities, selects a city, and switches back to Current Location. */
    @Test
    fun locationPickerFlow_opensFromCityBar_searchesSelectsCityAndSwitchesBackToCurrentLocation() = runComposeUiTest {
        val parisResult = CitySearchResult(
            name = "Paris",
            state = "Ile-de-France",
            country = "FR",
            coordinates = Coordinates(48.8566, 2.3522),
        )
        var state by mutableStateOf(
            WeatherUiState.Content(
                dayData = demoDayData,
                selectedIndex = 0,
                isDemoMode = false,
            ),
        )
        var settings by mutableStateOf(WeatherSettings())
        var searchState by mutableStateOf(CitySearchUiState())
        var currentLocationSelections = 0

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = state,
                    onSectionSelected = {},
                    onRefresh = {},
                    onRetry = {},
                    onRequestPermission = {},
                    onEnableDemoMode = {},
                    settings = settings,
                    citySearchState = searchState,
                    onCitySearchQueryChanged = { query ->
                        searchState = if (query.trim().equals("Paris", ignoreCase = true)) {
                            CitySearchUiState(
                                query = query,
                                results = listOf(parisResult),
                                hasSearched = true,
                            )
                        } else {
                            CitySearchUiState(query = query)
                        }
                    },
                    onClearCitySearch = { searchState = CitySearchUiState() },
                    onSelectCurrentLocation = {
                        currentLocationSelections += 1
                        settings = settings.copy(locationPreference = LocationPreference.CurrentLocation)
                        state = state.copy(dayData = demoDayData)
                    },
                    onSelectCity = { city ->
                        settings = settings.copy(
                            locationPreference = LocationPreference.CustomCity(
                                name = city.name,
                                state = city.state,
                                country = city.country,
                                coordinates = city.coordinates,
                            ),
                        )
                        state = state.copy(
                            dayData = demoDayData.copy(
                                city = demoDayData.city.copy(name = city.name, country = city.country),
                            ),
                        )
                        searchState = CitySearchUiState()
                    },
                    animateIcons = false,
                )
            }
        }

        // Open Location Picker by tapping the city name in the bottom bar.
        onNodeWithTag("location_picker_button").assertIsDisplayed().performClick()
        waitForIdle()
        onNodeWithTag("location_picker_screen").assertIsDisplayed()
        onNodeWithTag("location_current_active_badge", useUnmergedTree = true).assertIsDisplayed()

        // Search for Paris and select the result.
        onNodeWithTag("location_search_input").performTextInput("Paris")
        waitForIdle()
        onNodeWithTag("city_result_0").assertIsDisplayed().performClick()
        waitForIdle()

        // Overlay dismisses and bottom bar shows Paris.
        onNodeWithTag("location_picker_screen").assertDoesNotExist()
        onNodeWithTag("city_name_text").assertTextEquals("Paris")

        // Re-open Location Picker, verify custom city card is active, and switch back to Current Location.
        onNodeWithTag("location_picker_button").performClick()
        waitForIdle()
        onNodeWithTag("location_active_city_card").assertIsDisplayed()
        onNodeWithTag("location_current_button").performClick()
        waitForIdle()

        onNodeWithTag("location_picker_screen").assertDoesNotExist()
        assertEquals(1, currentLocationSelections)
        onNodeWithTag("city_name_text").assertTextEquals("Zagreb")
    }

    /** Verifies REQ-707: Location Picker displays saved recent cities, promotes on re-select, and supports removing an item. */
    @Test
    fun locationPicker_showsRecentCitiesAllowsReselectAndRemoval() = runComposeUiTest {
        val tokyo = CitySearchResult("Tokyo", null, "JP", Coordinates(35.6762, 139.6503))
        val paris = CitySearchResult("Paris", "Ile-de-France", "FR", Coordinates(48.8566, 2.3522))
        var state by mutableStateOf(
            WeatherUiState.Content(dayData = demoDayData, selectedIndex = 0),
        )
        var settings by mutableStateOf(
            WeatherSettings(recentCities = listOf(tokyo, paris)),
        )

        setContent {
            WeatherTheme {
                WeatherScreen(
                    uiState = state,
                    onSectionSelected = {},
                    onRefresh = {},
                    onRetry = {},
                    onRequestPermission = {},
                    onEnableDemoMode = {},
                    settings = settings,
                    onSelectCity = { city ->
                        settings = settings.copy(
                            locationPreference = LocationPreference.CustomCity(
                                name = city.name,
                                state = city.state,
                                country = city.country,
                                coordinates = city.coordinates,
                            ),
                            recentCities = RecentCitiesLru.record(settings.recentCities, city),
                        )
                        state = state.copy(
                            dayData = demoDayData.copy(
                                city = demoDayData.city.copy(name = city.name, country = city.country),
                            ),
                        )
                    },
                    onRemoveRecentCity = { city ->
                        settings = settings.copy(
                            recentCities = RecentCitiesLru.remove(settings.recentCities, city),
                        )
                    },
                    animateIcons = false,
                )
            }
        }

        // Open Location Picker and confirm Recent Cities card shows Tokyo (0) and Paris (1).
        onNodeWithTag("location_picker_button").performClick()
        waitForIdle()
        onNodeWithTag("recent_cities_card").assertIsDisplayed()
        onNodeWithTag("recent_city_0").assertIsDisplayed()
        onNodeWithTag("recent_city_1").assertIsDisplayed()

        // Tap Paris (index 1) -> closes picker, updates city bar to Paris, and promotes Paris to index 0.
        onNodeWithTag("recent_city_1").performClick()
        waitForIdle()
        onNodeWithTag("location_picker_screen").assertDoesNotExist()
        onNodeWithTag("city_name_text").assertTextEquals("Paris")
        assertEquals(listOf("Paris", "Tokyo"), settings.recentCities.map { it.name })

        // Re-open Location Picker and remove Tokyo (now index 1).
        onNodeWithTag("location_picker_button").performClick()
        waitForIdle()
        onNodeWithTag("recent_city_remove_1").performClick()
        waitForIdle()
        assertEquals(listOf("Paris"), settings.recentCities.map { it.name })
        onNodeWithTag("recent_city_1").assertDoesNotExist()
    }
}
