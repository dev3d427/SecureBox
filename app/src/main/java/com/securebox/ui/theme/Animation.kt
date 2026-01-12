package com.securebox.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.graphics.Color

// =============================================================================
// MODERN ANIMATIONS - 1Password 8 Style with Smooth Physics
// =============================================================================

object PremiumAnimations {

    // -------------------------------------------------------------------------
    // Spring Animations - Smooth, Modern Feel
    // -------------------------------------------------------------------------

    /**
     * Standard spring - smooth transitions
     * Use for: Most UI transitions, cards, modals
     */
    val standardSpring = spring<Float>(
        dampingRatio = 0.8f,
        stiffness = 400f
    )

    /**
     * Quick spring - snappy feedback
     * Use for: Button presses, toggles, quick interactions
     */
    val quickSpring = spring<Float>(
        dampingRatio = 0.75f,
        stiffness = 600f
    )

    /**
     * Gentle spring - elegant, slow motion
     * Use for: Modal presentations, large transitions
     */
    val gentleSpring = spring<Float>(
        dampingRatio = 0.85f,
        stiffness = 200f
    )

    /**
     * Snappy spring - precise controls
     * Use for: Switches, sliders, precise elements
     */
    val snappySpring = spring<Float>(
        dampingRatio = 0.65f,
        stiffness = 500f
    )

    /**
     * Bouncy spring - playful interactions
     * Use for: Success states, celebrations, fun elements
     */
    val bouncySpring = spring<Float>(
        dampingRatio = 0.4f,
        stiffness = 350f
    )

    /**
     * Card press spring - subtle press feedback
     * Use for: Feature cards, list items
     */
    val cardPressSpring = spring<Float>(
        dampingRatio = 0.7f,
        stiffness = 800f
    )

    /**
     * Scale spring - for scale animations
     */
    val scaleSpring = spring<Float>(
        dampingRatio = 0.6f,
        stiffness = 450f
    )

    // -------------------------------------------------------------------------
    // Duration Constants
    // -------------------------------------------------------------------------

    /** Ultra fast - micro-interactions (100ms) */
    const val DURATION_INSTANT = 100

    /** Fast - button feedback, quick states (150ms) */
    const val DURATION_FAST = 150

    /** Standard - most transitions (200ms) */
    const val DURATION_STANDARD = 200

    /** Medium - card transitions (300ms) */
    const val DURATION_MEDIUM = 300

    /** Slow - complex animations (400ms) */
    const val DURATION_SLOW = 400

    /** Dramatic - emphasis animations (600ms) */
    const val DURATION_DRAMATIC = 600

    /** Gradient animation cycle (3000ms) */
    const val DURATION_GRADIENT_CYCLE = 3000

    // -------------------------------------------------------------------------
    // Easing Curves - Modern, Smooth Feel
    // -------------------------------------------------------------------------

    /** Standard ease-out - natural deceleration */
    val easeOut = CubicBezierEasing(0f, 0f, 0.2f, 1f)

    /** Ease-in - natural acceleration */
    val easeIn = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    /** Ease-in-out - symmetric smooth */
    val easeInOut = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    /** Apple-style ease - iOS feel */
    val appleEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

    /** Anticipate - slight pull back before motion */
    val anticipate = CubicBezierEasing(0.36f, 0f, 0.66f, -0.56f)

    /** Overshoot - slight overshoot at end */
    val overshoot = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

    /** Smooth - buttery smooth transitions */
    val smooth = CubicBezierEasing(0.4f, 0f, 0f, 1f)

    // -------------------------------------------------------------------------
    // Pre-built Animation Specs
    // -------------------------------------------------------------------------

    /** Button press animation */
    val buttonPressSpec = spring<Float>(
        dampingRatio = 0.7f,
        stiffness = 700f
    )

    /** Color transition spec */
    fun colorTransitionSpec() = tween<Color>(
        durationMillis = DURATION_FAST,
        easing = easeOut
    )

    /** Fade animation spec */
    fun fadeSpec() = tween<Float>(
        durationMillis = DURATION_STANDARD,
        easing = easeInOut
    )

    /** Scale animation spec for cards */
    val cardScaleSpec = spring<Float>(
        dampingRatio = 0.75f,
        stiffness = 500f
    )

    /** Shimmer animation spec */
    fun shimmerSpec() = infiniteRepeatable<Float>(
        animation = tween(durationMillis = DURATION_GRADIENT_CYCLE, easing = LinearEasing),
        repeatMode = RepeatMode.Restart
    )

    // -------------------------------------------------------------------------
    // Stagger Delays (for list animations)
    // -------------------------------------------------------------------------

    /** Delay between staggered items (ms) */
    const val STAGGER_DELAY = 50

    /** Maximum stagger delay to prevent long waits */
    const val STAGGER_MAX_DELAY = 400

    /**
     * Calculate stagger delay for item at index
     */
    fun staggerDelay(index: Int): Int {
        return (index * STAGGER_DELAY).coerceAtMost(STAGGER_MAX_DELAY)
    }

    // -------------------------------------------------------------------------
    // Scale Values
    // -------------------------------------------------------------------------

    /** Normal scale (1.0) */
    const val SCALE_NORMAL = 1f

    /** Pressed scale for cards */
    const val SCALE_PRESSED_CARD = 0.97f

    /** Pressed scale for buttons */
    const val SCALE_PRESSED_BUTTON = 0.95f

    /** Pressed scale for icons/small elements */
    const val SCALE_PRESSED_SMALL = 0.9f

    /** Hover/focus scale */
    const val SCALE_HOVER = 1.02f
}

// =============================================================================
// Gradient Animation Constants
// =============================================================================

object GradientAnimations {
    /** Gradient start point */
    const val GRADIENT_START = 0f

    /** Gradient end point */
    const val GRADIENT_END = 1000f

    /** Gradient animation duration */
    const val GRADIENT_DURATION = 4000

    /** Shimmer width ratio */
    const val SHIMMER_WIDTH_RATIO = 0.3f
}
