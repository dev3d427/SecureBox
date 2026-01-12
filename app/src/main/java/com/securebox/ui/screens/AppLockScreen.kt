package com.securebox.ui.screens

import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.securebox.R
import com.securebox.logging.LogManager
import com.securebox.settings.AppLockManager
import com.securebox.ui.components.CryptoButton
import com.securebox.ui.components.CryptoTextField
import com.securebox.ui.theme.*
import kotlinx.coroutines.delay

private const val TAG = "AppLockScreen"

@Composable
fun AppLockScreen(
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isBiometricEnabled by AppLockManager.isBiometricEnabled
    val biometricAvailable = remember { checkBiometricAvailable(context) }

    // Brute-force protection state
    val failedAttempts by AppLockManager.failedAttempts
    val lockoutUntil by AppLockManager.lockoutUntil
    var remainingSeconds by remember { mutableIntStateOf(AppLockManager.getRemainingLockoutSeconds()) }

    val wrongPasswordMsg = stringResource(R.string.wrong_password)
    val lockedSecondsText = stringResource(R.string.locked_seconds, remainingSeconds)
    val failedAttemptsText = stringResource(R.string.failed_attempts_count, failedAttempts)

    // Countdown timer for lockout
    LaunchedEffect(lockoutUntil) {
        while (true) {
            val now = System.currentTimeMillis()
            if (now < lockoutUntil) {
                remainingSeconds = ((lockoutUntil - now) / 1000).toInt()
            } else {
                remainingSeconds = 0
            }
            delay(1000)
        }
    }

    val isLockedOut = remainingSeconds > 0

    // Auto-trigger biometric on launch if enabled and not locked out
    LaunchedEffect(Unit) {
        if (isBiometricEnabled && biometricAvailable && !AppLockManager.isLockedOut()) {
            LogManager.d(TAG, "Auto-triggering biometric authentication")
            showBiometricPrompt(
                activity = context as FragmentActivity,
                onSuccess = {
                    LogManager.i(TAG, "Biometric authentication successful")
                    AppLockManager.resetFailedAttempts()
                    AppLockManager.unlockApp()
                    onUnlocked()
                },
                onError = { errorCode, errString ->
                    LogManager.w(TAG, "Biometric error: $errorCode - $errString")
                    // User can still enter password
                }
            )
        }
    }

    Scaffold(
        containerColor = DarkBackground
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Lock Icon
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = if (isLockedOut) AccentRed else AccentPurple,
                modifier = Modifier.size(80.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Title
            Text(
                text = stringResource(R.string.app_locked),
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )

            Text(
                text = stringResource(R.string.enter_app_password),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            // Show lockout warning
            if (isLockedOut) {
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AccentRed.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                        .padding(16.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = lockedSecondsText,
                            style = MaterialTheme.typography.titleMedium,
                            color = AccentRed
                        )
                        Text(
                            text = stringResource(R.string.too_many_attempts_wait, remainingSeconds),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Show failed attempts warning (if any, but not locked out)
            if (failedAttempts > 0 && !isLockedOut) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = failedAttemptsText,
                    style = MaterialTheme.typography.bodySmall,
                    color = AccentOrange
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Password Input
            CryptoTextField(
                value = password,
                onValueChange = {
                    password = it
                    errorMessage = null
                },
                label = stringResource(R.string.app_password),
                isPassword = true
            )

            // Error Message
            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = AccentRed
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Unlock Button
            CryptoButton(
                text = if (isLockedOut) lockedSecondsText else stringResource(R.string.unlock),
                onClick = {
                    // Check if still locked out
                    if (AppLockManager.isLockedOut()) {
                        LogManager.w(TAG, "Unlock attempt blocked - lockout active")
                        return@CryptoButton
                    }

                    if (AppLockManager.verifyPassword(password)) {
                        LogManager.i(TAG, "Password authentication successful")
                        AppLockManager.resetFailedAttempts()
                        AppLockManager.unlockApp()
                        onUnlocked()
                    } else {
                        LogManager.w(TAG, "Password authentication failed")
                        AppLockManager.recordFailedAttempt()
                        errorMessage = wrongPasswordMsg
                        password = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = password.isNotEmpty() && !isLockedOut
            )

            // Biometric Button (if available and enabled and not locked out)
            if (isBiometricEnabled && biometricAvailable && !isLockedOut) {
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    onClick = {
                        if (AppLockManager.isLockedOut()) {
                            return@OutlinedButton
                        }
                        showBiometricPrompt(
                            activity = context as FragmentActivity,
                            onSuccess = {
                                LogManager.i(TAG, "Biometric authentication successful")
                                AppLockManager.resetFailedAttempts()
                                AppLockManager.unlockApp()
                                onUnlocked()
                            },
                            onError = { errorCode, errString ->
                                LogManager.w(TAG, "Biometric error: $errorCode - $errString")
                                Toast.makeText(context, errString.toString(), Toast.LENGTH_SHORT).show()
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan)
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.use_biometric))
                }
            }
        }
    }
}

/**
 * Check if biometric authentication is available on this device.
 */
private fun checkBiometricAvailable(context: android.content.Context): Boolean {
    val biometricManager = BiometricManager.from(context)
    return when (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
        BiometricManager.BIOMETRIC_SUCCESS -> true
        else -> false
    }
}

/**
 * Show biometric authentication prompt.
 */
private fun showBiometricPrompt(
    activity: FragmentActivity,
    onSuccess: () -> Unit,
    onError: (Int, CharSequence) -> Unit
) {
    val executor = ContextCompat.getMainExecutor(activity)

    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            super.onAuthenticationSucceeded(result)
            onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            super.onAuthenticationError(errorCode, errString)
            onError(errorCode, errString)
        }

        override fun onAuthenticationFailed() {
            super.onAuthenticationFailed()
            // Called when biometric is valid but not recognized
            // User can try again, so we don't show error here
        }
    }

    val biometricPrompt = BiometricPrompt(activity, executor, callback)

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.biometric_title))
        .setSubtitle(activity.getString(R.string.biometric_subtitle))
        .setNegativeButtonText(activity.getString(R.string.use_password))
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .build()

    biometricPrompt.authenticate(promptInfo)
}
