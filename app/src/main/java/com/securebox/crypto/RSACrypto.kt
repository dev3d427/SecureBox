package com.securebox.crypto

import android.util.Base64
import com.securebox.logging.LogManager
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher

object RSACrypto {
    private const val TAG = "RSACrypto"
    private const val ALGORITHM = "RSA"
    private const val TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"
    // SECURITY: RSA-4096 provides security margin beyond 2030 (NIST recommendation)
    // RSA-2048 is minimum, 4096 recommended for high-security applications
    private const val KEY_SIZE = 4096

    data class KeyPairStrings(
        val publicKey: String,
        val privateKey: String
    )

    fun generateKeyPair(): KeyPairStrings {
        LogManager.d(TAG, "Generating RSA-$KEY_SIZE key pair")
        val keyPairGenerator = KeyPairGenerator.getInstance(ALGORITHM)
        keyPairGenerator.initialize(KEY_SIZE)
        val keyPair: KeyPair = keyPairGenerator.generateKeyPair()

        val publicKeyString = Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)
        val privateKeyString = Base64.encodeToString(keyPair.private.encoded, Base64.NO_WRAP)

        LogManager.d(TAG, "Key pair generated successfully")
        return KeyPairStrings(publicKeyString, privateKeyString)
    }

    fun encrypt(plainText: String, publicKeyString: String): String {
        LogManager.d(TAG, "RSA encryption started, input_length=${plainText.length}")
        val publicKey = stringToPublicKey(publicKeyString)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val result = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
        LogManager.d(TAG, "RSA encryption completed, output_length=${result.length}")
        return result
    }

    fun decrypt(encryptedText: String, privateKeyString: String): String {
        LogManager.d(TAG, "RSA decryption started, input_length=${encryptedText.length}")
        val privateKey = stringToPrivateKey(privateKeyString)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, privateKey)
        val decryptedBytes = cipher.doFinal(Base64.decode(encryptedText, Base64.NO_WRAP))
        LogManager.d(TAG, "RSA decryption completed, output_length=${decryptedBytes.size}")
        return String(decryptedBytes, Charsets.UTF_8)
    }

    private fun stringToPublicKey(publicKeyString: String): PublicKey {
        val keyBytes = Base64.decode(publicKeyString, Base64.NO_WRAP)
        val keySpec = X509EncodedKeySpec(keyBytes)
        val keyFactory = KeyFactory.getInstance(ALGORITHM)
        return keyFactory.generatePublic(keySpec)
    }

    private fun stringToPrivateKey(privateKeyString: String): PrivateKey {
        val keyBytes = Base64.decode(privateKeyString, Base64.NO_WRAP)
        val keySpec = PKCS8EncodedKeySpec(keyBytes)
        val keyFactory = KeyFactory.getInstance(ALGORITHM)
        return keyFactory.generatePrivate(keySpec)
    }
}
