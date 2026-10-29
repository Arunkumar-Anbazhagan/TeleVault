package com.televault.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.televault.core.ui.theme.TeleVaultTheme as CoreTeleVaultTheme

/**
 * App-level theme wrapper delegating to the central Cinematic Dark design system in :core:ui.
 */
@Composable
fun TeleVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    CoreTeleVaultTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        content = content
    )
}
