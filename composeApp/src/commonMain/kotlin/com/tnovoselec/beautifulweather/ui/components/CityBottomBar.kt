package com.tnovoselec.beautifulweather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-width `#000000` bottom city bar with `#FFFFFF` city name, `20.dp` base padding,
 * horizontal + bottom system-bar insets, optional subtle `"DEMO"` badge, and refresh action.
 *
 * Satisfies REQ-301, REQ-306, REQ-505, and REQ-506.
 */
@Composable
fun CityBottomBar(
    cityName: String,
    isRefreshing: Boolean,
    isDemoMode: Boolean,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(WeatherColors.CityBarBg)
            .windowInsetsPadding(
                safeInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
            .padding(20.dp)
            .testTag("city_bottom_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = cityName,
                color = WeatherColors.White,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .testTag("city_name_text"),
            )

            if (isDemoMode) {
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("demo_badge"),
                ) {
                    Text(
                        text = "DEMO",
                        color = WeatherColors.White.copy(alpha = 0.9f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onOpenSettings)
                    .semantics { contentDescription = "Open settings" }
                    .padding(4.dp)
                    .testTag("settings_button"),
                contentAlignment = Alignment.Center,
            ) {
                SettingsIconGlyph(
                    color = WeatherColors.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
            }

            if (isRefreshing) {
                CircularProgressIndicator(
                    color = WeatherColors.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .size(20.dp)
                        .testTag("refresh_indicator"),
                )
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onRefresh)
                        .semantics { contentDescription = "Refresh forecast" }
                        .padding(4.dp)
                        .testTag("refresh_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    RefreshIconGlyph(
                        color = WeatherColors.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsIconGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.11f
        val center = Offset(size.width / 2f, size.height / 2f)
        val innerRadius = size.minDimension * 0.18f
        val outerRadius = size.minDimension * 0.34f
        val toothOuter = size.minDimension * 0.45f

        drawCircle(
            color = color,
            radius = innerRadius,
            center = center,
            style = Stroke(width = strokeWidth),
        )
        drawCircle(
            color = color,
            radius = outerRadius,
            center = center,
            style = Stroke(width = strokeWidth),
        )

        for (i in 0 until 8) {
            val angleRad = (i * 45.0) * PI / 180.0
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()
            drawLine(
                color = color,
                start = Offset(center.x + cosA * outerRadius, center.y + sinA * outerRadius),
                end = Offset(center.x + cosA * toothOuter, center.y + sinA * toothOuter),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun RefreshIconGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.12f
        val inset = strokeWidth * 1.4f
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)

        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 295f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )

        // Small arrowhead at top-right end of arc
        val tipX = size.width - inset * 1.15f
        val tipY = inset + arcSize.height * 0.22f
        val arm = size.minDimension * 0.22f
        drawLine(
            color = color,
            start = Offset(tipX, tipY),
            end = Offset(tipX, tipY - arm),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(tipX, tipY),
            end = Offset(tipX - arm, tipY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}
