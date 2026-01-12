package com.securebox.crypto

import android.util.Base64
import com.securebox.logging.LogManager
import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM encryption with Argon2id key derivation.
 *
 * Security features:
 * - AES-256-GCM: Authenticated encryption (confidentiality + integrity)
 * - Argon2id: Memory-hard KDF, resistant to GPU/ASIC attacks (OWASP recommended)
 * - Random salt and IV for each encryption
 *
 * Parameters (Maximum Security):
 * - Argon2id: 64 MiB memory, 3 iterations, 1 parallelism
 * - AES: 256-bit key, 128-bit auth tag
 * - Salt: 16 bytes, IV: 12 bytes
 */
object AESCrypto {
    private const val TAG = "AESCrypto"

    // AES-GCM parameters
    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val KEY_LENGTH = 256
    private const val KEY_LENGTH_BYTES = KEY_LENGTH / 8
    private const val IV_LENGTH = 12
    private const val SALT_LENGTH = 16
    private const val TAG_LENGTH = 128

    // Argon2id parameters - Maximum Security
    // Memory: 64 MiB (makes GPU attacks extremely expensive)
    // Iterations: 3 (additional CPU hardening)
    // Parallelism: 1 (single-threaded for consistent timing)
    private const val ARGON2_MEMORY_COST_KIB = 65536  // 64 MiB
    private const val ARGON2_ITERATIONS = 3
    private const val ARGON2_PARALLELISM = 1

    // Lazy-initialized Argon2 instance
    private val argon2 by lazy { Argon2Kt() }

    /**
     * Encrypts a string using AES-256-GCM.
     *
     * @param plainText Text to encrypt
     * @param password Password for key derivation
     * @return Base64-encoded ciphertext (includes salt and IV)
     */
    fun encrypt(plainText: String, password: String): String {
        LogManager.d(TAG, "Text encryption started")
        val salt = ByteArray(SALT_LENGTH).apply { SecureRandom().nextBytes(this) }
        val iv = ByteArray(IV_LENGTH).apply { SecureRandom().nextBytes(this) }

        // Use KeyMaterial with use() to ensure secure cleanup
        deriveKey(password, salt).use { keyMaterial ->
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, keyMaterial.getKeySpec(), GCMParameterSpec(TAG_LENGTH, iv))

            val plainBytes = plainText.toByteArray(Charsets.UTF_8)
            val cipherText = cipher.doFinal(plainBytes)

            // Wipe plaintext bytes
            wipeBytes(plainBytes)

            // Combine: salt + iv + ciphertext
            val combined = ByteArray(salt.size + iv.size + cipherText.size)
            System.arraycopy(salt, 0, combined, 0, salt.size)
            System.arraycopy(iv, 0, combined, salt.size, iv.size)
            System.arraycopy(cipherText, 0, combined, salt.size + iv.size, cipherText.size)

            val result = Base64.encodeToString(combined, Base64.NO_WRAP)
            LogManager.d(TAG, "Text encryption completed")
            return result
        }
    }

    /**
     * Decrypts a Base64-encoded ciphertext.
     *
     * @param encryptedText Base64-encoded ciphertext from [encrypt]
     * @param password Password used for encryption
     * @return Decrypted plaintext
     * @throws javax.crypto.AEADBadTagException if password is wrong or data is corrupted
     */
    fun decrypt(encryptedText: String, password: String): String {
        LogManager.d(TAG, "Text decryption started, input_length=${encryptedText.length}")
        val combined = Base64.decode(encryptedText, Base64.NO_WRAP)

        val salt = combined.copyOfRange(0, SALT_LENGTH)
        val iv = combined.copyOfRange(SALT_LENGTH, SALT_LENGTH + IV_LENGTH)
        val cipherText = combined.copyOfRange(SALT_LENGTH + IV_LENGTH, combined.size)

        // Use KeyMaterial with use() to ensure secure cleanup
        deriveKey(password, salt).use { keyMaterial ->
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, keyMaterial.getKeySpec(), GCMParameterSpec(TAG_LENGTH, iv))

            val plainBytes = cipher.doFinal(cipherText)
            val result = String(plainBytes, Charsets.UTF_8)

            // Wipe plaintext bytes
            wipeBytes(plainBytes)

            LogManager.d(TAG, "Text decryption completed, output_length=${result.length}")
            return result
        }
    }

    /**
     * Encrypts raw bytes using AES-256-GCM.
     *
     * @param data Data to encrypt
     * @param password Password for key derivation
     * @return Encrypted bytes (includes salt and IV prefix)
     */
    fun encryptBytes(data: ByteArray, password: String): ByteArray {
        LogManager.d(TAG, "Bytes encryption started, input_size=${data.size}")
        val salt = ByteArray(SALT_LENGTH).apply { SecureRandom().nextBytes(this) }
        val iv = ByteArray(IV_LENGTH).apply { SecureRandom().nextBytes(this) }

        // Use KeyMaterial with use() to ensure secure cleanup
        deriveKey(password, salt).use { keyMaterial ->
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, keyMaterial.getKeySpec(), GCMParameterSpec(TAG_LENGTH, iv))

            val cipherText = cipher.doFinal(data)

            val combined = ByteArray(salt.size + iv.size + cipherText.size)
            System.arraycopy(salt, 0, combined, 0, salt.size)
            System.arraycopy(iv, 0, combined, salt.size, iv.size)
            System.arraycopy(cipherText, 0, combined, salt.size + iv.size, cipherText.size)

            LogManager.d(TAG, "Bytes encryption completed, output_size=${combined.size}")
            return combined
        }
    }

    /**
     * Decrypts raw bytes.
     *
     * @param encryptedData Encrypted bytes from [encryptBytes]
     * @param password Password used for encryption
     * @return Decrypted data
     * @throws javax.crypto.AEADBadTagException if password is wrong or data is corrupted
     */
    fun decryptBytes(encryptedData: ByteArray, password: String): ByteArray {
        LogManager.d(TAG, "Bytes decryption started, input_size=${encryptedData.size}")
        val salt = encryptedData.copyOfRange(0, SALT_LENGTH)
        val iv = encryptedData.copyOfRange(SALT_LENGTH, SALT_LENGTH + IV_LENGTH)
        val cipherText = encryptedData.copyOfRange(SALT_LENGTH + IV_LENGTH, encryptedData.size)

        // Use KeyMaterial with use() to ensure secure cleanup
        deriveKey(password, salt).use { keyMaterial ->
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, keyMaterial.getKeySpec(), GCMParameterSpec(TAG_LENGTH, iv))

            val result = cipher.doFinal(cipherText)
            LogManager.d(TAG, "Bytes decryption completed, output_size=${result.size}")
            return result
        }
    }

    // Magic header to identify new format with embedded extension
    private val MAGIC_HEADER = byteArrayOf('C'.code.toByte(), 'T'.code.toByte(), 'F'.code.toByte(), 'X'.code.toByte())

    /**
     * Encrypts file data along with its extension.
     * Format: [4 bytes magic "CTFX"][1 byte ext length][ext bytes][file data]
     * This allows restoring the original file type after decryption.
     */
    fun encryptFileWithExtension(data: ByteArray, extension: String, password: String): ByteArray {
        LogManager.d(TAG, "File encryption with extension started, ext=$extension, size=${data.size}")

        // Prepare extension bytes (max 255 chars)
        val extBytes = extension.toByteArray(Charsets.UTF_8)
        val extLength = minOf(extBytes.size, 255)

        // Combine: [4 bytes magic][1 byte ext length][ext bytes][file data]
        val combined = ByteArray(MAGIC_HEADER.size + 1 + extLength + data.size)
        System.arraycopy(MAGIC_HEADER, 0, combined, 0, MAGIC_HEADER.size)
        combined[MAGIC_HEADER.size] = extLength.toByte()
        System.arraycopy(extBytes, 0, combined, MAGIC_HEADER.size + 1, extLength)
        System.arraycopy(data, 0, combined, MAGIC_HEADER.size + 1 + extLength, data.size)

        return encryptBytes(combined, password)
    }

    /**
     * Decrypts file data and extracts the original extension.
     * Returns Pair(extension, fileData)
     */
    fun decryptFileWithExtension(encryptedData: ByteArray, password: String): Pair<String, ByteArray> {
        LogManager.d(TAG, "File decryption with extension started")

        val decrypted = decryptBytes(encryptedData, password)

        // Check for magic header
        val hasNewFormat = decrypted.size > MAGIC_HEADER.size &&
                decrypted[0] == MAGIC_HEADER[0] &&
                decrypted[1] == MAGIC_HEADER[1] &&
                decrypted[2] == MAGIC_HEADER[2] &&
                decrypted[3] == MAGIC_HEADER[3]

        return if (hasNewFormat) {
            // Extract extension
            val extLength = decrypted[MAGIC_HEADER.size].toInt() and 0xFF
            val extension = if (extLength > 0 && MAGIC_HEADER.size + 1 + extLength <= decrypted.size) {
                String(decrypted, MAGIC_HEADER.size + 1, extLength, Charsets.UTF_8)
            } else {
                ""
            }
            val fileData = decrypted.copyOfRange(MAGIC_HEADER.size + 1 + extLength, decrypted.size)
            LogManager.d(TAG, "File decryption completed, ext=$extension, size=${fileData.size}")
            Pair(extension, fileData)
        } else {
            // No magic header - raw data
            LogManager.d(TAG, "File decryption completed, no extension, size=${decrypted.size}")
            Pair("", decrypted)
        }
    }

    /**
     * Derives a 256-bit AES key from password using Argon2id.
     *
     * Argon2id is the recommended choice by OWASP for password hashing:
     * - Memory-hard: Resistant to GPU/ASIC attacks
     * - Hybrid: Combines Argon2i (side-channel resistant) and Argon2d (GPU resistant)
     *
     * Parameters (Maximum Security):
     * - Memory: 64 MiB (3.4x OWASP minimum)
     * - Iterations: 3
     * - Parallelism: 1
     *
     * SECURITY: Returns a KeyMaterial wrapper that must be closed after use
     * to securely wipe key bytes from memory.
     */
    private fun deriveKey(password: String, salt: ByteArray): KeyMaterial {
        LogManager.d(TAG, "Argon2id key derivation started")

        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        try {
            val hashResult = argon2.hash(
                mode = Argon2Mode.ARGON2_ID,
                password = passwordBytes,
                salt = salt,
                tCostInIterations = ARGON2_ITERATIONS,
                mCostInKibibyte = ARGON2_MEMORY_COST_KIB,
                parallelism = ARGON2_PARALLELISM,
                hashLengthInBytes = KEY_LENGTH_BYTES
            )

            val keyBytes = hashResult.rawHashAsByteArray()
            LogManager.d(TAG, "Argon2id key derivation completed")

            return KeyMaterial(keyBytes)
        } finally {
            // Wipe password bytes from memory
            Arrays.fill(passwordBytes, 0.toByte())
        }
    }

    /**
     * Securely wipe a byte array by overwriting with zeros.
     */
    private fun wipeBytes(bytes: ByteArray) {
        Arrays.fill(bytes, 0.toByte())
    }

    /**
     * Wrapper for key material that ensures secure cleanup.
     * MUST be used with use() or close() to ensure key is wiped.
     */
    class KeyMaterial(private val keyBytes: ByteArray) : AutoCloseable {
        private var isDestroyed = false

        fun getKeySpec(): SecretKeySpec {
            check(!isDestroyed) { "Key material has been destroyed" }
            return SecretKeySpec(keyBytes, "AES")
        }

        override fun close() {
            if (!isDestroyed) {
                Arrays.fill(keyBytes, 0.toByte())
                isDestroyed = true
            }
        }

        fun destroy() = close()
    }
}
