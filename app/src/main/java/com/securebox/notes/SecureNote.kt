package com.securebox.notes

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entity representing an encrypted note in the Secure Notes feature.
 * Notes are stored encrypted in the SQLCipher database.
 */
@Entity(tableName = "secure_notes")
data class SecureNote(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Note title (encrypted) */
    val title: String,

    /** Note content in Markdown format (encrypted) */
    val content: String,

    /** Folder/category for organization */
    val folder: String = "Default",

    /** Whether this note is pinned to the top */
    val isPinned: Boolean = false,

    /** Creation timestamp */
    val createdAt: Long = System.currentTimeMillis(),

    /** Last modification timestamp */
    val updatedAt: Long = System.currentTimeMillis()
)
