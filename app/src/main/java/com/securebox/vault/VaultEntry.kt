package com.securebox.vault

import androidx.annotation.StringRes
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.securebox.R

@Entity(tableName = "vault_entries")
data class VaultEntry(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val content: String,  // Encrypted content
    val category: String = "General",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class VaultCategory(val key: String, @StringRes val displayNameRes: Int) {
    GENERAL("General", R.string.category_general),
    PASSWORD("Passwords", R.string.category_passwords),
    API_KEY("API Keys", R.string.category_api_keys),
    LICENSE("Licenses", R.string.category_licenses),
    NOTE("Notes", R.string.category_notes),
    CRYPTO_KEY("Crypto Keys", R.string.category_crypto),
    TOTP("2FA", R.string.category_2fa)
}
