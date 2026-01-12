package com.securebox.crypto

import com.securebox.logging.LogManager
import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Streaming AES-256-GCM encryption for large files.
 *
 * Security features:
 * - AES-256-GCM: Authenticated encryption per chunk
 * - Argon2id: Memory-hard key derivation (64 MiB, 3 iterations)
 * - Chunk index in AAD: Prevents reordering attacks
 * - Total chunk count in header: Prevents truncation attacks
 * - Unique IV per chunk: Maximum security
 *
 * File format (v2):
 * [Header]
 *   - 4 bytes: Magic "CTFS"
 *   - 1 byte: Version (2)
 *   - 16 bytes: Salt
 *   - 1 byte: Extension length
 *   - N bytes: Extension
 *   - 2 bytes: Hint length (v2+)
 *   - M bytes: Hint (UTF-8, v2+)
 *   - 8 bytes: Total chunks (Long)
 *   - 8 bytes: Original file size (Long)
 * [Chunks]
 *   For each chunk:
 *   - 4 bytes: Encrypted data size (Int, includes GCM tag)
 *   - 12 bytes: IV
 *   - N bytes: Encrypted data + 16 bytes GCM tag
 *   - AAD = chunk index (8 bytes, not stored, derived)
 */
object AESStreamCrypto {
    private const val TAG = "AESStreamCrypto"

    // File format
    private val MAGIC = byteArrayOf('C'.code.toByte(), 'T'.code.toByte(), 'F'.code.toByte(), 'S'.code.toByte())
    private const val VERSION: Byte = 2
    private const val VERSION_WITH_HINT: Byte = 2
    private const val MAX_HINT_LENGTH = 500

    // AES-GCM parameters
    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val KEY_LENGTH_BYTES = 32  // 256 bits
    private const val IV_LENGTH = 12
    private const val SALT_LENGTH = 16
    private const val TAG_LENGTH_BITS = 128
    private const val TAG_LENGTH_BYTES = 16

    // Chunk size: 8 MB (good balance between memory and performance)
    const val CHUNK_SIZE = 8 * 1024 * 1024

    // Argon2id parameters - Maximum Security
    private const val ARGON2_MEMORY_COST_KIB = 65536  // 64 MiB
    private const val ARGON2_ITERATIONS = 3
    private const val ARGON2_PARALLELISM = 1

    private val argon2 by lazy { Argon2Kt() }
    private val secureRandom = SecureRandom()

    /**
     * Encrypts a file using streaming with chunked AES-GCM.
     *
     * @param inputStream Source file stream
     * @param outputStream Destination encrypted file stream
     * @param password Encryption password
     * @param extension Original file extension (e.g., "jpg", "pdf")
     * @param fileSize Total size of input file (for header)
     * @param hint Optional password hint (max 500 chars)
     * @param onProgress Progress callback (0.0 to 1.0)
     */
    fun encryptStream(
        inputStream: InputStream,
        outputStream: OutputStream,
        password: String,
        extension: String,
        fileSize: Long,
        hint: String = "",
        onProgress: ((Float) -> Unit)? = null
    ) {
        LogManager.i(TAG, "Stream encryption started, size=$fileSize, ext=$extension, hasHint=${hint.isNotEmpty()}")

        // Generate salt and derive key
        val salt = ByteArray(SALT_LENGTH).apply { secureRandom.nextBytes(this) }
        val key = deriveKey(password, salt)

        // Calculate total chunks
        val totalChunks = if (fileSize == 0L) 0L else (fileSize + CHUNK_SIZE - 1) / CHUNK_SIZE
        LogManager.d(TAG, "Total chunks: $totalChunks")

        // Write header
        writeHeader(outputStream, salt, extension, hint, totalChunks, fileSize)

        // Encrypt chunks
        val buffer = ByteArray(CHUNK_SIZE)
        var chunkIndex = 0L
        var bytesProcessed = 0L

        while (true) {
            val bytesRead = readFully(inputStream, buffer)
            if (bytesRead == 0) break

            val chunkData = if (bytesRead == CHUNK_SIZE) buffer else buffer.copyOf(bytesRead)
            encryptChunk(outputStream, key, chunkData, chunkIndex)

            bytesProcessed += bytesRead
            chunkIndex++

            onProgress?.invoke(bytesProcessed.toFloat() / fileSize)

            if (bytesRead < CHUNK_SIZE) break  // Last chunk
        }

        LogManager.i(TAG, "Stream encryption completed, chunks=$chunkIndex")
    }

