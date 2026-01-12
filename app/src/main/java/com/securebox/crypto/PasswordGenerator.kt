package com.securebox.crypto

import com.securebox.logging.LogManager
import java.security.SecureRandom
import kotlin.math.ln
import kotlin.math.log2

/**
 * Configuration options for password generation.
 *
 * @property includeLowercase Include lowercase letters (a-z)
 * @property includeUppercase Include uppercase letters (A-Z)
 * @property includeDigits Include digits (0-9)
 * @property includeSymbols Include special symbols
 * @property excludeSimilar Exclude visually similar characters (i, l, 1, L, o, 0, O)
 * @property excludeAmbiguous Exclude ambiguous characters (brackets, quotes, etc.)
 */
data class PasswordOptions(
    val includeLowercase: Boolean = true,
    val includeUppercase: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeSimilar: Boolean = false,
    val excludeAmbiguous: Boolean = false
)

/**
 * Password strength classification based on entropy.
 *
 * @property label Human-readable strength label
 * @property minEntropy Minimum entropy (in bits) for this strength level
 */
enum class PasswordStrength(val label: String, val minEntropy: Double) {
    WEAK("Weak", 0.0),
    FAIR("Fair", 40.0),
    STRONG("Strong", 60.0),
    VERY_STRONG("Very Strong", 80.0)
}

/**
 * Cryptographically secure password and passphrase generator.
 *
 * Uses [SecureRandom] for all random operations to ensure unpredictability.
 * Supports customizable character sets, PIN generation, and passphrase generation.
 */
object PasswordGenerator {
    private const val TAG = "PasswordGenerator"
    private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
    private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#\$%^&*()_+-=[]{}|;:,.<>?"
    private const val SIMILAR = "il1Lo0O"
    private const val AMBIGUOUS = "{}[]()/\\'\"`~,;:.<>"

    private val secureRandom = SecureRandom()

    // EFF Diceware word list (shortened for passphrases)
    private val WORD_LIST = listOf(
        "apple", "banana", "cherry", "dragon", "eagle", "falcon", "garden", "harbor",
        "island", "jungle", "kernel", "lemon", "mango", "nectar", "orange", "papaya",
        "quartz", "rocket", "silver", "thunder", "umbrella", "velvet", "whisper", "xenon",
        "yellow", "zephyr", "anchor", "beacon", "castle", "diamond", "ember", "forest",
        "glacier", "horizon", "ivory", "jasper", "knight", "lantern", "marble", "noble",
        "ocean", "phoenix", "quantum", "river", "shadow", "tiger", "ultra", "vortex",
        "wonder", "crystal", "blaze", "storm", "frost", "flame", "spark", "drift",
        "wave", "peak", "cloud", "star", "moon", "solar", "cosmic", "lunar",
        "aurora", "comet", "nebula", "galaxy", "orbit", "pulse", "echo", "nova"
    )

    /**
     * Generates a random password with the specified length and options.
     *
     * @param length Desired password length
     * @param options Character set configuration
     * @return Generated password, or empty string if no character sets are enabled
     */
    fun generate(length: Int, options: PasswordOptions): String {
        LogManager.d(TAG, "Generating password, length=$length, options=[lower=${options.includeLowercase}, upper=${options.includeUppercase}, digits=${options.includeDigits}, symbols=${options.includeSymbols}]")
        val charset = buildCharset(options)
        if (charset.isEmpty()) {
            LogManager.w(TAG, "Empty charset, cannot generate password")
            return ""
        }

        val password = StringBuilder()
        val charArray = charset.toCharArray()

        // Ensure at least one character from each enabled category is included
        val requiredChars = mutableListOf<Char>()
        if (options.includeLowercase) {
            val lower = filterCharset(LOWERCASE, options)
            if (lower.isNotEmpty()) requiredChars.add(lower[secureRandom.nextInt(lower.length)])
        }
        if (options.includeUppercase) {
            val upper = filterCharset(UPPERCASE, options)
            if (upper.isNotEmpty()) requiredChars.add(upper[secureRandom.nextInt(upper.length)])
        }
        if (options.includeDigits) {
            val digits = filterCharset(DIGITS, options)
            if (digits.isNotEmpty()) requiredChars.add(digits[secureRandom.nextInt(digits.length)])
        }
        if (options.includeSymbols) {
            val symbols = filterCharset(SYMBOLS, options)
            if (symbols.isNotEmpty()) requiredChars.add(symbols[secureRandom.nextInt(symbols.length)])
        }

        // Add required characters
        requiredChars.forEach { password.append(it) }

        // Fill the rest with random characters
        while (password.length < length) {
            password.append(charArray[secureRandom.nextInt(charArray.size)])
        }

        // Shuffle the password
        val result = shuffleString(password.toString())
        val entropy = calculateEntropy(result)
        LogManager.d(TAG, "Password generated, entropy=${String.format("%.1f", entropy)} bits")
        return result
    }

