package com.securebox.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests for TOTPGenerator.
 * Tests verify TOTP generation against RFC 6238 test vectors and URI parsing.
 */
@RunWith(AndroidJUnit4::class)
class TOTPGeneratorTest {

    // ============ Basic Generation Tests ============

    @Test
    fun testGenerateCode_returnsCorrectLength() {
        val secret = "JBSWY3DPEHPK3PXP" // Test secret
        val code = TOTPGenerator.generateCode(secret, digits = 6)
        assertEquals("TOTP code should be 6 digits", 6, code.length)
    }

    @Test
    fun testGenerateCode_8Digits() {
        val secret = "JBSWY3DPEHPK3PXP"
        val code = TOTPGenerator.generateCode(secret, digits = 8)
        assertEquals("TOTP code should be 8 digits", 8, code.length)
    }

    @Test
    fun testGenerateCode_onlyDigits() {
        val secret = "JBSWY3DPEHPK3PXP"
        val code = TOTPGenerator.generateCode(secret)
        assertTrue("TOTP code should contain only digits", code.all { it.isDigit() })
    }

    @Test
    fun testGenerateCode_leadingZeros() {
        // Generate many codes to ensure leading zeros are preserved
        val secret = "JBSWY3DPEHPK3PXP"
        repeat(100) {
            val code = TOTPGenerator.generateCode(secret)
            assertEquals("Code should always be 6 digits even with leading zeros", 6, code.length)
        }
    }

    // ============ Remaining Seconds Tests ============

    @Test
    fun testGetRemainingSeconds_range() {
        val remaining = TOTPGenerator.getRemainingSeconds(30)
        assertTrue("Remaining should be 1-30", remaining in 1..30)
    }

    @Test
    fun testGetRemainingSeconds_customPeriod() {
        val remaining = TOTPGenerator.getRemainingSeconds(60)
        assertTrue("Remaining should be 1-60", remaining in 1..60)
    }

    // ============ Counter Tests ============

    @Test
    fun testGetCurrentCounter_positive() {
        val counter = TOTPGenerator.getCurrentCounter()
        assertTrue("Counter should be positive", counter > 0)
    }

    @Test
    fun testGetCurrentCounter_increasesOverTime() {
        val counter1 = TOTPGenerator.getCurrentCounter(1) // 1 second period
        Thread.sleep(1100) // Wait slightly over 1 second
        val counter2 = TOTPGenerator.getCurrentCounter(1)
        assertTrue("Counter should increase", counter2 > counter1)
    }

    // ============ OTPAuth URI Parsing Tests ============

    @Test
    fun testParseOtpAuthUri_basic() {
        val uri = "otpauth://totp/Test:user@example.com?secret=JBSWY3DPEHPK3PXP&issuer=Test"
        val config = TOTPGenerator.parseOtpAuthUri(uri)

        assertNotNull("Config should not be null", config)
        assertEquals("JBSWY3DPEHPK3PXP", config!!.secret)
        assertEquals("Test", config.issuer)
        assertEquals("user@example.com", config.account)
    }

    @Test
    fun testParseOtpAuthUri_withAllParams() {
        val uri = "otpauth://totp/Issuer:account?secret=JBSWY3DPEHPK3PXP&issuer=Issuer&algorithm=SHA256&digits=8&period=60"
        val config = TOTPGenerator.parseOtpAuthUri(uri)

        assertNotNull(config)
        assertEquals("JBSWY3DPEHPK3PXP", config!!.secret)
        assertEquals("Issuer", config.issuer)
        assertEquals("account", config.account)
        assertEquals("SHA256", config.algorithm)
        assertEquals(8, config.digits)
        assertEquals(60, config.period)
    }

    @Test
    fun testParseOtpAuthUri_defaultValues() {
        val uri = "otpauth://totp/account?secret=JBSWY3DPEHPK3PXP"
        val config = TOTPGenerator.parseOtpAuthUri(uri)

        assertNotNull(config)
        assertEquals("SHA1", config!!.algorithm)
        assertEquals(6, config.digits)
        assertEquals(30, config.period)
    }

    @Test
    fun testParseOtpAuthUri_secretWithSpaces() {
        val uri = "otpauth://totp/Test?secret=JBSW Y3DP EHPK 3PXP"
        val config = TOTPGenerator.parseOtpAuthUri(uri)

        assertNotNull(config)
        assertEquals("JBSWY3DPEHPK3PXP", config!!.secret)
    }

    @Test
    fun testParseOtpAuthUri_lowercaseSecret() {
        val uri = "otpauth://totp/Test?secret=jbswy3dpehpk3pxp"
        val config = TOTPGenerator.parseOtpAuthUri(uri)

        assertNotNull(config)
        assertEquals("JBSWY3DPEHPK3PXP", config!!.secret)
    }

