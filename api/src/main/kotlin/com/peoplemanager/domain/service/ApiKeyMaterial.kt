package com.peoplemanager.domain.service

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Generation and hashing of API key material. Pure JDK, no framework.
 *
 * Format: `ccp_` + 32 random bytes, base64url without padding (43 chars). The key is high-entropy
 * random, so an unsalted SHA-256 is sufficient for storage.
 */
object ApiKeyMaterial {
    const val PREFIX = "ccp_"
    const val DISPLAY_PREFIX_LENGTH = 8
    private const val RANDOM_BYTES = 32
    private const val ENCODED_LENGTH = 43

    private val secureRandom = SecureRandom()
    private val wellFormed = Regex("^ccp_[A-Za-z0-9_-]{$ENCODED_LENGTH}$")

    data class Generated(val plaintext: String, val prefix: String, val hash: String)

    fun generate(): Generated {
        val bytes = ByteArray(RANDOM_BYTES)
        secureRandom.nextBytes(bytes)
        val plaintext = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        return Generated(plaintext, plaintext.take(DISPLAY_PREFIX_LENGTH), hash(plaintext))
    }

    fun hash(plaintext: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(plaintext.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun isWellFormed(candidate: String): Boolean = wellFormed.matches(candidate)

    /** Constant-time comparison of two hex hashes. */
    fun hashesEqual(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}
