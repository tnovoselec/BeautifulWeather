package com.tnovoselec.beautifulweather.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tnovoselec.beautifulweather.domain.FormatUtils
import com.tnovoselec.beautifulweather.domain.model.DaySectionData
import com.tnovoselec.beautifulweather.domain.model.WeatherSettings
import com.tnovoselec.beautifulweather.ui.choreography.SectionChoreography
import com.tnovoselec.beautifulweather.ui.icon.WeatherIconCanvas
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors
import com.tnovoselec.beautifulweather.ui.theme.backgroundColor
import kotlinx.coroutines.delay

/**
 * Single weather time-of-day band matching legacy `item_section.xml` + `DaySectionView.java`.
 *
 * Implements the 3:2 horizontal split, exact color/typography tokens, edge-to-edge insets
 * (top inset on band `0` only; horizontal insets on all bands), and staggered icon/detail
 * choreography with cancellation safety.
 *
 * Satisfies REQ-301, REQ-302, REQ-304, REQ-305, REQ-306, and REQ-403.
 */
@Composable
fun DaySectionBand(
    index: Int,
    sectionData: DaySectionData,
    sectionHeightDp: Dp,
    isSelected: Boolean,
    wasPreviouslySelected: Boolean,
    movingUp: Boolean,
    selectionVersion: Int,
    animateIcons: Boolean,
    onClick: () -> Unit,
    settings: WeatherSettings = WeatherSettings(),
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val sectionHeightPx = with(density) { sectionHeightDp.toPx() }
    val defaultIconHeightPx = with(density) { 150.dp.toPx() }

    var showIcon by remember { mutableStateOf(isSelected) }
    var showDetails by remember { mutableStateOf(isSelected) }
    val iconOffsetY = remember { Animatable(0f) }
    val detailOffsetY = remember { Animatable(0f) }

    LaunchedEffect(selectionVersion) {
        if (selectionVersion == 0) {
            showIcon = isSelected
            showDetails = isSelected
            iconOffsetY.snapTo(0f)
            detailOffsetY.snapTo(0f)
            return@LaunchedEffect
        }

        val iconSlidePx = defaultIconHeightPx.coerceAtLeast(1f)
        val detailSlidePx = sectionHeightPx.coerceAtLeast(1f)

        when {
            isSelected -> {
                showIcon = false
                showDetails = false
                delay(SectionChoreography.ICON_DURATION_MS.toLong())

                iconOffsetY.snapTo(if (movingUp) iconSlidePx else -iconSlidePx)
                showIcon = true
                iconOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = SectionChoreography.ICON_DURATION_MS,
                        easing = LinearOutSlowInEasing,
                    ),
                )

                detailOffsetY.snapTo(detailSlidePx)
                showDetails = true
                detailOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = SectionChoreography.DATA_REVEAL_DURATION_MS,
                        easing = LinearOutSlowInEasing,
                    ),
                )
            }

            wasPreviouslySelected -> {
                if (showIcon) {
                    iconOffsetY.animateTo(
                        targetValue = if (movingUp) -iconSlidePx else iconSlidePx,
                        animationSpec = tween(
                            durationMillis = SectionChoreography.ICON_DURATION_MS,
                            easing = FastOutLinearInEasing,
                        ),
                    )
                    showIcon = false
                    iconOffsetY.snapTo(0f)
                    val remainingDelay =
                        (SectionChoreography.DATA_REVEAL_DELAY_MS - SectionChoreography.ICON_DURATION_MS)
                            .coerceAtLeast(0)
                    delay(remainingDelay.toLong())
                } else {
                    delay(SectionChoreography.DATA_REVEAL_DELAY_MS.toLong())
                }
                showDetails = false
                detailOffsetY.snapTo(0f)
            }

            else -> {
                showIcon = false
                showDetails = false
                iconOffsetY.snapTo(0f)
                detailOffsetY.snapTo(0f)
            }
        }
    }

    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val bandInsetSides = if (index == 0) {
        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
    } else {
        WindowInsetsSides.Horizontal
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(sectionData.daySection.backgroundColor())
            .clipToBounds()
            .semantics { selected = isSelected }
            .testTag("day_section_band_$index")
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .windowInsetsPadding(safeInsets.only(bandInsetSides))
                .height(sectionHeightDp)
                .padding(16.dp),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val compactHeight = maxHeight < 180.dp
                val tempBottomSpacing = if (compactHeight) 8.dp else 24.dp
                val descBottomSpacing = if (compactHeight) 6.dp else 16.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    // Left icon slot (3/5 width)
                    Box(
                        modifier = Modifier
                            .weight(3f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val iconSize = minOf(150.dp, maxWidth, maxHeight).coerceAtLeast(0.dp)
                            if (showIcon && iconSize > 0.dp) {
                                WeatherIconCanvas(
                                    icon = sectionData.icon,
                                    strokeColor = WeatherColors.White,
                                    animate = animateIcons && showIcon,
                                    modifier = Modifier
                                        .size(iconSize)
                                        .graphicsLayer { translationY = iconOffsetY.value }
                                        .testTag("day_section_icon_$index"),
                                )
                            }
                        }
                    }

                    // Right text column (2/5 width)
                    Column(
                        modifier = Modifier
                            .weight(2f)
                            .fillMaxHeight(),
                    ) {
                        Text(
                            text = sectionData.daySection.label,
                            color = WeatherColors.SectionLabelCream,
                            fontSize = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("day_section_label_$index"),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = FormatUtils.formatTemperature(
                                tempCelsius = sectionData.temperature,
                                unit = settings.temperatureUnit,
                            ),
                            color = WeatherColors.White,
                            fontSize = 26.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("day_section_temp_$index"),
                        )
                        Spacer(modifier = Modifier.height(tempBottomSpacing))

                        if (showDetails) {
                            Column(
                                modifier = Modifier
                                    .graphicsLayer { translationY = detailOffsetY.value }
                                    .testTag("day_section_details_$index"),
                            ) {
                                Text(
                                    text = FormatUtils.formatDescription(sectionData.description),
                                    color = WeatherColors.White,
                                    fontSize = 22.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("day_section_description_$index"),
                                )
                                Spacer(modifier = Modifier.height(descBottomSpacing))
                                Text(
                                    text = FormatUtils.formatWind(
                                        speedMetersPerSecond = sectionData.windSpeed,
                                        unit = settings.windSpeedUnit,
                                    ),
                                    color = WeatherColors.White,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("day_section_wind_$index"),
                                )
                                Text(
                                    text = FormatUtils.formatHumidity(sectionData.humidity),
                                    color = WeatherColors.White,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("day_section_humidity_$index"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
