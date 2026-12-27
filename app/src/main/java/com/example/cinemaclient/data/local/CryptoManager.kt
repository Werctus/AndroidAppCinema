package com.example.cinemaclient.data.local

import com.example.cinema.shared.security.TokenCipher
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CryptoManager @Inject constructor() {
    private val cipher = TokenCipher("CinemaClientTokenKey")

    fun encrypt(plainText: String): String = cipher.encrypt(plainText)

    fun decrypt(cipherText: String): String? = cipher.decrypt(cipherText)
}
