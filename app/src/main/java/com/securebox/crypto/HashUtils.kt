package com.securebox.crypto

import com.securebox.logging.LogManager
import java.io.InputStream
import java.security.MessageDigest
import java.security.MessageDigest.isEqual

object HashUtils {
    private const val TAG = "HashUtils"

    /**
     * Available hash algorithms.
     * WARNING: MD5 and SHA-1 are cryptographically broken and should NOT be used
     * for security-sensitive operations. They are included only for legacy
     * compatibility and file verification (non-security) purposes.
     */
    enum class HashAlgorithm(
        val algorithmName: String,
        val displayName: String,
        val isSecure: Boolean,
        val securityWarning: String?
    ) {
        MD5("MD5", "MD5 (INSECURE)", false, "MD5 is cryptographically broken. Do not use for security purposes."),
        SHA1("SHA-1", "SHA-1 (INSECURE)", false, "SHA-1 is cryptographically broken. Do not use for security purposes."),
        SHA256("SHA-256", "SHA-256", true, null),
        SHA512("SHA-512", "SHA-512", true, null)
    }

    fun hash(input: String, algorithm: HashAlgorithm): String {
        LogManager.d(TAG, "Hashing text with ${algorithm.displayName}, input_length=${input.length}")
        val bytes = input.toByteArray(Charsets.UTF_8)
        return hashBytes(bytes, algorithm)
    }

    fun hashBytes(input: ByteArray, algorithm: HashAlgorithm): String {
        LogManager.d(TAG, "Hashing bytes with ${algorithm.displayName}, input_size=${input.size}")
        val digest = MessageDigest.getInstance(algorithm.algorithmName)
        val hashBytes = digest.digest(input)
        val result = bytesToHex(hashBytes)
        LogManager.d(TAG, "Hash completed, output_length=${result.length}")
        return result
    }

    fun hashStream(inputStream: InputStream, algorithm: HashAlgorithm): String {
        LogManager.d(TAG, "Hashing stream with ${algorithm.displayName}")
        val digest = MessageDigest.getInstance(algorithm.algorithmName)
        val buffer = ByteArray(8192)
        var bytesRead: Int
        var totalBytes = 0L

        inputStream.use { stream ->
            while (stream.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
                totalBytes += bytesRead
            }
        }

        val result = bytesToHex(digest.digest())
        LogManager.d(TAG, "Stream hash completed, bytes_processed=$totalBytes")
        return result
    }

    /**
     * Verify a hash using constant-time comparison to prevent timing attacks.
     * SECURITY: Uses MessageDigest.isEqual() which is constant-time.
     */
    fun verifyHash(input: String, expectedHash: String, algorithm: HashAlgorithm): Boolean {
        LogManager.d(TAG, "Verifying hash with ${algorithm.displayName}")
        val computedHash = hash(input, algorithm)

        // Convert both to lowercase bytes for constant-time comparison
        val computedBytes = computedHash.lowercase().toByteArray(Charsets.UTF_8)
        val expectedBytes = expectedHash.lowercase().toByteArray(Charsets.UTF_8)

        // Use constant-time comparison to prevent timing attacks
        val matches = constantTimeEquals(computedBytes, expectedBytes)
        LogManager.d(TAG, "Hash verification result: $matches")
        return matches
    }

    /**
     * Verify hash bytes using constant-time comparison.
     */
    fun verifyHashBytes(input: ByteArray, expectedHash: String, algorithm: HashAlgorithm): Boolean {
        val computedHash = hashBytes(input, algorithm)
        val computedBytes = computedHash.lowercase().toByteArray(Charsets.UTF_8)
        val expectedBytes = expectedHash.lowercase().toByteArray(Charsets.UTF_8)
        return constantTimeEquals(computedBytes, expectedBytes)
    }

    /**
     * Constant-time byte array comparison to prevent timing attacks.
     * Returns true if arrays are equal, false otherwise.
     * Time taken is independent of where arrays differ.
     */
    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) {
            // Still do a dummy comparison to maintain constant time
            // even when sizes differ (within reason)
            val dummy = ByteArray(a.size)
            isEqual(a, dummy)
            return false
        }
        return isEqual(a, b)
    }

    private fun bytesToHex(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Get a list of secure algorithms only.
     */
    fun getSecureAlgorithms(): List<HashAlgorithm> {
        return HashAlgorithm.entries.filter { it.isSecure }
    }
}
