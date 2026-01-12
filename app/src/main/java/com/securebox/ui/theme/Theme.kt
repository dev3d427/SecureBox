package com.securebox.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// =============================================================================
// MODERN DARK THEME - 1Password 8 Inspired
// =============================================================================

private val ModernDarkColorScheme = darkColorScheme(
    // Primary colors - Vibrant Blue
    primary = VibrantBlue,
    onPrimary = Color.White,
    primaryContainer = BrightBlue,
    onPrimaryContainer = Color.White,

    // Secondary colors - Purple
    secondary = VibrantPurple,
    onSecondary = Color.White,
    secondaryContainer = BrightPurple,
    onSecondaryContainer = Color.White,

    // Tertiary colors - Cyan
    tertiary = VibrantCyan,
    onTertiary = DeepBlack,
    tertiaryContainer = BrightCyan,
    onTertiaryContainer = DeepBlack,

    // Background - Deep Black for OLED
    background = DeepBlack,
    onBackground = TextPrimary,

    // Surface colors
    surface = CardDark,
    onSurface = TextPrimary,
    surfaceVariant = CardDarkElevated,
    onSurfaceVariant = TextSecondary,
    surfaceTint = VibrantBlue,

    // Inverse colors
    inverseSurface = TextPrimary,
    inverseOnSurface = DeepBlack,
    inversePrimary = BrightBlue,

    // Error colors - Vibrant Red
    error = VibrantRed,
    onError = Color.White,
    errorContainer = VibrantRed.copy(alpha = 0.2f),
    onErrorContainer = VibrantRed,

    // Outline colors
    outline = PremiumSeparator,
    outlineVariant = SurfaceGlass,

    // Scrim
    scrim = Color.Black.copy(alpha = 0.6f)
)

@Composable
fun SecureBoxTheme(
    content: @Composable () -> Unit
) {
    val colorScheme = ModernDarkColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window

            // Pure black for OLED optimization
            window.statusBarColor = DeepBlack.toArgb()
            window.navigationBarColor = DeepBlack.toArgb()

            // Light icons for dark theme
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PremiumTypography,
        content = content
    )
}
