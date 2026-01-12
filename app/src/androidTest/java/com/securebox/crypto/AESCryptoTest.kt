package com.securebox.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.AEADBadTagException

/**
 * Instrumented tests for AESCrypto.
 * Tests verify encryption/decryption roundtrips and security properties.
 */
@RunWith(AndroidJUnit4::class)
class AESCryptoTest {

    companion object {
        const val TEST_PASSWORD = "TestPassword123!"
        const val WRONG_PASSWORD = "WrongPassword456!"
    }

    // ============ Text Encryption/Decryption Tests ============

    @Test
    fun testEncryptDecrypt_text_roundtrip() {
        val plainText = "Hello, World!"
        val encrypted = AESCrypto.encrypt(plainText, TEST_PASSWORD)
        val decrypted = AESCrypto.decrypt(encrypted, TEST_PASSWORD)

        assertEquals("Decrypted text should match original", plainText, decrypted)
    }

    @Test
    fun testEncryptDecrypt_text_emptyString() {
        val plainText = ""
        val encrypted = AESCrypto.encrypt(plainText, TEST_PASSWORD)
        val decrypted = AESCrypto.decrypt(encrypted, TEST_PASSWORD)

        assertEquals("Empty string should encrypt/decrypt correctly", plainText, decrypted)
    }

    @Test
    fun testEncryptDecrypt_text_unicode() {
        val plainText = "Grüß Gott! 你好世界 🎉🔐"
        val encrypted = AESCrypto.encrypt(plainText, TEST_PASSWORD)
        val decrypted = AESCrypto.decrypt(encrypted, TEST_PASSWORD)

        assertEquals("Unicode should encrypt/decrypt correctly", plainText, decrypted)
    }

    @Test
    fun testEncryptDecrypt_text_longText() {
        val plainText = "A".repeat(100_000)
        val encrypted = AESCrypto.encrypt(plainText, TEST_PASSWORD)
        val decrypted = AESCrypto.decrypt(encrypted, TEST_PASSWORD)

        assertEquals("Long text should encrypt/decrypt correctly", plainText, decrypted)
    }

    @Test(expected = Exception::class)
    fun testDecrypt_text_wrongPassword() {
        val plainText = "Secret message"
        val encrypted = AESCrypto.encrypt(plainText, TEST_PASSWORD)

        // Should throw exception with wrong password
        AESCrypto.decrypt(encrypted, WRONG_PASSWORD)
    }

    @Test
    fun testEncrypt_text_differentCiphertexts() {
        val plainText = "Same text"

        val encrypted1 = AESCrypto.encrypt(plainText, TEST_PASSWORD)
        val encrypted2 = AESCrypto.encrypt(plainText, TEST_PASSWORD)

        // Same plaintext should produce different ciphertexts (due to random IV/salt)
        assertNotEquals("Same plaintext should produce different ciphertexts", encrypted1, encrypted2)
    }

    // ============ Bytes Encryption/Decryption Tests ============

    @Test
    fun testEncryptDecryptBytes_roundtrip() {
        val data = "Hello, bytes!".toByteArray()
        val encrypted = AESCrypto.encryptBytes(data, TEST_PASSWORD)
        val decrypted = AESCrypto.decryptBytes(encrypted, TEST_PASSWORD)

        assertArrayEquals("Decrypted bytes should match original", data, decrypted)
    }

    @Test
    fun testEncryptDecryptBytes_emptyArray() {
        val data = ByteArray(0)
        val encrypted = AESCrypto.encryptBytes(data, TEST_PASSWORD)
        val decrypted = AESCrypto.decryptBytes(encrypted, TEST_PASSWORD)

        assertArrayEquals("Empty array should encrypt/decrypt correctly", data, decrypted)
    }

    @Test
    fun testEncryptDecryptBytes_binaryData() {
        // Test with all possible byte values
        val data = ByteArray(256) { it.toByte() }
        val encrypted = AESCrypto.encryptBytes(data, TEST_PASSWORD)
        val decrypted = AESCrypto.decryptBytes(encrypted, TEST_PASSWORD)

        assertArrayEquals("Binary data should encrypt/decrypt correctly", data, decrypted)
    }

    @Test
    fun testEncryptDecryptBytes_largeData() {
        // 1 MB of random data
        val data = ByteArray(1024 * 1024) { (it % 256).toByte() }
        val encrypted = AESCrypto.encryptBytes(data, TEST_PASSWORD)
        val decrypted = AESCrypto.decryptBytes(encrypted, TEST_PASSWORD)

        assertArrayEquals("Large data should encrypt/decrypt correctly", data, decrypted)
    }

    @Test(expected = Exception::class)
    fun testDecryptBytes_wrongPassword() {
        val data = "Secret data".toByteArray()
        val encrypted = AESCrypto.encryptBytes(data, TEST_PASSWORD)

        AESCrypto.decryptBytes(encrypted, WRONG_PASSWORD)
    }

    // ============ File With Extension Tests ============

