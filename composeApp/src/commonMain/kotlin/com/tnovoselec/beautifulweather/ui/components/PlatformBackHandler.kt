package com.tnovoselec.beautifulweather.ui.components

import androidx.compose.runtime.Composable

/**
 * Platform-aware system Back handler (active on Android; no-op on iOS/Desktop).
 * Satisfies REQ-606.
 */
@Composable
expect fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
)
