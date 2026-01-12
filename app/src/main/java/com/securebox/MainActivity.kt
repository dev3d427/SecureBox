package com.securebox

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.securebox.logging.LogManager
import com.securebox.navigation.MainTab
import com.securebox.navigation.Screen
import com.securebox.security.SecurityManager
import com.securebox.settings.AppLockManager
import com.securebox.settings.BackupManager
import com.securebox.settings.LanguageManager
import com.securebox.settings.VaultLockManager
import com.securebox.settings.VaultSettingsManager
import com.securebox.ui.components.SecureBoxBottomNavigation
import com.securebox.ui.screens.*
import com.securebox.ui.screens.tabs.*
import com.securebox.ui.theme.*

private const val TAG = "MainActivity"

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        // Load SQLCipher native library (required for 16KB page size support)
        System.loadLibrary("sqlcipher")

        // Initialize LogManager first (before LanguageManager uses it)
        LogManager.init(newBase)
        LogManager.i(TAG, "App starting")

        // Initialize language manager and apply saved locale
        LanguageManager.init(newBase)
        val localizedContext = LanguageManager.getLocalizedContext(newBase)
        LogManager.d(TAG, "Applying localized context")
        super.attachBaseContext(localizedContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LogManager.d(TAG, "onCreate called")

        // Initialize VaultSettingsManager
        VaultSettingsManager.init(this)

        // Initialize AppLockManager
        AppLockManager.init(this)

        // Initialize BackupManager
        BackupManager.init(this)

        // FLAG_SECURE: Prevent screenshots and screen recording (if enabled)
        updateScreenshotBlocking()

        // Perform security checks
        val securityStatus = SecurityManager.checkSecurity(this)

        enableEdgeToEdge()
        setContent {
            SecureBoxTheme {
                SecureBoxApp(securityStatus = securityStatus)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        LogManager.d(TAG, "onPause called")

        // Lock app when going to background
        AppLockManager.lockApp()

        // Auto-lock vault when app goes to background (if enabled)
        if (VaultSettingsManager.lockOnBackground) {
            LogManager.i(TAG, "Lock on background enabled - triggering vault lock")
            VaultLockManager.lockVault()
        }
    }

    override fun onDestroy() {
        LogManager.d(TAG, "onDestroy called")
        // Clear password from memory on destroy
        VaultLockManager.clearPassword()
        super.onDestroy()
    }

    fun updateScreenshotBlocking() {
        if (LanguageManager.screenshotBlocking.value) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
            LogManager.i(TAG, "FLAG_SECURE enabled - screenshots blocked")
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            LogManager.i(TAG, "FLAG_SECURE disabled - screenshots allowed")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecureBoxApp(securityStatus: SecurityManager.SecurityStatus) {
    val navController = rememberNavController()
    var showSecurityWarning by remember { mutableStateOf(securityStatus.hasThreat) }

    // Current tab state - persisted across configuration changes
    var currentTab by rememberSaveable { mutableStateOf(MainTab.Crypto.route) }

    // App Lock State
    val isAppLocked by AppLockManager.isAppLocked
    val isAppLockEnabled by AppLockManager.isAppLockEnabled

    // Show App Lock Screen if enabled and locked
    if (isAppLockEnabled && isAppLocked) {
        AppLockScreen(
            onUnlocked = {
                // App is now unlocked, navigation will show
            }
        )
        return
    }

    // Security warning dialog
    if (showSecurityWarning) {
        SecurityWarningDialog(
            securityStatus = securityStatus,
            onDismiss = { showSecurityWarning = false }
        )
    }

    // Get current route to determine if we're on a tab or feature screen
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Determine if bottom bar should be shown (only on tab screens)
    val showBottomBar = currentRoute in MainTab.tabs.map { it.route }

    Scaffold(
        containerColor = DarkBackground,
        bottomBar = {
            if (showBottomBar) {
                SecureBoxBottomNavigation(
                    currentTab = MainTab.tabs.find { it.route == currentTab } ?: MainTab.Crypto,
                    onTabSelected = { tab ->
                        currentTab = tab.route
                        navController.navigate(tab.route) {
                            // Pop up to the start destination to avoid building up a large stack
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            // Avoid multiple copies of the same destination
                            launchSingleTop = true
                            // Restore state when reselecting a previously selected tab
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        NavHost(
            navController = navController,
            startDestination = MainTab.Crypto.route,
            modifier = Modifier.padding(paddingValues)
        ) {
            // Tab Screens
            composable(MainTab.Crypto.route) {
                CryptoTabScreen(
                    onNavigateToTextEncrypt = { navController.navigate(Screen.TextEncrypt.route) },
                    onNavigateToFileEncrypt = { navController.navigate(Screen.FileEncrypt.route) },
                    onNavigateToHash = { navController.navigate(Screen.Hash.route) }
                )
            }

            composable(MainTab.Security.route) {
                SecurityTabScreen(
                    onNavigateToPassword = { navController.navigate(Screen.Password.route) },
                    onNavigateToVault = { navController.navigate(Screen.Vault.route) },
                    onNavigateToSecureNotes = { navController.navigate(Screen.SecureNotes.route) }
                )
            }

            composable(MainTab.Media.route) {
                MediaTabScreen(
                    onNavigateToQRCode = { navController.navigate(Screen.QRCode.route) },
                    onNavigateToExifViewer = { navController.navigate(Screen.ExifViewer.route) }
                )
            }

            composable(MainTab.Privacy.route) {
                PrivacyTabScreen(
                    onNavigateToSecureShare = { navController.navigate(Screen.SecureShare.route) }
                )
            }

            composable(MainTab.Settings.route) {
                SettingsScreen(onNavigateBack = { navController.popBackStack() })
            }

            // Feature Screens - Crypto
            composable(Screen.TextEncrypt.route) {
                TextEncryptScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(Screen.FileEncrypt.route) {
                FileEncryptScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(Screen.Hash.route) {
                HashScreen(onNavigateBack = { navController.popBackStack() })
            }

            // Feature Screens - Security
            composable(Screen.Password.route) {
                PasswordScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(Screen.Vault.route) {
                VaultScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToVaultSettings = { navController.navigate(Screen.VaultSettings.route) }
                )
            }

            composable(Screen.VaultSettings.route) {
                val masterPassword = VaultLockManager.getPassword()
                if (masterPassword != null) {
                    VaultSettingsScreen(
                        masterPassword = masterPassword,
                        onNavigateBack = { navController.popBackStack() },
                        onVaultLock = {
                            VaultLockManager.lockVault()
                            navController.popBackStack(Screen.Vault.route, inclusive = false)
                        }
                    )
                } else {
                    // If no password, navigate back to vault
                    LaunchedEffect(Unit) {
                        navController.popBackStack(Screen.Vault.route, inclusive = false)
                    }
                }
            }

            composable(Screen.SecureNotes.route) {
                SecureNotesScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToEditor = { noteId ->
                        navController.navigate("note_editor/$noteId")
                    }
                )
            }

            composable("note_editor/{noteId}") { backStackEntry ->
                val noteId = backStackEntry.arguments?.getString("noteId")?.toLongOrNull() ?: -1L
                NoteEditorScreen(
                    noteId = noteId,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            // Feature Screens - Media
            composable(Screen.QRCode.route) {
                QRCodeScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(Screen.ExifViewer.route) {
                ExifViewerScreen(onNavigateBack = { navController.popBackStack() })
            }

            // Feature Screens - Privacy
            composable(Screen.SecureShare.route) {
                SecureShareScreen(onNavigateBack = { navController.popBackStack() })
            }
        }
    }
}

@Composable
fun SecurityWarningDialog(
    securityStatus: SecurityManager.SecurityStatus,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = AccentOrange,
                    modifier = Modifier.size(48.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.security_warning_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.security_warning_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Show detected threats
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            DarkSurfaceVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp)
                ) {
                    securityStatus.threats.forEach { threat ->
                        val threatText = when (threat) {
                            "ROOT_DETECTED" -> stringResource(R.string.threat_root)
                            "FRIDA_DETECTED" -> stringResource(R.string.threat_frida)
                            "EMULATOR_DETECTED" -> stringResource(R.string.threat_emulator)
                            "DEBUGGABLE_RELEASE" -> stringResource(R.string.threat_debuggable)
                            else -> threat
                        }
                        Text(
                            text = "• $threatText",
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentRed
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) {
                    Text(
                        text = stringResource(R.string.understood),
                        color = DarkBackground
                    )
                }
            }
        }
    }
}
