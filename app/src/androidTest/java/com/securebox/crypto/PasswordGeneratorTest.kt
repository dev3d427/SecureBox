package com.securebox.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests for PasswordGenerator.
 * Tests verify password generation, entropy calculation, and strength assessment.
 */
@RunWith(AndroidJUnit4::class)
class PasswordGeneratorTest {

    // ============ Length Tests ============

    @Test
    fun testGenerate_correctLength() {
        val options = PasswordOptions()
        listOf(8, 12, 16, 20, 32, 64).forEach { length ->
            val password = PasswordGenerator.generate(length, options)
            assertEquals("Password should be exactly $length characters", length, password.length)
        }
    }

    @Test
    fun testGenerate_minimumLength() {
        val options = PasswordOptions()
        val password = PasswordGenerator.generate(4, options)
        assertEquals(4, password.length)
    }

    // ============ Character Set Tests ============

    @Test
    fun testGenerate_lowercaseOnly() {
        val options = PasswordOptions(
            includeLowercase = true,
            includeUppercase = false,
            includeDigits = false,
            includeSymbols = false
        )
        val password = PasswordGenerator.generate(20, options)
        assertTrue("Should contain only lowercase", password.all { it in 'a'..'z' })
    }

    @Test
    fun testGenerate_uppercaseOnly() {
        val options = PasswordOptions(
            includeLowercase = false,
            includeUppercase = true,
            includeDigits = false,
            includeSymbols = false
        )
        val password = PasswordGenerator.generate(20, options)
        assertTrue("Should contain only uppercase", password.all { it in 'A'..'Z' })
    }

    @Test
    fun testGenerate_digitsOnly() {
        val options = PasswordOptions(
            includeLowercase = false,
            includeUppercase = false,
            includeDigits = true,
            includeSymbols = false
        )
        val password = PasswordGenerator.generate(20, options)
        assertTrue("Should contain only digits", password.all { it.isDigit() })
    }

    @Test
    fun testGenerate_symbolsOnly() {
        val options = PasswordOptions(
            includeLowercase = false,
            includeUppercase = false,
            includeDigits = false,
            includeSymbols = true
        )
        val password = PasswordGenerator.generate(20, options)
        assertTrue("Should contain only symbols", password.all { !it.isLetterOrDigit() })
    }

    @Test
    fun testGenerate_allCharacterTypes() {
        val options = PasswordOptions(
            includeLowercase = true,
            includeUppercase = true,
            includeDigits = true,
            includeSymbols = true
        )
        // Generate longer password to ensure all types are included
        val password = PasswordGenerator.generate(20, options)

        assertTrue("Should contain lowercase", password.any { it in 'a'..'z' })
        assertTrue("Should contain uppercase", password.any { it in 'A'..'Z' })
        assertTrue("Should contain digits", password.any { it.isDigit() })
        assertTrue("Should contain symbols", password.any { !it.isLetterOrDigit() })
    }

    @Test
    fun testGenerate_emptyCharset() {
        val options = PasswordOptions(
            includeLowercase = false,
            includeUppercase = false,
            includeDigits = false,
            includeSymbols = false
        )
        val password = PasswordGenerator.generate(10, options)
        assertEquals("Empty charset should return empty string", "", password)
    }

    // ============ Exclusion Tests ============

    @Test
    fun testGenerate_excludeSimilar() {
        val options = PasswordOptions(
            includeLowercase = true,
            includeUppercase = true,
            includeDigits = true,
            includeSymbols = false,
            excludeSimilar = true
        )
        val similarChars = "il1Lo0O"

        // Generate multiple passwords to increase confidence
        repeat(10) {
            val password = PasswordGenerator.generate(50, options)
            assertFalse("Should not contain similar chars: $password",
                password.any { it in similarChars })
        }
    }

    @Test
    fun testGenerate_excludeAmbiguous() {
        val options = PasswordOptions(
            includeLowercase = true,
            includeUppercase = true,
            includeDigits = true,
            includeSymbols = true,
            excludeAmbiguous = true
        )
        val ambiguousChars = "{}[]()/\\'\"`~,;:.<>"

        repeat(10) {
            val password = PasswordGenerator.generate(50, options)
            assertFalse("Should not contain ambiguous chars",
                password.any { it in ambiguousChars })
        }
    }

    // ============ PIN Tests ============

    @Test
    fun testGeneratePin_correctLength() {
        listOf(4, 6, 8).forEach { length ->
            val pin = PasswordGenerator.generatePin(length)
            assertEquals(length, pin.length)
        }
    }

    @Test
    fun testGeneratePin_onlyDigits() {
        val pin = PasswordGenerator.generatePin(10)
        assertTrue("PIN should contain only digits", pin.all { it.isDigit() })
    }

    // ============ Passphrase Tests ============

    @Test
    fun testGeneratePassphrase_correctWordCount() {
        listOf(3, 4, 5, 6).forEach { wordCount ->
            val passphrase = PasswordGenerator.generatePassphrase(wordCount, "-")
            val words = passphrase.split("-")
            assertEquals(wordCount, words.size)
        }
    }

    @Test
    fun testGeneratePassphrase_customSeparator() {
        val passphrase = PasswordGenerator.generatePassphrase(4, "_")
        assertTrue("Should use underscore separator", passphrase.contains("_"))
        assertFalse("Should not contain hyphen", passphrase.contains("-"))
    }

