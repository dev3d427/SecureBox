package com.securebox.ui.screens.tabs

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import com.securebox.R
import com.securebox.logging.LogManager
import com.securebox.ui.components.FeatureCard
import com.securebox.ui.theme.*

private const val TAG = "PrivacyTabScreen"

@Composable
fun PrivacyTabScreen(
    onNavigateToSecureShare: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val alpha1 by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(PremiumAnimations.DURATION_MEDIUM, delayMillis = 0),
        label = "alpha1"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PremiumSpacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(PremiumSpacing.cardGap)
    ) {
        Spacer(modifier = Modifier.height(PremiumSpacing.sm))

        FeatureCard(
            title = "Private Share",
            description = "Anonymous file sharing via Tor",
            icon = Icons.Outlined.Shield,
            color = VibrantPink,
            gradientColors = GradientPrivacyColors,
            onClick = {
                LogManager.d(TAG, "Navigating to SecureShare")
                onNavigateToSecureShare()
            },
            modifier = Modifier.alpha(alpha1)
        )

        Spacer(modifier = Modifier.height(PremiumSpacing.xxl))
    }
}
