package com.securebox.crypto

import android.net.Uri
import com.securebox.logging.LogManager
import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

private const val TAG = "TOTPGenerator"

/**
 * TOTP Generator implementing RFC 6238
 * Time-Based One-Time Password Algorithm
 */
object TOTPGenerator {

    private const val DEFAULT_TIME_STEP = 30
    private const val DEFAULT_DIGITS = 6
    private const val DEFAULT_ALGORITHM = "SHA1"

    /**
     * Generate a TOTP code for the given secret
     */
    fun generateCode(
        secret: String,
        timeStep: Int = DEFAULT_TIME_STEP,
        digits: Int = DEFAULT_DIGITS,
        algorithm: String = DEFAULT_ALGORITHM
    ): String {
        LogManager.d(TAG, "Generating TOTP code (algorithm: $algorithm, digits: $digits)")
        val key = base32Decode(secret)
        val counter = System.currentTimeMillis() / 1000 / timeStep
        return generateHOTP(key, counter, digits, algorithm)
    }

    /**
     * Get remaining seconds until next code
     */
    fun getRemainingSeconds(timeStep: Int = DEFAULT_TIME_STEP): Int {
        val seconds = (System.currentTimeMillis() / 1000) % timeStep
        return timeStep - seconds.toInt()
    }

    /**
     * Get current time step counter
     */
    fun getCurrentCounter(timeStep: Int = DEFAULT_TIME_STEP): Long {
        return System.currentTimeMillis() / 1000 / timeStep
    }

    /**
     * Parse otpauth:// URI (from QR codes)
     * Format: otpauth://totp/Label?secret=XXX&issuer=YYY&algorithm=SHA1&digits=6&period=30
     */
    fun parseOtpAuthUri(uriString: String): TOTPConfig? {
        LogManager.d(TAG, "Parsing otpauth URI")
        if (!uriString.startsWith("otpauth://totp/")) {
            LogManager.w(TAG, "Invalid otpauth URI format")
            return null
        }

        return try {
            val uri = Uri.parse(uriString)
            val path = uri.path?.removePrefix("/") ?: ""

            // Parse label (may contain issuer: "Issuer:account" or just "account")
            val labelParts = path.split(":")
            val account = if (labelParts.size > 1) labelParts[1].trim() else labelParts[0].trim()
            val labelIssuer = if (labelParts.size > 1) labelParts[0].trim() else null

            val secret = uri.getQueryParameter("secret") ?: return null
            val issuer = uri.getQueryParameter("issuer") ?: labelIssuer
            val algorithm = uri.getQueryParameter("algorithm") ?: DEFAULT_ALGORITHM
            val digits = uri.getQueryParameter("digits")?.toIntOrNull() ?: DEFAULT_DIGITS
            val period = uri.getQueryParameter("period")?.toIntOrNull() ?: DEFAULT_TIME_STEP

            LogManager.i(TAG, "Successfully parsed TOTP config for issuer: ${issuer ?: "unknown"}")
            TOTPConfig(
                secret = secret.uppercase().replace(" ", ""),
                issuer = issuer,
                account = account,
                algorithm = algorithm.uppercase(),
                period = period,
                digits = digits
            )
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to parse otpauth URI: ${e.message}")
            null
        }
    }

    /**
     * Check if a string is a valid otpauth URI
     */
    fun isOtpAuthUri(text: String): Boolean {
        return text.startsWith("otpauth://totp/")
    }

    /**
     * Generate HOTP (HMAC-based One-Time Password) - base for TOTP
     */
    private fun generateHOTP(key: ByteArray, counter: Long, digits: Int, algorithm: String): String {
        val hmacAlgorithm = when (algorithm.uppercase()) {
            "SHA1" -> "HmacSHA1"
            "SHA256" -> "HmacSHA256"
            "SHA512" -> "HmacSHA512"
            else -> "HmacSHA1"
        }

        // Convert counter to 8-byte big-endian
        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()

        // Calculate HMAC
        val mac = Mac.getInstance(hmacAlgorithm)
        mac.init(SecretKeySpec(key, hmacAlgorithm))
        val hash = mac.doFinal(counterBytes)

        // Dynamic truncation
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)

        // Generate digits
        val otp = binary % 10.0.pow(digits).toInt()
        return otp.toString().padStart(digits, '0')
    }

    /**
     * Decode Base32 string to bytes
     * Base32 alphabet: A-Z and 2-7
     */
    private fun base32Decode(input: String): ByteArray {
        val base32Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val cleanInput = input.uppercase().replace(" ", "").replace("=", "")

        val output = mutableListOf<Byte>()
        var buffer = 0
        var bitsLeft = 0

        for (char in cleanInput) {
            val value = base32Chars.indexOf(char)
            if (value < 0) continue // Skip invalid characters

            buffer = (buffer shl 5) or value
            bitsLeft += 5

            if (bitsLeft >= 8) {
                bitsLeft -= 8
                output.add((buffer shr bitsLeft).toByte())
                buffer = buffer and ((1 shl bitsLeft) - 1)
            }
        }

        return output.toByteArray()
    }
}

/**
 * Configuration for a TOTP entry
 */
data class TOTPConfig(
    val secret: String,
    val issuer: String?,
    val account: String?,
    val algorithm: String = "SHA1",
    val period: Int = 30,
    val digits: Int = 6
) {
    /**
     * Serialize to JSON-like string for storage
     */
    fun toStorageString(): String {
        return buildString {
            append(secret)
            append("|")
            append(issuer ?: "")
            append("|")
            append(account ?: "")
            append("|")
            append(algorithm)
            append("|")
            append(period)
            append("|")
            append(digits)
        }
    }

    companion object {
        /**
         * Parse from storage string
         */
        fun fromStorageString(data: String): TOTPConfig? {
            val parts = data.split("|")
            if (parts.size < 6) return null

            return try {
                TOTPConfig(
                    secret = parts[0],
                    issuer = parts[1].ifEmpty { null },
                    account = parts[2].ifEmpty { null },
                    algorithm = parts[3],
                    period = parts[4].toInt(),
                    digits = parts[5].toInt()
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}
