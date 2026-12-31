package com.tnovoselec.beautifulweather.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import com.tnovoselec.beautifulweather.ui.icon.WeatherIconCanvas
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors

/**
 * Full-screen warm dawn-to-dusk gradient loading overlay matching the four day bands and app icon,
 * featuring the centered `300.dp` animated white sun icon.
 * Consumes pointer events so forecast bands beneath cannot be tapped while loading.
 *
 * Satisfies REQ-502.
 */
@Composable
fun LoaderOverlay(
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(WeatherColors.LoaderGradientStops))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {},
            )
            .testTag("weather_loader"),
        contentAlignment = Alignment.Center,
    ) {
        val iconSize = minOf(300.dp, maxWidth * 0.85f, maxHeight * 0.85f).coerceAtLeast(0.dp)
        if (iconSize > 0.dp) {
            WeatherIconCanvas(
                icon = WeatherIcon.SUN,
                strokeColor = WeatherColors.White,
                animate = animate,
                modifier = Modifier
                    .size(iconSize)
                    .testTag("loader_sun_icon"),
            )
        }
    }
}
