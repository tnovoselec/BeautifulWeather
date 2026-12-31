package com.tnovoselec.beautifulweather.ui.components

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // No system back button on iOS; Settings is dismissed via its header Close button.
}