    /**
     * Decrypts a file using streaming with chunked AES-GCM.
     *
     * @param inputStream Source encrypted file stream
     * @param outputStream Destination decrypted file stream
     * @param password Decryption password
     * @param onProgress Progress callback (0.0 to 1.0)
     * @return Original file extension
     */
    fun decryptStream(
        inputStream: InputStream,
        outputStream: OutputStream,
        password: String,
        onProgress: ((Float) -> Unit)? = null
    ): String {
        LogManager.i(TAG, "Stream decryption started")

        // Read and validate header
        val header = readHeader(inputStream)
        LogManager.d(TAG, "Header: ext=${header.extension}, chunks=${header.totalChunks}, size=${header.originalSize}")

        // Derive key
        val key = deriveKey(password, header.salt)

        // Decrypt chunks
        var bytesWritten = 0L

        for (chunkIndex in 0 until header.totalChunks) {
            val decryptedChunk = decryptChunk(inputStream, key, chunkIndex)
            outputStream.write(decryptedChunk)

            bytesWritten += decryptedChunk.size
            onProgress?.invoke(bytesWritten.toFloat() / header.originalSize)
        }

        // Verify we got all data
        if (bytesWritten != header.originalSize) {
            throw SecurityException("File size mismatch: expected ${header.originalSize}, got $bytesWritten")
        }

        LogManager.i(TAG, "Stream decryption completed, size=$bytesWritten")
        return header.extension
    }

