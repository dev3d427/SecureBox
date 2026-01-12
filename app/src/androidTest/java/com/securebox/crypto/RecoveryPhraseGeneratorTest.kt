package com.securebox.crypto

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests for [RecoveryPhraseGenerator].
 *
 * Tests phrase generation, validation, storage, and verification.
 */
@RunWith(AndroidJUnit4::class)
class RecoveryPhraseGeneratorTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        // Clear any existing recovery phrase
        RecoveryPhraseGenerator.clearRecoveryHash(context)
    }

    @After
    fun tearDown() {
        // Clean up after tests
        RecoveryPhraseGenerator.clearRecoveryHash(context)
    }

    @Test
    fun generatePhrase_returns12Words() {
        val phrase = RecoveryPhraseGenerator.generatePhrase()

        assertEquals(12, phrase.size)
    }

    @Test
    fun generatePhrase_allWordsAreValid() {
        val phrase = RecoveryPhraseGenerator.generatePhrase()

        assertTrue(RecoveryPhraseGenerator.validatePhrase(phrase))
    }

    @Test
    fun generatePhrase_differentEachTime() {
        val phrase1 = RecoveryPhraseGenerator.generatePhrase()
        val phrase2 = RecoveryPhraseGenerator.generatePhrase()

        // Very unlikely to generate same phrase twice
        assertNotEquals(phrase1, phrase2)
    }

    @Test
    fun validatePhrase_validPhrase_returnsTrue() {
        val validPhrase = listOf(
            "abandon", "ability", "able", "about",
            "above", "absent", "absorb", "abstract",
            "absurd", "abuse", "access", "accident"
        )

        assertTrue(RecoveryPhraseGenerator.validatePhrase(validPhrase))
    }

    @Test
    fun validatePhrase_wrongLength_returnsFalse() {
        val shortPhrase = listOf("abandon", "ability", "able")
        val longPhrase = (1..15).map { "abandon" }

        assertFalse(RecoveryPhraseGenerator.validatePhrase(shortPhrase))
        assertFalse(RecoveryPhraseGenerator.validatePhrase(longPhrase))
    }

    @Test
    fun validatePhrase_invalidWord_returnsFalse() {
        val invalidPhrase = listOf(
            "abandon", "ability", "able", "about",
            "above", "absent", "absorb", "abstract",
            "absurd", "abuse", "access", "invalidword"
        )

        assertFalse(RecoveryPhraseGenerator.validatePhrase(invalidPhrase))
    }

    @Test
    fun validatePhrase_caseInsensitive() {
        val mixedCasePhrase = listOf(
            "ABANDON", "Ability", "ABLE", "About",
            "above", "ABSENT", "absorb", "Abstract",
            "absurd", "ABUSE", "Access", "accident"
        )

        assertTrue(RecoveryPhraseGenerator.validatePhrase(mixedCasePhrase))
    }

    @Test
    fun validatePhrase_trimWhitespace() {
        val phraseWithSpaces = listOf(
            " abandon ", "ability ", " able", "about",
            "above", "absent", "absorb", "abstract",
            "absurd", "abuse", "access", " accident "
        )

        assertTrue(RecoveryPhraseGenerator.validatePhrase(phraseWithSpaces))
    }

    @Test
    fun hasRecoveryPhrase_initiallyFalse() {
        assertFalse(RecoveryPhraseGenerator.hasRecoveryPhrase(context))
    }

    @Test
    fun storeAndVerify_correctPhrase_returnsTrue() {
        val phrase = RecoveryPhraseGenerator.generatePhrase()

        RecoveryPhraseGenerator.storeRecoveryHash(context, phrase)

        assertTrue(RecoveryPhraseGenerator.hasRecoveryPhrase(context))
        assertTrue(RecoveryPhraseGenerator.verifyPhrase(context, phrase))
    }

    @Test
    fun verifyPhrase_wrongPhrase_returnsFalse() {
        val phrase1 = RecoveryPhraseGenerator.generatePhrase()
        val phrase2 = RecoveryPhraseGenerator.generatePhrase()

        RecoveryPhraseGenerator.storeRecoveryHash(context, phrase1)

        assertFalse(RecoveryPhraseGenerator.verifyPhrase(context, phrase2))
    }

    @Test
    fun verifyPhrase_caseInsensitive() {
        val phrase = RecoveryPhraseGenerator.generatePhrase()
        val uppercasePhrase = phrase.map { it.uppercase() }

        RecoveryPhraseGenerator.storeRecoveryHash(context, phrase)

        assertTrue(RecoveryPhraseGenerator.verifyPhrase(context, uppercasePhrase))
    }

    @Test
    fun clearRecoveryHash_removesPhrase() {
        val phrase = RecoveryPhraseGenerator.generatePhrase()
        RecoveryPhraseGenerator.storeRecoveryHash(context, phrase)

        assertTrue(RecoveryPhraseGenerator.hasRecoveryPhrase(context))

        RecoveryPhraseGenerator.clearRecoveryHash(context)

        assertFalse(RecoveryPhraseGenerator.hasRecoveryPhrase(context))
    }

    @Test
    fun getVerificationIndices_returnsTwoDifferentIndices() {
        val (first, second) = RecoveryPhraseGenerator.getVerificationIndices()

        assertNotEquals(first, second)
        assertTrue(first in 0..11)
        assertTrue(second in 0..11)
    }

    @Test
    fun getVerificationIndices_firstIsLessThanSecond() {
        // Test multiple times due to randomness
        repeat(20) {
            val (first, second) = RecoveryPhraseGenerator.getVerificationIndices()
            assertTrue("First ($first) should be less than second ($second)", first < second)
        }
    }

    @Test
    fun verifyPhrase_noStoredPhrase_returnsFalse() {
        val phrase = RecoveryPhraseGenerator.generatePhrase()

        assertFalse(RecoveryPhraseGenerator.verifyPhrase(context, phrase))
    }
}
