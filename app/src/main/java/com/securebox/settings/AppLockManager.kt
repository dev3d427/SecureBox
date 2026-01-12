package com.securebox.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.securebox.logging.LogManager
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Manages App Lock functionality including:
 * - App password storage and verification
 * - Biometric settings
 * - Lock state management
 */
object AppLockManager {
    private const val TAG = "AppLockManager"
    private const val PREFS_NAME = "app_lock_prefs"
    private const val KEY_PASSWORD_HASH = "password_hash"
    private const val KEY_PASSWORD_SALT = "password_salt"
    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
    private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
    private const val KEY_LOCKOUT_UNTIL = "lockout_until"

    private const val PBKDF2_ITERATIONS = 100_000
    private const val HASH_LENGTH = 256

    private lateinit var encryptedPrefs: SharedPreferences

    // Lock state - observed by UI
    val isAppLocked = mutableStateOf(true)

    // Settings state
    val isAppLockEnabled = mutableStateOf(false)
    val isBiometricEnabled = mutableStateOf(false)

    // Brute-force protection state
    val failedAttempts = mutableStateOf(0)
    val lockoutUntil = mutableStateOf(0L)

    /**
     * Initialize AppLockManager with encrypted preferences.
     * Must be called before using any other methods.
     */
    fun init(context: Context) {
        LogManager.d(TAG, "Initializing AppLockManager")

        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        encryptedPrefs = EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        // Load settings
        isAppLockEnabled.value = encryptedPrefs.getBoolean(KEY_APP_LOCK_ENABLED, false)
        isBiometricEnabled.value = encryptedPrefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)

        // Load brute-force protection state
        failedAttempts.value = encryptedPrefs.getInt(KEY_FAILED_ATTEMPTS, 0)
        lockoutUntil.value = encryptedPrefs.getLong(KEY_LOCKOUT_UNTIL, 0L)

        // Set initial lock state
        isAppLocked.value = isAppLockEnabled.value

        LogManager.i(TAG, "AppLockManager initialized - Lock enabled: ${isAppLockEnabled.value}, Biometric: ${isBiometricEnabled.value}, Failed attempts: ${failedAttempts.value}")
    }

    /**
     * Check if app lock password has been set.
     */
    fun hasPassword(): Boolean {
        return encryptedPrefs.contains(KEY_PASSWORD_HASH)
    }

    /**
     * Set the app lock password.
     * Hashes the password with PBKDF2 and stores it securely.
     */
    fun setPassword(password: String): Boolean {
        LogManager.i(TAG, "Setting app lock password")

        try {
            val salt = ByteArray(16)
            SecureRandom().nextBytes(salt)

            val hash = hashPassword(password, salt)

            encryptedPrefs.edit()
                .putString(KEY_PASSWORD_HASH, hash.toHexString())
                .putString(KEY_PASSWORD_SALT, salt.toHexString())
                .putBoolean(KEY_APP_LOCK_ENABLED, true)
                .apply()

            isAppLockEnabled.value = true
            LogManager.i(TAG, "App lock password set successfully")
            return true
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to set password: ${e.message}")
            return false
        }
    }

    /**
     * Verify the provided password against stored hash.
     */
    fun verifyPassword(password: String): Boolean {
        LogManager.d(TAG, "Verifying app lock password")

        val storedHash = encryptedPrefs.getString(KEY_PASSWORD_HASH, null) ?: return false
        val saltHex = encryptedPrefs.getString(KEY_PASSWORD_SALT, null) ?: return false
        val salt = saltHex.hexToByteArray()

        val inputHash = hashPassword(password, salt)
        val isValid = inputHash.toHexString() == storedHash

        LogManager.d(TAG, "Password verification: ${if (isValid) "success" else "failed"}")
        return isValid
    }

    /**
     * Change the app lock password.
     */
    fun changePassword(currentPassword: String, newPassword: String): Boolean {
        if (!verifyPassword(currentPassword)) {
            LogManager.w(TAG, "Cannot change password - current password incorrect")
            return false
        }
        return setPassword(newPassword)
    }

    /**
     * Remove app lock password and disable app lock.
     */
    fun removePassword() {
        LogManager.i(TAG, "Removing app lock password")

        encryptedPrefs.edit()
            .remove(KEY_PASSWORD_HASH)
            .remove(KEY_PASSWORD_SALT)
            .putBoolean(KEY_APP_LOCK_ENABLED, false)
            .putBoolean(KEY_BIOMETRIC_ENABLED, false)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()

        isAppLockEnabled.value = false
        isBiometricEnabled.value = false
        isAppLocked.value = false
        failedAttempts.value = 0
        lockoutUntil.value = 0L
    }

    /**
     * Enable/disable biometric authentication.
     */
    fun setBiometricEnabled(enabled: Boolean) {
        LogManager.i(TAG, "Biometric authentication ${if (enabled) "enabled" else "disabled"}")

        encryptedPrefs.edit()
            .putBoolean(KEY_BIOMETRIC_ENABLED, enabled)
            .apply()

        isBiometricEnabled.value = enabled
    }

    /**
     * Unlock the app (called after successful authentication).
     */
    fun unlockApp() {
        LogManager.i(TAG, "App unlocked")
        isAppLocked.value = false
    }

    /**
     * Lock the app (called when app goes to background or on demand).
     */
    fun lockApp() {
        if (isAppLockEnabled.value) {
            LogManager.i(TAG, "App locked")
            isAppLocked.value = true
        }
    }

    // ============== Brute-Force Protection ==============

    /**
     * Check if currently locked out due to too many failed attempts.
     */
    fun isLockedOut(): Boolean {
        return System.currentTimeMillis() < lockoutUntil.value
    }

    /**
     * Get remaining lockout time in seconds.
     */
    fun getRemainingLockoutSeconds(): Int {
        val remaining = lockoutUntil.value - System.currentTimeMillis()
        return if (remaining > 0) (remaining / 1000).toInt() else 0
    }

    /**
     * Calculate lockout duration based on number of failed attempts.
     */
    private fun getLockoutDuration(attempts: Int): Long = when {
        attempts >= 7 -> 5 * 60 * 1000L  // 5 minutes
        attempts >= 5 -> 60 * 1000L      // 1 minute
        attempts >= 3 -> 30 * 1000L      // 30 seconds
        else -> 0L
    }

    /**
     * Record a failed unlock attempt and apply lockout if needed.
     */
    fun recordFailedAttempt() {
        failedAttempts.value++
        LogManager.w(TAG, "Failed app unlock attempt #${failedAttempts.value}")

        encryptedPrefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, failedAttempts.value)
            .apply()

        val lockoutDuration = getLockoutDuration(failedAttempts.value)
        if (lockoutDuration > 0) {
            lockoutUntil.value = System.currentTimeMillis() + lockoutDuration
            encryptedPrefs.edit()
                .putLong(KEY_LOCKOUT_UNTIL, lockoutUntil.value)
                .apply()
            LogManager.w(TAG, "App lock lockout activated for ${lockoutDuration / 1000} seconds")
        }
    }

    /**
     * Reset failed attempts counter (called after successful unlock).
     */
    fun resetFailedAttempts() {
        if (failedAttempts.value > 0 || lockoutUntil.value > 0) {
            LogManager.i(TAG, "Resetting failed attempts counter")
            failedAttempts.value = 0
            lockoutUntil.value = 0L
            encryptedPrefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .apply()
        }
    }

    // ============== Helper Functions ==============
    private fun hashPassword(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_LENGTH)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToByteArray(): ByteArray {
        return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}
