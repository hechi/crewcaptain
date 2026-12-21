package com.peoplemanager.adapters.web.dto

import com.peoplemanager.domain.ApiKey
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class CreateApiKeyRequest(
    @field:NotBlank(message = "must not be blank")
    @field:Size(max = ApiKey.MAX_NAME_LENGTH, message = "must not exceed 100 characters")
    val name: String? = null,

    @field:Min(1, message = "must be at least 1")
    @field:Max(ApiKey.MAX_EXPIRY_DAYS.toLong(), message = "must not exceed 365")
    val expiresInDays: Int? = null
)

/** Listing view of a key. Never contains the key or its hash. */
data class ApiKeyResponse(
    val id: UUID,
    val name: String,
    val prefix: String,
    val scopes: List<String>,
    val expiresAt: Instant,
    val lastUsedAt: Instant?,
    val createdAt: Instant,
    val revokedAt: Instant?
) {
    companion object {
        fun from(key: ApiKey) = ApiKeyResponse(
            id = key.id.value,
            name = key.name,
            prefix = key.keyPrefix,
            scopes = key.scopes.map { it.value }.sorted(),
            expiresAt = key.expiresAt,
            lastUsedAt = key.lastUsedAt,
            createdAt = key.createdAt,
            revokedAt = key.revokedAt
        )
    }
}

/** Creation response: the only place the plaintext key ever appears. */
data class CreatedApiKeyResponse(
    val id: UUID,
    val name: String,
    val prefix: String,
    val scopes: List<String>,
    val expiresAt: Instant,
    val createdAt: Instant,
    val key: String
) {
    companion object {
        fun from(key: ApiKey, plaintext: String) = CreatedApiKeyResponse(
            id = key.id.value,
            name = key.name,
            prefix = key.keyPrefix,
            scopes = key.scopes.map { it.value }.sorted(),
            expiresAt = key.expiresAt,
            createdAt = key.createdAt,
            key = plaintext
        )
    }
}