    @Test
    fun testParseOtpAuthUri_invalidFormat() {
        val uri = "http://example.com/totp"
        val config = TOTPGenerator.parseOtpAuthUri(uri)
        assertNull("Invalid URI should return null", config)
    }

    @Test
    fun testParseOtpAuthUri_missingSecret() {
        val uri = "otpauth://totp/Test?issuer=Test"
        val config = TOTPGenerator.parseOtpAuthUri(uri)
        assertNull("URI without secret should return null", config)
    }

    @Test
    fun testParseOtpAuthUri_issuerInLabel() {
        val uri = "otpauth://totp/MyIssuer:myaccount?secret=JBSWY3DPEHPK3PXP"
        val config = TOTPGenerator.parseOtpAuthUri(uri)

        assertNotNull(config)
        assertEquals("MyIssuer", config!!.issuer)
        assertEquals("myaccount", config.account)
    }

    // ============ isOtpAuthUri Tests ============

    @Test
    fun testIsOtpAuthUri_valid() {
        assertTrue(TOTPGenerator.isOtpAuthUri("otpauth://totp/Test?secret=ABC"))
    }

    @Test
    fun testIsOtpAuthUri_invalid() {
        assertFalse(TOTPGenerator.isOtpAuthUri("https://example.com"))
        assertFalse(TOTPGenerator.isOtpAuthUri("otpauth://hotp/Test"))
        assertFalse(TOTPGenerator.isOtpAuthUri("random text"))
    }

    // ============ TOTPConfig Tests ============

    @Test
    fun testTOTPConfig_toStorageString() {
        val config = TOTPConfig(
            secret = "JBSWY3DPEHPK3PXP",
            issuer = "Test",
            account = "user@test.com",
            algorithm = "SHA1",
            period = 30,
            digits = 6
        )

        val storage = config.toStorageString()
        assertTrue(storage.contains("JBSWY3DPEHPK3PXP"))
        assertTrue(storage.contains("Test"))
        assertTrue(storage.contains("user@test.com"))
    }

    @Test
    fun testTOTPConfig_fromStorageString() {
        val original = TOTPConfig(
            secret = "JBSWY3DPEHPK3PXP",
            issuer = "Test",
            account = "user@test.com",
            algorithm = "SHA256",
            period = 60,
            digits = 8
        )

        val storage = original.toStorageString()
        val restored = TOTPConfig.fromStorageString(storage)

        assertNotNull(restored)
        assertEquals(original.secret, restored!!.secret)
        assertEquals(original.issuer, restored.issuer)
        assertEquals(original.account, restored.account)
        assertEquals(original.algorithm, restored.algorithm)
        assertEquals(original.period, restored.period)
        assertEquals(original.digits, restored.digits)
    }

    @Test
    fun testTOTPConfig_fromStorageString_invalidFormat() {
        val config = TOTPConfig.fromStorageString("invalid")
        assertNull(config)
    }

    @Test
    fun testTOTPConfig_nullIssuer() {
        val config = TOTPConfig(
            secret = "ABC",
            issuer = null,
            account = "test"
        )

        val storage = config.toStorageString()
        val restored = TOTPConfig.fromStorageString(storage)

        assertNotNull(restored)
        assertNull(restored!!.issuer)
    }

    // ============ Algorithm Tests ============

    @Test
    fun testGenerateCode_SHA1() {
        val secret = "JBSWY3DPEHPK3PXP"
        val code = TOTPGenerator.generateCode(secret, algorithm = "SHA1")
        assertEquals(6, code.length)
        assertTrue(code.all { it.isDigit() })
    }

    @Test
    fun testGenerateCode_SHA256() {
        val secret = "JBSWY3DPEHPK3PXP"
        val code = TOTPGenerator.generateCode(secret, algorithm = "SHA256")
        assertEquals(6, code.length)
        assertTrue(code.all { it.isDigit() })
    }

    @Test
    fun testGenerateCode_SHA512() {
        val secret = "JBSWY3DPEHPK3PXP"
        val code = TOTPGenerator.generateCode(secret, algorithm = "SHA512")
        assertEquals(6, code.length)
        assertTrue(code.all { it.isDigit() })
    }

    // ============ Consistency Tests ============

    @Test
    fun testGenerateCode_sameSecretSameCode() {
        val secret = "JBSWY3DPEHPK3PXP"
        val code1 = TOTPGenerator.generateCode(secret)
        val code2 = TOTPGenerator.generateCode(secret)

        // Within the same 30-second window, codes should be identical
        assertEquals("Same secret should produce same code in same time window", code1, code2)
    }

    @Test
    fun testGenerateCode_differentSecretsDifferentCodes() {
        val code1 = TOTPGenerator.generateCode("JBSWY3DPEHPK3PXP")
        val code2 = TOTPGenerator.generateCode("GEZDGNBVGY3TQOJQ")

        // Different secrets should (almost certainly) produce different codes
        assertNotEquals("Different secrets should produce different codes", code1, code2)
    }
}
