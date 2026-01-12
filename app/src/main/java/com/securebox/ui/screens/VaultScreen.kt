package com.securebox.ui.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.securebox.utils.ClipboardHelper
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.compose.ui.input.pointer.pointerInput
import com.securebox.R
import com.securebox.crypto.RecoveryPhraseGenerator
import com.securebox.crypto.TOTPConfig
import com.securebox.crypto.TOTPGenerator
import com.securebox.logging.LogManager
import com.securebox.settings.VaultLockManager
import com.securebox.settings.VaultSettingsManager
import com.securebox.ui.components.*
import com.securebox.ui.theme.*
import com.securebox.vault.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "VaultScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    onNavigateBack: () -> Unit,
    onNavigateToVaultSettings: () -> Unit = {}
) {
    // Use global unlock state from VaultLockManager
    val globalUnlocked by VaultLockManager.isVaultUnlocked
    // Sync local state with global state immediately
    var isUnlocked by remember { mutableStateOf(false) }
    var masterPassword by remember { mutableStateOf("") }

    // Immediately sync with global state on every recomposition
    if (!globalUnlocked && isUnlocked) {
        isUnlocked = false
        masterPassword = ""
    }
    var repository by remember { mutableStateOf<VaultRepository?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Check if vault exists (first time setup vs unlock)
    var isFirstSetup by remember { mutableStateOf(!VaultDatabase.exists(context)) }

    // Brute-force protection
    val securityPrefs = remember { context.getSharedPreferences("vault_security", Context.MODE_PRIVATE) }
    var failedAttempts by remember { mutableIntStateOf(securityPrefs.getInt("failed_attempts", 0)) }
    var lockoutUntil by remember { mutableLongStateOf(securityPrefs.getLong("lockout_until", 0L)) }

    // Auto-lock timer - key that resets on user interaction
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Restore repository if vault is already unlocked (e.g., returning from VaultSettings)
    LaunchedEffect(globalUnlocked) {
        if (globalUnlocked && repository == null) {
            val savedPassword = VaultLockManager.getPassword()
            if (savedPassword != null) {
                LogManager.d(TAG, "Restoring vault session from global state")
                try {
                    repository = VaultRepository(context, savedPassword)
                    masterPassword = savedPassword
                    isUnlocked = true
                } catch (e: Exception) {
                    LogManager.e(TAG, "Failed to restore vault session: ${e.message}")
                    VaultLockManager.lockVault()
                    isUnlocked = false
                }
            }
        } else if (!globalUnlocked) {
            isUnlocked = false
            repository = null
            masterPassword = ""
        }
    }

    // Observe global lock trigger from VaultLockManager
    val shouldLock by VaultLockManager.shouldLock

    // Handle global lock trigger (e.g., from onPause when lock on background is enabled)
    LaunchedEffect(shouldLock) {
        if (shouldLock && isUnlocked) {
            LogManager.i(TAG, "Global lock triggered - locking vault")
            VaultRepository.close()
            isUnlocked = false
            masterPassword = ""
            repository = null
            VaultLockManager.resetLockFlag()
        }
    }

    // Auto-lock timer effect
    val autoLockTimeout = VaultSettingsManager.autoLockTimeout
    LaunchedEffect(autoLockTimeout, lastInteractionTime, isUnlocked) {
        if (autoLockTimeout > 0 && isUnlocked) {
            val timeoutMs = autoLockTimeout * 60 * 1000L
            delay(timeoutMs)
            // Check if still unlocked after delay
            if (isUnlocked) {
                LogManager.i(TAG, "Auto-lock timeout reached ($autoLockTimeout min) - locking vault")
                VaultRepository.close()
                VaultLockManager.clearAndLock()
                isUnlocked = false
                masterPassword = ""
                repository = null
            }
        }
    }

    val failedUnlockMsg = stringResource(R.string.failed_unlock)
    val passwordMinLengthMsg = stringResource(R.string.password_min_length)
    val copiedToClipboardMsg = stringResource(R.string.copied_to_clipboard)
    val passwordChangedMsg = stringResource(R.string.password_changed)
    val wrongPasswordMsg = stringResource(R.string.wrong_password)

    // Setup Screen (first time)
    if (!isUnlocked && isFirstSetup) {
        LogManager.d(TAG, "Showing vault setup screen (first time)")
        VaultSetupScreen(
            onSetupComplete = { password ->
                try {
                    LogManager.i(TAG, "Creating new vault...")
                    repository = VaultRepository(context, password)
                    masterPassword = password
                    VaultLockManager.unlockVault(password)
                    isUnlocked = true
                    isFirstSetup = false
                    LogManager.i(TAG, "Vault created successfully")
                } catch (e: Exception) {
                    LogManager.e(TAG, "Failed to create vault: ${e.message}")
                    Toast.makeText(context, failedUnlockMsg, Toast.LENGTH_SHORT).show()
                }
            },
            onNavigateBack = onNavigateBack
        )
        return
    }

    // Helper function to calculate lockout duration
    fun getLockoutDuration(attempts: Int): Long = when {
        attempts >= 7 -> 5 * 60 * 1000L  // 5 minutes
        attempts >= 5 -> 60 * 1000L      // 1 minute
        attempts >= 3 -> 30 * 1000L      // 30 seconds
        else -> 0L
    }

    // Unlock Screen (existing vault)
    if (!isUnlocked) {
        LogManager.d(TAG, "Showing vault unlock screen")
        VaultUnlockScreen(
            masterPassword = masterPassword,
            onPasswordChange = { masterPassword = it },
            failedAttempts = failedAttempts,
            lockoutUntil = lockoutUntil,
            onUnlock = {
                // Check if still locked out
                val currentTime = System.currentTimeMillis()
                if (currentTime < lockoutUntil) {
                    LogManager.w(TAG, "Unlock attempt blocked - lockout active")
                    return@VaultUnlockScreen
                }

                LogManager.d(TAG, "Attempting vault unlock...")
                // Verify the password - any wrong password counts as failed attempt
                if (masterPassword.isNotEmpty() && VaultDatabase.verifyPassword(context, masterPassword)) {
                    // Success - reset counter
                    LogManager.i(TAG, "Password verified successfully")
                    failedAttempts = 0
                    lockoutUntil = 0L
                    securityPrefs.edit()
                        .putInt("failed_attempts", 0)
                        .putLong("lockout_until", 0L)
                        .apply()

                    try {
                        repository = VaultRepository(context, masterPassword)
                        VaultLockManager.unlockVault(masterPassword)
                        isUnlocked = true
                        LogManager.i(TAG, "Vault unlocked successfully")
                    } catch (e: Exception) {
                        LogManager.e(TAG, "Failed to open vault: ${e.message}")
                        Toast.makeText(context, failedUnlockMsg, Toast.LENGTH_SHORT).show()
                    }
                } else {
                    // Failed attempt - counts for brute-force protection
                    failedAttempts++
                    LogManager.w(TAG, "Failed unlock attempt #$failedAttempts")
                    securityPrefs.edit()
                        .putInt("failed_attempts", failedAttempts)
                        .apply()

                    val lockoutDuration = getLockoutDuration(failedAttempts)
                    if (lockoutDuration > 0) {
                        lockoutUntil = currentTime + lockoutDuration
                        securityPrefs.edit()
                            .putLong("lockout_until", lockoutUntil)
                            .apply()
                        LogManager.w(TAG, "Lockout activated for ${lockoutDuration/1000} seconds")
                    }

                    Toast.makeText(context, wrongPasswordMsg, Toast.LENGTH_SHORT).show()
                    masterPassword = "" // Clear password field after failed attempt
                }
            },
            onResetVault = {
                LogManager.w(TAG, "Vault reset initiated by user")
                VaultDatabase.deleteDatabase(context)
                // Also reset failed attempts on vault reset
                failedAttempts = 0
                lockoutUntil = 0L
                securityPrefs.edit()
                    .putInt("failed_attempts", 0)
                    .putLong("lockout_until", 0L)
                    .apply()
                isFirstSetup = true
                masterPassword = ""
                LogManager.i(TAG, "Vault reset complete")
            },
            onNavigateBack = onNavigateBack
        )
        return
    }

    // Safety check - if repository is null but we got here, show unlock screen
    if (repository == null) {
        LogManager.w(TAG, "Repository is null but isUnlocked=true, resetting state")
        isUnlocked = false
        return
    }

    // Handle system back gesture - lock vault and navigate back
    BackHandler {
        LogManager.d(TAG, "System back pressed - locking vault")
        VaultRepository.close()
        VaultLockManager.clearAndLock()
        isUnlocked = false
        masterPassword = ""
        repository = null
        onNavigateBack()
    }

    // Vault Content
    val entries by repository!!.getAllEntries().collectAsState(initial = emptyList())

    val filteredEntries = remember(entries, searchQuery, selectedCategory) {
        entries.filter { entry ->
            (searchQuery.isEmpty() || entry.title.contains(searchQuery, ignoreCase = true)) &&
                    (selectedCategory == null || entry.category == selectedCategory)
        }.let { filtered ->
            if (selectedCategory == null) {
                // When "All": Sort passwords → API keys → rest
                filtered.sortedBy { entry ->
                    when (entry.category) {
                        VaultCategory.PASSWORD.key -> 0
                        VaultCategory.API_KEY.key -> 1
                        else -> 2
                    }
                }
            } else {
                filtered
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.secure_vault)) },
                navigationIcon = {
                    IconButton(onClick = {
                        LogManager.d(TAG, "Navigating back from vault - locking")
                        VaultRepository.close()
                        VaultLockManager.clearAndLock()
                        isUnlocked = false
                        masterPassword = ""
                        repository = null
                        onNavigateBack()
                    }) {
                        Icon(Icons.Default.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = {
                        LogManager.d(TAG, "Navigating to vault settings")
                        onNavigateToVaultSettings()
                    }) {
                        Icon(Icons.Default.Settings, stringResource(R.string.vault_settings))
                    }
                    IconButton(onClick = { showChangePasswordDialog = true }) {
                        Icon(Icons.Default.Key, stringResource(R.string.change_password))
                    }
                    IconButton(onClick = {
                        LogManager.i(TAG, "User locking vault")
                        VaultRepository.close()
                        VaultLockManager.clearAndLock()
                        isUnlocked = false
                        masterPassword = ""
                        repository = null
                    }) {
                        Icon(Icons.Default.Lock, stringResource(R.string.lock_vault))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DarkBackground,
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = TextPrimary,
                    actionIconContentColor = AccentRed
                ),
                windowInsets = WindowInsets(0.dp)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = AccentPurple,
                contentColor = DarkBackground
            ) {
                Icon(Icons.Default.Add, stringResource(R.string.add_entry))
            }
        },
        containerColor = DarkBackground
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .pointerInput(Unit) {
                    // Reset auto-lock timer on any touch interaction
                    while (true) {
                        awaitPointerEventScope {
                            val event = awaitPointerEvent()
                            if (event.changes.isNotEmpty()) {
                                lastInteractionTime = System.currentTimeMillis()
                            }
                        }
                    }
                }
        ) {
            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentPurple,
                    unfocusedBorderColor = DarkSurfaceVariant
                )
            )

            // Category Filter: All | General | 2FA Codes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // "All" Chip
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text(stringResource(R.string.all)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentPurple,
                        selectedLabelColor = DarkBackground
                    )
                )

                // "General" chip - shows passwords
                FilterChip(
                    selected = selectedCategory == VaultCategory.PASSWORD.key,
                    onClick = {
                        selectedCategory = if (selectedCategory == VaultCategory.PASSWORD.key) null
                        else VaultCategory.PASSWORD.key
                    },
                    label = { Text(stringResource(R.string.category_general)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentPurple,
                        selectedLabelColor = DarkBackground
                    )
                )

                // "2FA Codes" Chip
                FilterChip(
                    selected = selectedCategory == VaultCategory.TOTP.key,
                    onClick = {
                        selectedCategory = if (selectedCategory == VaultCategory.TOTP.key) null
                        else VaultCategory.TOTP.key
                    },
                    label = { Text(stringResource(R.string.category_2fa)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentPurple,
                        selectedLabelColor = DarkBackground
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Entries List
            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            stringResource(R.string.no_entries),
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary
                        )
                        Text(
                            stringResource(R.string.tap_to_add),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredEntries, key = { it.id }) { entry ->
                        if (entry.category == VaultCategory.TOTP.key) {
                            // TOTP Entry with live code
                            TOTPEntryCard(
                                title = entry.title,
                                encryptedContent = entry.content,
                                decryptContent = { repository!!.decryptContent(it) },
                                onDelete = {
                                    scope.launch {
                                        repository!!.deleteEntry(entry.id)
                                    }
                                }
                            )
                        } else {
                            // Regular entry
                            VaultEntryCard(
                                entry = entry,
                                onCopy = {
                                    val decrypted = repository!!.decryptContent(entry.content)
                                    ClipboardHelper.copyWithAutoClear(context, decrypted, "Vault Entry")
                                    Toast.makeText(context, copiedToClipboardMsg, Toast.LENGTH_SHORT).show()
                                },
                                onDelete = {
                                    scope.launch {
                                        repository!!.deleteEntry(entry.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Add Entry Dialog
    if (showAddDialog) {
        AddEntryDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { title, content, category ->
                scope.launch {
                    LogManager.d(TAG, "Adding new entry: $title (category: $category)")
                    repository!!.addEntry(title, content, category)
                    LogManager.i(TAG, "Entry added successfully")
                    showAddDialog = false
                }
            }
        )
    }

    // Change Password Dialog
    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            onDismiss = { showChangePasswordDialog = false },
            onChangePassword = { currentPw, newPw ->
                scope.launch {
                    if (currentPw == masterPassword) {
                        LogManager.i(TAG, "Attempting password change...")
                        val newRepo = VaultRepository.changePassword(context, currentPw, newPw)
                        if (newRepo != null) {
                            repository = newRepo
                            masterPassword = newPw
                            showChangePasswordDialog = false
                            LogManager.i(TAG, "Password changed successfully")
                            Toast.makeText(context, passwordChangedMsg, Toast.LENGTH_SHORT).show()
                        } else {
                            LogManager.e(TAG, "Password change failed")
                            Toast.makeText(context, failedUnlockMsg, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        LogManager.w(TAG, "Password change failed - wrong current password")
                        Toast.makeText(context, wrongPasswordMsg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultUnlockScreen(
    masterPassword: String,
    onPasswordChange: (String) -> Unit,
    failedAttempts: Int,
    lockoutUntil: Long,
    onUnlock: () -> Unit,
    onResetVault: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    var showResetDialog by remember { mutableStateOf(false) }
    var showRecoveryScreen by remember { mutableStateOf(false) }
    var remainingSeconds by remember { mutableIntStateOf(0) }
    val hasRecoveryPhrase = remember { RecoveryPhraseGenerator.hasRecoveryPhrase(context) }

    // Show Recovery Screen (fullscreen) when requested
    if (showRecoveryScreen) {
        RecoveryPhraseScreen(
            onDismiss = { showRecoveryScreen = false },
            onRecoverySuccess = { newPassword ->
                VaultDatabase.deleteDatabase(context)
                RecoveryPhraseGenerator.clearRecoveryHash(context)
                showRecoveryScreen = false
                onResetVault()
            },
            onShowReset = {
                showRecoveryScreen = false
                showResetDialog = true
            }
        )
        return
    }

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
    val lockedSecondsText = stringResource(R.string.locked_seconds, remainingSeconds)
    val failedAttemptsText = stringResource(R.string.failed_attempts_count, failedAttempts)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.secure_vault)) },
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
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = if (isLockedOut) AccentRed else AccentRed,
                modifier = Modifier.size(80.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                stringResource(R.string.enter_master_password),
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )

            Text(
                stringResource(R.string.vault_encrypted),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            // Show lockout warning
            if (isLockedOut) {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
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
                            stringResource(R.string.too_many_attempts_wait, remainingSeconds),
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentRed
                        )
                    }
                }
            }

            // Show failed attempts count
            if (failedAttempts > 0 && !isLockedOut) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    failedAttemptsText,
                    style = MaterialTheme.typography.bodySmall,
                    color = AccentOrange
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            CryptoTextField(
                value = masterPassword,
                onValueChange = onPasswordChange,
                label = stringResource(R.string.master_password),
                isPassword = true
            )

            Spacer(modifier = Modifier.height(24.dp))

            CryptoButton(
                text = if (isLockedOut) lockedSecondsText else stringResource(R.string.unlock_vault),
                onClick = onUnlock,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLockedOut
            )

            Spacer(modifier = Modifier.height(16.dp))

            TextButton(onClick = {
                if (hasRecoveryPhrase) {
                    showRecoveryScreen = true
                } else {
                    showResetDialog = true
                }
            }) {
                Text(
                    stringResource(R.string.forgot_password),
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }

    // Reset Dialog (when no recovery phrase)
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.reset_vault)) },
            text = {
                Text(
                    stringResource(R.string.reset_vault_warning),
                    color = AccentRed
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        RecoveryPhraseGenerator.clearRecoveryHash(context)
                        onResetVault()
                        showResetDialog = false
                    }
                ) {
                    Text(stringResource(R.string.reset), color = AccentRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            containerColor = DarkSurface
        )
    }
}

@Composable
fun VaultEntryCard(
    entry: VaultEntry,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                val categoryDisplayName = VaultCategory.entries
                    .find { it.key == entry.category }
                    ?.let { stringResource(it.displayNameRes) }
                    ?: entry.category
                Text(
                    text = categoryDisplayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = AccentCyan
                )
            }

            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, stringResource(R.string.copy), tint = AccentPurple)
            }

            IconButton(onClick = { showDeleteConfirm = true }) {
                Icon(Icons.Default.Delete, stringResource(R.string.delete), tint = AccentRed)
            }
        }
    }

    val deleteEntryMsg = stringResource(R.string.delete_entry)
    val deleteConfirmMsg = stringResource(R.string.delete_confirm, entry.title)

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(deleteEntryMsg) },
            text = { Text(deleteConfirmMsg) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete()
                        showDeleteConfirm = false
                    }
                ) {
                    Text(stringResource(R.string.delete), color = AccentRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            containerColor = DarkSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntryDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(VaultCategory.GENERAL) }
    var expanded by remember { mutableStateOf(false) }

    // TOTP specific fields
    var totpSecret by remember { mutableStateOf("") }
    var totpIssuer by remember { mutableStateOf("") }
    var totpAccount by remember { mutableStateOf("") }

    val isTOTP = selectedCategory == VaultCategory.TOTP

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_entry)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Category selector first for TOTP
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it }
                ) {
                    OutlinedTextField(
                        value = stringResource(selectedCategory.displayNameRes),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.category)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        VaultCategory.entries.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(stringResource(category.displayNameRes)) },
                                onClick = {
                                    selectedCategory = category
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                if (isTOTP) {
                    // TOTP-specific fields
                    OutlinedTextField(
                        value = totpIssuer,
                        onValueChange = { totpIssuer = it },
                        label = { Text(stringResource(R.string.totp_issuer)) },
                        placeholder = { Text("Google, GitHub, etc.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = totpAccount,
                        onValueChange = { totpAccount = it },
                        label = { Text(stringResource(R.string.totp_account)) },
                        placeholder = { Text("user@example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = totpSecret,
                        onValueChange = { totpSecret = it.uppercase().filter { c -> c.isLetterOrDigit() } },
                        label = { Text(stringResource(R.string.totp_secret)) },
                        placeholder = { Text("JBSWY3DPEHPK3PXP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    // Regular entry fields
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.title)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text(stringResource(R.string.content_encrypted)) },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (isTOTP) {
                        // Create TOTP config and store it
                        val config = TOTPConfig(
                            secret = totpSecret,
                            issuer = totpIssuer.ifEmpty { null },
                            account = totpAccount.ifEmpty { null },
                            algorithm = "SHA1",
                            period = 30,
                            digits = 6
                        )
                        val entryTitle = totpIssuer.ifEmpty { totpAccount.ifEmpty { "2FA Code" } }
                        onAdd(entryTitle, config.toStorageString(), selectedCategory.key)
                    } else {
                        onAdd(title, content, selectedCategory.key)
                    }
                },
                enabled = if (isTOTP) totpSecret.isNotEmpty() else (title.isNotEmpty() && content.isNotEmpty())
            ) {
                Text(stringResource(R.string.add), color = AccentPurple)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        containerColor = DarkSurface
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultSetupScreen(
    onSetupComplete: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current

    // Setup flow: 0 = Password, 1 = Show Phrase, 2 = Verify Phrase
    var setupStep by remember { mutableIntStateOf(0) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var recoveryPhrase by remember { mutableStateOf<List<String>>(emptyList()) }
    var hasWrittenDown by remember { mutableStateOf(false) }
    var verificationIndices by remember { mutableStateOf(Pair(0, 0)) }
    var verifyWord1 by remember { mutableStateOf("") }
    var verifyWord2 by remember { mutableStateOf("") }

    val passwordsMatch = password == confirmPassword && password.isNotEmpty()
    val isValidPassword = password.length >= 4

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.secure_vault)) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (setupStep > 0) setupStep-- else onNavigateBack()
                    }) {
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
        when (setupStep) {
            // Step 0: Create Password
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = AccentPurple,
                        modifier = Modifier.size(80.dp)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        stringResource(R.string.create_master_password),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )

                    Text(
                        stringResource(R.string.master_password_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    CryptoTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = stringResource(R.string.master_password),
                        isPassword = true
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    CryptoTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = stringResource(R.string.confirm_password),
                        isPassword = true
                    )

                    if (confirmPassword.isNotEmpty() && !passwordsMatch) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.passwords_dont_match),
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentRed
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    CryptoButton(
                        text = stringResource(R.string.next),
                        onClick = {
                            recoveryPhrase = RecoveryPhraseGenerator.generatePhrase()
                            verificationIndices = RecoveryPhraseGenerator.getVerificationIndices()
                            setupStep = 1
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = passwordsMatch && isValidPassword
                    )
                }
            }

            // Step 1: Show Recovery Phrase
            1 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        tint = AccentOrange,
                        modifier = Modifier.size(60.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        stringResource(R.string.recovery_phrase_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )

                    Text(
                        stringResource(R.string.recovery_phrase_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // 2x6 Grid for 12 words
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            for (row in 0..5) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    // Left column
                                    val leftIdx = row
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${leftIdx + 1}.",
                                            color = TextSecondary,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.width(24.dp)
                                        )
                                        Text(
                                            recoveryPhrase.getOrElse(leftIdx) { "" },
                                            color = AccentCyan,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(16.dp))

                                    // Right column
                                    val rightIdx = row + 6
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${rightIdx + 1}.",
                                            color = TextSecondary,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.width(24.dp)
                                        )
                                        Text(
                                            recoveryPhrase.getOrElse(rightIdx) { "" },
                                            color = AccentCyan,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                if (row < 5) Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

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
                                stringResource(R.string.recovery_phrase_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentRed
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = hasWrittenDown,
                            onCheckedChange = { hasWrittenDown = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = AccentPurple,
                                uncheckedColor = TextSecondary
                            )
                        )
                        Text(
                            stringResource(R.string.i_have_written_down),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    CryptoButton(
                        text = stringResource(R.string.next),
                        onClick = { setupStep = 2 },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = hasWrittenDown
                    )
                }
            }

            // Step 2: Verify Recovery Phrase
            2 -> {
                val (idx1, idx2) = verificationIndices
                val isVerified = verifyWord1.lowercase().trim() == recoveryPhrase[idx1] &&
                        verifyWord2.lowercase().trim() == recoveryPhrase[idx2]

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = AccentGreen,
                        modifier = Modifier.size(60.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        stringResource(R.string.verify_phrase_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )

                    Text(
                        stringResource(R.string.verify_phrase_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    OutlinedTextField(
                        value = verifyWord1,
                        onValueChange = { verifyWord1 = it },
                        label = { Text(stringResource(R.string.word_number, idx1 + 1)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentPurple,
                            unfocusedBorderColor = DarkSurfaceVariant
                        )
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = verifyWord2,
                        onValueChange = { verifyWord2 = it },
                        label = { Text(stringResource(R.string.word_number, idx2 + 1)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentPurple,
                            unfocusedBorderColor = DarkSurfaceVariant
                        )
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    CryptoButton(
                        text = stringResource(R.string.create_vault),
                        onClick = {
                            // Store recovery phrase hash and create vault
                            RecoveryPhraseGenerator.storeRecoveryHash(context, recoveryPhrase)
                            onSetupComplete(password)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = isVerified
                    )

                    if (verifyWord1.isNotEmpty() && verifyWord2.isNotEmpty() && !isVerified) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.words_dont_match),
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentRed
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onChangePassword: (currentPassword: String, newPassword: String) -> Unit
) {
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmNewPassword by remember { mutableStateOf("") }

    val passwordsMatch = newPassword == confirmNewPassword && newPassword.isNotEmpty()
    val isValidPassword = newPassword.length >= 4

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.change_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    label = { Text(stringResource(R.string.current_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text(stringResource(R.string.new_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = confirmNewPassword,
                    onValueChange = { confirmNewPassword = it },
                    label = { Text(stringResource(R.string.confirm_new_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (confirmNewPassword.isNotEmpty() && !passwordsMatch) {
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
                onClick = { onChangePassword(currentPassword, newPassword) },
                enabled = currentPassword.isNotEmpty() && passwordsMatch && isValidPassword
            ) {
                Text(stringResource(R.string.change_password), color = AccentPurple)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        containerColor = DarkSurface
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryPhraseScreen(
    onDismiss: () -> Unit,
    onRecoverySuccess: (newPassword: String) -> Unit,
    onShowReset: () -> Unit
) {
    val context = LocalContext.current
    var recoveryWords by remember { mutableStateOf(List(12) { "" }) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(0) } // 0 = enter words, 1 = set new password
    var verificationError by remember { mutableStateOf(false) }

    val passwordsMatch = newPassword == confirmPassword && newPassword.isNotEmpty()
    val isValidPassword = newPassword.length >= 4
    val allWordsEntered = recoveryWords.all { it.isNotEmpty() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (step == 0) stringResource(R.string.enter_recovery_phrase)
                        else stringResource(R.string.set_new_password)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (step > 0) step = 0 else onDismiss()
                    }) {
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
        when (step) {
            // Step 0: Enter 12 words
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        tint = AccentOrange,
                        modifier = Modifier.size(60.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        stringResource(R.string.enter_all_12_words),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // 2x6 Grid for 12 word inputs
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            for (row in 0..5) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Left column (1-6)
                                    val leftIdx = row
                                    OutlinedTextField(
                                        value = recoveryWords[leftIdx],
                                        onValueChange = { word ->
                                            recoveryWords = recoveryWords.toMutableList().also {
                                                it[leftIdx] = word.lowercase().filter { c -> c.isLetter() }
                                            }
                                            verificationError = false
                                        },
                                        label = { Text("${leftIdx + 1}.") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = AccentPurple,
                                            unfocusedBorderColor = DarkSurfaceVariant
                                        )
                                    )

                                    // Right column (7-12)
                                    val rightIdx = row + 6
                                    OutlinedTextField(
                                        value = recoveryWords[rightIdx],
                                        onValueChange = { word ->
                                            recoveryWords = recoveryWords.toMutableList().also {
                                                it[rightIdx] = word.lowercase().filter { c -> c.isLetter() }
                                            }
                                            verificationError = false
                                        },
                                        label = { Text("${rightIdx + 1}.") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = AccentPurple,
                                            unfocusedBorderColor = DarkSurfaceVariant
                                        )
                                    )
                                }
                                if (row < 5) Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }

                    if (verificationError) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.recovery_phrase_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentRed
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    TextButton(onClick = onShowReset) {
                        Text(
                            stringResource(R.string.dont_have_phrase),
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    CryptoButton(
                        text = stringResource(R.string.verify),
                        onClick = {
                            if (RecoveryPhraseGenerator.verifyPhrase(context, recoveryWords)) {
                                step = 1
                            } else {
                                verificationError = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = allWordsEntered
                    )
                }
            }

            // Step 1: Set new password
            1 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = AccentGreen,
                        modifier = Modifier.size(80.dp)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        stringResource(R.string.phrase_verified_set_password),
                        style = MaterialTheme.typography.bodyLarge,
                        color = AccentGreen,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    CryptoTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = stringResource(R.string.new_password),
                        isPassword = true
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    CryptoTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = stringResource(R.string.confirm_new_password),
                        isPassword = true
                    )

                    if (confirmPassword.isNotEmpty() && !passwordsMatch) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.passwords_dont_match),
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentRed
                        )
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    CryptoButton(
                        text = stringResource(R.string.recover_vault),
                        onClick = { onRecoverySuccess(newPassword) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = passwordsMatch && isValidPassword
                    )
                }
            }
        }
    }
}

@Composable
fun VaultSettingsDialog(
    onDismiss: () -> Unit,
    masterPassword: String,
    onVaultLock: () -> Unit
) {
    val context = LocalContext.current
    var showImportDialog by remember { mutableStateOf(false) }
    var importPassword by remember { mutableStateOf("") }
    var selectedImportUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val backupExportedMsg = stringResource(R.string.backup_exported)
    val backupFailedMsg = stringResource(R.string.backup_failed)
    val backupImportedMsg = stringResource(R.string.backup_imported)
    val importFailedMsg = stringResource(R.string.import_failed)
    val wrongPasswordMsg = stringResource(R.string.wrong_password)

    // File picker for import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            selectedImportUri = it
            showImportDialog = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vault_settings)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Export Backup
                OutlinedButton(
                    onClick = {
                        LogManager.i(TAG, "Exporting vault backup")
                        val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
                        val timestamp = dateFormat.format(Date())
                        val backupName = "securebox_backup_$timestamp.db"

                        val cacheDir = context.cacheDir
                        val backupFile = File(cacheDir, backupName)

                        if (VaultDatabase.exportDatabase(context, backupFile.absolutePath)) {
                            // Share the backup file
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

                            // Reopen database after export
                            VaultDatabase.getDatabase(context, masterPassword)
                        } else {
                            Toast.makeText(context, backupFailedMsg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan)
                ) {
                    Icon(Icons.Default.Upload, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.export_backup))
                }

                // Import Backup
                OutlinedButton(
                    onClick = { importLauncher.launch("*/*") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentOrange)
                ) {
                    Icon(Icons.Default.Download, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.import_backup))
                }

                Divider(color = DarkSurfaceVariant)

                // Database info
                val dbSize = VaultDatabase.getDatabaseSize(context)
                val sizeText = when {
                    dbSize < 1024 -> "$dbSize B"
                    dbSize < 1024 * 1024 -> "${dbSize / 1024} KB"
                    else -> "${dbSize / (1024 * 1024)} MB"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.database_size), color = TextSecondary)
                    Text(sizeText, color = TextPrimary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close), color = AccentPurple)
            }
        },
        containerColor = DarkSurface
    )

    // Import password dialog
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
                                // Copy to temp file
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
                                    onVaultLock() // Lock vault to force re-login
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
}
