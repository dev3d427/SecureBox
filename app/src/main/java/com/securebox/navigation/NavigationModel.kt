package com.securebox.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.securebox.R

/**
 * Defines the main navigation tabs for SecureBox Privacy Suite
 */
sealed class MainTab(
    val route: String,
    val titleRes: Int,
    val outlinedIcon: ImageVector,
    val filledIcon: ImageVector
) {
    object Crypto : MainTab(
        route = "crypto",
        titleRes = R.string.tab_crypto,
        outlinedIcon = Icons.Outlined.Lock,
        filledIcon = Icons.Filled.Lock
    )

    object Security : MainTab(
        route = "security",
        titleRes = R.string.tab_security,
        outlinedIcon = Icons.Outlined.Key,
        filledIcon = Icons.Filled.Key
    )

    object Media : MainTab(
        route = "media",
        titleRes = R.string.tab_media,
        outlinedIcon = Icons.Outlined.PhotoCamera,
        filledIcon = Icons.Filled.PhotoCamera
    )

    object Privacy : MainTab(
        route = "privacy",
        titleRes = R.string.tab_privacy,
        outlinedIcon = Icons.Outlined.Shield,
        filledIcon = Icons.Filled.Shield
    )

    object Settings : MainTab(
        route = "settings",
        titleRes = R.string.tab_settings,
        outlinedIcon = Icons.Outlined.Settings,
        filledIcon = Icons.Filled.Settings
    )

    companion object {
        val tabs: List<MainTab>
            get() = listOf(Crypto, Security, Media, Privacy, Settings)
    }
}

/**
 * Defines all screens/routes in the app
 */
sealed class Screen(val route: String) {
    // Crypto tab screens
    object TextEncrypt : Screen("text_encrypt")
    object FileEncrypt : Screen("file_encrypt")
    object Hash : Screen("hash")

    // Security tab screens
    object Password : Screen("password")
    object Vault : Screen("vault")
    object VaultSettings : Screen("vault_settings")
    object SecureNotes : Screen("secure_notes")
    object NoteEditor : Screen("note_editor/{noteId}") {
        fun createRoute(noteId: Long = -1L) = "note_editor/$noteId"
    }

    // Media tab screens
    object QRCode : Screen("qr_code")
    object ExifViewer : Screen("exif_viewer")

    // Privacy tab screens
    object SecureShare : Screen("secure_share")
}
