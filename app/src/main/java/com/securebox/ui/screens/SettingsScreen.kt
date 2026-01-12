package com.securebox.ui.screens

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.securebox.MainActivity
import com.securebox.R
import androidx.biometric.BiometricManager
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.securebox.BuildConfig
import com.securebox.logging.LogManager
import com.securebox.settings.AppLanguage
import com.securebox.settings.AppLockManager
import com.securebox.settings.LanguageManager
import com.securebox.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showClearLogsDialog by remember { mutableStateOf(false) }
    var showClipboardDialog by remember { mutableStateOf(false) }
    val currentLanguage by LanguageManager.currentLanguage
    var screenshotBlockingEnabled by remember { mutableStateOf(LanguageManager.screenshotBlocking.value) }
    var clipboardClearSeconds by remember { mutableStateOf(LanguageManager.clipboardClearSeconds.value) }
    var debugModeEnabled by remember { mutableStateOf(LogManager.isDebugModeEnabled()) }
    var autoDeleteDays by remember { mutableStateOf(LogManager.getAutoDeleteDays().toFloat()) }
    var logSize by remember { mutableStateOf(LogManager.getLogSizeFormatted()) }

    // App Lock state
    var showSetPasswordDialog by remember { mutableStateOf(false) }
    var showRemovePasswordDialog by remember { mutableStateOf(false) }
    val appLockEnabled by AppLockManager.isAppLockEnabled
    val biometricEnabled by AppLockManager.isBiometricEnabled
    val biometricAvailable = remember {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DarkBackground,
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = TextPrimary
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // General Section
            Text(
                text = stringResource(R.string.general),
                style = MaterialTheme.typography.labelMedium,
                color = AccentPurple,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column {
                    // Language Setting
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLanguageDialog = true }
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Language,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.language),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    currentLanguage.nativeName,
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = TextSecondary
                        )
                    }

                }
            }

            // Security Section
            Text(
                text = stringResource(R.string.security),
                style = MaterialTheme.typography.labelMedium,
                color = AccentPurple,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column {
                    // Screenshot Blocking Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.ScreenLockPortrait,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.screenshot_blocking),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.screenshot_blocking_desc),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Switch(
                            checked = screenshotBlockingEnabled,
                            onCheckedChange = {
                                screenshotBlockingEnabled = it
                                LanguageManager.setScreenshotBlocking(context, it)
                                // Update window flag immediately
                                (context as? MainActivity)?.updateScreenshotBlocking()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AccentGreen,
                                checkedTrackColor = AccentGreen.copy(alpha = 0.5f),
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = DarkSurfaceVariant
                            )
                        )
                    }

                    Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                    // Clipboard Auto-Clear
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showClipboardDialog = true }
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.ContentCut,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.clipboard_auto_clear),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.clipboard_auto_clear_desc),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Text(
                            text = when (clipboardClearSeconds) {
                                0 -> stringResource(R.string.clipboard_clear_off)
                                60 -> stringResource(R.string.clipboard_clear_1_minute)
                                in 1..99 -> stringResource(R.string.clipboard_clear_seconds, clipboardClearSeconds)
                                else -> stringResource(R.string.clipboard_clear_minutes, clipboardClearSeconds / 60)
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                    // App Lock Setting
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (appLockEnabled) {
                                    showRemovePasswordDialog = true
                                } else {
                                    showSetPasswordDialog = true
                                }
                            }
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = AccentPurple,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.app_lock),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.app_lock_desc),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Text(
                            text = if (appLockEnabled) stringResource(R.string.enabled) else stringResource(R.string.disabled),
                            color = if (appLockEnabled) AccentGreen else TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    // Biometric Toggle (only if app lock is enabled)
                    if (appLockEnabled) {
                        Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    Icons.Default.Fingerprint,
                                    contentDescription = null,
                                    tint = AccentCyan,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text(
                                        stringResource(R.string.biometric_unlock),
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        stringResource(R.string.biometric_unlock_desc),
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Switch(
                                checked = biometricEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && !biometricAvailable) {
                                        Toast.makeText(context, context.getString(R.string.biometric_not_available), Toast.LENGTH_SHORT).show()
                                    } else {
                                        AppLockManager.setBiometricEnabled(enabled)
                                    }
                                },
                                enabled = biometricAvailable,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = AccentCyan,
                                    checkedTrackColor = AccentCyan.copy(alpha = 0.5f),
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = DarkSurfaceVariant
                                )
                            )
                        }
                    }

                    Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                    // Encryption Info
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    "AES-256-GCM",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.military_grade),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Key,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    "Argon2id",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.argon2id_params),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Storage,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    "SQLCipher",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.encrypted_database),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }

            // Debugging Section
            Text(
                text = stringResource(R.string.debugging),
                style = MaterialTheme.typography.labelMedium,
                color = AccentPurple,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column {
                    // Debug Mode Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.BugReport,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.debug_mode),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.debug_mode_desc),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Switch(
                            checked = debugModeEnabled,
                            onCheckedChange = {
                                debugModeEnabled = it
                                LogManager.setDebugMode(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AccentOrange,
                                checkedTrackColor = AccentOrange.copy(alpha = 0.5f),
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = DarkSurfaceVariant
                            )
                        )
                    }

                    Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                    // Auto-Delete Logs
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.AutoDelete,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.auto_delete_logs),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                val days = kotlin.math.round(autoDeleteDays).toInt()
                                Text(
                                    if (days == 1)
                                        stringResource(R.string.one_day)
                                    else
                                        stringResource(R.string.days_format, days),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Slider(
                            value = autoDeleteDays,
                            onValueChange = { autoDeleteDays = it },
                            onValueChangeFinished = {
                                LogManager.setAutoDeleteDays(kotlin.math.round(autoDeleteDays).toInt())
                            },
                            valueRange = 1f..7f,
                            steps = 5,
                            colors = SliderDefaults.colors(
                                thumbColor = AccentCyan,
                                activeTrackColor = AccentCyan,
                                inactiveTrackColor = DarkSurfaceVariant
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("1", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            Text("7", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                    // Export Logs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val logFile = LogManager.getLogFile()
                                if (logFile != null && logFile.exists() && logFile.length() > 0) {
                                    try {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.provider",
                                            logFile
                                        )
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_logs))
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_logs)))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, context.getString(R.string.failed_to_share_logs), Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, context.getString(R.string.no_logs), Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.export_logs),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.export_logs_desc),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = TextSecondary
                        )
                    }

                    Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                    // Clear Logs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showClearLogsDialog = true }
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = AccentRed,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.clear_logs),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.clear_logs_desc),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Text(
                            logSize,
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // About Section
            Text(
                text = stringResource(R.string.about),
                style = MaterialTheme.typography.labelMedium,
                color = AccentPurple,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column {
                    // App Info
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                "SecureBox",
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME}",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Language Selection Dialog
    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.select_language)) },
            text = {
                Column {
                    AppLanguage.entries.forEach { language ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    LanguageManager.setLanguage(context, language)
                                    showLanguageDialog = false
                                    // Recreate activity to apply language change
                                    (context as? Activity)?.recreate()
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    language.nativeName,
                                    color = if (language == currentLanguage) AccentPurple else TextPrimary,
                                    fontWeight = if (language == currentLanguage) FontWeight.Bold else FontWeight.Normal
                                )
                                Text(
                                    language.displayName,
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (language == currentLanguage) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = AccentPurple
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.cancel), color = TextSecondary)
                }
            },
            containerColor = DarkSurface
        )
    }

    // Clipboard Clear Time Dialog
    if (showClipboardDialog) {
        val clipboardOptions = listOf(0, 15, 30, 45, 60, 120, 300)
        AlertDialog(
            onDismissRequest = { showClipboardDialog = false },
            title = { Text(stringResource(R.string.clipboard_auto_clear)) },
            text = {
                Column {
                    clipboardOptions.forEach { seconds ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clipboardClearSeconds = seconds
                                    LanguageManager.setClipboardClearSeconds(context, seconds)
                                    showClipboardDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (seconds) {
                                    0 -> stringResource(R.string.clipboard_clear_off)
                                    60 -> stringResource(R.string.clipboard_clear_1_minute)
                                    in 1..99 -> stringResource(R.string.clipboard_clear_seconds, seconds)
                                    else -> stringResource(R.string.clipboard_clear_minutes, seconds / 60)
                                },
                                color = if (seconds == clipboardClearSeconds) AccentPurple else TextPrimary,
                                fontWeight = if (seconds == clipboardClearSeconds) FontWeight.Bold else FontWeight.Normal
                            )
                            if (seconds == clipboardClearSeconds) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = AccentPurple
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showClipboardDialog = false }) {
                    Text(stringResource(R.string.cancel), color = TextSecondary)
                }
            },
            containerColor = DarkSurface
        )
    }

    // Clear Logs Confirmation Dialog
    if (showClearLogsDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogsDialog = false },
            title = { Text(stringResource(R.string.clear_logs_confirm)) },
            text = { Text(stringResource(R.string.clear_logs_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        LogManager.clearLogs()
                        logSize = LogManager.getLogSizeFormatted()
                        showClearLogsDialog = false
                        Toast.makeText(context, context.getString(R.string.logs_cleared), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.clear), color = AccentRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLogsDialog = false }) {
                    Text(stringResource(R.string.cancel), color = TextSecondary)
                }
            },
            containerColor = DarkSurface
        )
    }

    // Set App Password Dialog
    if (showSetPasswordDialog) {
        SetAppPasswordDialog(
            onDismiss = { showSetPasswordDialog = false },
            onPasswordSet = {
                showSetPasswordDialog = false
                Toast.makeText(context, context.getString(R.string.app_password_set), Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Remove App Password Dialog
    if (showRemovePasswordDialog) {
        RemoveAppPasswordDialog(
            onDismiss = { showRemovePasswordDialog = false },
            onPasswordRemoved = {
                showRemovePasswordDialog = false
                Toast.makeText(context, context.getString(R.string.app_password_removed), Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun SetAppPasswordDialog(
    onDismiss: () -> Unit,
    onPasswordSet: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val passwordsMatch = password == confirmPassword && password.isNotEmpty()
    val isValidPassword = password.length >= 4

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_app_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.app_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPurple,
                        unfocusedBorderColor = DarkSurfaceVariant,
                        focusedLabelColor = AccentPurple
                    )
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text(stringResource(R.string.confirm_app_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPurple,
                        unfocusedBorderColor = DarkSurfaceVariant,
                        focusedLabelColor = AccentPurple
                    )
                )
                if (confirmPassword.isNotEmpty() && !passwordsMatch) {
                    Text(
                        stringResource(R.string.passwords_dont_match),
                        style = MaterialTheme.typography.bodySmall,
                        color = AccentRed
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (AppLockManager.setPassword(password)) {
                        onPasswordSet()
                    }
                },
                enabled = passwordsMatch && isValidPassword
            ) {
                Text(stringResource(R.string.save), color = AccentPurple)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = TextSecondary)
            }
        },
        containerColor = DarkSurface
    )
}

@Composable
fun RemoveAppPasswordDialog(
    onDismiss: () -> Unit,
    onPasswordRemoved: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.remove_app_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.enter_current_password_to_remove),
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = false
                    },
                    label = { Text(stringResource(R.string.current_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = error,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPurple,
                        unfocusedBorderColor = DarkSurfaceVariant,
                        focusedLabelColor = AccentPurple,
                        errorBorderColor = AccentRed
                    )
                )
                if (error) {
                    Text(
                        stringResource(R.string.wrong_password),
                        style = MaterialTheme.typography.bodySmall,
                        color = AccentRed
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (AppLockManager.verifyPassword(password)) {
                        AppLockManager.removePassword()
                        onPasswordRemoved()
                    } else {
                        error = true
                    }
                },
                enabled = password.length >= 4
            ) {
                Text(stringResource(R.string.remove), color = AccentRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = TextSecondary)
            }
        },
        containerColor = DarkSurface
    )
}
