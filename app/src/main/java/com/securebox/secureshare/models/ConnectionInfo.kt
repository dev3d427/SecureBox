package com.securebox.secureshare.models

import android.net.Uri
import android.util.Base64
import com.securebox.logging.LogManager

/**
 * Connection information for SecureShare sessions.
 * Contains the .onion address and session password.
 */
data class ConnectionInfo(
    val onionAddress: String,
    val password: String,
    val port: Int = 80
) {
    companion object {
        private const val TAG = "ConnectionInfo"
        private const val SCHEME = "secureshare"
        private const val OBFUSCATED_PREFIX = "CRYPT-"

        /**
         * Parse a secureshare:// URI into ConnectionInfo.
         * Format: secureshare://abcdef...xyz.onion/PASSWORD
         */
        fun fromUri(uriString: String): ConnectionInfo? {
            return try {
                val uri = Uri.parse(uriString)

                if (uri.scheme != SCHEME) {
                    LogManager.w(TAG, "Invalid scheme: ${uri.scheme}")
                    return null
                }

                val host = uri.host ?: return null
                if (!host.endsWith(".onion")) {
                    LogManager.w(TAG, "Invalid host (not .onion): $host")
                    return null
                }

                val password = uri.path?.removePrefix("/") ?: return null
                if (password.isEmpty()) {
                    LogManager.w(TAG, "Missing password in URI")
                    return null
                }

                val port = if (uri.port > 0) uri.port else 80

                LogManager.d(TAG, "Parsed connection: $host (port $port)")
                ConnectionInfo(host, password, port)
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to parse URI: ${e.message}")
                null
            }
        }

        /**
         * Check if input is an obfuscated code (CRYPT-xxx format).
         */
        fun isObfuscatedCode(input: String): Boolean {
            return input.trim().startsWith(OBFUSCATED_PREFIX)
        }

        /**
         * Decode an obfuscated code back to ConnectionInfo.
         * Format: CRYPT-<base64(onionAddress|password|port)>
         */
        fun fromObfuscatedCode(code: String): ConnectionInfo? {
            return try {
                if (!isObfuscatedCode(code)) {
                    LogManager.w(TAG, "Not an obfuscated code")
                    return null
                }

                val encoded = code.trim().removePrefix(OBFUSCATED_PREFIX)
                val decoded = String(Base64.decode(encoded, Base64.NO_WRAP or Base64.URL_SAFE))
                val parts = decoded.split("|")

                if (parts.size != 3) {
                    LogManager.w(TAG, "Invalid obfuscated code format")
                    return null
                }

                val onionAddress = parts[0]
                val password = parts[1]
                val port = parts[2].toIntOrNull() ?: 80

                LogManager.d(TAG, "Decoded obfuscated code: ${onionAddress.take(8)}...")
                ConnectionInfo(onionAddress, password, port)
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to decode obfuscated code: ${e.message}")
                null
            }
        }

        /**
         * Parse any supported format (secureshare:// URI or CRYPT-xxx obfuscated code).
         */
        fun parse(input: String): ConnectionInfo? {
            val trimmed = input.trim()
            return when {
                isObfuscatedCode(trimmed) -> fromObfuscatedCode(trimmed)
                trimmed.startsWith("$SCHEME://") -> fromUri(trimmed)
                else -> {
                    LogManager.w(TAG, "Unknown format: ${trimmed.take(10)}...")
                    null
                }
            }
        }
    }

    /**
     * Convert to secureshare:// URI for QR code.
     */
    fun toUri(): String {
        return "$SCHEME://$onionAddress/$password"
    }

    /**
     * Convert to obfuscated code that looks like a license key.
     * Format: CRYPT-<base64(onionAddress|password|port)>
     */
    fun toObfuscatedCode(): String {
        val data = "$onionAddress|$password|$port"
        val encoded = Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP or Base64.URL_SAFE)
        return "CRYPT-$encoded"
    }

    /**
     * Get the full HTTP URL for connecting to the hidden service.
     */
    fun getHttpUrl(path: String = ""): String {
        return "http://$onionAddress:$port$path"
    }

    /**
     * Get a display-friendly version of the onion address (truncated).
     */
    fun getShortAddress(): String {
        return if (onionAddress.length > 20) {
            "${onionAddress.take(8)}...${onionAddress.takeLast(8)}"
        } else {
            onionAddress
        }
    }
}

/**
 * Represents the current state of a SecureShare session.
 */
enum class SessionState {
    IDLE,           // No session active
    STARTING_TOR,   // Tor is bootstrapping
    HOSTING,        // Hosting a session, waiting for peer
    CONNECTING,     // Connecting to a peer
    CONNECTED,      // Session established
    ERROR           // An error occurred
}

/**
 * Chat message in a SecureShare session.
 * Stored only in RAM, never persisted.
 */
data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val content: String,
    val isFromMe: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Represents a file selected for sharing.
 */
data class SharedFile(
    val id: String = java.util.UUID.randomUUID().toString(),
    val uri: android.net.Uri,
    val name: String,
    val size: Long,
    val mimeType: String = "application/octet-stream"
) {
    /**
     * Human-readable file size.
     */
    fun getSizeHuman(): String {
        return when {
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> "${size / 1024} KB"
            size < 1024 * 1024 * 1024 -> "${size / (1024 * 1024)} MB"
            else -> "${size / (1024 * 1024 * 1024)} GB"
        }
    }
}

/**
 * Information about the shared files (sent to client).
 */
data class ShareInfo(
    val fileName: String,      // Name of ZIP file
    val fileSize: Long,        // Total size in bytes
    val fileCount: Int,        // Number of files in ZIP
    val fileSizeHuman: String  // Human-readable size
)

/**
 * State of a file transfer.
 */
enum class TransferState {
    IDLE,           // No transfer active
    PREPARING,      // Creating ZIP archive
    READY,          // Ready to share
    TRANSFERRING,   // Download in progress
    COMPLETED,      // Transfer finished
    ERROR           // Transfer failed
}

/**
 * File transfer status.
 */
data class FileTransfer(
    val id: String = java.util.UUID.randomUUID().toString(),
    val fileName: String,
    val fileSize: Long,
    val isUpload: Boolean,
    val progress: Float = 0f,
    val state: TransferState = TransferState.IDLE,
    val error: String? = null
) {
    val isComplete: Boolean get() = state == TransferState.COMPLETED
}
