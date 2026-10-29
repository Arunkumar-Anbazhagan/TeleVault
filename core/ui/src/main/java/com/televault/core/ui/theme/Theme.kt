package com.televault.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Composable
fun TeleVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Opt-in so it doesn't override the cinematic dark palette
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val semanticColors = if (darkTheme) {
        TeleVaultSemanticColors()
    } else {
        TeleVaultSemanticColors(
            success = Color(0xFF2E7D32),
            onSuccess = Color.White,
            successContainer = Color(0xFFA5D6A7),
            warning = Color(0xFFF57F17),
            onWarning = Color.White,
            warningContainer = Color(0xFFFFE082),
            error = Color(0xFFD32F2F),
            onError = Color.White,
            errorContainer = Color(0xFFFFCDD2),
            info = Color(0xFF0288D1),
            onInfo = Color.White,
            infoContainer = Color(0xFFB3E5FC),
            borderGlow = Color(0x336200EE),
            borderSubtle = Color(0xFFE0E0E0),
            surfaceHigh = Color(0xFFF0F0F5)
        )
    }

    CompositionLocalProvider(
        LocalTeleVaultSemanticColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = TeleVaultShapes,
            typography = TeleVaultTypography,
            content = content
        )
    }
}

/**
 * Accessor for TeleVault custom semantic tokens (success, warning, info, glow, etc.)
 */
val MaterialTheme.semanticColors: TeleVaultSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalTeleVaultSemanticColors.current
