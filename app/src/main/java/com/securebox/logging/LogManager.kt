package com.securebox.logging

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.securebox.BuildConfig
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Centralized logging manager for SecureBox.
 * Provides file-based logging with rotation, debug mode toggle, and crash handling.
 *
 * IMPORTANT: Never log sensitive data (passwords, keys, encrypted content)
 */
object LogManager {
    private const val TAG = "LogManager"
    private const val PREFS_NAME = "crypto_toolkit_logging"
    private const val KEY_DEBUG_MODE = "debug_mode_enabled"
    private const val KEY_AUTO_DELETE_DAYS = "auto_delete_days"
    private const val LOG_FILE_NAME = "securebox.log"
    private const val MAX_LOG_SIZE_BYTES = 5 * 1024 * 1024L // 5MB
    private const val DEFAULT_AUTO_DELETE_DAYS = 7
    private const val DATE_FORMAT = "yyyy-MM-dd'T'HH:mm:ss.SSS"

    private var context: Context? = null
    private var prefs: SharedPreferences? = null
    private var logFile: File? = null
    private var isInitialized = false
    private var defaultUncaughtExceptionHandler: Thread.UncaughtExceptionHandler? = null

    // Async logging queue
    private val logQueue = ConcurrentLinkedQueue<String>()
    private val executor = Executors.newSingleThreadExecutor()

    private val dateFormat = SimpleDateFormat(DATE_FORMAT, Locale.US)

    enum class Level(val tag: String, val priority: Int) {
        DEBUG("DEBUG", 0),
        INFO("INFO", 1),
        WARN("WARN", 2),
        ERROR("ERROR", 3)
    }

    /**
     * Initialize the LogManager. Call this in Application.onCreate() or MainActivity.
     */
    fun init(appContext: Context) {
        if (isInitialized) return

        context = appContext.applicationContext
        prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        logFile = File(context?.filesDir, LOG_FILE_NAME)

        // Setup crash handler
        setupCrashHandler()

        // Check for log rotation
        checkLogRotation()

        isInitialized = true

        // Log app start
        i("LogManager", "Logging initialized, debug_mode=${isDebugModeEnabled()}")
    }

    /**
     * Check if debug mode is enabled. When disabled, only WARN and ERROR are logged.
     * In release builds, debug mode is always disabled regardless of user setting.
     */
    fun isDebugModeEnabled(): Boolean {
        // Never allow debug mode in release builds
        if (!BuildConfig.DEBUG) {
            return false
        }
        return prefs?.getBoolean(KEY_DEBUG_MODE, false) ?: false
    }

    /**
     * Check if this is a release build.
     */
    fun isReleaseBuild(): Boolean {
        return !BuildConfig.DEBUG
    }

    /**
     * Enable or disable debug mode.
     * In release builds, this has no effect - debug mode is always disabled.
     */
    fun setDebugMode(enabled: Boolean) {
        // Don't allow enabling debug mode in release builds
        if (!BuildConfig.DEBUG && enabled) {
            w("LogManager", "Cannot enable debug mode in release build")
            return
        }
        prefs?.edit()?.putBoolean(KEY_DEBUG_MODE, enabled)?.apply()
        i("LogManager", "Debug mode ${if (enabled) "enabled" else "disabled"}")
    }

    /**
     * Get the auto-delete period in days (1-7).
     */
    fun getAutoDeleteDays(): Int {
        return prefs?.getInt(KEY_AUTO_DELETE_DAYS, DEFAULT_AUTO_DELETE_DAYS) ?: DEFAULT_AUTO_DELETE_DAYS
    }

    /**
     * Set the auto-delete period in days (1-7).
     */
    fun setAutoDeleteDays(days: Int) {
        val validDays = days.coerceIn(1, 7)
        prefs?.edit()?.putInt(KEY_AUTO_DELETE_DAYS, validDays)?.apply()
        i("LogManager", "Auto-delete set to $validDays days")
        // Check if logs need to be deleted with new setting
        checkLogRotation()
    }

    /**
     * Log a DEBUG message. Only logged when debug mode is enabled.
     */
    fun d(component: String, message: String) {
        log(Level.DEBUG, component, message)
    }

    /**
     * Log an INFO message. Only logged when debug mode is enabled.
     */
    fun i(component: String, message: String) {
        log(Level.INFO, component, message)
    }

    /**
     * Log a WARN message. Always logged.
     */
    fun w(component: String, message: String) {
        log(Level.WARN, component, message)
    }

