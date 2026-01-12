package com.securebox.crypto

import android.content.Context
import android.content.SharedPreferences
import com.securebox.logging.LogManager
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private const val TAG = "RecoveryPhrase"
private const val PREFS_NAME = "vault_recovery"
private const val KEY_RECOVERY_HASH = "recovery_hash"
private const val KEY_RECOVERY_SALT = "recovery_salt"

object RecoveryPhraseGenerator {

    // BIP39 English wordlist (2048 words) - simplified to 256 common words for this app
    private val WORDLIST = listOf(
        "abandon", "ability", "able", "about", "above", "absent", "absorb", "abstract",
        "absurd", "abuse", "access", "accident", "account", "accuse", "achieve", "acid",
        "acoustic", "acquire", "across", "act", "action", "actor", "actress", "actual",
        "adapt", "add", "addict", "address", "adjust", "admit", "adult", "advance",
        "advice", "aerobic", "affair", "afford", "afraid", "again", "age", "agent",
        "agree", "ahead", "aim", "air", "airport", "aisle", "alarm", "album",
        "alcohol", "alert", "alien", "all", "alley", "allow", "almost", "alone",
        "alpha", "already", "also", "alter", "always", "amateur", "amazing", "among",
        "amount", "amused", "analyst", "anchor", "ancient", "anger", "angle", "angry",
        "animal", "ankle", "announce", "annual", "another", "answer", "antenna", "antique",
        "anxiety", "any", "apart", "apology", "appear", "apple", "approve", "april",
        "arch", "arctic", "area", "arena", "argue", "arm", "armed", "armor",
        "army", "around", "arrange", "arrest", "arrive", "arrow", "art", "artefact",
        "artist", "artwork", "ask", "aspect", "assault", "asset", "assist", "assume",
        "asthma", "athlete", "atom", "attack", "attend", "attitude", "attract", "auction",
        "audit", "august", "aunt", "author", "auto", "autumn", "average", "avocado",
        "avoid", "awake", "aware", "away", "awesome", "awful", "awkward", "axis",
        "baby", "bachelor", "bacon", "badge", "bag", "balance", "balcony", "ball",
        "bamboo", "banana", "banner", "bar", "barely", "bargain", "barrel", "base",
        "basic", "basket", "battle", "beach", "bean", "beauty", "because", "become",
        "beef", "before", "begin", "behave", "behind", "believe", "below", "belt",
        "bench", "benefit", "best", "betray", "better", "between", "beyond", "bicycle",
        "bid", "bike", "bind", "biology", "bird", "birth", "bitter", "black",
        "blade", "blame", "blanket", "blast", "bleak", "bless", "blind", "blood",
        "blossom", "blouse", "blue", "blur", "blush", "board", "boat", "body",
        "boil", "bomb", "bone", "bonus", "book", "boost", "border", "boring",
        "borrow", "boss", "bottom", "bounce", "box", "boy", "bracket", "brain",
        "brand", "brass", "brave", "bread", "breeze", "brick", "bridge", "brief",
        "bright", "bring", "brisk", "broccoli", "broken", "bronze", "broom", "brother",
        "brown", "brush", "bubble", "buddy", "budget", "buffalo", "build", "bulb",
        "bulk", "bullet", "bundle", "bunker", "burden", "burger", "burst", "bus",
        "business", "busy", "butter", "buyer", "buzz", "cabbage", "cabin", "cable"
    )

    /**
     * Generates a 12-word recovery phrase using SecureRandom
     */
    fun generatePhrase(): List<String> {
        LogManager.d(TAG, "Generating new recovery phrase")
        val random = SecureRandom()
        val phrase = mutableListOf<String>()

        repeat(12) {
            val index = random.nextInt(WORDLIST.size)
            phrase.add(WORDLIST[index])
        }

        LogManager.i(TAG, "Recovery phrase generated (12 words)")
        return phrase
    }

    /**
     * Validates if a phrase contains valid words from the wordlist
     */
    fun validatePhrase(phrase: List<String>): Boolean {
        if (phrase.size != 12) return false
        return phrase.all { word ->
            WORDLIST.contains(word.lowercase().trim())
        }
    }

    /**
     * Stores the hash of the recovery phrase for later verification
     */
    fun storeRecoveryHash(context: Context, phrase: List<String>) {
        LogManager.d(TAG, "Storing recovery phrase hash")
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Generate salt
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)

        // Hash the phrase
        val phraseString = phrase.joinToString(" ").lowercase()
        val hash = hashPhrase(phraseString, salt)

        prefs.edit()
            .putString(KEY_RECOVERY_HASH, hash.toHexString())
            .putString(KEY_RECOVERY_SALT, salt.toHexString())
            .apply()

        LogManager.i(TAG, "Recovery phrase hash stored")
    }

    /**
     * Verifies if the given phrase matches the stored hash
     */
    fun verifyPhrase(context: Context, phrase: List<String>): Boolean {
        LogManager.d(TAG, "Verifying recovery phrase")
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val storedHash = prefs.getString(KEY_RECOVERY_HASH, null) ?: return false
        val saltHex = prefs.getString(KEY_RECOVERY_SALT, null) ?: return false

        val salt = saltHex.hexToByteArray()
        val phraseString = phrase.joinToString(" ").lowercase()
        val hash = hashPhrase(phraseString, salt)

        val matches = hash.toHexString() == storedHash
        LogManager.d(TAG, "Recovery phrase verification: ${if (matches) "success" else "failed"}")
        return matches
    }

    /**
     * Checks if a recovery phrase has been set up
     */
    fun hasRecoveryPhrase(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_RECOVERY_HASH, null) != null
    }

    /**
     * Clears the stored recovery phrase hash (used when vault is reset)
     */
    fun clearRecoveryHash(context: Context) {
        LogManager.w(TAG, "Clearing recovery phrase hash")
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }

    /**
     * Gets random indices for verification (returns 2 random positions)
     */
    fun getVerificationIndices(): Pair<Int, Int> {
        val random = SecureRandom()
        val first = random.nextInt(12)
        var second = random.nextInt(12)
        while (second == first) {
            second = random.nextInt(12)
        }
        return if (first < second) Pair(first, second) else Pair(second, first)
    }

    private fun hashPhrase(phrase: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(phrase.toCharArray(), salt, 100000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02x".format(it) }

    private fun String.hexToByteArray(): ByteArray =
        chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
