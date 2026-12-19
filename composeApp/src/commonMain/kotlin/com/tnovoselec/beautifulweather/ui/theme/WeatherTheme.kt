package com.tnovoselec.beautifulweather.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val WeatherColorScheme = darkColorScheme(
    primary = WeatherColors.MorningBg,
    onPrimary = WeatherColors.CityBarBg,
    secondary = WeatherColors.DayBg,
    onSecondary = WeatherColors.CityBarBg,
    tertiary = WeatherColors.EveningBg,
    onTertiary = WeatherColors.White,
    background = WeatherColors.NightBg,
    onBackground = WeatherColors.White,
    surface = WeatherColors.NightBg,
    onSurface = WeatherColors.White,
)

@Composable
fun WeatherTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = WeatherColorScheme,
        typography = Typography(),
        content = content,
    )
}
