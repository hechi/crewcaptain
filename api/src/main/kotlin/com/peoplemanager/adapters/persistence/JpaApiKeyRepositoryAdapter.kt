package com.peoplemanager.adapters.persistence

import com.peoplemanager.application.port.output.ApiKeyRepository
import com.peoplemanager.domain.ApiKey
import com.peoplemanager.domain.ApiKeyId
import com.peoplemanager.domain.ApiKeyScope
import com.peoplemanager.domain.UserId
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Repository
@Transactional
class JpaApiKeyRepositoryAdapter(
    private val springDataApiKeyRepository: SpringDataApiKeyRepository
) : ApiKeyRepository {

    override fun save(apiKey: ApiKey): ApiKey =
        springDataApiKeyRepository.save(apiKey.toEntity()).toDomain()

    override fun findByKeyHash(keyHash: String): ApiKey? =
        springDataApiKeyRepository.findByKeyHash(keyHash)?.toDomain()

    override fun findByIdAndUserId(id: ApiKeyId, userId: UserId): ApiKey? =
        springDataApiKeyRepository.findByIdAndUserId(id.value, userId.value)?.toDomain()

    override fun findAllByUserId(userId: UserId): List<ApiKey> =
        springDataApiKeyRepository.findAllByUserId(userId.value).map { it.toDomain() }

    override fun countActiveByUserId(userId: UserId, now: Instant): Long =
        springDataApiKeyRepository.countActiveByUserId(userId.value, now)

    override fun touchLastUsed(id: ApiKeyId, now: Instant, olderThan: Instant): Boolean =
        springDataApiKeyRepository.touchLastUsed(id.value, now, olderThan) > 0

    private fun ApiKey.toEntity() = ApiKeyEntity(
        id = id.value,
        userId = userId.value,
        name = name,
        keyPrefix = keyPrefix,
        keyHash = keyHash,
        scopes = scopes.map { it.value }.toTypedArray(),
        expiresAt = expiresAt,
        lastUsedAt = lastUsedAt,
        revokedAt = revokedAt,
        createdAt = createdAt
    )

    private fun ApiKeyEntity.toDomain() = ApiKey(
        id = ApiKeyId(id),
        userId = UserId(userId),
        name = name,
        keyPrefix = keyPrefix,
        keyHash = keyHash,
        // unknown scopes grant nothing
        scopes = scopes.mapNotNull { ApiKeyScope.fromValueOrNull(it) }.toSet(),
        expiresAt = expiresAt,
        lastUsedAt = lastUsedAt,
        revokedAt = revokedAt,
        createdAt = createdAt
    )
}
