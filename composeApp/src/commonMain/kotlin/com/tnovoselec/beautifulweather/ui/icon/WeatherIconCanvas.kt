package com.tnovoselec.beautifulweather.ui.icon

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon

private const val MAX_FRAME_DT_SECONDS: Float = 0.05f
private const val NANOS_PER_SECOND: Float = 1_000_000_000f

/**
 * Exhaustive Compose Multiplatform Canvas renderer for all 8 [WeatherIcon] variants.
 *
 * Drives deterministic delta-time progression via `withFrameNanos` ONLY while [animate] is `true`,
 * pausing completely when hidden/collapsed and guarding cleanly against zero-sized bounds.
 *
 * Satisfies REQ-401, REQ-402, REQ-403, and REQ-404..409.
 */
@Composable
fun WeatherIconCanvas(
    icon: WeatherIcon,
    strokeColor: Color = Color.White,
    backgroundColor: Color = Color.Transparent,
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var iconState by remember(icon) { mutableStateOf(WeatherIconState.initialFor(icon)) }

    LaunchedEffect(icon, animate) {
        if (!animate) return@LaunchedEffect
        var lastFrameNanos = withFrameNanos { it }
        while (true) {
            val frameNanos = withFrameNanos { it }
            val rawDt = (frameNanos - lastFrameNanos) / NANOS_PER_SECOND
            lastFrameNanos = frameNanos
            val clampedDt = rawDt.coerceIn(0f, MAX_FRAME_DT_SECONDS)
            if (clampedDt > 0f) {
                iconState = iconState.advance(clampedDt)
            }
        }
    }

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        if (backgroundColor != Color.Transparent) {
            drawRect(color = backgroundColor)
        }
        drawWeatherIcon(
            icon = icon,
            state = iconState,
            strokeColor = strokeColor,
        )
    }
}

internal fun DrawScope.drawWeatherIcon(
    icon: WeatherIcon,
    state: WeatherIconState,
    strokeColor: Color,
) {
    if (size.width <= 0f || size.height <= 0f) return
    when (icon) {
        WeatherIcon.SUN -> drawSun(
            state = state as? WeatherIconState.Sun ?: WeatherIconState.Sun(),
            strokeColor = strokeColor,
        )
        WeatherIcon.MOON -> drawMoon(
            state = state as? WeatherIconState.Moon ?: WeatherIconState.Moon(),
            strokeColor = strokeColor,
        )
        WeatherIcon.CLOUD -> drawCloud(
            state = state as? WeatherIconState.Cloud ?: WeatherIconState.Cloud(),
            strokeColor = strokeColor,
        )
        WeatherIcon.RAIN -> drawRain(
            state = state as? WeatherIconState.Rain ?: WeatherIconState.Rain(),
            strokeColor = strokeColor,
        )
        WeatherIcon.THUNDERSTORM -> drawThunder(
            state = state as? WeatherIconState.Thunder ?: WeatherIconState.Thunder(),
            strokeColor = strokeColor,
        )
        WeatherIcon.SNOW -> drawSnow(
            state = state as? WeatherIconState.Snow ?: WeatherIconState.Snow(),
            strokeColor = strokeColor,
        )
        WeatherIcon.MIST -> drawMist(
            state = state as? WeatherIconState.Mist ?: WeatherIconState.Mist(),
            strokeColor = strokeColor,
        )
        WeatherIcon.WIND -> drawWind(
            state = state as? WeatherIconState.Wind ?: WeatherIconState.Wind(),
            strokeColor = strokeColor,
        )
    }
}
