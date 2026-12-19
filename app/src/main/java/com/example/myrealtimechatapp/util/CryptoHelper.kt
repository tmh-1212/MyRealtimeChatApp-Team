package com.example.myrealtimechatapp.util

import android.util.Base64
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object CryptoHelper {

    private const val ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/ECB/PKCS5Padding"
    private const val SALT = "HabeshaChatSecureSalt2026"
    private const val ENC_PREFIX = "ENC:"

    private fun generateKey(secret: String): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = (secret + SALT).toByteArray(Charsets.UTF_8)
        val keyBytes = digest.digest(bytes)
        return SecretKeySpec(keyBytes, ALGORITHM)
    }

    fun encrypt(plainText: String, secretKey: String): String {
        if (plainText.isEmpty()) return plainText
        return try {
            val key = generateKey(secretKey)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val base64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
            ENC_PREFIX + base64
        } catch (e: Exception) {
            e.printStackTrace()
            plainText
        }
    }

    fun decrypt(cipherText: String, secretKey: String): String {
        if (cipherText.isEmpty() || !cipherText.startsWith(ENC_PREFIX)) return cipherText
        return try {
            val rawBase64 = cipherText.removePrefix(ENC_PREFIX)
            val key = generateKey(secretKey)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key)
            val decodedBytes = Base64.decode(rawBase64, Base64.NO_WRAP)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            e.printStackTrace()
            cipherText.removePrefix(ENC_PREFIX)
        }
    }
}
