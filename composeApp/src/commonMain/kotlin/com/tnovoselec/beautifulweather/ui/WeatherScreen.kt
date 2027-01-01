package com.tnovoselec.beautifulweather.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.LocationPreference
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import com.tnovoselec.beautifulweather.presentation.CitySearchUiState
import com.tnovoselec.beautifulweather.presentation.WeatherUiState
import com.tnovoselec.beautifulweather.ui.choreography.SectionChoreography
import com.tnovoselec.beautifulweather.ui.components.CityBottomBar
import com.tnovoselec.beautifulweather.ui.components.DaySectionBand
import com.tnovoselec.beautifulweather.ui.components.ErrorView
import com.tnovoselec.beautifulweather.ui.components.LoaderOverlay
import com.tnovoselec.beautifulweather.ui.components.LocationPickerScreen
import com.tnovoselec.beautifulweather.ui.components.PermissionRequiredView
import com.tnovoselec.beautifulweather.ui.components.PlatformBackHandler
import com.tnovoselec.beautifulweather.ui.components.SettingsScreen
import com.tnovoselec.beautifulweather.ui.theme.SystemStatusBarEffect
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors
import com.tnovoselec.beautifulweather.ui.theme.backgroundColor
import com.tnovoselec.beautifulweather.ui.theme.shouldUseDarkStatusBarIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class SelectionTransition(
    val current: Int,
    val previous: Int,
    val version: Int,
) {
    val movingUp: Boolean
        get() = current < previous
}

private class SelectionTracker(initialSelection: Int) {
    private var current: Int = initialSelection
    private var previous: Int = initialSelection
    private var version: Int = 0

    fun advanceTo(newSelection: Int): SelectionTransition {
        if (newSelection != current) {
            previous = current
            current = newSelection
            version += 1
        }
        return SelectionTransition(
            current = current,
            previous = previous,
            version = version,
        )
    }
}

/**
 * Stateless root weather screen rendering all [WeatherUiState] states, dynamic WCAG status-bar
 * contrast, the 4-band choreographed forecast layout, bottom city bar, and animated loader overlay.
 *
 * Satisfies REQ-301..307, REQ-401..409, and REQ-501..506.
 */