    /**
     * Read exactly the requested number of bytes, or less if EOF reached.
     */
    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var totalRead = 0
        while (totalRead < buffer.size) {
            val bytesRead = input.read(buffer, totalRead, buffer.size - totalRead)
            if (bytesRead == -1) break
            totalRead += bytesRead
        }
        return totalRead
    }

    private fun writeHeader(
        output: OutputStream,
        salt: ByteArray,
        extension: String,
        hint: String,
        totalChunks: Long,
        originalSize: Long
    ) {
        // Magic
        output.write(MAGIC)

        // Version
        output.write(VERSION.toInt())

        // Salt
        output.write(salt)

        // Extension
        val extBytes = extension.toByteArray(Charsets.UTF_8)
        val extLength = minOf(extBytes.size, 255)
        output.write(extLength)
        if (extLength > 0) {
            output.write(extBytes, 0, extLength)
        }

        // Hint (v2+): 2 bytes length + hint bytes
        val hintBytes = hint.take(MAX_HINT_LENGTH).toByteArray(Charsets.UTF_8)
        val hintLengthBuffer = ByteBuffer.allocate(2).putShort(hintBytes.size.toShort()).array()
        output.write(hintLengthBuffer)
        if (hintBytes.isNotEmpty()) {
            output.write(hintBytes)
        }

        // Total chunks (8 bytes, big-endian)
        val chunkBuffer = ByteBuffer.allocate(8).putLong(totalChunks).array()
        output.write(chunkBuffer)

        // Original size (8 bytes, big-endian)
        val sizeBuffer = ByteBuffer.allocate(8).putLong(originalSize).array()
        output.write(sizeBuffer)
    }

    private data class FileHeader(
        val salt: ByteArray,
        val extension: String,
        val hint: String,
        val totalChunks: Long,
        val originalSize: Long
    )

    /**
     * Data class to hold peeked header info (extension and hint).
     */
    data class PeekedHeader(
        val extension: String,
        val hint: String
    )

    /**
     * Reads only the header to get file extension without decrypting.
     * Useful for getting the original filename before prompting where to save.
     */
    fun peekExtension(inputStream: InputStream): String {
        return peekHeader(inputStream).extension
    }

    /**
     * Reads only the header to get password hint without decrypting.
     * Useful for showing hint before user enters password.
     */
    fun peekHint(inputStream: InputStream): String {
        return peekHeader(inputStream).hint
    }

    /**
     * Reads the header to get extension and hint without decrypting.
     */
    fun peekHeader(inputStream: InputStream): PeekedHeader {
        // Magic
        val magic = ByteArray(4)
        if (readFully(inputStream, magic) != 4 || !magic.contentEquals(MAGIC)) {
            throw SecurityException("Invalid file format: bad magic")
        }

        // Version
        val version = inputStream.read()
        if (version < 1 || version > VERSION.toInt()) {
            throw SecurityException("Unsupported file version: $version")
        }

        // Skip salt (16 bytes)
        val salt = ByteArray(SALT_LENGTH)
        if (readFully(inputStream, salt) != SALT_LENGTH) {
            throw SecurityException("Invalid file format: incomplete salt")
        }

        // Extension
        val extLength = inputStream.read()
        if (extLength < 0) {
            throw SecurityException("Invalid file format: bad extension length")
        }
        val extension = if (extLength > 0) {
            val extBytes = ByteArray(extLength)
            if (readFully(inputStream, extBytes) != extLength) {
                throw SecurityException("Invalid file format: incomplete extension")
            }
            String(extBytes, Charsets.UTF_8)
        } else {
            ""
        }

        // Hint (v2+)
        val hint = if (version >= VERSION_WITH_HINT.toInt()) {
            val hintLengthBuffer = ByteArray(2)
            if (readFully(inputStream, hintLengthBuffer) != 2) {
                throw SecurityException("Invalid file format: incomplete hint length")
            }
            val hintLength = ByteBuffer.wrap(hintLengthBuffer).getShort().toInt() and 0xFFFF
            if (hintLength > 0) {
                val hintBytes = ByteArray(hintLength)
                if (readFully(inputStream, hintBytes) != hintLength) {
                    throw SecurityException("Invalid file format: incomplete hint")
                }
                String(hintBytes, Charsets.UTF_8)
            } else {
                ""
            }
        } else {
            "" // v1 files have no hint
        }

        return PeekedHeader(extension, hint)
    }

    private fun readHeader(input: InputStream): FileHeader {
        // Magic
        val magic = ByteArray(4)
        if (readFully(input, magic) != 4 || !magic.contentEquals(MAGIC)) {
            throw SecurityException("Invalid file format: bad magic")
        }

        // Version
        val version = input.read()
        if (version < 1 || version > VERSION.toInt()) {
            throw SecurityException("Unsupported file version: $version")
        }

        // Salt
        val salt = ByteArray(SALT_LENGTH)
        if (readFully(input, salt) != SALT_LENGTH) {
            throw SecurityException("Invalid file format: incomplete salt")
        }

        // Extension
        val extLength = input.read()
        if (extLength < 0) {
            throw SecurityException("Invalid file format: bad extension length")
        }
        val extension = if (extLength > 0) {
            val extBytes = ByteArray(extLength)
            if (readFully(input, extBytes) != extLength) {
                throw SecurityException("Invalid file format: incomplete extension")
            }
            String(extBytes, Charsets.UTF_8)
        } else {
            ""
        }

        // Hint (v2+)
        val hint = if (version >= VERSION_WITH_HINT.toInt()) {
            val hintLengthBuffer = ByteArray(2)
            if (readFully(input, hintLengthBuffer) != 2) {
                throw SecurityException("Invalid file format: incomplete hint length")
            }
            val hintLength = ByteBuffer.wrap(hintLengthBuffer).getShort().toInt() and 0xFFFF
            if (hintLength > 0) {
                val hintBytes = ByteArray(hintLength)
                if (readFully(input, hintBytes) != hintLength) {
                    throw SecurityException("Invalid file format: incomplete hint")
                }
                String(hintBytes, Charsets.UTF_8)
            } else {
                ""
            }
        } else {
            "" // v1 files have no hint
        }

        // Total chunks
        val chunkBuffer = ByteArray(8)
        if (readFully(input, chunkBuffer) != 8) {
            throw SecurityException("Invalid file format: incomplete chunk count")
        }
        val totalChunks = ByteBuffer.wrap(chunkBuffer).getLong()

        // Original size
        val sizeBuffer = ByteArray(8)
        if (readFully(input, sizeBuffer) != 8) {
            throw SecurityException("Invalid file format: incomplete size")
        }
        val originalSize = ByteBuffer.wrap(sizeBuffer).getLong()

        return FileHeader(salt, extension, hint, totalChunks, originalSize)
    }

    private fun encryptChunk(output: OutputStream, key: SecretKeySpec, data: ByteArray, chunkIndex: Long) {
        // Generate unique IV for this chunk
        val iv = ByteArray(IV_LENGTH).apply { secureRandom.nextBytes(this) }

        // Create AAD from chunk index (prevents reordering)
        val aad = ByteBuffer.allocate(8).putLong(chunkIndex).array()

        // Encrypt
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        cipher.updateAAD(aad)
        val cipherText = cipher.doFinal(data)

        // Write chunk size (4 bytes)
        val sizeBuffer = ByteBuffer.allocate(4).putInt(cipherText.size).array()
        output.write(sizeBuffer)

        // Write IV
        output.write(iv)

        // Write ciphertext (includes GCM tag)
        output.write(cipherText)
    }

    private fun decryptChunk(input: InputStream, key: SecretKeySpec, chunkIndex: Long): ByteArray {
        // Read chunk size
        val sizeBuffer = ByteArray(4)
        if (readFully(input, sizeBuffer) != 4) {
            throw SecurityException("Invalid chunk $chunkIndex: incomplete size")
        }
        val cipherSize = ByteBuffer.wrap(sizeBuffer).getInt()

        if (cipherSize < TAG_LENGTH_BYTES || cipherSize > CHUNK_SIZE + TAG_LENGTH_BYTES) {
            throw SecurityException("Invalid chunk $chunkIndex: bad size $cipherSize")
        }

        // Read IV
        val iv = ByteArray(IV_LENGTH)
        if (readFully(input, iv) != IV_LENGTH) {
            throw SecurityException("Invalid chunk $chunkIndex: incomplete IV")
        }

        // Read ciphertext
        val cipherText = ByteArray(cipherSize)
        if (readFully(input, cipherText) != cipherSize) {
            throw SecurityException("Invalid chunk $chunkIndex: incomplete data")
        }

        // Create AAD from chunk index
        val aad = ByteBuffer.allocate(8).putLong(chunkIndex).array()

        // Decrypt
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        cipher.updateAAD(aad)

        return cipher.doFinal(cipherText)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        LogManager.d(TAG, "Argon2id key derivation started")

        val hashResult = argon2.hash(
            mode = Argon2Mode.ARGON2_ID,
            password = password.toByteArray(Charsets.UTF_8),
            salt = salt,
            tCostInIterations = ARGON2_ITERATIONS,
            mCostInKibibyte = ARGON2_MEMORY_COST_KIB,
            parallelism = ARGON2_PARALLELISM,
            hashLengthInBytes = KEY_LENGTH_BYTES
        )

        val keyBytes = hashResult.rawHashAsByteArray()
        LogManager.d(TAG, "Argon2id key derivation completed")

        return SecretKeySpec(keyBytes, "AES")
    }
}
