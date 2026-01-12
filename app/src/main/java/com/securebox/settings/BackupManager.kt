package com.securebox.settings

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.work.*
import com.securebox.logging.LogManager
import com.securebox.vault.VaultDatabase
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

private const val TAG = "BackupManager"

/**
 * Manages automatic vault backups including:
 * - Auto-backup settings (interval, retention)
 * - Backup scheduling via WorkManager
 * - Backup creation to Downloads folder
 * - Old backup cleanup
 */
object BackupManager {
    private const val PREFS_NAME = "backup_settings"
    private const val KEY_AUTO_BACKUP_ENABLED = "auto_backup_enabled"
    private const val KEY_BACKUP_INTERVAL = "backup_interval"
    private const val KEY_RETENTION_COUNT = "retention_count"
    private const val KEY_LAST_BACKUP_TIME = "last_backup_time"

    private const val WORK_NAME = "vault_auto_backup"
    private const val BACKUP_FOLDER = "SecureBox"
    private const val BACKUP_PREFIX = "vault_backup_"
    private const val BACKUP_EXTENSION = ".db"

    private lateinit var encryptedPrefs: SharedPreferences

    // Observable state for UI (default: enabled, daily)
    val autoBackupEnabled = mutableStateOf(true)
    val backupInterval = mutableStateOf(BackupInterval.DAILY)
    val retentionCount = mutableIntStateOf(5)
    val lastBackupTime = mutableLongStateOf(0L)

    enum class BackupInterval(val days: Long, val displayKey: String) {
        DAILY(1, "interval_daily"),
        WEEKLY(7, "interval_weekly"),
        MONTHLY(30, "interval_monthly")
    }

    /**
     * Initialize BackupManager with encrypted preferences.
     * Must be called before using any other methods.
     */
    fun init(context: Context) {
        LogManager.d(TAG, "Initializing BackupManager")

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

        // Load settings (default: enabled, daily)
        autoBackupEnabled.value = encryptedPrefs.getBoolean(KEY_AUTO_BACKUP_ENABLED, true)
        backupInterval.value = BackupInterval.entries.find {
            it.name == encryptedPrefs.getString(KEY_BACKUP_INTERVAL, BackupInterval.DAILY.name)
        } ?: BackupInterval.DAILY
        retentionCount.intValue = encryptedPrefs.getInt(KEY_RETENTION_COUNT, 5)
        lastBackupTime.longValue = encryptedPrefs.getLong(KEY_LAST_BACKUP_TIME, 0L)

        LogManager.i(TAG, "BackupManager initialized - Auto-backup: ${autoBackupEnabled.value}, " +
                "Interval: ${backupInterval.value}, Retention: ${retentionCount.intValue}")

        // Reschedule if enabled
        if (autoBackupEnabled.value) {
            scheduleAutoBackup(context)
        }
    }