    /**
     * Log an ERROR message. Always logged.
     */
    fun e(component: String, message: String, throwable: Throwable? = null) {
        val fullMessage = if (throwable != null) {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val stackTrace = sw.toString().lines().take(10).joinToString("\n")
            "$message: ${throwable.javaClass.simpleName} - ${throwable.message}\n$stackTrace"
        } else {
            message
        }
        log(Level.ERROR, component, fullMessage)
    }

    private fun log(level: Level, component: String, message: String) {
        // Skip DEBUG/INFO if debug mode is disabled
        if (!isDebugModeEnabled() && level.priority < Level.WARN.priority) {
            return
        }

        val timestamp = dateFormat.format(Date())
        val threadName = Thread.currentThread().name.take(15)
        val logLine = "$timestamp [$threadName] [${level.tag}] [$component] $message"

        // Also log to Android logcat
        when (level) {
            Level.DEBUG -> Log.d(component, message)
            Level.INFO -> Log.i(component, message)
            Level.WARN -> Log.w(component, message)
            Level.ERROR -> Log.e(component, message)
        }

        // Queue for file writing
        if (isInitialized) {
            logQueue.offer(logLine)
            flushLogsAsync()
        }
    }

    private fun flushLogsAsync() {
        executor.execute {
            try {
                val lines = mutableListOf<String>()
                while (logQueue.isNotEmpty()) {
                    logQueue.poll()?.let { lines.add(it) }
                }

                if (lines.isNotEmpty() && logFile != null) {
                    FileWriter(logFile, true).use { writer ->
                        lines.forEach { line ->
                            writer.appendLine(line)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write logs: ${e.message}")
            }
        }
    }

    private fun setupCrashHandler() {
        defaultUncaughtExceptionHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val crashLog = """
                    |=== CRASH REPORT ===
                    |Time: ${dateFormat.format(Date())}
                    |Thread: ${thread.name}
                    |Exception: ${throwable.javaClass.name}
                    |Message: ${throwable.message}
                    |Stack trace:
                    |$sw
                    |===================
                """.trimMargin()

                // Write crash synchronously
                logFile?.let { file ->
                    FileWriter(file, true).use { writer ->
                        writer.appendLine(crashLog)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to log crash: ${e.message}")
            }

            // Call default handler
            defaultUncaughtExceptionHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun checkLogRotation() {
        logFile?.let { file ->
            if (!file.exists()) return

            // Check size
            if (file.length() > MAX_LOG_SIZE_BYTES) {
                rotateLog("size_limit")
                return
            }

            // Check age based on user setting
            val maxAgeDays = getAutoDeleteDays()
            val ageMillis = System.currentTimeMillis() - file.lastModified()
            val ageDays = TimeUnit.MILLISECONDS.toDays(ageMillis)
            if (ageDays >= maxAgeDays) {
                rotateLog("age_limit_${maxAgeDays}d")
            }
        }
    }

    private fun rotateLog(reason: String) {
        try {
            logFile?.let { file ->
                if (file.exists()) {
                    // Keep one backup
                    val backupFile = File(file.parent, "${LOG_FILE_NAME}.old")
                    backupFile.delete()
                    file.renameTo(backupFile)
                    Log.i(TAG, "Log rotated due to $reason")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to rotate log: ${e.message}")
        }
    }

    /**
     * Get the current log file size in bytes.
     */
    fun getLogSize(): Long {
        return logFile?.length() ?: 0L
    }

    /**
     * Get formatted log size string (e.g., "1.5 MB")
     */
    fun getLogSizeFormatted(): String {
        val bytes = getLogSize()
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    /**
     * Get the log file for sharing/exporting.
     */
    fun getLogFile(): File? {
        return logFile
    }

    /**
     * Clear all logs.
     */
    fun clearLogs() {
        try {
            logFile?.let { file ->
                if (file.exists()) {
                    file.delete()
                }
            }
            // Also delete backup
            logFile?.parent?.let { parent ->
                File(parent, "${LOG_FILE_NAME}.old").delete()
            }
            i("LogManager", "Logs cleared by user")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear logs: ${e.message}")
        }
    }

    /**
     * Read the last N lines of the log (for preview).
     */
    fun getRecentLogs(lineCount: Int = 50): String {
        return try {
            logFile?.let { file ->
                if (file.exists()) {
                    file.readLines().takeLast(lineCount).joinToString("\n")
                } else {
                    "No logs available"
                }
            } ?: "Logging not initialized"
        } catch (e: Exception) {
            "Failed to read logs: ${e.message}"
        }
    }
}