    @Test
    fun testEncryptDecryptFileWithExtension_roundtrip() {
        val data = "Image data".toByteArray()
        val extension = "jpg"

        val encrypted = AESCrypto.encryptFileWithExtension(data, extension, TEST_PASSWORD)
        val (decryptedExtension, decryptedData) = AESCrypto.decryptFileWithExtension(encrypted, TEST_PASSWORD)

        assertEquals("Extension should be preserved", extension, decryptedExtension)
        assertArrayEquals("Data should be preserved", data, decryptedData)
    }

    @Test
    fun testEncryptDecryptFileWithExtension_emptyExtension() {
        val data = "No extension".toByteArray()
        val extension = ""

        val encrypted = AESCrypto.encryptFileWithExtension(data, extension, TEST_PASSWORD)
        val (decryptedExtension, decryptedData) = AESCrypto.decryptFileWithExtension(encrypted, TEST_PASSWORD)

        assertEquals("Empty extension should be preserved", extension, decryptedExtension)
        assertArrayEquals("Data should be preserved", data, decryptedData)
    }

    @Test
    fun testEncryptDecryptFileWithExtension_longExtension() {
        val data = "Test".toByteArray()
        val extension = "verylongextension"

        val encrypted = AESCrypto.encryptFileWithExtension(data, extension, TEST_PASSWORD)
        val (decryptedExtension, _) = AESCrypto.decryptFileWithExtension(encrypted, TEST_PASSWORD)

        assertEquals("Long extension should be preserved", extension, decryptedExtension)
    }

    @Test(expected = Exception::class)
    fun testDecryptFileWithExtension_wrongPassword() {
        val data = "Secret file".toByteArray()
        val encrypted = AESCrypto.encryptFileWithExtension(data, "pdf", TEST_PASSWORD)

        AESCrypto.decryptFileWithExtension(encrypted, WRONG_PASSWORD)
    }

    // ============ Security Property Tests ============

    @Test
    fun testEncrypt_outputContainsNoPlaintext() {
        val plainText = "FINDME_SECRET_DATA_FINDME"
        val encrypted = AESCrypto.encrypt(plainText, TEST_PASSWORD)

        assertFalse("Ciphertext should not contain plaintext",
            encrypted.contains("FINDME"))
    }

    @Test
    fun testEncrypt_outputSize() {
        val plainText = "Test"
        val encrypted = AESCrypto.encrypt(plainText, TEST_PASSWORD)

        // Encrypted output should be larger due to salt + IV + auth tag
        // Base64 encoded, so even larger
        assertTrue("Encrypted output should be larger than plaintext",
            encrypted.length > plainText.length)
    }

    @Test
    fun testEncryptBytes_outputSize() {
        val data = ByteArray(100)
        val encrypted = AESCrypto.encryptBytes(data, TEST_PASSWORD)

        // Salt (16) + IV (12) + data (100) + tag (16) = 144 bytes minimum
        assertTrue("Encrypted should include overhead",
            encrypted.size >= data.size + 44)
    }

    // ============ Password Variations Tests ============

    @Test
    fun testEncryptDecrypt_emptyPassword() {
        val plainText = "Test with empty password"
        val encrypted = AESCrypto.encrypt(plainText, "")
        val decrypted = AESCrypto.decrypt(encrypted, "")

        assertEquals(plainText, decrypted)
    }

    @Test
    fun testEncryptDecrypt_longPassword() {
        val longPassword = "A".repeat(1000)
        val plainText = "Test with very long password"

        val encrypted = AESCrypto.encrypt(plainText, longPassword)
        val decrypted = AESCrypto.decrypt(encrypted, longPassword)

        assertEquals(plainText, decrypted)
    }

    @Test
    fun testEncryptDecrypt_unicodePassword() {
        val password = "密码🔐Пароль"
        val plainText = "Test with unicode password"

        val encrypted = AESCrypto.encrypt(plainText, password)
        val decrypted = AESCrypto.decrypt(encrypted, password)

        assertEquals(plainText, decrypted)
    }

    // ============ Integrity Tests ============

    @Test(expected = Exception::class)
    fun testDecrypt_tamperedCiphertext() {
        val plainText = "Important data"
        val encrypted = AESCrypto.encrypt(plainText, TEST_PASSWORD)

        // Tamper with the ciphertext
        val bytes = android.util.Base64.decode(encrypted, android.util.Base64.NO_WRAP)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0xFF).toByte()
        val tampered = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)

        // Should throw exception due to authentication failure
        AESCrypto.decrypt(tampered, TEST_PASSWORD)
    }

    @Test(expected = Exception::class)
    fun testDecryptBytes_tamperedData() {
        val data = "Important data".toByteArray()
        val encrypted = AESCrypto.encryptBytes(data, TEST_PASSWORD)

        // Tamper with the ciphertext
        val tampered = encrypted.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0xFF).toByte()

        AESCrypto.decryptBytes(tampered, TEST_PASSWORD)
    }

    // ============ Determinism Tests ============

    @Test
    fun testEncrypt_nonDeterministic() {
        val plainText = "Same input"
        val results = mutableSetOf<String>()

        repeat(10) {
            results.add(AESCrypto.encrypt(plainText, TEST_PASSWORD))
        }

        // All encryptions should produce unique ciphertexts
        assertEquals("Each encryption should be unique", 10, results.size)
    }
}
