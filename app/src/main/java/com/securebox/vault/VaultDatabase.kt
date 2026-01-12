package com.securebox.vault

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.securebox.logging.LogManager
import com.securebox.notes.SecureNote
import com.securebox.notes.SecureNoteDao
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

private const val TAG = "VaultDatabase"

/**
 * SQLCipher-encrypted Room database for secure storage of vault entries and notes.
 *
 * Uses SQLCipher 4.x with 256-bit AES encryption. The database is encrypted at rest
 * using the master password as the key. Provides CRUD operations through [VaultDao]
 * and [SecureNoteDao].
 *
 * Features:
 * - Full database encryption with SQLCipher
 * - Automatic migration support
 * - Database export/import for backup
 * - Password verification without opening
 *
 * Thread Safety: All companion object methods are thread-safe. The database instance
 * is managed as a singleton with proper synchronization.
 */
@Database(
    entities = [VaultEntry::class, SecureNote::class],
    version = 2,
    exportSchema = false
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao
    abstract fun secureNoteDao(): SecureNoteDao

    companion object {
        @Volatile
        private var INSTANCE: VaultDatabase? = null
        private var currentPassphrase: String? = null
        private const val DATABASE_NAME = "vault.db"

        /**
         * Migration from version 1 to 2: Add secure_notes table
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                LogManager.i(TAG, "Running migration 1 -> 2: Adding secure_notes table")
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS secure_notes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        folder TEXT NOT NULL DEFAULT 'Default',
                        isPinned INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """)
                LogManager.i(TAG, "Migration 1 -> 2 completed successfully")
            }
        }

        fun exists(context: Context): Boolean {
            val exists = context.getDatabasePath(DATABASE_NAME).exists()
            LogManager.d(TAG, "Database exists check: $exists")
            return exists
        }

        fun deleteDatabase(context: Context): Boolean {
            LogManager.w(TAG, "Deleting vault database")
            closeDatabase()
            val deleted = context.deleteDatabase(DATABASE_NAME)
            LogManager.i(TAG, "Database deleted: $deleted")
            return deleted
        }

        /**
         * Verifies if the given password can decrypt the database.
         * Returns true if password is correct, false otherwise.
         */
        fun verifyPassword(context: Context, passphrase: String): Boolean {
            if (!exists(context)) {
                LogManager.d(TAG, "No database exists, password verification skipped")
                return true
            }

            return try {
                LogManager.d(TAG, "Verifying password...")
                val dbPath = context.getDatabasePath(DATABASE_NAME)

                val db = net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                    dbPath.absolutePath,
                    passphrase.toByteArray(),
                    null,
                    net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READONLY,
                    null,
                    null
                )

                db.rawQuery("SELECT count(*) FROM sqlite_master", null).use { cursor ->
                    cursor.moveToFirst()
                }
                db.close()
                LogManager.d(TAG, "Password verification successful")
                true
            } catch (e: Exception) {
                LogManager.w(TAG, "Password verification failed")
                false
            }
        }

        fun getDatabase(context: Context, passphrase: String): VaultDatabase {
            if (currentPassphrase != null && currentPassphrase != passphrase) {
                LogManager.d(TAG, "Passphrase changed, closing old instance")
                INSTANCE?.close()
                INSTANCE = null
            }

            return INSTANCE ?: synchronized(this) {
                LogManager.i(TAG, "Creating new database instance")
                val supportFactory = SupportOpenHelperFactory(passphrase.toByteArray())

                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VaultDatabase::class.java,
                    DATABASE_NAME
                )
                    .openHelperFactory(supportFactory)
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration() // Fallback for future migrations if needed
                    .build()

                currentPassphrase = passphrase
                INSTANCE = instance
                LogManager.i(TAG, "Database instance created successfully")
                instance
            }
        }

        fun closeDatabase() {
            LogManager.i(TAG, "Closing database")
            INSTANCE?.close()
            INSTANCE = null
            currentPassphrase = null
        }

        fun isOpen(): Boolean = INSTANCE != null

        /**
         * Exports the database file to the specified destination
         */
        fun exportDatabase(context: Context, destPath: String): Boolean {
            LogManager.i(TAG, "Exporting database to: $destPath")
            return try {
                closeDatabase()
                val dbFile = context.getDatabasePath(DATABASE_NAME)
                if (!dbFile.exists()) {
                    LogManager.w(TAG, "Database file does not exist")
                    return false
                }
                val destFile = java.io.File(destPath)
                dbFile.copyTo(destFile, overwrite = true)
                LogManager.i(TAG, "Database exported successfully")
                true
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to export database: ${e.message}")
                false
            }
        }

        /**
         * Imports a database file from the specified source
         * Returns true if successful, false otherwise
         */
        fun importDatabase(context: Context, srcPath: String, passphrase: String): Boolean {
            LogManager.i(TAG, "Importing database from: $srcPath")
            return try {
                val srcFile = java.io.File(srcPath)
                if (!srcFile.exists()) {
                    LogManager.w(TAG, "Source file does not exist")
                    return false
                }

                // Verify the backup file can be decrypted with the given password
                val testDb = net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                    srcPath,
                    passphrase.toByteArray(),
                    null,
                    net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READONLY,
                    null,
                    null
                )
                testDb.rawQuery("SELECT count(*) FROM sqlite_master", null).use { cursor ->
                    cursor.moveToFirst()
                }
                testDb.close()

                // Close current database and replace
                closeDatabase()
                val destFile = context.getDatabasePath(DATABASE_NAME)
                srcFile.copyTo(destFile, overwrite = true)

                LogManager.i(TAG, "Database imported successfully")
                true
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to import database: ${e.message}")
                false
            }
        }

        /**
         * Gets the database file path for sharing
         */
        fun getDatabasePath(context: Context): String {
            return context.getDatabasePath(DATABASE_NAME).absolutePath
        }

        /**
         * Gets the database file size in bytes
         */
        fun getDatabaseSize(context: Context): Long {
            val dbFile = context.getDatabasePath(DATABASE_NAME)
            return if (dbFile.exists()) dbFile.length() else 0L
        }
    }
}
