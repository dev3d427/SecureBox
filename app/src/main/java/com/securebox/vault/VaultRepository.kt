package com.securebox.vault

import android.content.Context
import com.securebox.crypto.AESCrypto
import com.securebox.logging.LogManager
import kotlinx.coroutines.flow.Flow

/**
 * Repository for managing vault entries with automatic encryption.
 *
 * Provides a high-level API for CRUD operations on vault entries. All sensitive content
 * is automatically encrypted before storage and decrypted on retrieval using AES-256-GCM.
 *
 * The repository manages access to the SQLCipher-encrypted database and handles
 * content encryption separately from database encryption for defense in depth.
 *
 * @param context Application context for database access.
 * @param masterPassword The master password used for both database and content encryption.
 */
class VaultRepository(context: Context, masterPassword: String) {
    private val database = VaultDatabase.getDatabase(context, masterPassword)
    private val dao = database.vaultDao()
    private val encryptionKey = masterPassword

    init {
        LogManager.i(TAG, "Vault repository initialized")
    }

    fun getAllEntries(): Flow<List<VaultEntry>> {
        LogManager.d(TAG, "Fetching all vault entries")
        return dao.getAllEntries()
    }

    fun getEntriesByCategory(category: String): Flow<List<VaultEntry>> {
        LogManager.d(TAG, "Fetching entries by category: $category")
        return dao.getEntriesByCategory(category)
    }

    fun searchEntries(query: String): Flow<List<VaultEntry>> {
        LogManager.d(TAG, "Searching entries with query length: ${query.length}")
        return dao.searchEntries(query)
    }

    suspend fun getEntryById(id: Long): VaultEntry? {
        LogManager.d(TAG, "Fetching entry by id: $id")
        return dao.getEntryById(id)
    }

    suspend fun addEntry(title: String, plainContent: String, category: String): Long {
        LogManager.i(TAG, "Adding new entry: title_length=${title.length}, category=$category")
        val encryptedContent = AESCrypto.encrypt(plainContent, encryptionKey)
        val entry = VaultEntry(
            title = title,
            content = encryptedContent,
            category = category
        )
        val id = dao.insertEntry(entry)
        LogManager.d(TAG, "Entry added with id: $id")
        return id
    }

    suspend fun updateEntry(id: Long, title: String, plainContent: String, category: String) {
        LogManager.i(TAG, "Updating entry id: $id")
        val encryptedContent = AESCrypto.encrypt(plainContent, encryptionKey)
        val existingEntry = dao.getEntryById(id)
        if (existingEntry == null) {
            LogManager.w(TAG, "Entry not found for update: $id")
            return
        }
        val updatedEntry = existingEntry.copy(
            title = title,
            content = encryptedContent,
            category = category,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateEntry(updatedEntry)
        LogManager.d(TAG, "Entry updated successfully")
    }

    suspend fun deleteEntry(id: Long) {
        LogManager.i(TAG, "Deleting entry id: $id")
        dao.deleteEntryById(id)
        LogManager.d(TAG, "Entry deleted")
    }

    fun decryptContent(encryptedContent: String): String {
        return try {
            LogManager.d(TAG, "Decrypting vault content")
            AESCrypto.decrypt(encryptedContent, encryptionKey)
        } catch (e: javax.crypto.AEADBadTagException) {
            LogManager.e(TAG, "Decryption failed: wrong password or corrupted data", e)
            "[Decryption Error]"
        } catch (e: IllegalArgumentException) {
            LogManager.e(TAG, "Decryption failed: invalid data format", e)
            "[Decryption Error]"
        } catch (e: java.security.GeneralSecurityException) {
            LogManager.e(TAG, "Decryption failed: crypto error", e)
            "[Decryption Error]"
        }
    }

    companion object {
        private const val TAG = "VaultRepository"

        fun close() {
            LogManager.i(TAG, "Closing vault database")
            VaultDatabase.closeDatabase()
        }

        /**
         * Changes the master password by re-encrypting all entries.
         * Returns the new VaultRepository instance if successful, null otherwise.
         */
        suspend fun changePassword(
            context: Context,
            oldPassword: String,
            newPassword: String
        ): VaultRepository? {
            LogManager.i(TAG, "Starting password change")
            return try {
                // 1. Open database with old password and read all entries
                val oldRepo = VaultRepository(context, oldPassword)
                val oldDao = oldRepo.dao

                // Get all entries and decrypt their content
                val entries = oldDao.getAllEntriesOnce()
                val decryptedEntries = entries.map { entry ->
                    entry to oldRepo.decryptContent(entry.content)
                }
                LogManager.d(TAG, "Read ${entries.size} entries for re-encryption")

                // 2. Close old database
                close()

                // 3. Delete old database
                VaultDatabase.deleteDatabase(context)
                LogManager.d(TAG, "Old database deleted")

                // 4. Create new database with new password
                val newRepo = VaultRepository(context, newPassword)

                // 5. Re-encrypt and insert all entries
                decryptedEntries.forEach { (oldEntry, plainContent) ->
                    val encryptedContent = AESCrypto.encrypt(plainContent, newPassword)
                    val newEntry = VaultEntry(
                        title = oldEntry.title,
                        content = encryptedContent,
                        category = oldEntry.category,
                        createdAt = oldEntry.createdAt,
                        updatedAt = oldEntry.updatedAt
                    )
                    newRepo.dao.insertEntry(newEntry)
                }

                LogManager.i(TAG, "Password changed successfully, ${entries.size} entries re-encrypted")
                newRepo
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to change password", e)
                null
            }
        }
    }
}
