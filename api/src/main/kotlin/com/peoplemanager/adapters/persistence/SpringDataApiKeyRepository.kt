package com.peoplemanager.adapters.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface SpringDataApiKeyRepository : JpaRepository<ApiKeyEntity, UUID> {

    fun findByKeyHash(keyHash: String): ApiKeyEntity?

    @Query("SELECT k FROM ApiKeyEntity k WHERE k.id = :id AND k.userId = :userId")
    fun findByIdAndUserId(@Param("id") id: UUID, @Param("userId") userId: UUID): ApiKeyEntity?

    @Query("SELECT k FROM ApiKeyEntity k WHERE k.userId = :userId ORDER BY k.createdAt DESC")
    fun findAllByUserId(@Param("userId") userId: UUID): List<ApiKeyEntity>

    @Query("SELECT COUNT(k) FROM ApiKeyEntity k WHERE k.userId = :userId AND k.revokedAt IS NULL AND k.expiresAt > :now")
    fun countActiveByUserId(@Param("userId") userId: UUID, @Param("now") now: Instant): Long

    @Modifying
    @Query("UPDATE ApiKeyEntity k SET k.lastUsedAt = :now WHERE k.id = :id AND (k.lastUsedAt IS NULL OR k.lastUsedAt <= :olderThan)")
    fun touchLastUsed(@Param("id") id: UUID, @Param("now") now: Instant, @Param("olderThan") olderThan: Instant): Int
}
