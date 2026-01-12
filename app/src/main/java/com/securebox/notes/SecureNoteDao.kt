package com.securebox.notes

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for SecureNote operations.
 */
@Dao
interface SecureNoteDao {

    /**
     * Get all notes ordered by pinned status and update time
     */
    @Query("SELECT * FROM secure_notes ORDER BY isPinned DESC, updatedAt DESC")
    fun getAllNotes(): Flow<List<SecureNote>>

    /**
     * Get notes filtered by folder
     */
    @Query("SELECT * FROM secure_notes WHERE folder = :folder ORDER BY isPinned DESC, updatedAt DESC")
    fun getNotesByFolder(folder: String): Flow<List<SecureNote>>

    /**
     * Search notes by title or content
     */
    @Query("SELECT * FROM secure_notes WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' ORDER BY isPinned DESC, updatedAt DESC")
    fun searchNotes(query: String): Flow<List<SecureNote>>

    /**
     * Get all unique folder names
     */
    @Query("SELECT DISTINCT folder FROM secure_notes ORDER BY folder")
    fun getAllFolders(): Flow<List<String>>

    /**
     * Get a single note by ID
     */
    @Query("SELECT * FROM secure_notes WHERE id = :id")
    suspend fun getNoteById(id: Long): SecureNote?

    /**
     * Insert a new note
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: SecureNote): Long

    /**
     * Update an existing note
     */
    @Update
    suspend fun updateNote(note: SecureNote)

    /**
     * Delete a note
     */
    @Delete
    suspend fun deleteNote(note: SecureNote)

    /**
     * Delete a note by ID
     */
    @Query("DELETE FROM secure_notes WHERE id = :id")
    suspend fun deleteNoteById(id: Long)

    /**
     * Get note count
     */
    @Query("SELECT COUNT(*) FROM secure_notes")
    suspend fun getNoteCount(): Int

    /**
     * Toggle pin status
     */
    @Query("UPDATE secure_notes SET isPinned = NOT isPinned, updatedAt = :timestamp WHERE id = :id")
    suspend fun togglePin(id: Long, timestamp: Long = System.currentTimeMillis())
}
