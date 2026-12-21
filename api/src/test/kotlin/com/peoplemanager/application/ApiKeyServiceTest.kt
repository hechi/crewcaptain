package com.peoplemanager.application

import com.peoplemanager.application.commands.CreateApiKeyCommand
import com.peoplemanager.application.commands.RevokeApiKeyCommand
import com.peoplemanager.application.port.output.ApiKeyRepository
import com.peoplemanager.application.queries.ListApiKeysQuery
import com.peoplemanager.domain.*
import com.peoplemanager.domain.service.ApiKeyMaterial
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

class ApiKeyServiceTest {

    private val now = Instant.parse("2026-06-01T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val repo = mockk<ApiKeyRepository>()
    private val audit = mockk<AuditLogService>(relaxed = true)
    private val service = ApiKeyService(repo, audit, clock)
    private val userId = UserId.generate()

    @BeforeEach
    fun setUp() {
        every { repo.save(any()) } answers { firstArg() }
        every { repo.countActiveByUserId(any(), any()) } returns 0
    }

    @Nested
    inner class Create {
        @Test
        fun `returns plaintext once, stores only the hash, and defaults to the directory scope`() {
            val created = service.createApiKey(CreateApiKeyCommand(userId, "  Notes sync "))
            created.plaintext.startsWith("ccp_") shouldBe true
            created.apiKey.keyHash shouldBe ApiKeyMaterial.hash(created.plaintext)
            created.apiKey.keyPrefix shouldBe created.plaintext.take(8)
            created.apiKey.name shouldBe "Notes sync"
            created.apiKey.scopes shouldBe setOf(ApiKeyScope.DIRECTORY_READ)
            created.apiKey.expiresAt shouldBe now.plus(90, ChronoUnit.DAYS)

            val saved = slot<ApiKey>()
            verify { repo.save(capture(saved)) }
            saved.captured.toString() shouldNotContain created.plaintext
        }

        @Test
        fun `honours expiresInDays`() {
            service.createApiKey(CreateApiKeyCommand(userId, "k", 365)).apiKey.expiresAt shouldBe now.plus(365, ChronoUnit.DAYS)
        }

        @Test
        fun `writes an audit entry without the key`() {
            val created = service.createApiKey(CreateApiKeyCommand(userId, "Notes sync"))
            val entry = slot<AuditLogEntry>()
            verify { audit.record(capture(entry)) }
            entry.captured.action shouldBe AuditAction.CREATE
            entry.captured.entityType shouldBe AuditEntityType.API_KEY
            entry.captured.userId shouldBe userId
            entry.captured.summary shouldNotContain created.plaintext
            entry.captured.summary shouldNotContain created.apiKey.keyHash
        }

        @Test
        fun `rejects the 11th active key`() {
            every { repo.countActiveByUserId(userId, now) } returns 10
            shouldThrow<ApiKeyLimitExceededException> { service.createApiKey(CreateApiKeyCommand(userId, "k")) }
            verify(exactly = 0) { repo.save(any()) }
        }

        @Test
        fun `command rejects out of range expiry and blank name`() {
            shouldThrow<IllegalArgumentException> { CreateApiKeyCommand(userId, "k", 0) }
            shouldThrow<IllegalArgumentException> { CreateApiKeyCommand(userId, "k", 366) }
            shouldThrow<IllegalArgumentException> { CreateApiKeyCommand(userId, " ") }
        }
    }

    @Nested
    inner class Revoke {
        private fun existing(revokedAt: Instant? = null) = ApiKey(
            id = ApiKeyId.generate(), userId = userId, name = "k", keyPrefix = "ccp_abcd", keyHash = "h",
            scopes = setOf(ApiKeyScope.DIRECTORY_READ), expiresAt = now.plus(5, ChronoUnit.DAYS), revokedAt = revokedAt
        )

        @Test
        fun `sets revokedAt and records audit`() {
            val key = existing()
            every { repo.findByIdAndUserId(key.id, userId) } returns key
            service.revokeApiKey(RevokeApiKeyCommand(userId, key.id))
            verify { repo.save(match { it.revokedAt == now }) }
            verify { audit.record(match { it.action == AuditAction.REVOKE && it.entityType == AuditEntityType.API_KEY }) }
        }

        @Test
        fun `another user's key is not found`() {
            val id = ApiKeyId.generate()
            every { repo.findByIdAndUserId(id, userId) } returns null
            shouldThrow<ApiKeyNotFoundException> { service.revokeApiKey(RevokeApiKeyCommand(userId, id)) }
            verify(exactly = 0) { repo.save(any()) }
        }

        @Test
        fun `revoking twice does nothing the second time`() {
            val key = existing(revokedAt = now.minusSeconds(10))
            every { repo.findByIdAndUserId(key.id, userId) } returns key
            service.revokeApiKey(RevokeApiKeyCommand(userId, key.id))
            verify(exactly = 0) { repo.save(any()) }
            verify(exactly = 0) { audit.record(any()) }
        }
    }

    @Test
    fun `list is scoped to the user`() {
        every { repo.findAllByUserId(userId) } returns emptyList()
        service.listApiKeys(ListApiKeysQuery(userId)) shouldBe emptyList()
        verify { repo.findAllByUserId(userId) }
    }

    @Nested
    inner class Authenticate {
        private val material = ApiKeyMaterial.generate()

        private fun stored(
            expiresAt: Instant = now.plus(1, ChronoUnit.DAYS),
            revokedAt: Instant? = null,
            lastUsedAt: Instant? = null
        ) = ApiKey(
            id = ApiKeyId.generate(), userId = userId, name = "k", keyPrefix = material.prefix, keyHash = material.hash,
            scopes = setOf(ApiKeyScope.DIRECTORY_READ), expiresAt = expiresAt, revokedAt = revokedAt, lastUsedAt = lastUsedAt
        )

        @BeforeEach
        fun touch() {
            every { repo.touchLastUsed(any(), any(), any()) } returns true
        }

        @Test
        fun `valid key resolves to its owner and scopes`() {
            val key = stored()
            every { repo.findByKeyHash(material.hash) } returns key
            val result = service.authenticate(material.plaintext)
            result shouldNotBe null
            result!!.userId shouldBe userId
            result.scopes shouldBe setOf(ApiKeyScope.DIRECTORY_READ)
        }

        @Test
        fun `unknown key is rejected`() {
            every { repo.findByKeyHash(any()) } returns null
            service.authenticate(material.plaintext) shouldBe null
        }

        @Test
        fun `malformed key is rejected without touching the database`() {
            service.authenticate("ccp_nope") shouldBe null
            verify(exactly = 0) { repo.findByKeyHash(any()) }
        }

        @Test
        fun `expired key is rejected`() {
            every { repo.findByKeyHash(material.hash) } returns stored(expiresAt = now.minusSeconds(1))
            service.authenticate(material.plaintext) shouldBe null
            verify(exactly = 0) { repo.touchLastUsed(any(), any(), any()) }
        }

        @Test
        fun `revoked key is rejected`() {
            every { repo.findByKeyHash(material.hash) } returns stored(revokedAt = now.minusSeconds(1))
            service.authenticate(material.plaintext) shouldBe null
        }

        @Test
        fun `lastUsedAt is written when never used`() {
            every { repo.findByKeyHash(material.hash) } returns stored(lastUsedAt = null)
            service.authenticate(material.plaintext)
            verify(exactly = 1) { repo.touchLastUsed(any(), now, now.minusSeconds(60)) }
        }

        @Test
        fun `lastUsedAt is not written again within a minute`() {
            every { repo.findByKeyHash(material.hash) } returns stored(lastUsedAt = now.minusSeconds(30))
            service.authenticate(material.plaintext) shouldNotBe null
            verify(exactly = 0) { repo.touchLastUsed(any(), any(), any()) }
        }

        @Test
        fun `lastUsedAt is written again after a minute`() {
            every { repo.findByKeyHash(material.hash) } returns stored(lastUsedAt = now.minusSeconds(61))
            service.authenticate(material.plaintext)
            verify(exactly = 1) { repo.touchLastUsed(any(), any(), any()) }
        }
    }
}
