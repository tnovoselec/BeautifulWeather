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
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.tnovoselec.beautifulweather.data.MockForecastRepository
import com.tnovoselec.beautifulweather.domain.FormatUtils
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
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
}
