package com.example.myrealtimechatapp.util

object CryptoHelper {
    // This app currently does not implement end-to-end encryption.
    // Firebase authentication and server-side rules protect access only.
    fun encrypt(plainText: String, secretKey: String): String {
        return plainText
    }

    fun decrypt(cipherText: String, secretKey: String): String {
        return cipherText
    }
}
