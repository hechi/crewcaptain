package com.peoplemanager.adapters.persistence

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "api_keys")
class ApiKeyEntity(
    @Id
    @Column(name = "id")
    val id: UUID = UUID.randomUUID(),

    @Column(name = "user_id", nullable = false)
    val userId: UUID = UUID.randomUUID(),

    @Column(name = "name", nullable = false, length = 100)
    var name: String = "",

    @Column(name = "key_prefix", nullable = false, length = 8)
    val keyPrefix: String = "",

    @Column(name = "key_hash", nullable = false, length = 64, updatable = false)
    val keyHash: String = "",

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "scopes", columnDefinition = "text[]", nullable = false)
    var scopes: Array<String> = emptyArray(),

    @Column(name = "expires_at", nullable = false)
    val expiresAt: Instant = Instant.now(),

    @Column(name = "last_used_at")
    var lastUsedAt: Instant? = null,

    @Column(name = "revoked_at")
    var revokedAt: Instant? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now()
)
