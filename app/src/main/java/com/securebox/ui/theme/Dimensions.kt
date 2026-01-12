package com.securebox.ui.theme

import androidx.compose.ui.unit.dp

// =============================================================================
// PREMIUM DIMENSIONS - iOS-inspired Spacing & Sizing System
// =============================================================================

/**
 * Spacing values based on 8pt grid system (iOS standard)
 */
object PremiumSpacing {
    /** 4dp - Micro spacing (icon gaps, tight spacing) */
    val xs = 4.dp

    /** 8dp - Small spacing (between related elements) */
    val sm = 8.dp

    /** 12dp - Medium-small spacing (list items, card gaps) */
    val ms = 12.dp

    /** 16dp - Medium spacing (standard padding) */
    val md = 16.dp

    /** 20dp - iOS list horizontal padding */
    val lg = 20.dp

    /** 24dp - Large spacing (section gaps) */
    val xl = 24.dp

    /** 32dp - Extra large spacing */
    val xxl = 32.dp

    /** 48dp - Huge spacing (major sections) */
    val xxxl = 48.dp

    // -------------------------------------------------------------------------
    // Semantic Spacing
    // -------------------------------------------------------------------------

    /** Standard screen horizontal padding */
    val screenHorizontal = 20.dp

    /** Standard screen vertical padding */
    val screenVertical = 16.dp

    /** Card internal padding */
    val cardPadding = 16.dp

    /** Gap between cards in a list */
    val cardGap = 12.dp

    /** iOS grouped list inset */
    val groupedListInset = 16.dp

    /** Bottom navigation safe area */
    val bottomNavSafeArea = 20.dp
}

/**
 * Corner radius values for consistent rounding
 */
object PremiumRadius {
    /** 6dp - Subtle rounding (small buttons, chips) */
    val xs = 6.dp

    /** 8dp - Small rounding (buttons, text fields) */
    val small = 8.dp

    /** 10dp - iOS text field corners */
    val textField = 10.dp

    /** 12dp - Medium rounding (cards, sheets) */
    val medium = 12.dp

    /** 16dp - Large rounding (modal sheets, large cards) */
    val large = 16.dp

    /** 22dp - Extra large rounding (feature cards) */
    val xlarge = 22.dp

    /** 9999dp - Full pill shape */
    val pill = 9999.dp
}

/**
 * Icon sizes for consistent iconography
 */
object PremiumIconSize {
    /** 16dp - Inline small icons */
    val xs = 16.dp

    /** 20dp - Small icons (list trailing icons) */
    val small = 20.dp

    /** 24dp - Standard icons (nav bar, buttons) */
    val medium = 24.dp

    /** 28dp - Emphasized icons */
    val large = 28.dp

    /** 44dp - Feature card icons */
    val feature = 44.dp

    /** 48dp - Large feature icons */
    val xlarge = 48.dp

    /** 64dp - Hero icons */
    val hero = 64.dp
}

/**
 * Component heights for consistent sizing
 */
object PremiumHeight {
    /** 44dp - iOS minimum touch target */
    val touchTarget = 44.dp

    /** 48dp - Standard button height */
    val button = 48.dp

    /** 50dp - Large button height */
    val buttonLarge = 50.dp

    /** 56dp - Text field height */
    val textField = 56.dp

    /** 48dp - iOS text field height */
    val textFieldCompact = 48.dp

    /** 88dp - Feature card height */
    val featureCard = 88.dp

    /** 83dp - Bottom nav bar (including safe area) */
    val bottomNav = 83.dp

    /** 56dp - Top app bar */
    val topBar = 56.dp

    /** 40dp - Circular progress indicator */
    val circularProgress = 40.dp
}

/**
 * Elevation values (subtle for iOS-like design)
 */
object PremiumElevation {
    /** No elevation */
    val none = 0.dp

    /** 2dp - Subtle elevation */
    val low = 2.dp

    /** 4dp - Standard elevation */
    val medium = 4.dp

    /** 8dp - Elevated surfaces */
    val high = 8.dp

    /** 16dp - Modal/overlay elevation */
    val modal = 16.dp

    /** 24dp - Top-level overlay */
    val overlay = 24.dp
}