@Composable
fun WeatherScreen(
    uiState: WeatherUiState,
    onSectionSelected: (Int) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    onEnableDemoMode: () -> Unit,
    settings: WeatherSettings = WeatherSettings(),
    onTemperatureUnitSelected: (TemperatureUnit) -> Unit = {},
    onWindSpeedUnitSelected: (WindSpeedUnit) -> Unit = {},
    citySearchState: CitySearchUiState = CitySearchUiState(),
    onCitySearchQueryChanged: (String) -> Unit = {},
    onClearCitySearch: () -> Unit = {},
    onSelectCurrentLocation: () -> Unit = {},
    onSelectCity: (CitySearchResult) -> Unit = {},
    onRemoveRecentCity: (CitySearchResult) -> Unit = {},
    animateIcons: Boolean = true,
    topOverlay: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var isSettingsOpen by remember { mutableStateOf(false) }
    var isLocationPickerOpen by remember { mutableStateOf(false) }
    val isAnyOverlayOpen = isSettingsOpen || isLocationPickerOpen

    PlatformBackHandler(enabled = isAnyOverlayOpen) {
        if (isLocationPickerOpen) {
            isLocationPickerOpen = false
            onClearCitySearch()
        } else {
            isSettingsOpen = false
        }
    }

    val topBackgroundColor = if (isAnyOverlayOpen) {
        WeatherColors.NightBg
    } else {
        when (uiState) {
            WeatherUiState.Loading -> WeatherColors.LoaderBg
            is WeatherUiState.Content -> uiState.dayData.sections
                .firstOrNull()
                ?.daySection
                ?.backgroundColor()
                ?: WeatherColors.MorningBg
            is WeatherUiState.PermissionRequired -> WeatherColors.NightBg
            is WeatherUiState.Error -> WeatherColors.NightBg
        }
    }

    SystemStatusBarEffect(useDarkIcons = shouldUseDarkStatusBarIcons(topBackgroundColor))

    Column(modifier = modifier.fillMaxSize()) {
        topOverlay?.invoke()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (uiState) {
                is WeatherUiState.Content -> {
                    ForecastContentScreen(
                        content = uiState,
                        settings = settings,
                        onSectionSelected = onSectionSelected,
                        onRefresh = onRefresh,
                        onOpenUnitsSettings = {
                            isLocationPickerOpen = false
                            isSettingsOpen = true
                        },
                        onOpenLocationPicker = {
                            isSettingsOpen = false
                            isLocationPickerOpen = true
                        },
                        animateIcons = animateIcons && !isAnyOverlayOpen,
                    )
                }

                is WeatherUiState.PermissionRequired -> {
                    PermissionRequiredView(
                        permanentlyDenied = uiState.permanentlyDenied,
                        onRequestPermission = onRequestPermission,
                        onRetry = onRetry,
                        onOpenSettings = onOpenSettings,
                        onEnableDemoMode = onEnableDemoMode,
                        onChooseCity = {
                            isSettingsOpen = false
                            isLocationPickerOpen = true
                        },
                        animateIcon = animateIcons && !isAnyOverlayOpen,
                    )
                }

                is WeatherUiState.Error -> {
                    ErrorView(
                        message = uiState.message,
                        canRetry = uiState.canRetry,
                        onRetry = onRetry,
                        onEnableDemoMode = onEnableDemoMode,
                        animateIcon = animateIcons && !isAnyOverlayOpen,
                    )
                }

                WeatherUiState.Loading -> {
                    // Rendered by the AnimatedVisibility LoaderOverlay below so Loading -> Content fades out smoothly.
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = uiState is WeatherUiState.Loading,
                enter = fadeIn(animationSpec = tween(durationMillis = 150)),
                exit = fadeOut(
                    animationSpec = tween(
                        durationMillis = 350,
                        easing = LinearOutSlowInEasing,
                    ),
                ),
            ) {
                LoaderOverlay(animate = animateIcons && !isAnyOverlayOpen)
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isSettingsOpen,
                enter = fadeIn(animationSpec = tween(durationMillis = 200)) +
                    slideInVertically(
                        animationSpec = tween(durationMillis = 240, easing = LinearOutSlowInEasing),
                        initialOffsetY = { it / 10 },
                    ),
                exit = fadeOut(animationSpec = tween(durationMillis = 180)) +
                    slideOutVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        targetOffsetY = { it / 10 },
                    ),
            ) {
                SettingsScreen(
                    settings = settings,
                    onTemperatureUnitSelected = onTemperatureUnitSelected,
                    onWindSpeedUnitSelected = onWindSpeedUnitSelected,
                    onClose = { isSettingsOpen = false },
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isLocationPickerOpen,
                enter = fadeIn(animationSpec = tween(durationMillis = 200)) +
                    slideInVertically(
                        animationSpec = tween(durationMillis = 240, easing = LinearOutSlowInEasing),
                        initialOffsetY = { it / 10 },
                    ),
                exit = fadeOut(animationSpec = tween(durationMillis = 180)) +
                    slideOutVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        targetOffsetY = { it / 10 },
                    ),
            ) {
                LocationPickerScreen(
                    locationPreference = settings.locationPreference,
                    searchState = citySearchState,
                    onQueryChanged = onCitySearchQueryChanged,
                    onClearQuery = onClearCitySearch,
                    onSelectCurrentLocation = {
                        isLocationPickerOpen = false
                        onSelectCurrentLocation()
                    },
                    onSelectCity = { city ->
                        isLocationPickerOpen = false
                        onSelectCity(city)
                    },
                    onClose = {
                        isLocationPickerOpen = false
                        onClearCitySearch()
                    },
                    recentCities = settings.recentCities,
                    onRemoveRecentCity = onRemoveRecentCity,
                )
            }
        }
    }
}

@Composable
private fun ForecastContentScreen(
    content: WeatherUiState.Content,
    settings: WeatherSettings,
    onSectionSelected: (Int) -> Unit,
    onRefresh: () -> Unit,
    onOpenUnitsSettings: () -> Unit,
    onOpenLocationPicker: () -> Unit,
    animateIcons: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("weather_content"),
    ) {
        ForecastBandsContainer(
            content = content,
            settings = settings,
            onSectionSelected = onSectionSelected,
            animateIcons = animateIcons,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )

        CityBottomBar(
            cityName = content.dayData.city.name,
            isRefreshing = content.isRefreshing,
            isDemoMode = content.isDemoMode,
            onRefresh = onRefresh,
            onOpenSettings = onOpenUnitsSettings,
            onOpenLocationPicker = onOpenLocationPicker,
            isCustomLocation = settings.locationPreference is LocationPreference.CustomCity,
        )
    }
}

