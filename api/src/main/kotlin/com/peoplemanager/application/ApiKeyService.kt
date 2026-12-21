package com.peoplemanager.application

import com.peoplemanager.application.commands.CreateApiKeyCommand
import com.peoplemanager.application.commands.RevokeApiKeyCommand
import com.peoplemanager.application.port.input.ApiKeyAuthenticationPort
import com.peoplemanager.application.port.input.ApiKeyCommandPort
import com.peoplemanager.application.port.input.ApiKeyQueryPort
import com.peoplemanager.application.port.input.AuthenticatedApiKey
import com.peoplemanager.application.port.input.CreatedApiKey
import com.peoplemanager.application.port.output.ApiKeyRepository
import com.peoplemanager.application.queries.ListApiKeysQuery
import com.peoplemanager.domain.ApiKey
import com.peoplemanager.domain.ApiKeyId
import com.peoplemanager.domain.ApiKeyScope
import com.peoplemanager.domain.AuditLogEntry
import com.peoplemanager.domain.service.ApiKeyMaterial
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.temporal.ChronoUnit

class ApiKeyNotFoundException(id: ApiKeyId) : RuntimeException("API key not found: ${id.value}")

class ApiKeyLimitExceededException :
    RuntimeException("Active API key limit of ${ApiKey.MAX_ACTIVE_KEYS_PER_USER} reached. Revoke a key first.")

@Service
@Transactional
class ApiKeyService(
    private val apiKeyRepository: ApiKeyRepository,
    private val auditLogService: AuditLogService,
    private val clock: Clock = Clock.systemUTC()
) : ApiKeyCommandPort, ApiKeyQueryPort, ApiKeyAuthenticationPort {

    override fun createApiKey(command: CreateApiKeyCommand): CreatedApiKey {
        val now = clock.instant()
        if (apiKeyRepository.countActiveByUserId(command.userId, now) >= ApiKey.MAX_ACTIVE_KEYS_PER_USER) {
            throw ApiKeyLimitExceededException()
        }
        val material = ApiKeyMaterial.generate()
        val apiKey = ApiKey(
            id = ApiKeyId.generate(),
            userId = command.userId,
            name = command.name.trim(),
            keyPrefix = material.prefix,
            keyHash = material.hash,
            scopes = setOf(ApiKeyScope.DIRECTORY_READ),
            expiresAt = now.plus(command.expiresInDays.toLong(), ChronoUnit.DAYS),
            createdAt = now
        )
        val saved = apiKeyRepository.save(apiKey)
        auditLogService.record(AuditLogEntry.apiKeyCreated(command.userId, saved.id, saved.name))
        return CreatedApiKey(saved, material.plaintext)
    }

    override fun revokeApiKey(command: RevokeApiKeyCommand) {
        val apiKey = apiKeyRepository.findByIdAndUserId(command.apiKeyId, command.userId)
            ?: throw ApiKeyNotFoundException(command.apiKeyId)
        if (apiKey.isRevoked()) return // idempotent: keep the original revocation time, no second audit entry
        apiKeyRepository.save(apiKey.revoke(clock.instant()))
        auditLogService.record(AuditLogEntry.apiKeyRevoked(command.userId, apiKey.id, apiKey.name))
    }

    @Transactional(readOnly = true)
    override fun listApiKeys(query: ListApiKeysQuery): List<ApiKey> =
        apiKeyRepository.findAllByUserId(query.userId)

    override fun authenticate(plaintextKey: String): AuthenticatedApiKey? {
        if (!ApiKeyMaterial.isWellFormed(plaintextKey)) return null
        val hash = ApiKeyMaterial.hash(plaintextKey)
        val apiKey = apiKeyRepository.findByKeyHash(hash) ?: return null
        if (!ApiKeyMaterial.hashesEqual(hash, apiKey.keyHash)) return null
        val now = clock.instant()
        if (!apiKey.isActive(now)) return null

        // Throttle writes: at most one last_used_at update per key per minute.
        val threshold = now.minus(LAST_USED_WRITE_INTERVAL)
        val last = apiKey.lastUsedAt
        if (last == null || !last.isAfter(threshold)) {
            apiKeyRepository.touchLastUsed(apiKey.id, now, threshold)
        }
        return AuthenticatedApiKey(apiKey.id, apiKey.userId, apiKey.scopes)
    }

    companion object {
        val LAST_USED_WRITE_INTERVAL: Duration = Duration.ofMinutes(1)
    }
}
