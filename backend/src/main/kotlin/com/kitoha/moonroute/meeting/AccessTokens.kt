package com.kitoha.moonroute.meeting

import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.HexFormat

private const val TOKEN_BYTES = 32

@Component
class AccessTokens {
    private val random = SecureRandom()

    fun issue(): String {
        val bytes = ByteArray(TOKEN_BYTES).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun hash(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
        return HexFormat.of().formatHex(digest)
    }

    fun matches(token: String?, expectedHash: String?): Boolean {
        if (token == null || expectedHash == null) return false
        return MessageDigest.isEqual(hash(token).toByteArray(), expectedHash.toByteArray())
    }
}
