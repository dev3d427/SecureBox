package com.securebox.settings

import android.content.Context
import android.content.SharedPreferences
import com.securebox.logging.LogManager

/**
 * Manages vault-specific settings using SharedPreferences.
 * Settings include auto-lock timeout and lock-on-background behavior.
 */
object VaultSettingsManager {
    private const val TAG = "VaultSettingsManager"
    private const val PREFS_NAME = "vault_settings"
    private const val KEY_AUTO_LOCK_TIMEOUT = "auto_lock_timeout"
    private const val KEY_LOCK_ON_BACKGROUND = "lock_on_background"

    private lateinit var prefs: SharedPreferences

    // Default values
    private const val DEFAULT_AUTO_LOCK_TIMEOUT = 5 // 5 minutes
    private const val DEFAULT_LOCK_ON_BACKGROUND = false

    /**
     * Initialize the VaultSettingsManager with application context.
     * Must be called before using any other methods.
     */
    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        LogManager.d(TAG, "VaultSettingsManager initialized")
    }

    /**
     * Auto-lock timeout in minutes.
     * 0 = never, 1/5/15/30 = minutes until auto-lock
     */
    var autoLockTimeout: Int
        get() {
            val timeout = prefs.getInt(KEY_AUTO_LOCK_TIMEOUT, DEFAULT_AUTO_LOCK_TIMEOUT)
            LogManager.d(TAG, "getAutoLockTimeout: $timeout minutes")
            return timeout
        }
        set(value) {
            LogManager.i(TAG, "setAutoLockTimeout: $value minutes")
            prefs.edit().putInt(KEY_AUTO_LOCK_TIMEOUT, value).apply()
        }

    /**
     * Whether to lock the vault when the app goes to background.
     */
    var lockOnBackground: Boolean
        get() {
            val lock = prefs.getBoolean(KEY_LOCK_ON_BACKGROUND, DEFAULT_LOCK_ON_BACKGROUND)
            LogManager.d(TAG, "getLockOnBackground: $lock")
            return lock
        }
        set(value) {
            LogManager.i(TAG, "setLockOnBackground: $value")
            prefs.edit().putBoolean(KEY_LOCK_ON_BACKGROUND, value).apply()
        }

    /**
     * Available auto-lock timeout options in minutes.
     * 0 represents "Never"
     */
    val timeoutOptions = listOf(0, 1, 5, 15, 30)
}
