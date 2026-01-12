package com.securebox.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Instrumented tests for AESStreamCrypto.
 * Tests verify streaming encryption/decryption for large files.
 */
@RunWith(AndroidJUnit4::class)
class AESStreamCryptoTest {

    companion object {
        const val TEST_PASSWORD = "StreamTestPassword123!"
        const val WRONG_PASSWORD = "WrongPassword456!"
    }

    // ============ Basic Roundtrip Tests ============

    @Test
    fun testEncryptDecryptStream_smallFile() {
        val data = "Hello, Stream Encryption!".toByteArray()
        val extension = "txt"

        val (encrypted, decrypted, decryptedExt) = encryptDecryptRoundtrip(data, extension)

        assertEquals("Extension should be preserved", extension, decryptedExt)
        assertArrayEquals("Data should be preserved", data, decrypted)
    }

    @Test
    fun testEncryptDecryptStream_emptyFile() {
        val data = ByteArray(0)
        val extension = "bin"

        val (encrypted, decrypted, decryptedExt) = encryptDecryptRoundtrip(data, extension)

        assertEquals(extension, decryptedExt)
        assertArrayEquals(data, decrypted)
    }

    @Test
    fun testEncryptDecryptStream_exactlyOneChunk() {
        // Exactly 8 MB = one chunk
        val data = ByteArray(AESStreamCrypto.CHUNK_SIZE) { (it % 256).toByte() }
        val extension = "dat"

        val (_, decrypted, decryptedExt) = encryptDecryptRoundtrip(data, extension)

        assertEquals(extension, decryptedExt)
        assertArrayEquals(data, decrypted)
    }

    @Test
    fun testEncryptDecryptStream_multipleChunks() {
        // 20 MB = 3 chunks (8 + 8 + 4)
        val data = ByteArray(20 * 1024 * 1024) { (it % 256).toByte() }
        val extension = "large"

        val (_, decrypted, decryptedExt) = encryptDecryptRoundtrip(data, extension)

        assertEquals(extension, decryptedExt)
        assertArrayEquals(data, decrypted)
    }

    @Test
    fun testEncryptDecryptStream_chunkBoundary() {
        // Exactly at chunk boundary + 1 byte
        val data = ByteArray(AESStreamCrypto.CHUNK_SIZE + 1) { (it % 256).toByte() }

        val (_, decrypted, _) = encryptDecryptRoundtrip(data, "bin")

        assertArrayEquals(data, decrypted)
    }

    // ============ Extension Tests ============

    @Test
    fun testEncryptDecryptStream_emptyExtension() {
        val data = "No extension".toByteArray()

        val (_, _, decryptedExt) = encryptDecryptRoundtrip(data, "")

        assertEquals("", decryptedExt)
    }

    @Test
    fun testEncryptDecryptStream_longExtension() {
        val data = "Test".toByteArray()
        val extension = "verylongfileextension"

        val (_, _, decryptedExt) = encryptDecryptRoundtrip(data, extension)

        assertEquals(extension, decryptedExt)
    }

    @Test
    fun testPeekExtension() {
        val data = "Test data".toByteArray()
        val extension = "pdf"

        val encryptedStream = ByteArrayOutputStream()
        val inputStream = ByteArrayInputStream(data)

        AESStreamCrypto.encryptStream(
            inputStream = inputStream,
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = extension,
            fileSize = data.size.toLong()
        )

        // Peek extension from encrypted stream
        val peekedExtension = AESStreamCrypto.peekExtension(
            ByteArrayInputStream(encryptedStream.toByteArray())
        )

        assertEquals("Peeked extension should match", extension, peekedExtension)
    }

    // ============ Wrong Password Tests ============

    @Test(expected = Exception::class)
    fun testDecryptStream_wrongPassword() {
        val data = "Secret data".toByteArray()

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "txt",
            fileSize = data.size.toLong()
        )

        val decryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.decryptStream(
            inputStream = ByteArrayInputStream(encryptedStream.toByteArray()),
            outputStream = decryptedStream,
            password = WRONG_PASSWORD
        )
    }

    // ============ Invalid File Format Tests ============

    @Test(expected = SecurityException::class)
    fun testDecryptStream_invalidMagic() {
        val invalidData = "XXXX".toByteArray() + ByteArray(100)

        AESStreamCrypto.decryptStream(
            inputStream = ByteArrayInputStream(invalidData),
            outputStream = ByteArrayOutputStream(),
            password = TEST_PASSWORD
        )
    }

    @Test(expected = SecurityException::class)
    fun testPeekExtension_invalidMagic() {
        val invalidData = "INVALID".toByteArray()

        AESStreamCrypto.peekExtension(ByteArrayInputStream(invalidData))
    }

    @Test(expected = SecurityException::class)
    fun testDecryptStream_wrongVersion() {
        val data = "CTFS".toByteArray() + byteArrayOf(99) + ByteArray(100) // Version 99

        AESStreamCrypto.decryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = ByteArrayOutputStream(),
            password = TEST_PASSWORD
        )
    }

    // ============ Progress Callback Tests ============

    @Test
    fun testEncryptStream_progressCallback() {
        val data = ByteArray(AESStreamCrypto.CHUNK_SIZE * 2) // 2 chunks
        val progressValues = mutableListOf<Float>()

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "bin",
            fileSize = data.size.toLong(),
            onProgress = { progressValues.add(it) }
        )

        assertTrue("Progress should be reported", progressValues.isNotEmpty())
        assertTrue("Progress should reach ~1.0", progressValues.last() >= 0.99f)
        assertTrue("Progress should increase", progressValues == progressValues.sorted())
    }

    @Test
    fun testDecryptStream_progressCallback() {
        val data = ByteArray(AESStreamCrypto.CHUNK_SIZE * 2)
        val progressValues = mutableListOf<Float>()

        // First encrypt
        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "bin",
            fileSize = data.size.toLong()
        )

        // Then decrypt with progress
        val decryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.decryptStream(
            inputStream = ByteArrayInputStream(encryptedStream.toByteArray()),
            outputStream = decryptedStream,
            password = TEST_PASSWORD,
            onProgress = { progressValues.add(it) }
        )

        assertTrue("Progress should be reported", progressValues.isNotEmpty())
        assertTrue("Progress should reach ~1.0", progressValues.last() >= 0.99f)
    }

    // ============ Security Property Tests ============

    @Test
    fun testEncryptStream_differentCiphertexts() {
        val data = "Same data".toByteArray()

        val encrypted1 = ByteArrayOutputStream()
        val encrypted2 = ByteArrayOutputStream()

        AESStreamCrypto.encryptStream(
            ByteArrayInputStream(data), encrypted1, TEST_PASSWORD, "txt", data.size.toLong()
        )
        AESStreamCrypto.encryptStream(
            ByteArrayInputStream(data), encrypted2, TEST_PASSWORD, "txt", data.size.toLong()
        )

        assertFalse("Same data should produce different ciphertexts",
            encrypted1.toByteArray().contentEquals(encrypted2.toByteArray()))
    }

    @Test
    fun testEncryptStream_noPlaintextInOutput() {
        val data = "FINDME_SECRET_DATA_FINDME".toByteArray()

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            ByteArrayInputStream(data), encryptedStream, TEST_PASSWORD, "txt", data.size.toLong()
        )

        val encryptedString = String(encryptedStream.toByteArray(), Charsets.ISO_8859_1)
        assertFalse("Ciphertext should not contain plaintext",
            encryptedString.contains("FINDME"))
    }

    // ============ Tamper Detection Tests ============

    @Test(expected = Exception::class)
    fun testDecryptStream_tamperedChunk() {
        val data = ByteArray(AESStreamCrypto.CHUNK_SIZE * 2) { (it % 256).toByte() }

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            ByteArrayInputStream(data), encryptedStream, TEST_PASSWORD, "bin", data.size.toLong()
        )

        // Tamper with the encrypted data (modify a byte in the middle)
        val tamperedData = encryptedStream.toByteArray()
        tamperedData[tamperedData.size / 2] = (tamperedData[tamperedData.size / 2].toInt() xor 0xFF).toByte()

        // Should fail authentication
        AESStreamCrypto.decryptStream(
            ByteArrayInputStream(tamperedData),
            ByteArrayOutputStream(),
            TEST_PASSWORD
        )
    }

    // ============ Binary Data Tests ============

    @Test
    fun testEncryptDecryptStream_allByteValues() {
        // Test with all possible byte values
        val data = ByteArray(256) { it.toByte() }

        val (_, decrypted, _) = encryptDecryptRoundtrip(data, "bin")

        assertArrayEquals(data, decrypted)
    }

    @Test
    fun testEncryptDecryptStream_randomData() {
        val data = ByteArray(10000) { (Math.random() * 256).toInt().toByte() }

        val (_, decrypted, _) = encryptDecryptRoundtrip(data, "random")

        assertArrayEquals(data, decrypted)
    }

    // ============ Header Verification Tests ============

    @Test
    fun testEncryptedStream_hasMagicHeader() {
        val data = "Test".toByteArray()

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            ByteArrayInputStream(data), encryptedStream, TEST_PASSWORD, "txt", data.size.toLong()
        )

        val encrypted = encryptedStream.toByteArray()
        assertEquals('C'.code.toByte(), encrypted[0])
        assertEquals('T'.code.toByte(), encrypted[1])
        assertEquals('F'.code.toByte(), encrypted[2])
        assertEquals('S'.code.toByte(), encrypted[3])
    }

    @Test
    fun testEncryptedStream_hasVersion2() {
        val data = "Test".toByteArray()

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            ByteArrayInputStream(data), encryptedStream, TEST_PASSWORD, "txt", data.size.toLong()
        )

        val encrypted = encryptedStream.toByteArray()
        assertEquals("Version should be 2", 2.toByte(), encrypted[4])
    }

    // ============ Password Hint Tests ============

    @Test
    fun testEncryptDecryptStream_withHint() {
        val data = "Secret data".toByteArray()
        val extension = "txt"
        val hint = "My favorite movie"

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = extension,
            fileSize = data.size.toLong(),
            hint = hint
        )

        // Decrypt and verify data is correct
        val decryptedStream = ByteArrayOutputStream()
        val decryptedExt = AESStreamCrypto.decryptStream(
            inputStream = ByteArrayInputStream(encryptedStream.toByteArray()),
            outputStream = decryptedStream,
            password = TEST_PASSWORD
        )

        assertEquals(extension, decryptedExt)
        assertArrayEquals(data, decryptedStream.toByteArray())
    }

    @Test
    fun testPeekHint() {
        val data = "Test data".toByteArray()
        val hint = "Remember: birthday + pet name"

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "txt",
            fileSize = data.size.toLong(),
            hint = hint
        )

        // Peek hint from encrypted stream
        val peekedHint = AESStreamCrypto.peekHint(
            ByteArrayInputStream(encryptedStream.toByteArray())
        )

        assertEquals("Peeked hint should match", hint, peekedHint)
    }

    @Test
    fun testPeekHeader() {
        val data = "Test data".toByteArray()
        val extension = "pdf"
        val hint = "Work password"

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = extension,
            fileSize = data.size.toLong(),
            hint = hint
        )

        // Peek full header
        val header = AESStreamCrypto.peekHeader(
            ByteArrayInputStream(encryptedStream.toByteArray())
        )

        assertEquals("Extension should match", extension, header.extension)
        assertEquals("Hint should match", hint, header.hint)
    }

    @Test
    fun testEncryptDecryptStream_emptyHint() {
        val data = "Test".toByteArray()

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "txt",
            fileSize = data.size.toLong(),
            hint = ""  // Empty hint
        )

        val peekedHint = AESStreamCrypto.peekHint(
            ByteArrayInputStream(encryptedStream.toByteArray())
        )

        assertEquals("Empty hint should be preserved", "", peekedHint)
    }

    @Test
    fun testEncryptDecryptStream_longHint() {
        val data = "Test".toByteArray()
        val longHint = "A".repeat(500)  // Max hint length

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "txt",
            fileSize = data.size.toLong(),
            hint = longHint
        )

        val peekedHint = AESStreamCrypto.peekHint(
            ByteArrayInputStream(encryptedStream.toByteArray())
        )

        assertEquals("Long hint should be preserved", longHint, peekedHint)
    }

    @Test
    fun testEncryptDecryptStream_hintTruncation() {
        val data = "Test".toByteArray()
        val tooLongHint = "B".repeat(600)  // Over max length

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "txt",
            fileSize = data.size.toLong(),
            hint = tooLongHint
        )

        val peekedHint = AESStreamCrypto.peekHint(
            ByteArrayInputStream(encryptedStream.toByteArray())
        )

        assertEquals("Hint should be truncated to 500 chars", 500, peekedHint.length)
        assertEquals("Hint should be truncated", "B".repeat(500), peekedHint)
    }

    @Test
    fun testEncryptDecryptStream_unicodeHint() {
        val data = "Test".toByteArray()
        val unicodeHint = "Password: 日本語 🔐 émojis"

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "txt",
            fileSize = data.size.toLong(),
            hint = unicodeHint
        )

        val peekedHint = AESStreamCrypto.peekHint(
            ByteArrayInputStream(encryptedStream.toByteArray())
        )

        assertEquals("Unicode hint should be preserved", unicodeHint, peekedHint)
    }

    @Test
    fun testEncryptDecryptStream_noHintParameter() {
        // Test default parameter (no hint)
        val data = "Test".toByteArray()

        val encryptedStream = ByteArrayOutputStream()
        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = "txt",
            fileSize = data.size.toLong()
            // No hint parameter - uses default ""
        )

        val peekedHint = AESStreamCrypto.peekHint(
            ByteArrayInputStream(encryptedStream.toByteArray())
        )

        assertEquals("Default hint should be empty", "", peekedHint)
    }

    // ============ Helper Function ============

    private fun encryptDecryptRoundtrip(
        data: ByteArray,
        extension: String
    ): Triple<ByteArray, ByteArray, String> {
        val encryptedStream = ByteArrayOutputStream()

        AESStreamCrypto.encryptStream(
            inputStream = ByteArrayInputStream(data),
            outputStream = encryptedStream,
            password = TEST_PASSWORD,
            extension = extension,
            fileSize = data.size.toLong()
        )

        val encrypted = encryptedStream.toByteArray()

        val decryptedStream = ByteArrayOutputStream()
        val decryptedExtension = AESStreamCrypto.decryptStream(
            inputStream = ByteArrayInputStream(encrypted),
            outputStream = decryptedStream,
            password = TEST_PASSWORD
        )

        return Triple(encrypted, decryptedStream.toByteArray(), decryptedExtension)
    }
}
