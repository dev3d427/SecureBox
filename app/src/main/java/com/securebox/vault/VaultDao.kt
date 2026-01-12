package com.securebox.vault

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for vault entries.
 *
 * Provides CRUD operations for [VaultEntry] items stored in the encrypted SQLCipher database.
 * All operations are either suspending functions for one-shot operations or return [Flow]
 * for reactive data streams.
 *
 * Thread Safety: All methods are safe to call from any coroutine context.
 * Room handles threading internally.
 */
@Dao
interface VaultDao {
    /**
     * Observes all vault entries sorted by last update time (newest first).
     *
     * @return A [Flow] that emits the current list of entries and updates on any change.
     */
    @Query("SELECT * FROM vault_entries ORDER BY updatedAt DESC")
    fun getAllEntries(): Flow<List<VaultEntry>>

    /**
     * Retrieves all vault entries once (non-reactive).
     *
     * Use this for one-shot operations like backup or export.
     * For UI that needs to react to changes, use [getAllEntries] instead.
     *
     * @return List of all entries sorted by last update time (newest first).
     */
    @Query("SELECT * FROM vault_entries ORDER BY updatedAt DESC")
    suspend fun getAllEntriesOnce(): List<VaultEntry>

    /**
     * Observes vault entries filtered by category.
     *
     * @param category The category to filter by (e.g., "Password", "API Key", "Note").
     * @return A [Flow] that emits filtered entries and updates on any change.
     */
    @Query("SELECT * FROM vault_entries WHERE category = :category ORDER BY updatedAt DESC")
    fun getEntriesByCategory(category: String): Flow<List<VaultEntry>>

    /**
     * Searches vault entries by title.
     *
     * Performs a case-insensitive partial match on the title field.
     *
     * @param query The search query (matches entries where title contains this string).
     * @return A [Flow] that emits matching entries and updates on any change.
     */
    @Query("SELECT * FROM vault_entries WHERE title LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun searchEntries(query: String): Flow<List<VaultEntry>>

    /**
     * Retrieves a single vault entry by its ID.
     *
     * @param id The unique identifier of the entry.
     * @return The [VaultEntry] if found, or null if no entry exists with that ID.
     */
    @Query("SELECT * FROM vault_entries WHERE id = :id")
    suspend fun getEntryById(id: Long): VaultEntry?

    /**
     * Inserts a new entry or replaces an existing one.
     *
     * If an entry with the same ID already exists, it will be replaced.
     *
     * @param entry The [VaultEntry] to insert or replace.
     * @return The row ID of the inserted entry.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: VaultEntry): Long

    /**
     * Updates an existing vault entry.
     *
     * @param entry The [VaultEntry] to update. Must have a valid ID.
     */
    @Update
    suspend fun updateEntry(entry: VaultEntry)

    /**
     * Deletes a vault entry.
     *
     * @param entry The [VaultEntry] to delete.
     */
    @Delete
    suspend fun deleteEntry(entry: VaultEntry)

    /**
     * Deletes a vault entry by its ID.
     *
     * More efficient than [deleteEntry] when you only have the ID.
     *
     * @param id The unique identifier of the entry to delete.
     */
    @Query("DELETE FROM vault_entries WHERE id = :id")
    suspend fun deleteEntryById(id: Long)
}
