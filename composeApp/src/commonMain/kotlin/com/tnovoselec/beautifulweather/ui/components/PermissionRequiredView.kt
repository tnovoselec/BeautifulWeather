package com.tnovoselec.beautifulweather.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tnovoselec.beautifulweather.domain.model.WeatherIcon
import com.tnovoselec.beautifulweather.ui.icon.WeatherIconCanvas
import com.tnovoselec.beautifulweather.ui.theme.WeatherColors

/**
 * Full-bleed permission rationale and recovery state replacing the legacy toast + infinite loader.
 *
 * Satisfies REQ-503.
 */
@Composable
fun PermissionRequiredView(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    onEnableDemoMode: () -> Unit,
    onChooseCity: (() -> Unit)? = null,
    animateIcon: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WeatherColors.NightBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag("permission_required_view"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            WeatherIconCanvas(
                icon = WeatherIcon.CLOUD,
                strokeColor = WeatherColors.White,
                animate = animateIcon,
                modifier = Modifier.size(128.dp),
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Location Permission Required",
                color = WeatherColors.SectionLabelCream,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(12.dp))

            val rationale = if (permanentlyDenied) {
                "Location access is disabled in system settings. Enable location permission in Settings to load your local forecast, or explore demo weather."
            } else {
                "BeautifulWeather needs your location to fetch the local morning, day, evening, and night forecast."
            }

            Text(
                text = rationale,
                color = WeatherColors.White.copy(alpha = 0.9f),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("permission_rationale_text"),
            )

            Spacer(modifier = Modifier.height(28.dp))

            if (!permanentlyDenied) {
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WeatherColors.MorningBg,
                        contentColor = WeatherColors.CityBarBg,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_permission_button"),
                ) {
                    Text(
                        text = "Grant Location Permission",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                if (onOpenSettings != null) {
                    Button(
                        onClick = onOpenSettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WeatherColors.MorningBg,
                            contentColor = WeatherColors.CityBarBg,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_settings_button"),
                    ) {
                        Text(
                            text = "Open Settings",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                OutlinedButton(
                    onClick = onRetry,
                    border = BorderStroke(1.dp, WeatherColors.White.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = WeatherColors.White,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("permission_retry_button"),
                ) {
                    Text(text = "Retry")
                }
            }

            if (onChooseCity != null) {
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onChooseCity,
                    border = BorderStroke(1.dp, WeatherColors.White.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = WeatherColors.White,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("permission_search_city_button"),
                ) {
                    Text(text = "Search for a City")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onEnableDemoMode,
                border = BorderStroke(1.dp, WeatherColors.SectionLabelCream.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = WeatherColors.SectionLabelCream,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("demo_mode_button"),
            ) {
                Text(text = "Try Demo Weather")
            }
        }
    }
}
