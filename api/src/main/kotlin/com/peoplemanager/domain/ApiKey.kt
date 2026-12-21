package com.peoplemanager.domain

import java.time.Instant
import java.util.UUID

@JvmInline
value class ApiKeyId(val value: UUID) {
    companion object {
        fun generate(): ApiKeyId = ApiKeyId(UUID.randomUUID())
    }
}

/** Permissions an API key can carry. Only one exists today: read-only access to the people directory. */
enum class ApiKeyScope(val value: String) {
    DIRECTORY_READ("directory:read");

    companion object {
        fun fromValue(value: String): ApiKeyScope =
            fromValueOrNull(value) ?: throw IllegalArgumentException("Unknown API key scope: $value")

        fun fromValueOrNull(value: String): ApiKeyScope? = entries.firstOrNull { it.value == value }
    }
}

/**
 * A long-lived, revocable, per-user credential for machine access to a narrow, read-only part of the API.
 * Only the SHA-256 hash of the key is held here; the plaintext is shown once at creation and never stored.
 */
data class ApiKey(
    val id: ApiKeyId,
    val userId: UserId,
    val name: String,
    val keyPrefix: String,
    val keyHash: String,
    val scopes: Set<ApiKeyScope>,
    val expiresAt: Instant,
    val lastUsedAt: Instant? = null,
    val revokedAt: Instant? = null,
    val createdAt: Instant = Instant.now()
) {
    init {
        require(name.isNotBlank()) { "API key name must not be blank" }
        require(name.length <= MAX_NAME_LENGTH) { "API key name must not exceed $MAX_NAME_LENGTH characters" }
    }

    fun isRevoked(): Boolean = revokedAt != null

    fun isExpired(now: Instant = Instant.now()): Boolean = !expiresAt.isAfter(now)

    fun isActive(now: Instant = Instant.now()): Boolean = !isRevoked() && !isExpired(now)

    fun revoke(now: Instant = Instant.now()): ApiKey = if (isRevoked()) this else copy(revokedAt = now)

    companion object {
        const val MAX_NAME_LENGTH = 100
        const val DEFAULT_EXPIRY_DAYS = 90
        const val MAX_EXPIRY_DAYS = 365
        const val MAX_ACTIVE_KEYS_PER_USER = 10
    }
}

/** The narrow, sync-oriented view of a person that the directory endpoint exposes. */
data class DirectoryEntry(
    val id: PersonId,
    val name: String,
    val preferredName: String?,
    val email: String?,
    val deletedAt: Instant?,
    val updatedAt: Instant
)
