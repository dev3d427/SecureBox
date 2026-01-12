package com.securebox.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests for [RSACrypto].
 *
 * Tests RSA-4096 key generation, encryption, and decryption with OAEP padding.
 */
@RunWith(AndroidJUnit4::class)
class RSACryptoTest {

    @Test
    fun generateKeyPair_createsValidKeyPair() {
        val keyPair = RSACrypto.generateKeyPair()

        assertNotNull(keyPair.publicKey)
        assertNotNull(keyPair.privateKey)
        assertTrue(keyPair.publicKey.isNotEmpty())
        assertTrue(keyPair.privateKey.isNotEmpty())
    }

    @Test
    fun encryptDecrypt_roundTrip_returnsOriginalText() {
        val keyPair = RSACrypto.generateKeyPair()
        val plainText = "Hello, RSA encryption!"

        val encrypted = RSACrypto.encrypt(plainText, keyPair.publicKey)
        val decrypted = RSACrypto.decrypt(encrypted, keyPair.privateKey)

        assertEquals(plainText, decrypted)
    }

    @Test
    fun encryptDecrypt_emptyString_works() {
        val keyPair = RSACrypto.generateKeyPair()
        val plainText = ""

        val encrypted = RSACrypto.encrypt(plainText, keyPair.publicKey)
        val decrypted = RSACrypto.decrypt(encrypted, keyPair.privateKey)

        assertEquals(plainText, decrypted)
    }

    @Test
    fun encryptDecrypt_unicodeText_preservesCharacters() {
        val keyPair = RSACrypto.generateKeyPair()
        val plainText = "日本語テスト 🔐 Ümläute"

        val encrypted = RSACrypto.encrypt(plainText, keyPair.publicKey)
        val decrypted = RSACrypto.decrypt(encrypted, keyPair.privateKey)

        assertEquals(plainText, decrypted)
    }

    @Test
    fun encryptDecrypt_maxLength_rsaOaep() {
        val keyPair = RSACrypto.generateKeyPair()
        // RSA-4096 with OAEP SHA-256 can encrypt up to 446 bytes
        val plainText = "A".repeat(400)

        val encrypted = RSACrypto.encrypt(plainText, keyPair.publicKey)
        val decrypted = RSACrypto.decrypt(encrypted, keyPair.privateKey)

        assertEquals(plainText, decrypted)
    }

    @Test
    fun encrypt_sameTextDifferentOutput_oaepRandomness() {
        val keyPair = RSACrypto.generateKeyPair()
        val plainText = "Test message"

        val encrypted1 = RSACrypto.encrypt(plainText, keyPair.publicKey)
        val encrypted2 = RSACrypto.encrypt(plainText, keyPair.publicKey)

        // OAEP uses random padding, so same plaintext produces different ciphertext
        assertNotEquals(encrypted1, encrypted2)

        // But both should decrypt to same plaintext
        assertEquals(plainText, RSACrypto.decrypt(encrypted1, keyPair.privateKey))
        assertEquals(plainText, RSACrypto.decrypt(encrypted2, keyPair.privateKey))
    }

    @Test
    fun generateKeyPair_differentEachTime() {
        val keyPair1 = RSACrypto.generateKeyPair()
        val keyPair2 = RSACrypto.generateKeyPair()

        assertNotEquals(keyPair1.publicKey, keyPair2.publicKey)
        assertNotEquals(keyPair1.privateKey, keyPair2.privateKey)
    }

    @Test(expected = Exception::class)
    fun decrypt_wrongPrivateKey_throwsException() {
        val keyPair1 = RSACrypto.generateKeyPair()
        val keyPair2 = RSACrypto.generateKeyPair()
        val plainText = "Secret message"

        val encrypted = RSACrypto.encrypt(plainText, keyPair1.publicKey)
        // Should throw exception when decrypting with wrong key
        RSACrypto.decrypt(encrypted, keyPair2.privateKey)
    }

    @Test(expected = Exception::class)
    fun decrypt_invalidCiphertext_throwsException() {
        val keyPair = RSACrypto.generateKeyPair()
        val invalidCiphertext = "not-valid-base64-ciphertext!@#"

        RSACrypto.decrypt(invalidCiphertext, keyPair.privateKey)
    }

    @Test(expected = Exception::class)
    fun encrypt_invalidPublicKey_throwsException() {
        val invalidKey = "not-a-valid-key"
        RSACrypto.encrypt("test", invalidKey)
    }
}
