package com.securebox.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream

/**
 * Instrumented tests for HashUtils.
 * Tests verify correct implementation of hash algorithms with known test vectors.
 */
@RunWith(AndroidJUnit4::class)
class HashUtilsTest {

    // Known test vectors from RFC/standards
    companion object {
        // Empty string hashes
        const val EMPTY_MD5 = "d41d8cd98f00b204e9800998ecf8427e"
        const val EMPTY_SHA1 = "da39a3ee5e6b4b0d3255bfef95601890afd80709"
        const val EMPTY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        const val EMPTY_SHA512 = "cf83e1357eefb8bdf1542850d66d8007d620e4050b5715dc83f4a921d36ce9ce47d0d13c5d85f2b0ff8318d2877eec2f63b931bd47417a81a538327af927da3e"

        // "hello" hashes
        const val HELLO_MD5 = "5d41402abc4b2a76b9719d911017c592"
        const val HELLO_SHA1 = "aaf4c61ddcc5e8a2dabede0f3b482cd9aea9434d"
        const val HELLO_SHA256 = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"
        const val HELLO_SHA512 = "9b71d224bd62f3785d96d46ad3ea3d73319bfbc2890caadae2dff72519673ca72323c3d99ba5c11d7c7acc6e14b8c5da0c4663475c2e5c3adef46f73bcdec043"
    }

    // ============ MD5 Tests ============

    @Test
    fun testMD5_emptyString() {
        val result = HashUtils.hash("", HashUtils.HashAlgorithm.MD5)
        assertEquals(EMPTY_MD5, result)
    }

    @Test
    fun testMD5_hello() {
        val result = HashUtils.hash("hello", HashUtils.HashAlgorithm.MD5)
        assertEquals(HELLO_MD5, result)
    }

    // ============ SHA-1 Tests ============

    @Test
    fun testSHA1_emptyString() {
        val result = HashUtils.hash("", HashUtils.HashAlgorithm.SHA1)
        assertEquals(EMPTY_SHA1, result)
    }

    @Test
    fun testSHA1_hello() {
        val result = HashUtils.hash("hello", HashUtils.HashAlgorithm.SHA1)
        assertEquals(HELLO_SHA1, result)
    }

    // ============ SHA-256 Tests ============

    @Test
    fun testSHA256_emptyString() {
        val result = HashUtils.hash("", HashUtils.HashAlgorithm.SHA256)
        assertEquals(EMPTY_SHA256, result)
    }

    @Test
    fun testSHA256_hello() {
        val result = HashUtils.hash("hello", HashUtils.HashAlgorithm.SHA256)
        assertEquals(HELLO_SHA256, result)
    }

    // ============ SHA-512 Tests ============

    @Test
    fun testSHA512_emptyString() {
        val result = HashUtils.hash("", HashUtils.HashAlgorithm.SHA512)
        assertEquals(EMPTY_SHA512, result)
    }

    @Test
    fun testSHA512_hello() {
        val result = HashUtils.hash("hello", HashUtils.HashAlgorithm.SHA512)
        assertEquals(HELLO_SHA512, result)
    }

    // ============ Bytes Tests ============

    @Test
    fun testHashBytes_SHA256() {
        val bytes = "hello".toByteArray(Charsets.UTF_8)
        val result = HashUtils.hashBytes(bytes, HashUtils.HashAlgorithm.SHA256)
        assertEquals(HELLO_SHA256, result)
    }

    @Test
    fun testHashBytes_emptyArray() {
        val result = HashUtils.hashBytes(ByteArray(0), HashUtils.HashAlgorithm.SHA256)
        assertEquals(EMPTY_SHA256, result)
    }

    // ============ Stream Tests ============

    @Test
    fun testHashStream_SHA256() {
        val inputStream = ByteArrayInputStream("hello".toByteArray(Charsets.UTF_8))
        val result = HashUtils.hashStream(inputStream, HashUtils.HashAlgorithm.SHA256)
        assertEquals(HELLO_SHA256, result)
    }

    @Test
    fun testHashStream_emptyStream() {
        val inputStream = ByteArrayInputStream(ByteArray(0))
        val result = HashUtils.hashStream(inputStream, HashUtils.HashAlgorithm.SHA256)
        assertEquals(EMPTY_SHA256, result)
    }

    @Test
    fun testHashStream_largeData() {
        // Test with 1MB of data to verify streaming works
        val data = ByteArray(1024 * 1024) { (it % 256).toByte() }
        val inputStream = ByteArrayInputStream(data)
        val result = HashUtils.hashStream(inputStream, HashUtils.HashAlgorithm.SHA256)

        // Verify against direct hash
        val expected = HashUtils.hashBytes(data, HashUtils.HashAlgorithm.SHA256)
        assertEquals(expected, result)
    }

    // ============ Verify Hash Tests ============

    @Test
    fun testVerifyHash_correct() {
        val isValid = HashUtils.verifyHash("hello", HELLO_SHA256, HashUtils.HashAlgorithm.SHA256)
        assertTrue(isValid)
    }

    @Test
    fun testVerifyHash_incorrect() {
        val isValid = HashUtils.verifyHash("hello", "wronghash", HashUtils.HashAlgorithm.SHA256)
        assertFalse(isValid)
    }

    @Test
    fun testVerifyHash_caseInsensitive() {
        val isValid = HashUtils.verifyHash("hello", HELLO_SHA256.uppercase(), HashUtils.HashAlgorithm.SHA256)
        assertTrue(isValid)
    }

    // ============ Unicode Tests ============

    @Test
    fun testHash_unicode() {
        // Test with German umlauts
        val result1 = HashUtils.hash("Grüß Gott", HashUtils.HashAlgorithm.SHA256)
        val result2 = HashUtils.hash("Grüß Gott", HashUtils.HashAlgorithm.SHA256)
        assertEquals(result1, result2)
        assertNotEquals(EMPTY_SHA256, result1)
    }

    @Test
    fun testHash_emoji() {
        val result = HashUtils.hash("Hello 👋 World 🌍", HashUtils.HashAlgorithm.SHA256)
        assertNotEquals(EMPTY_SHA256, result)
        assertEquals(64, result.length) // SHA-256 = 64 hex chars
    }

    // ============ Output Format Tests ============

    @Test
    fun testOutputFormat_MD5() {
        val result = HashUtils.hash("test", HashUtils.HashAlgorithm.MD5)
        assertEquals(32, result.length) // MD5 = 128 bits = 32 hex chars
        assertTrue(result.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun testOutputFormat_SHA1() {
        val result = HashUtils.hash("test", HashUtils.HashAlgorithm.SHA1)
        assertEquals(40, result.length) // SHA-1 = 160 bits = 40 hex chars
        assertTrue(result.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun testOutputFormat_SHA256() {
        val result = HashUtils.hash("test", HashUtils.HashAlgorithm.SHA256)
        assertEquals(64, result.length) // SHA-256 = 256 bits = 64 hex chars
        assertTrue(result.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun testOutputFormat_SHA512() {
        val result = HashUtils.hash("test", HashUtils.HashAlgorithm.SHA512)
        assertEquals(128, result.length) // SHA-512 = 512 bits = 128 hex chars
        assertTrue(result.all { it in '0'..'9' || it in 'a'..'f' })
    }

    // ============ Determinism Tests ============

    @Test
    fun testDeterminism() {
        val input = "Same input should produce same output"
        repeat(10) {
            val result = HashUtils.hash(input, HashUtils.HashAlgorithm.SHA256)
            assertEquals(HashUtils.hash(input, HashUtils.HashAlgorithm.SHA256), result)
        }
    }
}
