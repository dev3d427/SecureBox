package com.securebox.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.securebox.R
import com.securebox.logging.LogManager
import com.securebox.settings.BackupManager
import com.securebox.settings.VaultSettingsManager
import com.securebox.ui.theme.*
import com.securebox.vault.VaultDatabase
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private const val TAG = "VaultSettingsScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultSettingsScreen(
    masterPassword: String,
    onNavigateBack: () -> Unit,
    onVaultLock: () -> Unit
) {
    val context = LocalContext.current

    // Settings state
    var autoLockTimeout by remember { mutableStateOf(VaultSettingsManager.autoLockTimeout) }
    var lockOnBackground by remember { mutableStateOf(VaultSettingsManager.lockOnBackground) }
    var showTimeoutDialog by remember { mutableStateOf(false) }

    // Import state
    var showImportDialog by remember { mutableStateOf(false) }
    var importPassword by remember { mutableStateOf("") }
    var selectedImportUri by remember { mutableStateOf<android.net.Uri?>(null) }

    // Auto-backup state
    val autoBackupEnabled by BackupManager.autoBackupEnabled
    var backupInterval by remember { mutableStateOf(BackupManager.backupInterval.value) }
    var retentionCount by remember { mutableIntStateOf(BackupManager.retentionCount.intValue) }
    val lastBackupTime by BackupManager.lastBackupTime
    var showIntervalDialog by remember { mutableStateOf(false) }
    var showRetentionDialog by remember { mutableStateOf(false) }
    val backupFiles = remember { mutableStateOf<List<BackupManager.BackupFile>>(emptyList()) }
    var hasStoragePermission by remember { mutableStateOf(BackupManager.hasStoragePermission()) }

    // Permission request launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasStoragePermission = BackupManager.hasStoragePermission()
        if (hasStoragePermission) {
            backupFiles.value = BackupManager.getBackupFiles(context)
            LogManager.i(TAG, "Storage permission granted, refreshed backup list")
        }
    }

    // Load backup files on launch and refresh when auto-backup state changes
    LaunchedEffect(autoBackupEnabled, lastBackupTime) {
        backupFiles.value = BackupManager.getBackupFiles(context)
        LogManager.d(TAG, "Backup files refreshed: ${backupFiles.value.size} found")
    }

    // String resources for callbacks
    val backupExportedMsg = stringResource(R.string.backup_exported)
    val backupFailedMsg = stringResource(R.string.backup_failed)
    val backupImportedMsg = stringResource(R.string.backup_imported)
    val importFailedMsg = stringResource(R.string.import_failed)
    val wrongPasswordMsg = stringResource(R.string.wrong_password)
    val backupCreatedMsg = stringResource(R.string.backup_created)

    // File picker for import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            selectedImportUri = it
            showImportDialog = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.vault_settings)) },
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

            // Security Section
            Text(
                text = stringResource(R.string.security_section),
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
                    // Auto-Lock Timeout
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTimeoutDialog = true }
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Timer,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.auto_lock_timeout),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    getTimeoutDisplayText(autoLockTimeout),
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

                    // Lock on Background
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.PhonelinkLock,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.lock_on_background),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.lock_on_background_desc),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Switch(
                            checked = lockOnBackground,
                            onCheckedChange = {
                                lockOnBackground = it
                                VaultSettingsManager.lockOnBackground = it
                                LogManager.i(TAG, "Lock on background: $it")
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AccentOrange,
                                checkedTrackColor = AccentOrange.copy(alpha = 0.5f),
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = DarkSurfaceVariant
                            )
                        )
                    }
                }
            }

            // Backup Section
            Text(
                text = stringResource(R.string.backup_section),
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
                    // Export Backup
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                LogManager.i(TAG, "Exporting vault backup")
                                val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                                val timestamp = dateFormat.format(Date())
                                val backupName = "securebox_backup_$timestamp.db"

                                val cacheDir = context.cacheDir
                                val backupFile = File(cacheDir, backupName)

                                if (VaultDatabase.exportDatabase(context, backupFile.absolutePath)) {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.provider",
                                        backupFile
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/octet-stream"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, backupExportedMsg))
                                    VaultDatabase.getDatabase(context, masterPassword)
                                } else {
                                    Toast.makeText(context, backupFailedMsg, Toast.LENGTH_SHORT).show()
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
                                Icons.Default.Upload,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.export_backup),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.export_backup_desc),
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

                    // Import Backup
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { importLauncher.launch("*/*") }
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.import_backup),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.import_backup_desc_short),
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

                    // Auto-Backup Enable Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.Backup,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    stringResource(R.string.auto_backup_enabled),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.auto_backup_enabled_desc),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Switch(
                            checked = autoBackupEnabled,
                            onCheckedChange = {
                                BackupManager.setAutoBackupEnabled(context, it)
                                LogManager.i(TAG, "Auto-backup: $it")
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AccentCyan,
                                checkedTrackColor = AccentCyan.copy(alpha = 0.5f),
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = DarkSurfaceVariant
                            )
                        )
                    }

                    if (autoBackupEnabled) {
                        Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                        // Backup Interval
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showIntervalDialog = true }
                                .padding(20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = AccentGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    stringResource(R.string.backup_interval),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    getIntervalDisplayText(backupInterval),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = TextSecondary
                                )
                            }
                        }

                        Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                        // Retention Count
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showRetentionDialog = true }
                                .padding(20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    Icons.Default.FolderCopy,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    stringResource(R.string.backup_retention),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.retention_count, retentionCount),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = TextSecondary
                                )
                            }
                        }

                        Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                        // Backup Status Info
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    stringResource(R.string.last_backup),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    if (lastBackupTime > 0) {
                                        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                                            .format(Date(lastBackupTime))
                                    } else {
                                        stringResource(R.string.never)
                                    },
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    stringResource(R.string.saved_backups),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "${backupFiles.value.size}",
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                text = "/Download/SecureBox/",
                                color = TextSecondary.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.bodySmall
                            )

                            // Permission warning
                            if (!hasStoragePermission && backupFiles.value.isEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            LogManager.i(TAG, "Requesting storage permission")
                                            permissionLauncher.launch(BackupManager.getStoragePermissionIntent(context))
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = AccentOrange,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.grant_storage_permission),
                                        color = AccentOrange,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    Divider(color = DarkSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))

                    // Backup Now Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                LogManager.i(TAG, "Manual backup triggered")
                                if (BackupManager.performBackup(context)) {
                                    Toast.makeText(context, backupCreatedMsg, Toast.LENGTH_SHORT).show()
                                    BackupManager.cleanupOldBackups(context)
                                    backupFiles.value = BackupManager.getBackupFiles(context)
                                } else {
                                    Toast.makeText(context, backupFailedMsg, Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.backup_now),
                            color = AccentPurple,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Info Section
            Text(
                text = stringResource(R.string.info_section),
                style = MaterialTheme.typography.labelMedium,
                color = AccentPurple,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    val dbSize = VaultDatabase.getDatabaseSize(context)
                    val sizeText = when {
                        dbSize < 1024 -> "$dbSize B"
                        dbSize < 1024 * 1024 -> "${dbSize / 1024} KB"
                        else -> "${dbSize / (1024 * 1024)} MB"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Storage,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                stringResource(R.string.database_size),
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            sizeText,
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Timeout Selection Dialog
    if (showTimeoutDialog) {
        AlertDialog(
            onDismissRequest = { showTimeoutDialog = false },
            title = { Text(stringResource(R.string.auto_lock_timeout)) },
            text = {
                Column {
                    VaultSettingsManager.timeoutOptions.forEach { minutes ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    autoLockTimeout = minutes
                                    VaultSettingsManager.autoLockTimeout = minutes
                                    LogManager.i(TAG, "Auto-lock timeout set to: $minutes minutes")
                                    showTimeoutDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                getTimeoutDisplayText(minutes),
                                color = if (minutes == autoLockTimeout) AccentPurple else TextPrimary,
                                fontWeight = if (minutes == autoLockTimeout) FontWeight.Bold else FontWeight.Normal
                            )
                            if (minutes == autoLockTimeout) {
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
                TextButton(onClick = { showTimeoutDialog = false }) {
                    Text(stringResource(R.string.cancel), color = TextSecondary)
                }
            },
            containerColor = DarkSurface
        )
    }

    // Import Password Dialog
    if (showImportDialog && selectedImportUri != null) {
        AlertDialog(
            onDismissRequest = {
                showImportDialog = false
                selectedImportUri = null
                importPassword = ""
            },
            title = { Text(stringResource(R.string.import_backup)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.import_backup_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurfaceVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AccentRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.import_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentRed
                            )
                        }
                    }

                    OutlinedTextField(
                        value = importPassword,
                        onValueChange = { importPassword = it },
                        label = { Text(stringResource(R.string.backup_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        LogManager.i(TAG, "Importing vault backup")
                        selectedImportUri?.let { uri ->
                            try {
                                val tempFile = File(context.cacheDir, "import_temp.db")
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    tempFile.outputStream().use { output ->
                                        input.copyTo(output)
                                    }
                                }

                                if (VaultDatabase.importDatabase(context, tempFile.absolutePath, importPassword)) {
                                    Toast.makeText(context, backupImportedMsg, Toast.LENGTH_SHORT).show()
                                    tempFile.delete()
                                    showImportDialog = false
                                    selectedImportUri = null
                                    importPassword = ""
                                    onVaultLock()
                                } else {
                                    Toast.makeText(context, wrongPasswordMsg, Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                LogManager.e(TAG, "Import failed: ${e.message}")
                                Toast.makeText(context, importFailedMsg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = importPassword.length >= 4
                ) {
                    Text(stringResource(R.string.import_action), color = AccentPurple)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showImportDialog = false
                    selectedImportUri = null
                    importPassword = ""
                }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            containerColor = DarkSurface
        )
    }

    // Backup Interval Dialog
    if (showIntervalDialog) {
        AlertDialog(
            onDismissRequest = { showIntervalDialog = false },
            title = { Text(stringResource(R.string.backup_interval)) },
            text = {
                Column {
                    BackupManager.BackupInterval.entries.forEach { interval ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    backupInterval = interval
                                    BackupManager.setBackupInterval(context, interval)
                                    LogManager.i(TAG, "Backup interval set to: ${interval.name}")
                                    showIntervalDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                getIntervalDisplayText(interval),
                                color = if (interval == backupInterval) AccentPurple else TextPrimary,
                                fontWeight = if (interval == backupInterval) FontWeight.Bold else FontWeight.Normal
                            )
                            if (interval == backupInterval) {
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
                TextButton(onClick = { showIntervalDialog = false }) {
                    Text(stringResource(R.string.cancel), color = TextSecondary)
                }
            },
            containerColor = DarkSurface
        )
    }

    // Retention Count Dialog
    if (showRetentionDialog) {
        AlertDialog(
            onDismissRequest = { showRetentionDialog = false },
            title = { Text(stringResource(R.string.backup_retention)) },
            text = {
                Column {
                    listOf(3, 5, 10).forEach { count ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    retentionCount = count
                                    BackupManager.setRetentionCount(count)
                                    LogManager.i(TAG, "Retention count set to: $count")
                                    showRetentionDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.retention_count, count),
                                color = if (count == retentionCount) AccentPurple else TextPrimary,
                                fontWeight = if (count == retentionCount) FontWeight.Bold else FontWeight.Normal
                            )
                            if (count == retentionCount) {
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
                TextButton(onClick = { showRetentionDialog = false }) {
                    Text(stringResource(R.string.cancel), color = TextSecondary)
                }
            },
            containerColor = DarkSurface
        )
    }
}

@Composable
private fun getTimeoutDisplayText(minutes: Int): String {
    return when (minutes) {
        0 -> stringResource(R.string.auto_lock_never)
        1 -> stringResource(R.string.auto_lock_1min)
        5 -> stringResource(R.string.auto_lock_5min)
        15 -> stringResource(R.string.auto_lock_15min)
        30 -> stringResource(R.string.auto_lock_30min)
        else -> "$minutes min"
    }
}

@Composable
private fun getIntervalDisplayText(interval: BackupManager.BackupInterval): String {
    return when (interval) {
        BackupManager.BackupInterval.DAILY -> stringResource(R.string.interval_daily)
        BackupManager.BackupInterval.WEEKLY -> stringResource(R.string.interval_weekly)
        BackupManager.BackupInterval.MONTHLY -> stringResource(R.string.interval_monthly)
    }
}
