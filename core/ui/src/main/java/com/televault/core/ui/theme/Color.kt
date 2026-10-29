package com.televault.core.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ==========================================
// CINEMATIC DARK TOKENS (Netflix-meets-Apple-TV)
// ==========================================

// Primary Brand: Deep Electric Violet & Neon Accents
val VioletPrimary = Color(0xFF7C4DFF)
val VioletPrimaryLight = Color(0xFF9E75FF)
val VioletPrimaryContainer = Color(0xFF281454)
val VioletOnPrimaryContainer = Color(0xFFEADBFF)

val CyanSecondary = Color(0xFF00E5FF)
val CyanAccent = CyanSecondary
val CyanSecondaryContainer = Color(0xFF004D56)
val CyanOnSecondaryContainer = Color(0xFF80F4FF)

val AmberTertiary = Color(0xFFFF9100)
val AmberTertiaryContainer = Color(0xFF522800)
val AmberOnTertiaryContainer = Color(0xFFFFDBC2)

// Obsidian & Midnight Surfaces
val ObsidianBlack = Color(0xFF0A0A0F)
val ObsidianSurfaceLowest = Color(0xFF0D0D14)
val ObsidianSurface = Color(0xFF12121D)
val ObsidianSurfaceElevated = Color(0xFF181826)
val ObsidianSurfaceHigh = Color(0xFF222234)
val ObsidianSurfaceHighest = Color(0xFF2D2D44)

val SurfaceCard = ObsidianSurface
val SurfaceElevated = ObsidianSurfaceElevated

// Text & Content on Dark
val OnDarkPure = Color(0xFFFFFFFF)
val OnDarkPrimary = Color(0xFFF1EFF8)
val OnDarkSecondary = Color(0xFFA5A2BA)
val OnDarkTertiary = Color(0xFF6F6C85)

// Borders & Dividers
val BorderSubtle = Color(0xFF242438)
val BorderHighlight = Color(0x337C4DFF)
val BorderGlow = Color(0x4D00E5FF)

// Semantic Action Colors
val MintSuccess = Color(0xFF00E676)
val MintSuccessContainer = Color(0xFF003819)
val OnMintSuccess = Color(0xFF00210C)

val WarningAmber = Color(0xFFFFAB00)
val WarningAmberContainer = Color(0xFF422B00)
val OnWarningAmber = Color(0xFF281900)

val CrimsonError = Color(0xFFFF5252)
val CrimsonErrorContainer = Color(0xFF520005)
val OnCrimsonError = Color(0xFF380002)

val AzureInfo = Color(0xFF40C4FF)
val AzureInfoContainer = Color(0xFF003D54)
val OnAzureInfo = Color(0xFF002230)

// ==========================================
// GRADIENTS & SCRIMS
// ==========================================
object TeleVaultGradients {
    val VioletGradient = Brush.horizontalGradient(
        colors = listOf(Color(0xFF7C4DFF), Color(0xFF651FFF))
    )

    val VioletCyanGradient = Brush.horizontalGradient(
        colors = listOf(Color(0xFF7C4DFF), Color(0xFF00E5FF))
    )

    val AmbientGlow = Brush.radialGradient(
        colors = listOf(Color(0x337C4DFF), Color(0x000A0A0F))
    )

    val PosterScrim = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            Color(0x4D0A0A0F),
            Color(0xCC0A0A0F),
            Color(0xFC0A0A0F)
        )
    )

    val TopBarScrim = Brush.verticalGradient(
        colors = listOf(
            Color(0xEE0A0A0F),
            Color(0xB30A0A0F),
            Color.Transparent
        )
    )

    val CardBorder = Brush.linearGradient(
        colors = listOf(
            Color(0x337C4DFF),
            Color(0x1AFFFFFF),
            Color(0x05FFFFFF)
        )
    )
}

// ==========================================
// MATERIAL 3 COLOR SCHEMES
// ==========================================

val DarkColorScheme = darkColorScheme(
    primary = VioletPrimary,
    onPrimary = Color.White,
    primaryContainer = VioletPrimaryContainer,
    onPrimaryContainer = VioletOnPrimaryContainer,
    secondary = CyanSecondary,
    onSecondary = Color(0xFF00363D),
    secondaryContainer = CyanSecondaryContainer,
    onSecondaryContainer = CyanOnSecondaryContainer,
    tertiary = AmberTertiary,
    onTertiary = Color(0xFF482300),
    tertiaryContainer = AmberTertiaryContainer,
    onTertiaryContainer = AmberOnTertiaryContainer,
    background = ObsidianBlack,
    onBackground = OnDarkPrimary,
    surface = ObsidianSurface,
    onSurface = OnDarkPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = OnDarkSecondary,
    surfaceContainerLowest = ObsidianSurfaceLowest,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = BorderSubtle,
    outlineVariant = Color(0xFF1B1B2A),
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonErrorContainer,
    onErrorContainer = Color(0xFFFFDAD6)
)

val LightColorScheme = lightColorScheme(
    primary = Color(0xFF6200EE),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF00796B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB2DFDB),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = Color(0xFFE65100),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFCCBC),
    onTertiaryContainer = Color(0xFF3E1200),
    background = Color(0xFFF9F9FE),
    onBackground = Color(0xFF1B1B23),
    surface = Color.White,
    onSurface = Color(0xFF1B1B23),
    surfaceVariant = Color(0xFFE7E7F0),
    onSurfaceVariant = Color(0xFF464552),
    outline = Color(0xFFC7C5D4),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

// ==========================================
// EXTENDED SEMANTIC COLORS
// ==========================================

@Immutable
data class TeleVaultSemanticColors(
    val success: Color = MintSuccess,
    val onSuccess: Color = OnMintSuccess,
    val successContainer: Color = MintSuccessContainer,
    val warning: Color = WarningAmber,
    val onWarning: Color = OnWarningAmber,
    val warningContainer: Color = WarningAmberContainer,
    val error: Color = CrimsonError,
    val onError: Color = OnCrimsonError,
    val errorContainer: Color = CrimsonErrorContainer,
    val info: Color = AzureInfo,
    val onInfo: Color = OnAzureInfo,
    val infoContainer: Color = AzureInfoContainer,
    val borderGlow: Color = BorderGlow,
    val borderSubtle: Color = BorderSubtle,
    val surfaceHigh: Color = ObsidianSurfaceHigh
)

val LocalTeleVaultSemanticColors = staticCompositionLocalOf { TeleVaultSemanticColors() }
