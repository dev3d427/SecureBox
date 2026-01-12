package com.securebox.settings

import androidx.compose.runtime.mutableStateOf
import com.securebox.logging.LogManager
import java.util.Arrays

/**
 * Global lock state manager for the vault.
 * Used to trigger vault lock from anywhere in the app (e.g., from MainActivity's onPause).
 * Also holds the master password in memory for use by VaultSettingsScreen.
 *
 * SECURITY: Password is stored as CharArray and securely wiped when cleared.
 */
object VaultLockManager {
    private const val TAG = "VaultLockManager"

    /**
     * Flag indicating that the vault should be locked.
     * VaultScreen observes this and locks when true.
     */
    var shouldLock = mutableStateOf(false)
        private set

    /**
     * Global unlock state - persists across navigation within the app.
     * This allows navigating to VaultSettings and back without re-entering password.
     */
    var isVaultUnlocked = mutableStateOf(false)
        private set

    /**
     * Current master password (only held in memory while vault is unlocked).
     * Stored as CharArray for secure memory wiping.
     * Cleared when vault is locked.
     */
    @Volatile
    private var masterPassword: CharArray? = null

    /**
     * Mark vault as unlocked. Called after successful password verification.
     */
    fun unlockVault(password: String) {
        LogManager.i(TAG, "unlockVault() - vault unlocked")
        setPassword(password)
        isVaultUnlocked.value = true
    }

    /**
     * Trigger vault lock. Called when app goes to background.
     */
    fun lockVault() {
        LogManager.i(TAG, "lockVault() called - triggering vault lock")
        shouldLock.value = true
        isVaultUnlocked.value = false
        clearPassword()
    }

    /**
     * Reset the lock flag after VaultScreen has processed it.
     */
    fun resetLockFlag() {
        LogManager.d(TAG, "resetLockFlag() - clearing lock trigger")
        shouldLock.value = false
    }

    /**
     * Store the master password when vault is unlocked.
     * Only kept in memory, never persisted.
     * SECURITY: Creates a copy of the password as CharArray.
     */
    fun setPassword(password: String) {
        LogManager.d(TAG, "setPassword() - storing password in memory")
        // Clear any existing password first
        clearPasswordInternal()
        // Store as CharArray (copy to prevent external modification)
        masterPassword = password.toCharArray()
    }

    /**
     * Get the current master password as String.
     * Returns null if vault is locked.
     * Note: Caller should minimize time the String is held in memory.
     */
    fun getPassword(): String? {
        return masterPassword?.let { String(it) }
    }

    /**
     * Get the current master password as CharArray.
     * Returns null if vault is locked.
     * SECURITY: Returns a copy - caller is responsible for wiping it after use.
     */
    fun getPasswordAsCharArray(): CharArray? {
        return masterPassword?.copyOf()
    }

    /**
     * Clear the password from memory and mark vault as locked.
     * Used for auto-lock and manual lock within VaultScreen.
     * Does NOT set shouldLock flag (used for internal locking).
     */
    fun clearAndLock() {
        LogManager.d(TAG, "clearAndLock() - clearing password and marking vault locked")
        isVaultUnlocked.value = false
        clearPasswordInternal()
    }

    /**
     * Clear the password from memory.
     * Called when vault is locked.
     * SECURITY: Overwrites the CharArray before nulling reference.
     */
    fun clearPassword() {
        LogManager.d(TAG, "clearPassword() - securely clearing password from memory")
        clearPasswordInternal()
    }

    /**
     * Internal method to securely wipe password from memory.
     */
    private fun clearPasswordInternal() {
        masterPassword?.let { pwd ->
            // Overwrite with zeros before releasing
            Arrays.fill(pwd, '\u0000')
        }
        masterPassword = null
    }
}
