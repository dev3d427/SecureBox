package com.securebox.settings

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.mutableStateOf
import com.securebox.logging.LogManager
import java.util.Locale

private const val TAG = "LanguageManager"

enum class AppLanguage(val code: String, val displayName: String, val nativeName: String) {
    ENGLISH("en", "English", "English"),
    GERMAN("de", "German", "Deutsch"),
    FRENCH("fr", "French", "Français"),
    RUSSIAN("ru", "Russian", "Русский")
}

object LanguageManager {
    private const val PREFS_NAME = "crypto_toolkit_prefs"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_SCREENSHOT_BLOCKING = "screenshot_blocking"
    private const val KEY_CLIPBOARD_CLEAR_SECONDS = "clipboard_clear_seconds"

    val currentLanguage = mutableStateOf(AppLanguage.ENGLISH)
    val screenshotBlocking = mutableStateOf(true)
    val clipboardClearSeconds = mutableStateOf(30)

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedCode = prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code)
        val language = AppLanguage.entries.find { it.code == savedCode } ?: AppLanguage.ENGLISH
        currentLanguage.value = language
        LogManager.i(TAG, "Initialized with language: ${language.displayName} (${language.code})")

        // Load screenshot blocking setting (default: true)
        screenshotBlocking.value = prefs.getBoolean(KEY_SCREENSHOT_BLOCKING, true)
        LogManager.i(TAG, "Screenshot blocking: ${screenshotBlocking.value}")

        // Load clipboard clear setting (default: 30 seconds)
        clipboardClearSeconds.value = prefs.getInt(KEY_CLIPBOARD_CLEAR_SECONDS, 30)
        LogManager.i(TAG, "Clipboard auto-clear: ${clipboardClearSeconds.value}s")
    }

    fun setScreenshotBlocking(context: Context, enabled: Boolean) {
        LogManager.i(TAG, "Screenshot blocking changed: $enabled")
        screenshotBlocking.value = enabled

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_SCREENSHOT_BLOCKING, enabled).apply()
    }

    fun setClipboardClearSeconds(context: Context, seconds: Int) {
        LogManager.i(TAG, "Clipboard auto-clear changed: ${seconds}s")
        clipboardClearSeconds.value = seconds

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_CLIPBOARD_CLEAR_SECONDS, seconds).apply()
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        LogManager.i(TAG, "Language change requested: ${language.displayName} (${language.code})")
        currentLanguage.value = language

        // Save to preferences synchronously
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val success = prefs.edit().putString(KEY_LANGUAGE, language.code).commit()
        if (success) {
            LogManager.d(TAG, "Language preference saved successfully")
        } else {
            LogManager.w(TAG, "Failed to save language preference")
        }

        // Apply locale
        applyLocale(context, language)
    }

    fun applyLocale(context: Context, language: AppLanguage): Context {
        LogManager.d(TAG, "Applying locale: ${language.code}")
        val locale = Locale(language.code)
        Locale.setDefault(locale)

        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)

        val newContext = context.createConfigurationContext(config)
        LogManager.d(TAG, "Locale applied: ${newContext.resources.configuration.locales[0]}")
        return newContext
    }

    fun getLocalizedContext(context: Context): Context {
        LogManager.d(TAG, "Getting localized context for: ${currentLanguage.value.displayName}")
        return applyLocale(context, currentLanguage.value)
    }
}
