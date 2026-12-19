package com.tnovoselec.beautifulweather.ui.theme

import androidx.compose.runtime.Composable

/**
 * Platform-specific side effect that updates system status bar icon contrast
 * (`useDarkIcons = true` for dark glyphs on light backgrounds, `false` for light glyphs on dark backgrounds).
 * Satisfies REQ-307.
 */
@Composable
expect fun SystemStatusBarEffect(useDarkIcons: Boolean)
