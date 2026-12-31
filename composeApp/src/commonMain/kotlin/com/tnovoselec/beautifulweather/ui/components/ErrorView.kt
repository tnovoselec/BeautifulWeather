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
 * Full-bleed recoverable error state with human-readable message, Retry, and Demo Weather fallback.
 *
 * Satisfies REQ-504.
 */
@Composable
fun ErrorView(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onEnableDemoMode: () -> Unit,
    animateIcon: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WeatherColors.NightBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag("error_view"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            WeatherIconCanvas(
                icon = WeatherIcon.THUNDERSTORM,
                strokeColor = WeatherColors.White,
                animate = animateIcon,
                modifier = Modifier.size(128.dp),
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Weather Unavailable",
                color = WeatherColors.SectionLabelCream,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = message,
                color = WeatherColors.White.copy(alpha = 0.9f),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("error_message_text"),
            )

            Spacer(modifier = Modifier.height(28.dp))

            if (canRetry) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WeatherColors.MorningBg,
                        contentColor = WeatherColors.CityBarBg,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("retry_button"),
                ) {
                    Text(
                        text = "Retry",
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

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