@Composable
private fun ForecastBandsContainer(
    content: WeatherUiState.Content,
    settings: WeatherSettings,
    onSectionSelected: (Int) -> Unit,
    animateIcons: Boolean,
    modifier: Modifier = Modifier,
) {
    val sections = content.dayData.sections
    if (sections.isEmpty()) {
        Box(modifier = modifier)
        return
    }

    val safeSelectedIndex = content.selectedIndex.coerceIn(0, sections.lastIndex)
    val tracker = remember { SelectionTracker(safeSelectedIndex) }
    val transition = remember(safeSelectedIndex) { tracker.advanceTo(safeSelectedIndex) }

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .testTag("forecast_bands_container"),
    ) {
        val density = LocalDensity.current
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val topInsetPx = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .getTop(density)
            .toFloat()
            .coerceIn(0f, containerHeightPx.coerceAtLeast(0f))
        val sectionHeightPx = SectionChoreography.sectionHeight(containerHeightPx, topInsetPx)
        val sectionHeightDp = with(density) { sectionHeightPx.toDp() }

        val bandOffsets = remember(sections.size) {
            List(sections.size) { index ->
                Animatable(
                    SectionChoreography.bandTopY(
                        index = index,
                        selectedIndex = safeSelectedIndex,
                        containerHeightPx = containerHeightPx,
                        topInsetPx = topInsetPx,
                    ),
                )
            }
        }
        var lastMeasuredHeightPx by remember { mutableStateOf(containerHeightPx) }
        var lastMeasuredTopInsetPx by remember { mutableStateOf(topInsetPx) }

        LaunchedEffect(safeSelectedIndex, containerHeightPx, topInsetPx) {
            if (containerHeightPx <= 0f) return@LaunchedEffect
            val isGeometryChange =
                containerHeightPx != lastMeasuredHeightPx || topInsetPx != lastMeasuredTopInsetPx
            lastMeasuredHeightPx = containerHeightPx
            lastMeasuredTopInsetPx = topInsetPx

            if (isGeometryChange) {
                sections.indices.forEach { index ->
                    val targetY = SectionChoreography.bandTopY(
                        index = index,
                        selectedIndex = safeSelectedIndex,
                        containerHeightPx = containerHeightPx,
                        topInsetPx = topInsetPx,
                    )
                    bandOffsets[index].snapTo(targetY)
                }
            } else {
                sections.indices.forEach { index ->
                    val targetY = SectionChoreography.bandTopY(
                        index = index,
                        selectedIndex = safeSelectedIndex,
                        containerHeightPx = containerHeightPx,
                        topInsetPx = topInsetPx,
                    )
                    if (bandOffsets[index].value != targetY) {
                        launch {
                            bandOffsets[index].animateTo(
                                targetValue = targetY,
                                animationSpec = tween(
                                    durationMillis = SectionChoreography.SHIFT_DURATION_MS,
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                        }
                    }
                }
            }
        }

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                sections.forEachIndexed { index, sectionData ->
                    val isSelected = index == safeSelectedIndex
                    val wasPreviouslySelected =
                        transition.version > 0 && index == transition.previous && !isSelected

                    DaySectionBand(
                        index = index,
                        sectionData = sectionData,
                        sectionHeightDp = sectionHeightDp,
                        isSelected = isSelected,
                        wasPreviouslySelected = wasPreviouslySelected,
                        movingUp = transition.movingUp,
                        selectionVersion = transition.version,
                        animateIcons = animateIcons,
                        onClick = { onSectionSelected(index) },
                        settings = settings,
                    )
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val heightFloat = height.toFloat()

            val geometryMatches =
                lastMeasuredHeightPx == heightFloat &&
                    lastMeasuredTopInsetPx == topInsetPx &&
                    heightFloat > 0f
            val positions = IntArray(measurables.size) { idx ->
                val rawY = if (geometryMatches) {
                    bandOffsets[idx].value
                } else {
                    SectionChoreography.bandTopY(
                        index = idx,
                        selectedIndex = safeSelectedIndex,
                        containerHeightPx = heightFloat,
                        topInsetPx = topInsetPx,
                    )
                }
                rawY.roundToInt().coerceIn(0, height)
            }

            val placeables = measurables.mapIndexed { idx, measurable ->
                val topY = positions[idx]
                val bottomY = if (idx < positions.lastIndex) positions[idx + 1] else height
                val bandVisibleHeight = (bottomY - topY).coerceAtLeast(0)
                measurable.measure(
                    Constraints.fixed(
                        width = width.coerceAtLeast(0),
                        height = bandVisibleHeight,
                    ),
                )
            }

            layout(width, height) {
                placeables.forEachIndexed { idx, placeable ->
                    placeable.placeRelative(x = 0, y = positions[idx], zIndex = idx.toFloat())
                }
            }
        }
    }
}
