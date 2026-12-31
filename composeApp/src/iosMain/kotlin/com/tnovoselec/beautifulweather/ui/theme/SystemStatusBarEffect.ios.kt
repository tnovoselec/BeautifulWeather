package com.tnovoselec.beautifulweather.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect

/**
 * Bridge allowing `MainViewController` on iOS to observe status bar icon contrast changes
 * and update `preferredStatusBarStyle`.
 */
internal object IosStatusBarBridge {
    var onStyleChange: ((Boolean) -> Unit)? = null
}

@Composable
actual fun SystemStatusBarEffect(useDarkIcons: Boolean) {
    SideEffect {
        IosStatusBarBridge.onStyleChange?.invoke(useDarkIcons)
    }
}
