package com.securebox.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.securebox.R
import com.securebox.logging.LogManager
import com.securebox.ui.components.FeatureCard
import com.securebox.ui.theme.*

private const val TAG = "HomeScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToTextEncrypt: () -> Unit,
    onNavigateToFileEncrypt: () -> Unit,
    onNavigateToHash: () -> Unit,
    onNavigateToQRCode: () -> Unit,
    onNavigateToVault: () -> Unit,
    onNavigateToPassword: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "SecureBox",
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                actions = {
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = stringResource(R.string.settings),
                            tint = TextSecondary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DarkBackground,
                    titleContentColor = TextPrimary
                ),
                windowInsets = WindowInsets(0.dp)
            )
        },
        containerColor = DarkBackground
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            FeatureCard(
                title = stringResource(R.string.text_encryption),
                description = stringResource(R.string.text_encryption_desc),
                icon = Icons.Default.Lock,
                color = AccentPurple,
                onClick = {
                    LogManager.d(TAG, "Navigating to Text Encryption")
                    onNavigateToTextEncrypt()
                }
            )

            FeatureCard(
                title = stringResource(R.string.file_encryption),
                description = stringResource(R.string.file_encryption_desc),
                icon = Icons.Default.InsertDriveFile,
                color = AccentCyan,
                onClick = {
                    LogManager.d(TAG, "Navigating to File Encryption")
                    onNavigateToFileEncrypt()
                }
            )

            FeatureCard(
                title = stringResource(R.string.hash_generator),
                description = stringResource(R.string.hash_generator_desc),
                icon = Icons.Default.Tag,
                color = AccentGreen,
                onClick = {
                    LogManager.d(TAG, "Navigating to Hash Generator")
                    onNavigateToHash()
                }
            )

            FeatureCard(
                title = stringResource(R.string.qr_code),
                description = stringResource(R.string.qr_code_desc),
                icon = Icons.Default.QrCode2,
                color = AccentOrange,
                onClick = {
                    LogManager.d(TAG, "Navigating to QR Code")
                    onNavigateToQRCode()
                }
            )

            FeatureCard(
                title = stringResource(R.string.password_generator),
                description = stringResource(R.string.password_generator_desc),
                icon = Icons.Default.Key,
                color = AccentYellow,
                onClick = {
                    LogManager.d(TAG, "Navigating to Password Generator")
                    onNavigateToPassword()
                }
            )

            FeatureCard(
                title = stringResource(R.string.secure_vault),
                description = stringResource(R.string.secure_vault_desc),
                icon = Icons.Default.Security,
                color = AccentRed,
                onClick = {
                    LogManager.d(TAG, "Navigating to Secure Vault")
                    onNavigateToVault()
                }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