    /**
     * Generates a numeric PIN.
     *
     * @param length Number of digits
     * @return Generated PIN string
     */
    fun generatePin(length: Int): String {
        LogManager.d(TAG, "Generating PIN, length=$length")
        val pin = StringBuilder()
        for (i in 0 until length) {
            pin.append(DIGITS[secureRandom.nextInt(DIGITS.length)])
        }
        LogManager.d(TAG, "PIN generated")
        return pin.toString()
    }

    /**
     * Generates a passphrase from random words.
     *
     * @param wordCount Number of words to include
     * @param separator Character(s) between words (default: "-")
     * @param capitalize Whether to capitalize first letter of each word
     * @return Generated passphrase
     */
    fun generatePassphrase(wordCount: Int, separator: String = "-", capitalize: Boolean = true): String {
        LogManager.d(TAG, "Generating passphrase, word_count=$wordCount")
        val words = mutableListOf<String>()
        for (i in 0 until wordCount) {
            var word = WORD_LIST[secureRandom.nextInt(WORD_LIST.size)]
            if (capitalize) {
                word = word.replaceFirstChar { it.uppercase() }
            }
            words.add(word)
        }
        val result = words.joinToString(separator)
        LogManager.d(TAG, "Passphrase generated, total_length=${result.length}")
        return result
    }

    /**
     * Calculates the entropy of a password in bits.
     *
     * Entropy is calculated based on the character pool size and password length.
     * Higher entropy indicates a stronger password.
     *
     * @param password Password to analyze
     * @return Entropy in bits
     */
    fun calculateEntropy(password: String): Double {
        if (password.isEmpty()) return 0.0

        val hasLower = password.any { it in 'a'..'z' }
        val hasUpper = password.any { it in 'A'..'Z' }
        val hasDigit = password.any { it.isDigit() }
        val hasSymbol = password.any { !it.isLetterOrDigit() }

        var poolSize = 0
        if (hasLower) poolSize += 26
        if (hasUpper) poolSize += 26
        if (hasDigit) poolSize += 10
        if (hasSymbol) poolSize += 32

        if (poolSize == 0) return 0.0

        return password.length * log2(poolSize.toDouble())
    }

    /**
     * Determines the strength classification of a password.
     *
     * @param password Password to analyze
     * @return [PasswordStrength] classification
     */
    fun calculateStrength(password: String): PasswordStrength {
        val entropy = calculateEntropy(password)
        return when {
            entropy >= PasswordStrength.VERY_STRONG.minEntropy -> PasswordStrength.VERY_STRONG
            entropy >= PasswordStrength.STRONG.minEntropy -> PasswordStrength.STRONG
            entropy >= PasswordStrength.FAIR.minEntropy -> PasswordStrength.FAIR
            else -> PasswordStrength.WEAK
        }
    }

    /**
     * Returns a progress value (0.0 to 1.0) representing password strength.
     *
     * @param password Password to analyze
     * @return Progress value where 1.0 represents 100+ bits of entropy
     */
    fun getStrengthProgress(password: String): Float {
        val entropy = calculateEntropy(password)
        // Normalize to 0-1 (100 bits = max)
        return (entropy / 100.0).toFloat().coerceIn(0f, 1f)
    }

    private fun buildCharset(options: PasswordOptions): String {
        val charset = StringBuilder()
        if (options.includeLowercase) charset.append(filterCharset(LOWERCASE, options))
        if (options.includeUppercase) charset.append(filterCharset(UPPERCASE, options))
        if (options.includeDigits) charset.append(filterCharset(DIGITS, options))
        if (options.includeSymbols) charset.append(filterCharset(SYMBOLS, options))
        return charset.toString()
    }

    private fun filterCharset(charset: String, options: PasswordOptions): String {
        var result = charset
        if (options.excludeSimilar) {
            result = result.filter { it !in SIMILAR }
        }
        if (options.excludeAmbiguous) {
            result = result.filter { it !in AMBIGUOUS }
        }
        return result
    }

    private fun shuffleString(input: String): String {
        val chars = input.toCharArray()
        for (i in chars.indices.reversed()) {
            val j = secureRandom.nextInt(i + 1)
            val temp = chars[i]
            chars[i] = chars[j]
            chars[j] = temp
        }
        return String(chars)
    }
}
