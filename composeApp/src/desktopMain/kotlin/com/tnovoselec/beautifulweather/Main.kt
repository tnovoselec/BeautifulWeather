package com.tnovoselec.beautifulweather

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.tnovoselec.beautifulweather.di.AppContainer
import com.tnovoselec.beautifulweather.domain.model.CityPreset
import com.tnovoselec.beautifulweather.domain.model.DefaultCityPresets
import com.tnovoselec.beautifulweather.platform.DesktopLocationProvider
import com.tnovoselec.beautifulweather.platform.DesktopSettingsRepository
import com.tnovoselec.beautifulweather.presentation.WeatherUiState
import com.tnovoselec.beautifulweather.ui.BeautifulWeatherApp
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.awt.Dimension
import javax.imageio.ImageIO
import kotlin.time.ExperimentalTime

private val DesktopToolbarBg = Color(0xFF121212)
private val DesktopChipBg = Color(0xFF242424)
private val DesktopActiveChipBg = Color(0xFF3D3D3D)
private val DesktopDividerColor = Color(0xFF2C2C2C)

/**
 * Compose Desktop entry point (`com.tnovoselec.beautifulweather.MainKt`).
 *
 * Launches a resizable window (`420.dp × 840.dp` default) with a compact top utility bar for
 * switching between [DefaultCityPresets.all] and toggling Live vs. Demo mode (REQ-205, REQ-206, REQ-506).
 */
@OptIn(ExperimentalTime::class)
fun main() = application {
    val locationProvider = remember { DesktopLocationProvider() }
    val appContainer = remember {
        AppContainer(
            locationProvider = locationProvider,
            settingsRepository = DesktopSettingsRepository(),
        )
    }
    val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    val viewModel = remember { appContainer.createWeatherViewModel(scope = appScope) }

    var selectedPreset by remember { mutableStateOf(locationProvider.selectedPreset) }

    val windowState = rememberWindowState(width = 420.dp, height = 840.dp)
    val appIcon = remember {
        Thread.currentThread().contextClassLoader
            ?.getResourceAsStream("app_icon.png")
            ?.use { stream -> BitmapPainter(ImageIO.read(stream).toComposeImageBitmap()) }
    }

    Window(
        onCloseRequest = {
            appScope.cancel()
            appContainer.close()
            exitApplication()
        },
        title = "BeautifulWeather",
        icon = appIcon,
        state = windowState,
        resizable = true,
    ) {
        window.minimumSize = Dimension(320, 480)

        val uiState by viewModel.uiState.collectAsState()
        val isDemoActive = (uiState as? WeatherUiState.Content)?.isDemoMode
            ?: !viewModel.isApiKeyConfigured

        BeautifulWeatherApp(
            viewModel = viewModel,
            onRequestLocationPermission = { viewModel.onPermissionResult(granted = true) },
            topOverlay = {
                DesktopUtilityToolbar(
                    presets = DefaultCityPresets.all,
                    selectedPreset = selectedPreset,
                    isDemoMode = isDemoActive,
                    isApiKeyConfigured = viewModel.isApiKeyConfigured,
                    onSelectPreset = { preset ->
                        selectedPreset = preset
                        locationProvider.selectPreset(preset)
                        viewModel.selectCoordinates(
                            coordinates = preset.coordinates,
                            cityLabel = preset.name,
                        )
                    },
                    onSelectLiveMode = {
                        viewModel.disableDemoMode()
                    },
                    onSelectDemoMode = {
                        viewModel.enableDemoMode(cityName = selectedPreset.name)
                    },
                )
            },
        )
    }
}

@Composable
internal fun DesktopUtilityToolbar(
    presets: List<CityPreset>,
    selectedPreset: CityPreset,
    isDemoMode: Boolean,
    isApiKeyConfigured: Boolean,
    onSelectPreset: (CityPreset) -> Unit,
    onSelectLiveMode: () -> Unit,
    onSelectDemoMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var presetMenuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(DesktopToolbarBg)
            .testTag("desktop_utility_toolbar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(DesktopChipBg)
                        .clickable { presetMenuExpanded = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("desktop_city_selector"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${selectedPreset.name}, ${selectedPreset.country} ▾",
                        color = WeatherColors.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                DropdownMenu(
                    expanded = presetMenuExpanded,
                    onDismissRequest = { presetMenuExpanded = false },
                ) {
                    presets.forEach { preset ->
                        val isSelected = preset == selectedPreset
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${preset.name}, ${preset.country}",
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                presetMenuExpanded = false
                                onSelectPreset(preset)
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DesktopChipBg)
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeSegmentButton(
                    label = if (isApiKeyConfigured) "Live" else "Live (No Key)",
                    selected = !isDemoMode && isApiKeyConfigured,
                    enabled = isApiKeyConfigured,
                    onClick = onSelectLiveMode,
                    modifier = Modifier.testTag("desktop_live_mode_button"),
                )
                Spacer(modifier = Modifier.width(2.dp))
                ModeSegmentButton(
                    label = "Demo",
                    selected = isDemoMode,
                    enabled = true,
                    onClick = onSelectDemoMode,
                    modifier = Modifier.testTag("desktop_demo_mode_button"),
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.align(Alignment.BottomCenter),
            thickness = 1.dp,
            color = DesktopDividerColor,
        )
    }
}

@Composable
private fun ModeSegmentButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (selected) DesktopActiveChipBg else Color.Transparent
    val textColor = when {
        selected -> WeatherColors.White
        enabled -> WeatherColors.SectionLabelCream
        else -> Color(0xFF777777)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}
