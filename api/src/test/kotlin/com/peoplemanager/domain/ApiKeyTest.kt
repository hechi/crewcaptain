package com.peoplemanager.domain

import com.peoplemanager.domain.service.ApiKeyMaterial
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class ApiKeyTest {

    private val now = Instant.parse("2026-01-01T00:00:00Z")

    private fun key(
        expiresAt: Instant = now.plus(30, ChronoUnit.DAYS),
        revokedAt: Instant? = null,
        name: String = "Notes sync"
    ) = ApiKey(
        id = ApiKeyId.generate(),
        userId = UserId.generate(),
        name = name,
        keyPrefix = "ccp_abcd",
        keyHash = "hash",
        scopes = setOf(ApiKeyScope.DIRECTORY_READ),
        expiresAt = expiresAt,
        revokedAt = revokedAt
    )

    @Test
    fun `active key is not expired or revoked`() {
        key().isActive(now) shouldBe true
    }

    @Test
    fun `key is expired at its expiry instant`() {
        val k = key(expiresAt = now)
        k.isExpired(now) shouldBe true
        k.isActive(now) shouldBe false
    }

    @Test
    fun `revoked key is inactive and revoke is idempotent`() {
        val revoked = key().revoke(now)
        revoked.isActive(now) shouldBe false
        revoked.revoke(now.plusSeconds(60)).revokedAt shouldBe now
    }

    @Test
    fun `blank or overlong name is rejected`() {
        shouldThrow<IllegalArgumentException> { key(name = " ") }
        shouldThrow<IllegalArgumentException> { key(name = "x".repeat(101)) }
    }

    @Test
    fun `scope value round trips and unknown scope is rejected`() {
        ApiKeyScope.fromValue("directory:read") shouldBe ApiKeyScope.DIRECTORY_READ
        shouldThrow<IllegalArgumentException> { ApiKeyScope.fromValue("persons:write") }
    }

    @Test
    fun `generated key has ccp prefix, 8 char display prefix and matching sha-256 hash`() {
        val g = ApiKeyMaterial.generate()
        g.plaintext shouldStartWith "ccp_"
        g.plaintext.length shouldBe 47 // ccp_ + 43 base64url chars (32 bytes)
        g.prefix shouldBe g.plaintext.take(8)
        g.hash shouldBe ApiKeyMaterial.hash(g.plaintext)
        g.hash.length shouldBe 64
        ApiKeyMaterial.isWellFormed(g.plaintext) shouldBe true
    }

    @Test
    fun `generated keys are unique`() {
        (1..50).map { ApiKeyMaterial.generate().plaintext }.toSet().size shouldBe 50
    }

    @Test
    fun `malformed keys are not well formed`() {
        ApiKeyMaterial.isWellFormed("ccp_short") shouldBe false
        ApiKeyMaterial.isWellFormed("xxx_" + "a".repeat(43)) shouldBe false
        ApiKeyMaterial.isWellFormed("ccp_" + "a".repeat(42) + "!") shouldBe false
        ApiKeyMaterial.isWellFormed("") shouldBe false
    }

    @Test
    fun `hash comparison is exact`() {
        ApiKeyMaterial.hashesEqual("abc", "abc") shouldBe true
        ApiKeyMaterial.hashesEqual("abc", "abd") shouldBe false
        ApiKeyMaterial.hashesEqual("abc", "abcd") shouldBe false
    }
}
