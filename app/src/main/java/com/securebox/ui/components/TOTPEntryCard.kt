package com.securebox.ui.components

import android.widget.Toast
import com.securebox.utils.ClipboardHelper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.securebox.R
import com.securebox.crypto.TOTPConfig
import com.securebox.crypto.TOTPGenerator
import com.securebox.logging.LogManager
import com.securebox.ui.theme.*
import kotlinx.coroutines.delay

// =============================================================================
// PREMIUM TOTP CARD - iOS-inspired Design with Animations
// =============================================================================

private const val TAG = "TOTPEntryCard"

@Composable
fun TOTPEntryCard(
    title: String,
    encryptedContent: String,
    decryptContent: (String) -> String,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var totpConfig by remember { mutableStateOf<TOTPConfig?>(null) }
    var currentCode by remember { mutableStateOf("------") }
    var remainingSeconds by remember { mutableIntStateOf(30) }
    var lastCounter by remember { mutableLongStateOf(0L) }
    var pressed by remember { mutableStateOf(false) }

    val copiedMsg = stringResource(R.string.copied_to_clipboard)

    // Card press animation
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = PremiumAnimations.quickSpring,
        label = "cardScale"
    )

    // Decrypt and parse TOTP config once
    LaunchedEffect(encryptedContent) {
        try {
            LogManager.d(TAG, "Decrypting TOTP config for: $title")
            val decrypted = decryptContent(encryptedContent)
            totpConfig = TOTPConfig.fromStorageString(decrypted)
            LogManager.d(TAG, "TOTP config loaded: ${totpConfig?.issuer ?: title}")
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to decrypt TOTP config for: $title", e)
        }
    }

    // Update code every second
    LaunchedEffect(totpConfig) {
        val config = totpConfig ?: return@LaunchedEffect

        while (true) {
            val counter = TOTPGenerator.getCurrentCounter(config.period)
            remainingSeconds = TOTPGenerator.getRemainingSeconds(config.period)

            // Only regenerate code when counter changes
            if (counter != lastCounter) {
                lastCounter = counter
                currentCode = TOTPGenerator.generateCode(
                    secret = config.secret,
                    timeStep = config.period,
                    digits = config.digits,
                    algorithm = config.algorithm
                )
            }

            delay(100) // Update frequently for smooth countdown
        }
    }

    // Animate color based on remaining time - iOS-style colors
    val progressColor by animateColorAsState(
        targetValue = when {
            remainingSeconds <= 5 -> PremiumError
            remainingSeconds <= 10 -> PremiumWarning
            else -> PremiumSuccess
        },
        animationSpec = tween(PremiumAnimations.DURATION_STANDARD),
        label = "progressColor"
    )

    val config = totpConfig
    val period = config?.period ?: 30

    Card(
        modifier = modifier
            .fillMaxWidth()
            .scale(cardScale)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = {
                        // Copy code on tap
                        LogManager.d(TAG, "TOTP code copied for: ${config?.issuer ?: title}")
                        ClipboardHelper.copyWithAutoClear(context, currentCode, "TOTP Code")
                        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                    }
                )
            },
        colors = CardDefaults.cardColors(containerColor = PremiumSurface),
        shape = RoundedCornerShape(PremiumRadius.medium),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(PremiumSpacing.md)
        ) {
            // Header Row: Title/Issuer + Timer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config?.issuer ?: title,
                        style = MaterialTheme.typography.titleMedium,
                        color = PremiumTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (config?.account != null) {
                        Text(
                            text = config.account,
                            style = MaterialTheme.typography.labelLarge,
                            color = PremiumTextSecondary
                        )
                    }
                }

                // Premium Circular Timer
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(PremiumHeight.circularProgress)
                ) {
                    CircularProgressIndicator(
                        progress = remainingSeconds.toFloat() / period,
                        modifier = Modifier.fillMaxSize(),
                        color = progressColor,
                        trackColor = PremiumSeparator,
                        strokeWidth = 3.dp,
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = remainingSeconds.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = progressColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(PremiumSpacing.lg))

            // Code Display - Large and prominent
            val formattedCode = if (currentCode.length == 6) {
                "${currentCode.substring(0, 3)} ${currentCode.substring(3)}"
            } else {
                currentCode
            }

            Text(
                text = formattedCode,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 6.sp,
                    fontSize = 36.sp
                ),
                color = PremiumTextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(PremiumSpacing.lg))

            // Action Buttons - iOS style
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PremiumSpacing.ms)
            ) {
                PremiumSecondaryButton(
                    text = stringResource(R.string.copy),
                    icon = Icons.Default.ContentCopy,
                    onClick = {
                        LogManager.d(TAG, "Copy button clicked for: ${config?.issuer ?: title}")
                        ClipboardHelper.copyWithAutoClear(context, currentCode, "TOTP Code")
                        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                    },
                    tint = PremiumAccent,
                    modifier = Modifier.weight(1f)
                )

                PremiumSecondaryButton(
                    text = stringResource(R.string.delete),
                    icon = Icons.Default.Delete,
                    onClick = {
                        LogManager.i(TAG, "Delete requested for TOTP: ${config?.issuer ?: title}")
                        onDelete()
                    },
                    tint = PremiumError,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
