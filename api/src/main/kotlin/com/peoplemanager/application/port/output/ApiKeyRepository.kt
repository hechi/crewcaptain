package com.peoplemanager.application.port.output

import com.peoplemanager.domain.ApiKey
import com.peoplemanager.domain.ApiKeyId
import com.peoplemanager.domain.UserId
import java.time.Instant

interface ApiKeyRepository {
    fun save(apiKey: ApiKey): ApiKey
    fun findByKeyHash(keyHash: String): ApiKey?
    fun findByIdAndUserId(id: ApiKeyId, userId: UserId): ApiKey?
    fun findAllByUserId(userId: UserId): List<ApiKey>
    fun countActiveByUserId(userId: UserId, now: Instant): Long

    /** Sets last_used_at to [now] only if it is null or not after [olderThan]. Returns true if a row changed. */
    fun touchLastUsed(id: ApiKeyId, now: Instant, olderThan: Instant): Boolean
}
