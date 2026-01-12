package com.securebox.secureshare

import com.securebox.logging.LogManager
import java.security.SecureRandom

/**
 * Cryptographic utilities for SecureShare sessions.
 * Generates secure session passwords for connection authentication.
 */
object SessionCrypto {
    private const val TAG = "SessionCrypto"

    // Base32 alphabet (RFC 4648) - easy to read/type, no ambiguous chars
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val PASSWORD_LENGTH = 16

    private val secureRandom = SecureRandom()

    /**
     * Generate a cryptographically secure session password.
     * Uses Base32 encoding for human-readability.
     *
     * 16 chars * 5 bits = 80 bits of entropy
     * Brute-force: 2^80 attempts needed
     */
    fun generateSessionPassword(): String {
        val password = StringBuilder(PASSWORD_LENGTH)
        val randomBytes = ByteArray(PASSWORD_LENGTH)
        secureRandom.nextBytes(randomBytes)

        for (i in 0 until PASSWORD_LENGTH) {
            // Use 5 bits per character (0-31 range for Base32)
            val index = (randomBytes[i].toInt() and 0xFF) % 32
            password.append(BASE32_ALPHABET[index])
        }

        val result = password.toString()
        LogManager.d(TAG, "Generated session password (${result.length} chars)")
        return result
    }

    /**
     * Validate a session password format.
     */
    fun isValidPassword(password: String): Boolean {
        if (password.length != PASSWORD_LENGTH) return false
        return password.all { it in BASE32_ALPHABET }
    }

    /**
     * Constant-time password comparison to prevent timing attacks.
     */
    fun verifyPassword(provided: String, expected: String): Boolean {
        if (provided.length != expected.length) {
            // Still do work to maintain constant time
            var dummy = 0
            for (i in expected.indices) {
                dummy = dummy or (expected[i].code xor 'A'.code)
            }
            return false
        }

        var result = 0
        for (i in provided.indices) {
            result = result or (provided[i].code xor expected[i].code)
        }
        return result == 0
    }
}