    /**
     * Check if app has permission to access all files (needed for reading backups on Android 11+).
     */
    fun hasStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true // Permission not needed on older versions
        }
    }

    /**
     * Get intent to request MANAGE_EXTERNAL_STORAGE permission.
     */
    fun getStoragePermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent() // Empty intent for older versions
        }
    }

    /**
     * Enable or disable automatic backups.
     */
    fun setAutoBackupEnabled(context: Context, enabled: Boolean) {
        LogManager.i(TAG, "Auto-backup ${if (enabled) "enabled" else "disabled"}")

        encryptedPrefs.edit()
            .putBoolean(KEY_AUTO_BACKUP_ENABLED, enabled)
            .apply()

        autoBackupEnabled.value = enabled

        if (enabled) {
            scheduleAutoBackup(context)
        } else {
            cancelAutoBackup(context)
        }
    }

    /**
     * Set the backup interval.
     */
    fun setBackupInterval(context: Context, interval: BackupInterval) {
        LogManager.i(TAG, "Backup interval set to: ${interval.name}")

        encryptedPrefs.edit()
            .putString(KEY_BACKUP_INTERVAL, interval.name)
            .apply()

        backupInterval.value = interval

        // Reschedule with new interval
        if (autoBackupEnabled.value) {
            scheduleAutoBackup(context)
        }
    }

    /**
     * Set the number of backups to retain.
     */
    fun setRetentionCount(count: Int) {
        LogManager.i(TAG, "Retention count set to: $count")

        encryptedPrefs.edit()
            .putInt(KEY_RETENTION_COUNT, count)
            .apply()

        retentionCount.intValue = count
    }

    /**
     * Update last backup timestamp.
     */
    fun updateLastBackupTime(time: Long = System.currentTimeMillis()) {
        encryptedPrefs.edit()
            .putLong(KEY_LAST_BACKUP_TIME, time)
            .apply()

        lastBackupTime.longValue = time
    }

    /**
     * Schedule automatic backups using WorkManager.
     */
    fun scheduleAutoBackup(context: Context) {
        LogManager.i(TAG, "Scheduling auto-backup with interval: ${backupInterval.value.days} days")

        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<BackupWorker>(
            backupInterval.value.days, TimeUnit.DAYS
        )
            .setConstraints(constraints)
            .setInitialDelay(backupInterval.value.days, TimeUnit.DAYS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )

        LogManager.i(TAG, "Auto-backup scheduled")
    }

    /**
     * Cancel scheduled automatic backups.
     */
    fun cancelAutoBackup(context: Context) {
        LogManager.i(TAG, "Cancelling auto-backup")
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    /**
     * Perform a backup now.
     * Returns true if successful, false otherwise.
     */
    fun performBackup(context: Context): Boolean {
        LogManager.i(TAG, "Performing backup")

        if (!VaultDatabase.exists(context)) {
            LogManager.w(TAG, "No vault database to backup")
            return false
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val backupName = "$BACKUP_PREFIX$timestamp$BACKUP_EXTENSION"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Android 10+ - Use MediaStore
                saveToDownloadsMediaStore(context, backupName)
            } else {
                // Android 9 and below - Direct file access
                saveToDownloadsLegacy(context, backupName)
            }
        } catch (e: Exception) {
            LogManager.e(TAG, "Backup failed: ${e.message}")
            false
        }
    }

    /**
     * Save backup to Downloads folder using MediaStore (Android 10+).
     */
    private fun saveToDownloadsMediaStore(context: Context, backupName: String): Boolean {
        LogManager.d(TAG, "Saving backup via MediaStore: $backupName")

        // First export to temp file
        val tempFile = File(context.cacheDir, "backup_temp.db")
        if (!VaultDatabase.exportDatabase(context, tempFile.absolutePath)) {
            LogManager.e(TAG, "Failed to export database to temp file")
            return false
        }

        val contentValues = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, backupName)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$BACKUP_FOLDER")
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)

        if (uri == null) {
            LogManager.e(TAG, "Failed to create MediaStore entry")
            tempFile.delete()
            return false
        }

        return try {
            resolver.openOutputStream(uri)?.use { outputStream ->
                tempFile.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            tempFile.delete()
            updateLastBackupTime()
            LogManager.i(TAG, "Backup saved successfully: $backupName")
            true
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to write backup: ${e.message}")
            resolver.delete(uri, null, null)
            tempFile.delete()
            false
        }
    }

    /**
     * Save backup to Downloads folder directly (Android 9 and below).
     */
    @Suppress("DEPRECATION")
    private fun saveToDownloadsLegacy(context: Context, backupName: String): Boolean {
        LogManager.d(TAG, "Saving backup via legacy method: $backupName")

        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val backupDir = File(downloadsDir, BACKUP_FOLDER)

        if (!backupDir.exists() && !backupDir.mkdirs()) {
            LogManager.e(TAG, "Failed to create backup directory")
            return false
        }

        val backupFile = File(backupDir, backupName)
        val success = VaultDatabase.exportDatabase(context, backupFile.absolutePath)

        if (success) {
            updateLastBackupTime()
            LogManager.i(TAG, "Backup saved successfully: ${backupFile.absolutePath}")
        }

        return success
    }

    /**
     * Get list of backup files in Downloads folder.
     * On Android 11+, requires MANAGE_EXTERNAL_STORAGE permission to see files
     * from previous app installations.
     */
    fun getBackupFiles(context: Context): List<BackupFile> {
        LogManager.d(TAG, "Getting backup files list (hasStoragePermission: ${hasStoragePermission()})")

        val backups = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+: Use direct file access if we have permission
            if (hasStoragePermission()) {
                getBackupFilesDirect(context)
            } else {
                // Try MediaStore (will only find files this app created)
                getBackupFilesMediaStore(context)
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10: MediaStore with fallback
            val mediaStoreBackups = getBackupFilesMediaStore(context)
            if (mediaStoreBackups.isEmpty()) {
                getBackupFilesDirect(context)
            } else {
                mediaStoreBackups
            }
        } else {
            getBackupFilesLegacy()
        }

        LogManager.i(TAG, "Total backup files found: ${backups.size}")
        return backups
    }

    /**
     * Direct file access for Android 10+ as fallback.
     */
    private fun getBackupFilesDirect(context: Context): List<BackupFile> {
        val downloadsPath = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val backupDir = File(downloadsPath, BACKUP_FOLDER)

        if (!backupDir.exists()) {
            LogManager.d(TAG, "Backup directory does not exist: ${backupDir.absolutePath}")
            return emptyList()
        }

        val backups = backupDir.listFiles { file ->
            file.name.endsWith(BACKUP_EXTENSION)
        }?.map { file ->
            BackupFile(
                id = file.absolutePath.hashCode().toLong(),
                name = file.name,
                date = file.lastModified(),
                size = file.length(),
                path = file.absolutePath
            )
        }?.sortedByDescending { it.date } ?: emptyList()

        LogManager.d(TAG, "Found ${backups.size} backup files via direct access")
        return backups
    }

    /**
     * Get backup files via MediaStore (Android 10+).
     * Searches for all .db files created by this app in Downloads.
     */
    private fun getBackupFilesMediaStore(context: Context): List<BackupFile> {
        val backups = mutableListOf<BackupFile>()
        val resolver = context.contentResolver

        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.DATE_ADDED,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.RELATIVE_PATH
        )

        // Search for .db files - query all and filter
        val selection = "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$BACKUP_EXTENSION")

        LogManager.d(TAG, "MediaStore query: DISPLAY_NAME LIKE '%$BACKUP_EXTENSION'")

        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Downloads.DATE_ADDED} DESC"
        )?.use { cursor ->
            LogManager.d(TAG, "MediaStore cursor count: ${cursor.count}")

            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_ADDED)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.RELATIVE_PATH)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val name = cursor.getString(nameColumn)
                val date = cursor.getLong(dateColumn) * 1000
                val size = cursor.getLong(sizeColumn)
                val path = cursor.getString(pathColumn)

                LogManager.d(TAG, "Found file: $name in $path")

                // Filter for SecureBox folder
                if (path.contains(BACKUP_FOLDER)) {
                    backups.add(BackupFile(id, name, date, size))
                }
            }
        }

        LogManager.d(TAG, "Found ${backups.size} backup files via MediaStore")
        return backups
    }

    /**
     * Get backup files directly (Android 9 and below).
     * Searches for all .db files in the SecureBox folder.
     */
    @Suppress("DEPRECATION")
    private fun getBackupFilesLegacy(): List<BackupFile> {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val backupDir = File(downloadsDir, BACKUP_FOLDER)

        if (!backupDir.exists()) {
            LogManager.d(TAG, "Backup directory does not exist")
            return emptyList()
        }

        val backups = backupDir.listFiles { file ->
            file.name.endsWith(BACKUP_EXTENSION)
        }?.map { file ->
            BackupFile(
                id = file.absolutePath.hashCode().toLong(),
                name = file.name,
                date = file.lastModified(),
                size = file.length(),
                path = file.absolutePath
            )
        }?.sortedByDescending { it.date } ?: emptyList()

        LogManager.d(TAG, "Found ${backups.size} backup files via legacy method")
        return backups
    }

    /**
     * Delete old backups beyond retention count.
     */
    fun cleanupOldBackups(context: Context) {
        LogManager.i(TAG, "Cleaning up old backups, retention: ${retentionCount.intValue}")

        val backups = getBackupFiles(context)
        if (backups.size <= retentionCount.intValue) {
            LogManager.d(TAG, "No cleanup needed, ${backups.size} backups within retention limit")
            return
        }

        val backupsToDelete = backups.drop(retentionCount.intValue)
        LogManager.i(TAG, "Deleting ${backupsToDelete.size} old backups")

        for (backup in backupsToDelete) {
            deleteBackup(context, backup)
        }
    }

    /**
     * Delete a specific backup file.
     */
    fun deleteBackup(context: Context, backup: BackupFile): Boolean {
        LogManager.d(TAG, "Deleting backup: ${backup.name}")

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uri = android.content.ContentUris.withAppendedId(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    backup.id
                )
                context.contentResolver.delete(uri, null, null) > 0
            } else {
                backup.path?.let { File(it).delete() } ?: false
            }
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to delete backup: ${e.message}")
            false
        }
    }

    /**
     * Get next scheduled backup time.
     */
    fun getNextBackupTime(): Long {
        if (!autoBackupEnabled.value || lastBackupTime.longValue == 0L) {
            return 0L
        }
        return lastBackupTime.longValue + (backupInterval.value.days * 24 * 60 * 60 * 1000)
    }

    /**
     * Data class representing a backup file.
     */
    data class BackupFile(
        val id: Long,
        val name: String,
        val date: Long,
        val size: Long,
        val path: String? = null
    )
}

/**
 * WorkManager Worker for scheduled backups.
 */
class BackupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        LogManager.i("BackupWorker", "Auto-backup started")

        // Perform backup
        val success = BackupManager.performBackup(applicationContext)

        if (success) {
            // Cleanup old backups
            BackupManager.cleanupOldBackups(applicationContext)
            LogManager.i("BackupWorker", "Auto-backup completed successfully")
            return Result.success()
        } else {
            LogManager.w("BackupWorker", "Auto-backup failed, will retry")
            return Result.retry()
        }
    }
}
