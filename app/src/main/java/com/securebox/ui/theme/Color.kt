package com.securebox.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// =============================================================================
// MODERN PREMIUM DESIGN - 1Password 8 Inspired with Glassmorphism
// =============================================================================

// -----------------------------------------------------------------------------
// Base Colors - Deep Dark Theme
// -----------------------------------------------------------------------------
val DeepBlack = Color(0xFF000000)
val RichBlack = Color(0xFF0A0A0F)
val DarkNavy = Color(0xFF0D1117)
val CardDark = Color(0xFF161B22)
val CardDarkElevated = Color(0xFF1C2128)
val SurfaceGlass = Color(0xFF21262D)

// -----------------------------------------------------------------------------
// Vibrant Accent Colors - Category Colors (1Password Style)
// -----------------------------------------------------------------------------

// Blue - Primary / Encryption
val VibrantBlue = Color(0xFF0066FF)
val BrightBlue = Color(0xFF339DFF)
val SkyBlue = Color(0xFF58A6FF)

// Purple - Security / Vault
val VibrantPurple = Color(0xFF8B5CF6)
val BrightPurple = Color(0xFFA78BFA)
val LightPurple = Color(0xFFC4B5FD)

// Pink/Magenta - Privacy
val VibrantPink = Color(0xFFEC4899)
val BrightPink = Color(0xFFF472B6)
val HotPink = Color(0xFFFF6B9D)

// Cyan/Teal - Info / Files
val VibrantCyan = Color(0xFF06B6D4)
val BrightCyan = Color(0xFF22D3EE)
val TealGlow = Color(0xFF2DD4BF)

// Green - Success / Verified
val VibrantGreen = Color(0xFF10B981)
val BrightGreen = Color(0xFF34D399)
val LimeGreen = Color(0xFF4ADE80)

// Orange - Warning / Password
val VibrantOrange = Color(0xFFF97316)
val BrightOrange = Color(0xFFFB923C)
val GoldenOrange = Color(0xFFFFAA33)

// Red - Error / Delete
val VibrantRed = Color(0xFFEF4444)
val BrightRed = Color(0xFFF87171)
val CoralRed = Color(0xFFFF6B6B)

// Yellow - Highlight
val VibrantYellow = Color(0xFFFACC15)
val BrightYellow = Color(0xFFFDE047)

// -----------------------------------------------------------------------------
// Text Colors
// -----------------------------------------------------------------------------
val TextWhite = Color(0xFFFFFFFF)
val TextPrimary = Color(0xFFF0F6FC)
val TextSecondary = Color(0xFF8B949E)
val TextTertiary = Color(0xFF6E7681)
val TextMuted = Color(0xFF484F58)

// -----------------------------------------------------------------------------
// Glass/Blur Effect Colors
// -----------------------------------------------------------------------------
val GlassWhite = Color(0x1AFFFFFF)      // 10% white
val GlassBorder = Color(0x33FFFFFF)     // 20% white border
val GlassHighlight = Color(0x4DFFFFFF)  // 30% white highlight
val GlassShadow = Color(0x66000000)     // 40% black shadow

// -----------------------------------------------------------------------------
// Gradients - Feature Category Gradients
// -----------------------------------------------------------------------------

// Encryption Gradient (Blue)
val GradientEncryption = Brush.linearGradient(
    colors = listOf(VibrantBlue, BrightBlue, SkyBlue)
)
val GradientEncryptionColors = listOf(VibrantBlue, BrightBlue)

// Security Gradient (Purple)
val GradientSecurity = Brush.linearGradient(
    colors = listOf(VibrantPurple, BrightPurple)
)
val GradientSecurityColors = listOf(VibrantPurple, BrightPurple)

// Privacy Gradient (Pink/Magenta)
val GradientPrivacy = Brush.linearGradient(
    colors = listOf(VibrantPink, HotPink)
)
val GradientPrivacyColors = listOf(VibrantPink, HotPink)

// Media Gradient (Cyan/Teal)
val GradientMedia = Brush.linearGradient(
    colors = listOf(VibrantCyan, TealGlow)
)
val GradientMediaColors = listOf(VibrantCyan, TealGlow)

// Success Gradient (Green)
val GradientSuccess = Brush.linearGradient(
    colors = listOf(VibrantGreen, BrightGreen)
)
val GradientSuccessColors = listOf(VibrantGreen, BrightGreen)

// Warning Gradient (Orange)
val GradientWarning = Brush.linearGradient(
    colors = listOf(VibrantOrange, GoldenOrange)
)
val GradientWarningColors = listOf(VibrantOrange, GoldenOrange)

// Error Gradient (Red)
val GradientError = Brush.linearGradient(
    colors = listOf(VibrantRed, CoralRed)
)
val GradientErrorColors = listOf(VibrantRed, CoralRed)

// Premium Gradient (Purple to Blue)
val GradientPremium = Brush.linearGradient(
    colors = listOf(VibrantPurple, VibrantBlue)
)
val GradientPremiumColors = listOf(VibrantPurple, VibrantBlue)

// Rainbow Gradient (for special elements)
val GradientRainbow = Brush.linearGradient(
    colors = listOf(VibrantRed, VibrantOrange, VibrantYellow, VibrantGreen, VibrantCyan, VibrantBlue, VibrantPurple)
)

// -----------------------------------------------------------------------------
// Legacy Aliases (for backward compatibility)
// -----------------------------------------------------------------------------
val DarkBackground = DeepBlack
val DarkSurface = CardDark
val DarkSurfaceVariant = CardDarkElevated
val AccentPurple = VibrantPurple
val AccentCyan = VibrantCyan
val AccentGreen = VibrantGreen
val AccentRed = VibrantRed
val AccentOrange = VibrantOrange
val AccentYellow = VibrantYellow

// Premium theme aliases
val PremiumBackground = DeepBlack
val PremiumSurface = CardDark
val PremiumSurfaceElevated = CardDarkElevated
val PremiumSurfaceTertiary = SurfaceGlass
val PremiumAccent = VibrantBlue
val PremiumAccentVariant = VibrantPurple
val PremiumSuccess = VibrantGreen
val PremiumWarning = VibrantOrange
val PremiumError = VibrantRed
val PremiumInfo = VibrantCyan
val PremiumTextPrimary = TextPrimary
val PremiumTextSecondary = TextSecondary
val PremiumTextTertiary = TextTertiary
val PremiumSeparator = Color(0xFF30363D)
val PremiumOpaqueSeparator = Color(0xFF484F58)

// Feature icon colors
val FeatureIconCrypto = VibrantBlue
val FeatureIconSecurity = VibrantPurple
val FeatureIconMedia = VibrantCyan
val FeatureIconPrivacy = VibrantPink

// Material3 compatibility
val Purple80 = VibrantPurple
val PurpleGrey80 = TextSecondary
val Cyan80 = VibrantCyan
val Purple40 = BrightPurple
val PurpleGrey40 = TextTertiary
val Cyan40 = BrightCyan
