package com.tnovoselec.beautifulweather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tnovoselec.beautifulweather.domain.FormatUtils
import com.tnovoselec.beautifulweather.domain.model.TemperatureUnit
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.domain.model.WindSpeedUnit
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors

private val SettingsBottomBg = Color(0xFF473134)
private val SettingsCardBg = Color.White.copy(alpha = 0.09f)
private val SettingsCardBorder = Color.White.copy(alpha = 0.14f)
private val SettingsSegmentTrackBg = Color.Black.copy(alpha = 0.24f)
private val SettingsSelectedContentColor = Color(0xFF2B1D1E)

/**
 * Minimalist Settings overlay matching BeautifulWeather's warm dusk palette, letting users
 * switch Temperature (`°C` / `°F`) and Wind Speed (`m/s` / `km/h` / `mph`) units with
 * immediate live previews and zero network reloads.
 *
 * Satisfies REQ-605 and REQ-606.
 */
@Composable
fun SettingsScreen(
    settings: WeatherSettings,
    onTemperatureUnitSelected: (TemperatureUnit) -> Unit,
    onWindSpeedUnitSelected: (WindSpeedUnit) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(WeatherColors.NightBg, SettingsBottomBg),
                ),
            )
            // Consume unhandled touches so underlying forecast bands cannot be tapped while Settings is open,
            // without merging child accessibility semantics.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .windowInsetsPadding(safeInsets)
            .testTag("settings_screen"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Settings",
                    color = WeatherColors.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("settings_title"),
                )

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SettingsCardBg)
                        .border(1.dp, SettingsCardBorder, RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onClose)
                        .semantics { contentDescription = "Close settings" }
                        .testTag("settings_close_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    CloseIconGlyph(
                        color = WeatherColors.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Temperature Unit Section
            SettingsUnitCard(
                title = "TEMPERATURE",
                previewText = FormatUtils.formatTemperature(
                    tempCelsius = 20.0,
                    unit = settings.temperatureUnit,
                ),
                previewTag = "settings_temp_preview",
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SettingsSegmentTrackBg)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    UnitSegmentOption(
                        label = "°C",
                        subtitle = "Celsius",
                        isSelected = settings.temperatureUnit == TemperatureUnit.CELSIUS,
                        testTag = "unit_temp_celsius",
                        onClick = { onTemperatureUnitSelected(TemperatureUnit.CELSIUS) },
                        modifier = Modifier.weight(1f),
                    )
                    UnitSegmentOption(
                        label = "°F",
                        subtitle = "Fahrenheit",
                        isSelected = settings.temperatureUnit == TemperatureUnit.FAHRENHEIT,
                        testTag = "unit_temp_fahrenheit",
                        onClick = { onTemperatureUnitSelected(TemperatureUnit.FAHRENHEIT) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Wind Speed Unit Section
            SettingsUnitCard(
                title = "WIND SPEED",
                previewText = FormatUtils.formatWind(
                    speedMetersPerSecond = 5.0,
                    unit = settings.windSpeedUnit,
                ),
                previewTag = "settings_wind_preview",
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SettingsSegmentTrackBg)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    UnitSegmentOption(
                        label = "m/s",
                        subtitle = null,
                        isSelected = settings.windSpeedUnit == WindSpeedUnit.METERS_PER_SECOND,
                        testTag = "unit_wind_mps",
                        onClick = { onWindSpeedUnitSelected(WindSpeedUnit.METERS_PER_SECOND) },
                        modifier = Modifier.weight(1f),
                    )
                    UnitSegmentOption(
                        label = "km/h",
                        subtitle = null,
                        isSelected = settings.windSpeedUnit == WindSpeedUnit.KILOMETERS_PER_HOUR,
                        testTag = "unit_wind_kmh",
                        onClick = { onWindSpeedUnitSelected(WindSpeedUnit.KILOMETERS_PER_HOUR) },
                        modifier = Modifier.weight(1f),
                    )
                    UnitSegmentOption(
                        label = "mph",
                        subtitle = null,
                        isSelected = settings.windSpeedUnit == WindSpeedUnit.MILES_PER_HOUR,
                        testTag = "unit_wind_mph",
                        onClick = { onWindSpeedUnitSelected(WindSpeedUnit.MILES_PER_HOUR) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Unit changes apply immediately across all forecast sections.",
                color = WeatherColors.White.copy(alpha = 0.65f),
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun SettingsUnitCard(
    title: String,
    previewText: String,
    previewTag: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SettingsCardBg)
            .border(1.dp, SettingsCardBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                color = WeatherColors.SectionLabelCream,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            )
            Text(
                text = previewText,
                color = WeatherColors.White.copy(alpha = 0.88f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.testTag(previewTag),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        content()
    }
}

@Composable
private fun UnitSegmentOption(
    label: String,
    subtitle: String?,
    isSelected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backgroundColor = if (isSelected) WeatherColors.MorningBg else Color.Transparent
    val primaryTextColor = if (isSelected) SettingsSelectedContentColor else WeatherColors.White
    val subtitleTextColor = if (isSelected) {
        SettingsSelectedContentColor.copy(alpha = 0.78f)
    } else {
        WeatherColors.White.copy(alpha = 0.65f)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(backgroundColor)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = isSelected }
            .testTag(testTag)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            color = primaryTextColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = subtitleTextColor,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CloseIconGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.14f
        val inset = stroke
        drawLine(
            color = color,
            start = Offset(inset, inset),
            end = Offset(size.width - inset, size.height - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width - inset, inset),
            end = Offset(inset, size.height - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