    @Test
    fun testGeneratePassphrase_capitalized() {
        val passphrase = PasswordGenerator.generatePassphrase(4, "-", capitalize = true)
        val words = passphrase.split("-")
        words.forEach { word ->
            assertTrue("Each word should start with uppercase: $word",
                word.first().isUpperCase())
        }
    }

    @Test
    fun testGeneratePassphrase_notCapitalized() {
        val passphrase = PasswordGenerator.generatePassphrase(4, "-", capitalize = false)
        val words = passphrase.split("-")
        words.forEach { word ->
            assertTrue("Each word should be lowercase: $word",
                word.all { it.isLowerCase() })
        }
    }

    // ============ Entropy Tests ============

    @Test
    fun testCalculateEntropy_emptyPassword() {
        val entropy = PasswordGenerator.calculateEntropy("")
        assertEquals(0.0, entropy, 0.001)
    }

    @Test
    fun testCalculateEntropy_lowercaseOnly() {
        // 8 lowercase chars = 8 * log2(26) = 8 * 4.7 = ~37.6 bits
        val entropy = PasswordGenerator.calculateEntropy("abcdefgh")
        assertTrue("Entropy should be around 37.6 bits", entropy > 37 && entropy < 38)
    }

    @Test
    fun testCalculateEntropy_mixedCase() {
        // 8 chars with upper+lower = 8 * log2(52) = 8 * 5.7 = ~45.6 bits
        val entropy = PasswordGenerator.calculateEntropy("AbCdEfGh")
        assertTrue("Entropy should be around 45.6 bits", entropy > 45 && entropy < 46)
    }

    @Test
    fun testCalculateEntropy_withDigits() {
        // 8 chars with upper+lower+digits = 8 * log2(62) = 8 * 5.95 = ~47.6 bits
        val entropy = PasswordGenerator.calculateEntropy("AbCd1234")
        assertTrue("Entropy should be around 47.6 bits", entropy > 47 && entropy < 48)
    }

    @Test
    fun testCalculateEntropy_withSymbols() {
        // 8 chars with all = 8 * log2(94) = 8 * 6.55 = ~52.4 bits
        val entropy = PasswordGenerator.calculateEntropy("AbC1!@#$")
        assertTrue("Entropy should be around 52 bits", entropy > 50 && entropy < 54)
    }

    @Test
    fun testCalculateEntropy_longerIsStronger() {
        val short = PasswordGenerator.calculateEntropy("Abc123!@")
        val long = PasswordGenerator.calculateEntropy("Abc123!@Abc123!@")
        assertTrue("Longer password should have higher entropy", long > short)
    }

    // ============ Strength Tests ============

    @Test
    fun testCalculateStrength_weak() {
        val strength = PasswordGenerator.calculateStrength("abc")
        assertEquals(PasswordStrength.WEAK, strength)
    }

    @Test
    fun testCalculateStrength_fair() {
        // ~40+ bits entropy needed
        val strength = PasswordGenerator.calculateStrength("abcdefghij")
        assertEquals(PasswordStrength.FAIR, strength)
    }

    @Test
    fun testCalculateStrength_strong() {
        // ~60+ bits entropy needed (but under 80)
        val strength = PasswordGenerator.calculateStrength("Abcdefgh123")
        assertEquals(PasswordStrength.STRONG, strength)
    }

    @Test
    fun testCalculateStrength_veryStrong() {
        // ~80+ bits entropy needed
        val strength = PasswordGenerator.calculateStrength("AbCdEfGh12345!@#$%")
        assertEquals(PasswordStrength.VERY_STRONG, strength)
    }

    // ============ Progress Tests ============

    @Test
    fun testGetStrengthProgress_empty() {
        val progress = PasswordGenerator.getStrengthProgress("")
        assertEquals(0f, progress, 0.001f)
    }

    @Test
    fun testGetStrengthProgress_range() {
        val progress = PasswordGenerator.getStrengthProgress("Abc123!@#")
        assertTrue("Progress should be between 0 and 1", progress in 0f..1f)
    }

    @Test
    fun testGetStrengthProgress_maxAt100Bits() {
        // Very long password should cap at 1.0
        val progress = PasswordGenerator.getStrengthProgress("AbCdEfGhIjKlMnOpQrStUvWxYz123456!@#$%^")
        assertEquals(1f, progress, 0.001f)
    }

    // ============ Randomness Tests ============

    @Test
    fun testGenerate_uniquePasswords() {
        val options = PasswordOptions()
        val passwords = mutableSetOf<String>()

        repeat(100) {
            passwords.add(PasswordGenerator.generate(16, options))
        }

        // All 100 passwords should be unique
        assertEquals("All generated passwords should be unique", 100, passwords.size)
    }

    @Test
    fun testGeneratePin_uniquePins() {
        val pins = mutableSetOf<String>()

        repeat(100) {
            pins.add(PasswordGenerator.generatePin(6))
        }

        // All 100 PINs should be unique (statistically almost certain)
        assertEquals("All generated PINs should be unique", 100, pins.size)
    }

    @Test
    fun testGeneratePassphrase_uniquePassphrases() {
        val passphrases = mutableSetOf<String>()

        repeat(100) {
            passphrases.add(PasswordGenerator.generatePassphrase(4))
        }

        assertEquals("All generated passphrases should be unique", 100, passphrases.size)
    }
}
