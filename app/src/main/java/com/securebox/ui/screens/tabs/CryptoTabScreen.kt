package com.securebox.ui.screens.tabs

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import com.securebox.R
import com.securebox.logging.LogManager
import com.securebox.ui.components.FeatureCard
import com.securebox.ui.theme.*

private const val TAG = "CryptoTabScreen"

@Composable
fun CryptoTabScreen(
    onNavigateToTextEncrypt: () -> Unit,
    onNavigateToFileEncrypt: () -> Unit,
    onNavigateToHash: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val alpha1 by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(PremiumAnimations.DURATION_MEDIUM, delayMillis = 0),
        label = "alpha1"
    )
    val alpha2 by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(PremiumAnimations.DURATION_MEDIUM, delayMillis = PremiumAnimations.STAGGER_DELAY),
        label = "alpha2"
    )
    val alpha3 by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(PremiumAnimations.DURATION_MEDIUM, delayMillis = PremiumAnimations.STAGGER_DELAY * 2),
        label = "alpha3"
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
            title = stringResource(R.string.text_encryption),
            description = stringResource(R.string.text_encryption_desc),
            icon = Icons.Default.Lock,
            color = VibrantBlue,
            gradientColors = GradientEncryptionColors,
            onClick = {
                LogManager.d(TAG, "Navigating to Text Encryption")
                onNavigateToTextEncrypt()
            },
            modifier = Modifier.alpha(alpha1)
        )

        FeatureCard(
            title = stringResource(R.string.file_encryption),
            description = stringResource(R.string.file_encryption_desc),
            icon = Icons.Default.InsertDriveFile,
            color = VibrantCyan,
            gradientColors = GradientMediaColors,
            onClick = {
                LogManager.d(TAG, "Navigating to File Encryption")
                onNavigateToFileEncrypt()
            },
            modifier = Modifier.alpha(alpha2)
        )

        FeatureCard(
            title = stringResource(R.string.hash_generator),
            description = stringResource(R.string.hash_generator_desc),
            icon = Icons.Default.Tag,
            color = VibrantGreen,
            gradientColors = GradientSuccessColors,
            onClick = {
                LogManager.d(TAG, "Navigating to Hash Generator")
                onNavigateToHash()
            },
            modifier = Modifier.alpha(alpha3)
        )

        Spacer(modifier = Modifier.height(PremiumSpacing.xxl))
    }
}
